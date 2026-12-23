use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct McAccount {
    pub id: String,
    pub username: String,
    pub uuid: String,
    pub access_token: String,
    pub refresh_token: String,
    pub expires_at: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModEntry {
    pub file_name: String,
    pub name: String,
    pub enabled: bool,
    pub is_scuffle_client: Option<bool>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct McInstance {
    pub id: String,
    pub name: String,
    pub mc_version: String,
    pub loader_version: String,
    pub account_id: Option<String>,
    pub ram_mb: u32,
    pub java_path: String,
    pub jvm_args: String,
    pub game_dir: String,
    pub mods: Vec<ModEntry>,
    pub last_played: Option<u64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct LauncherCustomization {
    pub preset: String,
    pub accent_color: String,
    pub secondary_accent: String,
    pub compact_sidebar: bool,
    pub border_radius: String,
    pub background_opacity: f64,
    pub custom_title: String,
    pub in_game_hud_enabled: bool,
    pub in_game_custom_menu: bool,
    pub pvp_modules: serde_json::Value,
    pub crosshair: serde_json::Value,
    pub optimizations: serde_json::Value,
    pub console_behavior: String,
}

impl Default for LauncherCustomization {
    fn default() -> Self {
        Self {
            preset: "scuffle".to_string(),
            accent_color: "#22c55e".to_string(),
            secondary_accent: "#a855f7".to_string(),
            compact_sidebar: false,
            border_radius: "rounded".to_string(),
            background_opacity: 1.0,
            custom_title: "ScuffleClient".to_string(),
            in_game_hud_enabled: true,
            in_game_custom_menu: true,
            pvp_modules: serde_json::json!({
                "toggleSprint": true,
                "cpsCounter": true,
                "keystrokes": true,
                "armorHud": true,
                "fullbright": true,
                "fpsCoords": true
            }),
            crosshair: serde_json::json!({
                "enabled": true,
                "style": "cross",
                "color": "#22c55e",
                "size": 7,
                "gap": 2,
                "thickness": 2
            }),
            optimizations: serde_json::json!({
                "fpsBoost": true,
                "lowParticles": false,
                "lowFire": true,
                "clearWeather": false,
                "fullbright": true
            }),
            console_behavior: "switch_tab".to_string(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase", default)]
pub struct PersistedState {
    pub accounts: Vec<McAccount>,
    pub instances: Vec<McInstance>,
    pub customization: LauncherCustomization,
    pub msa_client_id: String,
    pub backend_url: String,
    pub curseforge_api_key: String,
}
