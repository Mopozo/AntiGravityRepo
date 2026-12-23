use crate::models::McAccount;
use serde::{Deserialize, Serialize};
use serde_json::json;
use std::sync::{Arc, Mutex};
use std::time::{SystemTime, UNIX_EPOCH};
use tauri::{AppHandle, Manager, WebviewUrl, WebviewWindowBuilder, WindowEvent};

const MC_PUBLIC_CLIENT_ID: &str = "00000000402b5328";
const MC_REDIRECT_URI: &str = "https://login.live.com/oauth20_desktop.srf";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DeviceCodeInfo {
    pub device_code: String,
    pub user_code: String,
    pub verification_uri: String,
    pub expires_in: u64,
    pub interval: u64,
    pub message: String,
}

#[derive(Debug, Deserialize)]
struct MsaTokenResponse {
    access_token: Option<String>,
    refresh_token: Option<String>,
    expires_in: Option<u64>,
    error: Option<String>,
    error_description: Option<String>,
}

#[derive(Debug, Deserialize)]
struct XblResponse {
    #[serde(rename = "Token")]
    token: String,
    #[serde(rename = "DisplayClaims")]
    display_claims: XblClaims,
}

#[derive(Debug, Deserialize)]
struct XblClaims {
    xui: Vec<XblXui>,
}

#[derive(Debug, Deserialize)]
struct XblXui {
    uhs: String,
}

#[derive(Debug, Deserialize)]
struct McAuthResponse {
    access_token: String,
    expires_in: u64,
}

#[derive(Debug, Deserialize)]
struct McProfileResponse {
    id: String,
    name: String,
}

async fn exchange_msa_to_minecraft(
    client: &reqwest::Client,
    msa_access: &str,
    msa_refresh: String,
    expires_in: u64,
) -> Result<McAccount, String> {
    // Try standard prefixes for Xbox Live RPS ticket (Azure v2 uses "d=", Live.com MBI_SSL uses raw or "t=")
    let mut xbl_opt: Option<XblResponse> = None;
    let mut last_err = String::new();
    for ticket in [
        format!("d={msa_access}"),
        msa_access.to_string(),
        format!("t={msa_access}"),
    ] {
        let xbl_res = client
            .post("https://user.auth.xboxlive.com/user/authenticate")
            .json(&json!({
                "Properties": {
                    "AuthMethod": "RPS",
                    "SiteName": "user.auth.xboxlive.com",
                    "RpsTicket": ticket
                },
                "RelyingParty": "http://auth.xboxlive.com",
                "TokenType": "JWT"
            }))
            .send()
            .await
            .map_err(|e| format!("XBL auth failed: {e}"))?;

        if xbl_res.status().is_success() {
            xbl_opt = Some(
                xbl_res
                    .json()
                    .await
                    .map_err(|e| format!("XBL parse error: {e}"))?,
            );
            break;
        }
        last_err = xbl_res.text().await.unwrap_or_default();
    }

    let xbl = xbl_opt.ok_or_else(|| format!("Xbox Live error: {last_err}"))?;
    let uhs = xbl
        .display_claims
        .xui
        .first()
        .map(|x| x.uhs.clone())
        .ok_or("Missing XBL user hash (uhs)")?;

    let xsts_res = client
        .post("https://xsts.auth.xboxlive.com/xsts/authorize")
        .json(&json!({
            "Properties": {
                "SandboxId": "RETAIL",
                "UserTokens": [xbl.token]
            },
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT"
        }))
        .send()
        .await
        .map_err(|e| format!("XSTS auth failed: {e}"))?;

    if !xsts_res.status().is_success() {
        let body = xsts_res.text().await.unwrap_or_default();
        return Err(format!("XSTS error: {body}"));
    }

    let xsts: XblResponse = xsts_res
        .json()
        .await
        .map_err(|e| format!("XSTS parse error: {e}"))?;

    let mc_res = client
        .post("https://api.minecraftservices.com/authentication/login_with_xbox")
        .json(&json!({
            "identityToken": format!("XBL3.0 x={uhs};{}", xsts.token)
        }))
        .send()
        .await
        .map_err(|e| format!("Minecraft login_with_xbox failed: {e}"))?;

    if !mc_res.status().is_success() {
        let body = mc_res.text().await.unwrap_or_default();
        return Err(format!("Minecraft auth error: {body}"));
    }

    let mc_auth: McAuthResponse = mc_res
        .json()
        .await
        .map_err(|e| format!("Minecraft auth parse error: {e}"))?;

    let profile_res = client
        .get("https://api.minecraftservices.com/minecraft/profile")
        .bearer_auth(&mc_auth.access_token)
        .send()
        .await
        .map_err(|e| format!("Profile request failed: {e}"))?;

    if !profile_res.status().is_success() {
        let body = profile_res.text().await.unwrap_or_default();
        return Err(format!(
            "Failed to load Minecraft profile (does this account own Minecraft?): {body}"
        ));
    }

    let profile: McProfileResponse = profile_res
        .json()
        .await
        .map_err(|e| format!("Profile parse error: {e}"))?;

    let now = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs();

    Ok(McAccount {
        id: uuid::Uuid::new_v4().to_string(),
        username: profile.name,
        uuid: profile.id,
        access_token: mc_auth.access_token,
        refresh_token: msa_refresh,
        expires_at: now + mc_auth.expires_in.max(expires_in),
    })
}

pub async fn login_with_microsoft_webview(app: &AppHandle) -> Result<McAccount, String> {
    if let Some(existing) = app.get_webview_window("msa_login") {
        let _ = existing.close();
    }

    let auth_url_str = format!(
        "https://login.live.com/oauth20_authorize.srf?client_id={MC_PUBLIC_CLIENT_ID}&response_type=code&redirect_uri={MC_REDIRECT_URI}&scope=service::user.auth.xboxlive.com::MBI_SSL&prompt=select_account"
    );
    let auth_url: tauri::Url = auth_url_str
        .parse()
        .map_err(|e| format!("Invalid Microsoft auth URL: {e}"))?;

    let (tx, rx) = tokio::sync::oneshot::channel::<Result<String, String>>();
    let tx_shared = Arc::new(Mutex::new(Some(tx)));
    let tx_nav = Arc::clone(&tx_shared);
    let tx_close = Arc::clone(&tx_shared);

    let login_window = WebviewWindowBuilder::new(app, "msa_login", WebviewUrl::External(auth_url))
        .title("Sign in with Microsoft — ScuffleClient")
        .inner_size(520.0, 680.0)
        .center()
        .on_navigation(move |nav_url| {
            let s = nav_url.as_str();
            if s.starts_with(MC_REDIRECT_URI) {
                let mut code_res: Result<String, String> =
                    Err("Microsoft sign-in was cancelled.".to_string());
                for (k, v) in nav_url.query_pairs() {
                    if k == "code" {
                        code_res = Ok(v.to_string());
                        break;
                    }
                    if k == "error_description" || k == "error" {
                        code_res = Err(format!("Microsoft sign-in failed: {v}"));
                    }
                }
                if let Some(sender) = tx_nav.lock().ok().and_then(|mut g| g.take()) {
                    let _ = sender.send(code_res);
                }
                return false;
            }
            true
        })
        .build()
        .map_err(|e| format!("Failed opening Microsoft sign-in window: {e}"))?;

    login_window.on_window_event(move |ev| {
        if let WindowEvent::Destroyed = ev {
            if let Some(sender) = tx_close.lock().ok().and_then(|mut g| g.take()) {
                let _ = sender.send(Err("Sign-in window closed before completing login.".to_string()));
            }
        }
    });

    let code = rx
        .await
        .map_err(|_| "Microsoft sign-in cancelled.".to_string())??;

    if let Some(win) = app.get_webview_window("msa_login") {
        let _ = win.close();
    }

    let client = reqwest::Client::new();
    let token_res = client
        .post("https://login.live.com/oauth20_token.srf")
        .form(&[
            ("client_id", MC_PUBLIC_CLIENT_ID),
            ("code", code.as_str()),
            ("grant_type", "authorization_code"),
            ("redirect_uri", MC_REDIRECT_URI),
            ("scope", "service::user.auth.xboxlive.com::MBI_SSL"),
        ])
        .send()
        .await
        .map_err(|e| format!("Microsoft token exchange failed: {e}"))?;

    let token_json: MsaTokenResponse = token_res
        .json()
        .await
        .map_err(|e| format!("Failed parsing Microsoft token response: {e}"))?;

    if let Some(err) = token_json.error.as_deref() {
        return Err(format!(
            "Microsoft auth error ({err}): {}",
            token_json.error_description.unwrap_or_default()
        ));
    }

    let msa_access = token_json
        .access_token
        .ok_or("Missing access_token in Microsoft token response")?;
    let msa_refresh = token_json.refresh_token.unwrap_or_default();

    exchange_msa_to_minecraft(
        &client,
        &msa_access,
        msa_refresh,
        token_json.expires_in.unwrap_or(3600),
    )
    .await
}

pub async fn start_device_auth(client_id: &str) -> Result<DeviceCodeInfo, String> {
    let client = reqwest::Client::new();
    let res = client
        .post("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode")
        .form(&[
            ("client_id", client_id),
            ("scope", "XboxLive.signin offline_access"),
        ])
        .send()
        .await
        .map_err(|e| format!("Network error requesting device code: {e}"))?;

    if !res.status().is_success() {
        let body = res.text().await.unwrap_or_default();
        return Err(format!("Microsoft device code error: {body}"));
    }

    res.json::<DeviceCodeInfo>()
        .await
        .map_err(|e| format!("Invalid device code response: {e}"))
}

pub async fn poll_device_auth(
    client_id: &str,
    device_code: &str,
) -> Result<Option<McAccount>, String> {
    let client = reqwest::Client::new();
    let token_res = client
        .post("https://login.microsoftonline.com/consumers/oauth2/v2.0/token")
        .form(&[
            ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
            ("client_id", client_id),
            ("device_code", device_code),
        ])
        .send()
        .await
        .map_err(|e| format!("Token request failed: {e}"))?;

    let token_json: MsaTokenResponse = token_res
        .json()
        .await
        .map_err(|e| format!("Failed parsing MSA token response: {e}"))?;

    if let Some(err) = token_json.error.as_deref() {
        if err == "authorization_pending" || err == "slow_down" {
            return Ok(None);
        }
        return Err(format!(
            "Microsoft auth error ({err}): {}",
            token_json.error_description.unwrap_or_default()
        ));
    }

    let msa_access = token_json
        .access_token
        .ok_or("Missing access_token in MSA response")?;
    let msa_refresh = token_json.refresh_token.unwrap_or_default();

    let acc = exchange_msa_to_minecraft(
        &client,
        &msa_access,
        msa_refresh,
        token_json.expires_in.unwrap_or(3600),
    )
    .await?;

    Ok(Some(acc))
}
