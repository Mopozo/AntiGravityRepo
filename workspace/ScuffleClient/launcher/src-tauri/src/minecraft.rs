use crate::models::{LauncherCustomization, McAccount, McInstance};
use serde::{Deserialize, Serialize};
use serde_json::json;
use std::collections::HashMap;
use std::fs;
use std::io::{BufRead, BufReader, Read};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
#[cfg(target_os = "windows")]
use std::os::windows::process::CommandExt;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use tauri::{AppHandle, Emitter};
use tokio::sync::Semaphore;
use tokio::task::JoinSet;

pub struct RunningProcesses(pub Mutex<HashMap<String, Child>>);
pub struct InstanceLogs(pub Arc<Mutex<HashMap<String, Vec<String>>>>);

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct McLogEvent {
    pub instance_id: String,
    pub instance_name: String,
    pub line: String,
}

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct LaunchProgressEvent {
    pub instance_id: String,
    pub stage: String,
}

#[derive(Deserialize)]
struct VersionManifest {
    versions: Vec<ManifestEntry>,
}

#[derive(Deserialize)]
struct ManifestEntry {
    id: String,
    url: String,
}

#[derive(Deserialize)]
struct VanillaProfile {
    #[serde(rename = "assetIndex")]
    asset_index: AssetIndexMeta,
    downloads: ProfileDownloads,
    libraries: Vec<VanillaLibrary>,
}

#[derive(Deserialize)]
struct AssetIndexMeta {
    id: String,
    url: String,
}

#[derive(Deserialize)]
struct ProfileDownloads {
    client: DownloadArtifact,
}

#[derive(Deserialize)]
struct DownloadArtifact {
    url: String,
}

#[derive(Deserialize)]
struct VanillaLibrary {
    downloads: Option<LibraryDownloads>,
    rules: Option<Vec<Rule>>,
}

#[derive(Deserialize)]
struct LibraryDownloads {
    artifact: Option<LibraryArtifact>,
    classifiers: Option<HashMap<String, LibraryArtifact>>,
}

#[derive(Deserialize)]
struct LibraryArtifact {
    path: String,
    url: String,
}

#[derive(Deserialize)]
struct Rule {
    action: String,
    os: Option<OsRule>,
}

#[derive(Deserialize)]
struct OsRule {
    name: Option<String>,
    arch: Option<String>,
}

#[derive(Deserialize)]
struct FabricProfile {
    #[serde(rename = "mainClass")]
    main_class: String,
    libraries: Vec<FabricLibrary>,
}

#[derive(Deserialize)]
struct FabricLibrary {
    name: String,
    url: Option<String>,
}

#[derive(Deserialize)]
struct AssetIndexJson {
    objects: HashMap<String, AssetObject>,
}

#[derive(Deserialize)]
struct AssetObject {
    hash: String,
}

fn rule_allows_windows(rules: &Option<Vec<Rule>>) -> bool {
    let Some(rules) = rules else {
        return true;
    };
    let mut allowed = false;
    for r in rules {
        let matches = match &r.os {
            None => true,
            Some(os) => {
                let name_ok = os.name.as_deref().is_none_or(|n| n == "windows");
                let arch_ok = os
                    .arch
                    .as_deref()
                    .is_none_or(|a| a == "x86_64" || a == "amd64");
                name_ok && arch_ok
            }
        };
        if matches {
            allowed = r.action == "allow";
        }
    }
    allowed
}

fn resolve_java_executable(configured: &str) -> String {
    let trimmed = configured.trim();
    if !trimmed.is_empty() && trimmed != "java" {
        return trimmed.to_string();
    }
    // Prefer JDK 25 if installed under C:\Program Files\Java (required target for MC 26.3)
    if let Ok(rd) = fs::read_dir(r"C:\Program Files\Java") {
        for entry in rd.flatten() {
            let name = entry.file_name().to_string_lossy().to_string();
            if name.starts_with("jdk-25") {
                let candidate = entry.path().join("bin").join("java.exe");
                if candidate.is_file() {
                    return candidate.to_string_lossy().to_string();
                }
            }
        }
    }
    "java".to_string()
}

fn vanilla_dot_minecraft() -> Option<PathBuf> {
    std::env::var_os("APPDATA").map(|appdata| PathBuf::from(appdata).join(".minecraft"))
}

fn try_seed_from_local(dest: &Path, local_seed: Option<&Path>) -> bool {
    if dest.exists() {
        return true;
    }
    if let Some(src) = local_seed {
        if src.is_file() {
            if let Some(parent) = dest.parent() {
                let _ = fs::create_dir_all(parent);
            }
            if fs::copy(src, dest).is_ok() {
                return true;
            }
        }
    }
    false
}

async fn download_if_missing(
    client: &reqwest::Client,
    url: &str,
    dest: &Path,
    local_seed: Option<&Path>,
) -> Result<(), String> {
    if try_seed_from_local(dest, local_seed) {
        return Ok(());
    }
    if let Some(parent) = dest.parent() {
        fs::create_dir_all(parent).map_err(|e| format!("Failed creating parent dir: {e}"))?;
    }
    let bytes = client
        .get(url)
        .send()
        .await
        .map_err(|e| format!("Download failed ({url}): {e}"))?
        .error_for_status()
        .map_err(|e| format!("HTTP error ({url}): {e}"))?
        .bytes()
        .await
        .map_err(|e| format!("Read bytes failed ({url}): {e}"))?;

    fs::write(dest, &bytes).map_err(|e| format!("Failed writing {}: {e}", dest.display()))
}

async fn download_batch_parallel(
    app: &AppHandle,
    instance_id: &str,
    label: &str,
    client: &reqwest::Client,
    items: Vec<(String, PathBuf, Option<PathBuf>)>,
) -> Result<(), String> {
    let missing: Vec<(String, PathBuf, Option<PathBuf>)> = items
        .into_iter()
        .filter(|(_, dest, seed)| !try_seed_from_local(dest, seed.as_deref()))
        .collect();

    let total = missing.len();
    if total == 0 {
        return Ok(());
    }

    let sem = Arc::new(Semaphore::new(40));
    let done = Arc::new(AtomicUsize::new(0));
    let mut set = JoinSet::new();

    for (url, dest, _) in missing {
        let sem = Arc::clone(&sem);
        let client = client.clone();
        let done = Arc::clone(&done);
        let app = app.clone();
        let id = instance_id.to_string();
        let lbl = label.to_string();

        set.spawn(async move {
            let _permit = sem.acquire().await.map_err(|e| e.to_string())?;
            if let Some(parent) = dest.parent() {
                fs::create_dir_all(parent)
                    .map_err(|e| format!("Failed creating parent dir: {e}"))?;
            }
            let bytes = client
                .get(&url)
                .send()
                .await
                .map_err(|e| format!("Download failed ({url}): {e}"))?
                .error_for_status()
                .map_err(|e| format!("HTTP error ({url}): {e}"))?
                .bytes()
                .await
                .map_err(|e| format!("Read bytes failed ({url}): {e}"))?;

            fs::write(&dest, &bytes)
                .map_err(|e| format!("Failed writing {}: {e}", dest.display()))?;

            let completed = done.fetch_add(1, Ordering::Relaxed) + 1;
            if completed == total || completed % 50 == 0 {
                let _ = app.emit(
                    "launch-progress",
                    LaunchProgressEvent {
                        instance_id: id,
                        stage: format!("{lbl}: {completed}/{total}"),
                    },
                );
            }
            Ok::<(), String>(())
        });
    }

    while let Some(res) = set.join_next().await {
        res.map_err(|e| format!("Download task panicked: {e}"))??;
    }

    Ok(())
}

fn maven_coords_to_path(coords: &str) -> Result<String, String> {
    let parts: Vec<&str> = coords.split(':').collect();
    if parts.len() < 3 {
        return Err(format!("Invalid maven coords: {coords}"));
    }
    let group = parts[0].replace('.', "/");
    let artifact = parts[1];
    let version = parts[2];
    if parts.len() >= 4 {
        let classifier = parts[3];
        return Ok(format!(
            "{group}/{artifact}/{version}/{artifact}-{version}-{classifier}.jar"
        ));
    }
    Ok(format!("{group}/{artifact}/{version}/{artifact}-{version}.jar"))
}

fn extract_natives(jar_path: &Path, natives_dir: &Path) -> Result<(), String> {
    fs::create_dir_all(natives_dir).map_err(|e| format!("Failed creating natives dir: {e}"))?;
    let file = fs::File::open(jar_path).map_err(|e| format!("Failed opening native jar: {e}"))?;
    let mut archive = zip::ZipArchive::new(file).map_err(|e| format!("Invalid native zip: {e}"))?;
    for i in 0..archive.len() {
        let mut entry = archive.by_index(i).map_err(|e| format!("Zip entry error: {e}"))?;
        let name = entry.name().to_string();
        if entry.is_dir() || name.starts_with("META-INF") {
            continue;
        }
        if name.ends_with(".dll") || name.ends_with(".so") || name.ends_with(".dylib") {
            let out_name = Path::new(&name)
                .file_name()
                .ok_or("Invalid native file name")?;
            let out_path = natives_dir.join(out_name);
            if !out_path.exists() {
                let mut buf = Vec::new();
                entry
                    .read_to_end(&mut buf)
                    .map_err(|e| format!("Native read error: {e}"))?;
                fs::write(out_path, buf).map_err(|e| format!("Native write error: {e}"))?;
            }
        }
    }
    Ok(())
}

pub fn write_scuffle_config(
    game_dir: &str,
    instance: &McInstance,
    account: &McAccount,
    customization: &LauncherCustomization,
    backend_url: &str,
) -> Result<(), String> {
    let config_dir = Path::new(game_dir).join("config");
    fs::create_dir_all(&config_dir).map_err(|e| format!("Failed creating config dir: {e}"))?;

    let ui_theme = match customization.preset.as_str() {
        "royal_navy" => "ROYAL_NAVY",
        "retro_forge" => "RETRO_FORGE",
        "arcade_quest" => "ARCADE_QUEST",
        _ => "SKYGENS_BLEND",
    };

    let payload = json!({
        "accountUsername": account.username,
        "accountUuid": account.uuid,
        "backendUrl": backend_url,
        "instanceName": instance.name,
        "accentColor": customization.accent_color,
        "secondaryColor": customization.secondary_accent,
        "uiTheme": ui_theme,
        "menuAnimations": true,
        "preset": customization.preset,
        "customTitle": customization.custom_title,
        "inGameHudEnabled": customization.in_game_hud_enabled,
        "inGameCustomMenu": customization.in_game_custom_menu,
        "toggleSprint": customization.pvp_modules.get("toggleSprint").and_then(|v| v.as_bool()).unwrap_or(true),
        "keystrokesHud": customization.pvp_modules.get("keystrokes").and_then(|v| v.as_bool()).unwrap_or(true),
        "cpsCounterHud": customization.pvp_modules.get("cpsCounter").and_then(|v| v.as_bool()).unwrap_or(true),
        "armorHud": customization.pvp_modules.get("armorHud").and_then(|v| v.as_bool()).unwrap_or(true),
        "customCrosshairEnabled": customization.crosshair.get("enabled").and_then(|v| v.as_bool()).unwrap_or(true),
        "crosshairStyle": customization.crosshair.get("style").and_then(|v| v.as_str()).unwrap_or("cross"),
        "crosshairColor": customization.crosshair.get("color").and_then(|v| v.as_str()).unwrap_or("#22c55e"),
        "crosshairSize": customization.crosshair.get("size").and_then(|v| v.as_i64()).unwrap_or(7),
        "crosshairGap": customization.crosshair.get("gap").and_then(|v| v.as_i64()).unwrap_or(2),
        "crosshairThickness": customization.crosshair.get("thickness").and_then(|v| v.as_i64()).unwrap_or(2),
        "fpsBoost": customization.optimizations.get("fpsBoost").and_then(|v| v.as_bool()).unwrap_or(true),
        "lowParticles": customization.optimizations.get("lowParticles").and_then(|v| v.as_bool()).unwrap_or(false),
        "lowFire": customization.optimizations.get("lowFire").and_then(|v| v.as_bool()).unwrap_or(true),
        "clearWeather": customization.optimizations.get("clearWeather").and_then(|v| v.as_bool()).unwrap_or(false),
        "fullbright": customization.optimizations.get("fullbright").and_then(|v| v.as_bool()).unwrap_or(true),
    });

    let serialized = serde_json::to_string_pretty(&payload)
        .map_err(|e| format!("Failed serializing ScuffleClient config: {e}"))?;
    fs::write(config_dir.join("scuffleclient.json"), serialized)
        .map_err(|e| format!("Failed writing scuffleclient.json: {e}"))
}

fn push_log(
    app: &AppHandle,
    logs: &Arc<Mutex<HashMap<String, Vec<String>>>>,
    instance_id: &str,
    instance_name: &str,
    line: String,
) {
    if let Ok(mut guard) = logs.lock() {
        let buf = guard.entry(instance_id.to_string()).or_default();
        if buf.len() >= 1500 {
            buf.drain(0..300);
        }
        buf.push(line.clone());
    }
    let _ = app.emit(
        "mc-log",
        McLogEvent {
            instance_id: instance_id.to_string(),
            instance_name: instance_name.to_string(),
            line,
        },
    );
}

fn spawn_pipe_reader<R: Read + Send + 'static>(
    reader: R,
    app: AppHandle,
    logs: Arc<Mutex<HashMap<String, Vec<String>>>>,
    instance_id: String,
    instance_name: String,
) {
    std::thread::spawn(move || {
        let buf = BufReader::new(reader);
        for line in buf.lines().map_while(Result::ok) {
            push_log(&app, &logs, &instance_id, &instance_name, line);
        }
    });
}

pub async fn launch_instance(
    app: &AppHandle,
    cache_root: &Path,
    instance: McInstance,
    account: McAccount,
    customization: LauncherCustomization,
    backend_url: String,
    processes: &RunningProcesses,
    logs: &InstanceLogs,
) -> Result<u32, String> {
    fs::create_dir_all(&instance.game_dir)
        .map_err(|e| format!("Failed creating instance gameDir: {e}"))?;

    if let Ok(mut guard) = logs.0.lock() {
        guard.insert(
            instance.id.clone(),
            vec![format!(
                "[ScuffleLauncher] Preparing {} (MC {} / Fabric {}) as {}...",
                instance.name, instance.mc_version, instance.loader_version, account.username
            )],
        );
    }

    write_scuffle_config(
        &instance.game_dir,
        &instance,
        &account,
        &customization,
        &backend_url,
    )?;

    if customization.in_game_custom_menu || customization.in_game_hud_enabled {
        let _ = crate::mods::sync_scuffle_mod(&instance.game_dir);
        let mods_dir = Path::new(&instance.game_dir).join("mods");
        let has_fabric_api = fs::read_dir(&mods_dir)
            .ok()
            .into_iter()
            .flatten()
            .flatten()
            .any(|e| {
                let n = e.file_name().to_string_lossy().to_lowercase();
                n.starts_with("fabric-api") && n.ends_with(".jar")
            });
        if !has_fabric_api {
            let _ = app.emit(
                "launch-progress",
                LaunchProgressEvent {
                    instance_id: instance.id.clone(),
                    stage: "Installing Fabric API for ScuffleClient...".to_string(),
                },
            );
            let _ = crate::mods::install_modrinth_optimization_mod(
                &instance.game_dir,
                "fabric-api",
                &instance.mc_version,
            )
            .await;
        }
    }

    let client = reqwest::Client::builder()
        .pool_max_idle_per_host(40)
        .build()
        .map_err(|e| format!("Failed creating HTTP client: {e}"))?;

    let local_mc = vanilla_dot_minecraft();
    let libraries_dir = cache_root.join("libraries");
    let assets_dir = cache_root.join("assets");
    let versions_dir = cache_root.join("versions").join(&instance.mc_version);
    let natives_dir = cache_root.join("natives").join(&instance.mc_version).join("x64");

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            instance_id: instance.id.clone(),
            stage: "Fetching version metadata...".to_string(),
        },
    );

    // 1. Fetch Mojang version manifest
    let manifest: VersionManifest = client
        .get("https://launchermeta.mojang.com/mc/game/version_manifest_v2.json")
        .send()
        .await
        .map_err(|e| format!("Failed fetching version manifest: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Invalid version manifest JSON: {e}"))?;

    let entry = manifest
        .versions
        .into_iter()
        .find(|v| v.id == instance.mc_version)
        .ok_or_else(|| format!("Minecraft version {} not found in manifest", instance.mc_version))?;

    let vanilla: VanillaProfile = client
        .get(&entry.url)
        .send()
        .await
        .map_err(|e| format!("Failed fetching vanilla profile: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Invalid vanilla profile JSON: {e}"))?;

    // 2. Download vanilla client jar
    let client_jar = versions_dir.join(format!("{}.jar", instance.mc_version));
    let client_seed = local_mc.as_ref().map(|p| {
        p.join("versions")
            .join(&instance.mc_version)
            .join(format!("{}.jar", instance.mc_version))
    });
    download_if_missing(
        &client,
        &vanilla.downloads.client.url,
        &client_jar,
        client_seed.as_deref(),
    )
    .await?;

    let mut classpath: Vec<PathBuf> = Vec::new();
    let mut lib_downloads: Vec<(String, PathBuf, Option<PathBuf>)> = Vec::new();
    let mut native_jars: Vec<PathBuf> = Vec::new();

    // 3. Collect vanilla libraries & natives
    for lib in &vanilla.libraries {
        if !rule_allows_windows(&lib.rules) {
            continue;
        }
        if let Some(downloads) = &lib.downloads {
            if let Some(art) = &downloads.artifact {
                let dest = libraries_dir.join(&art.path);
                let seed = local_mc
                    .as_ref()
                    .map(|p| p.join("libraries").join(&art.path));
                lib_downloads.push((art.url.clone(), dest.clone(), seed));
                classpath.push(dest);
            }
            if let Some(classifiers) = &downloads.classifiers {
                if let Some(native_art) = classifiers.get("natives-windows") {
                    let native_dest = libraries_dir.join(&native_art.path);
                    let seed = local_mc
                        .as_ref()
                        .map(|p| p.join("libraries").join(&native_art.path));
                    lib_downloads.push((native_art.url.clone(), native_dest.clone(), seed));
                    native_jars.push(native_dest);
                }
            }
        }
    }

    // 4. Fetch Fabric Loader profile & collect Fabric libraries
    let fabric_url = format!(
        "https://meta.fabricmc.net/v2/versions/loader/{}/{}/profile/json",
        instance.mc_version, instance.loader_version
    );
    let fabric: FabricProfile = client
        .get(&fabric_url)
        .send()
        .await
        .map_err(|e| format!("Failed fetching Fabric profile ({fabric_url}): {e}"))?
        .error_for_status()
        .map_err(|e| format!("Fabric version not found for MC {}: {e}", instance.mc_version))?
        .json()
        .await
        .map_err(|e| format!("Invalid Fabric profile JSON: {e}"))?;

    for flib in &fabric.libraries {
        let rel_path = maven_coords_to_path(&flib.name)?;
        let base_url = flib
            .url
            .as_deref()
            .unwrap_or("https://maven.fabricmc.net/")
            .trim_end_matches('/');
        let full_url = format!("{base_url}/{rel_path}");
        let dest = libraries_dir.join(&rel_path);
        let seed = local_mc
            .as_ref()
            .map(|p| p.join("libraries").join(&rel_path));
        lib_downloads.push((full_url, dest.clone(), seed));
        classpath.push(dest);
    }

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            instance_id: instance.id.clone(),
            stage: "Downloading libraries...".to_string(),
        },
    );
    download_batch_parallel(app, &instance.id, "Libraries", &client, lib_downloads).await?;

    for native_dest in &native_jars {
        extract_natives(native_dest, &natives_dir)?;
    }
    classpath.push(client_jar);

    // 5. Download asset index & assets IN PARALLEL (with local .minecraft seed)
    let index_path = assets_dir
        .join("indexes")
        .join(format!("{}.json", vanilla.asset_index.id));
    let index_seed = local_mc.as_ref().map(|p| {
        p.join("assets")
            .join("indexes")
            .join(format!("{}.json", vanilla.asset_index.id))
    });
    download_if_missing(
        &client,
        &vanilla.asset_index.url,
        &index_path,
        index_seed.as_deref(),
    )
    .await?;

    let index_raw =
        fs::read_to_string(&index_path).map_err(|e| format!("Failed reading asset index: {e}"))?;
    let asset_index: AssetIndexJson =
        serde_json::from_str(&index_raw).map_err(|e| format!("Invalid asset index JSON: {e}"))?;

    let asset_items: Vec<(String, PathBuf, Option<PathBuf>)> = asset_index
        .objects
        .values()
        .map(|obj| {
            let prefix = &obj.hash[..2];
            let dest = assets_dir.join("objects").join(prefix).join(&obj.hash);
            let seed = local_mc
                .as_ref()
                .map(|p| p.join("assets").join("objects").join(prefix).join(&obj.hash));
            let url = format!("https://resources.download.minecraft.net/{prefix}/{}", obj.hash);
            (url, dest, seed)
        })
        .collect();

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            instance_id: instance.id.clone(),
            stage: "Syncing game assets...".to_string(),
        },
    );
    download_batch_parallel(app, &instance.id, "Assets", &client, asset_items).await?;

    // 6. Build classpath and spawn Java process with piped stdout/stderr for Client Console
    let sep = if cfg!(windows) { ";" } else { ":" };
    let cp_str = classpath
        .iter()
        .map(|p| p.to_string_lossy().to_string())
        .collect::<Vec<_>>()
        .join(sep);

    fs::create_dir_all(&natives_dir).ok();
    let java_exe = resolve_java_executable(&instance.java_path);

    let _ = app.emit(
        "launch-progress",
        LaunchProgressEvent {
            instance_id: instance.id.clone(),
            stage: "Starting JVM...".to_string(),
        },
    );

    let jna_dir = natives_dir.join("jna");
    let lwjgl_dir = natives_dir.join("lwjgl");
    let netty_dir = natives_dir.join("netty");
    for d in [&jna_dir, &lwjgl_dir, &netty_dir] {
        let _ = fs::create_dir_all(d);
    }

    let mut cmd = Command::new(&java_exe);
    #[cfg(target_os = "windows")]
    cmd.creation_flags(0x08000000); // CREATE_NO_WINDOW: prevent blank java.exe console popup
    cmd.current_dir(&instance.game_dir)
        .arg(format!("-Xmx{}M", instance.ram_mb))
        .arg("-XX:StackShadowPages=32")
        .arg("--enable-native-access=ALL-UNNAMED")
        .arg("--add-exports=java.base/jdk.internal.misc=ALL-UNNAMED")
        .arg(format!("-Djava.library.path={}", natives_dir.display()))
        .arg(format!("-Djna.tmpdir={}", jna_dir.display()))
        .arg(format!(
            "-Dorg.lwjgl.system.SharedLibraryExtractPath={}",
            lwjgl_dir.display()
        ))
        .arg(format!("-Dio.netty.native.workdir={}", netty_dir.display()))
        .arg("-Dminecraft.launcher.brand=Scuffle Client")
        .arg("-Dminecraft.launcher.version=0.1.0");

    for arg in instance.jvm_args.split_whitespace() {
        if arg != "-XX:+ParallelRefProcEnabled" {
            cmd.arg(arg);
        }
    }

    cmd.arg("-cp")
        .arg(&cp_str)
        .arg(&fabric.main_class)
        .arg("--username")
        .arg(&account.username)
        .arg("--uuid")
        .arg(&account.uuid)
        .arg("--accessToken")
        .arg(&account.access_token)
        .arg("--version")
        .arg(&instance.mc_version)
        .arg("--gameDir")
        .arg(&instance.game_dir)
        .arg("--assetsDir")
        .arg(assets_dir)
        .arg("--assetIndex")
        .arg(&vanilla.asset_index.id)
        .arg("--userType")
        .arg("msa")
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());

    let mut child = cmd
        .spawn()
        .map_err(|e| format!("Failed starting Java ({java_exe}): {e}"))?;
    let pid = child.id();

    push_log(
        app,
        &logs.0,
        &instance.id,
        &instance.name,
        format!("[ScuffleLauncher] Process started (PID {pid})."),
    );

    if let Some(stdout) = child.stdout.take() {
        spawn_pipe_reader(
            stdout,
            app.clone(),
            Arc::clone(&logs.0),
            instance.id.clone(),
            instance.name.clone(),
        );
    }
    if let Some(stderr) = child.stderr.take() {
        spawn_pipe_reader(
            stderr,
            app.clone(),
            Arc::clone(&logs.0),
            instance.id.clone(),
            instance.name.clone(),
        );
    }

    let mut guard = processes
        .0
        .lock()
        .map_err(|_| "Process lock poisoned".to_string())?;
    guard.insert(instance.id, child);

    Ok(pid)
}
