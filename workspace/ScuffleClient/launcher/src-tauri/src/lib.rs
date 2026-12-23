mod auth;
mod minecraft;
mod models;
mod mods;

use crate::auth::DeviceCodeInfo;
use crate::minecraft::{InstanceLogs, McLogEvent, RunningProcesses};
use crate::models::{LauncherCustomization, McAccount, McInstance, ModEntry, PersistedState};
use crate::mods::ModSearchResult;
use std::collections::HashMap;
use std::fs;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use tauri::{AppHandle, Manager, State, WebviewUrl, WebviewWindowBuilder};

fn data_root(app: &AppHandle) -> Result<PathBuf, String> {
    let dir = app
        .path()
        .app_data_dir()
        .map_err(|e| format!("Failed resolving app data dir: {e}"))?;
    fs::create_dir_all(&dir).map_err(|e| format!("Failed creating app data dir: {e}"))?;
    Ok(dir)
}

#[tauri::command]
fn load_launcher_state(app: AppHandle) -> Result<PersistedState, String> {
    let path = data_root(&app)?.join("launcher_state.json");
    if !path.exists() {
        return Ok(PersistedState {
            backend_url: "ws://localhost:4040".to_string(),
            ..Default::default()
        });
    }
    let raw = fs::read_to_string(&path).map_err(|e| format!("Failed reading state: {e}"))?;
    serde_json::from_str(&raw).map_err(|e| format!("Invalid launcher state JSON: {e}"))
}

#[tauri::command]
fn save_launcher_state(app: AppHandle, state: PersistedState) -> Result<(), String> {
    let path = data_root(&app)?.join("launcher_state.json");
    let json = serde_json::to_string_pretty(&state)
        .map_err(|e| format!("Failed serializing state: {e}"))?;
    fs::write(path, json).map_err(|e| format!("Failed saving state: {e}"))
}

#[tauri::command]
fn get_default_game_dir(app: AppHandle, instance_id: String) -> Result<String, String> {
    let dir = data_root(&app)?.join("instances").join(instance_id);
    fs::create_dir_all(&dir).map_err(|e| format!("Failed creating instance dir: {e}"))?;
    Ok(dir.to_string_lossy().to_string())
}

#[tauri::command]
async fn sign_in_with_microsoft(app: AppHandle) -> Result<McAccount, String> {
    auth::login_with_microsoft_webview(&app).await
}

#[tauri::command]
async fn start_microsoft_device_auth(client_id: String) -> Result<DeviceCodeInfo, String> {
    auth::start_device_auth(&client_id).await
}

#[tauri::command]
async fn poll_microsoft_device_auth(
    client_id: String,
    device_code: String,
) -> Result<Option<McAccount>, String> {
    auth::poll_device_auth(&client_id, &device_code).await
}

#[tauri::command]
fn list_instance_mods(game_dir: String) -> Result<Vec<ModEntry>, String> {
    mods::list_mods(&game_dir)
}

#[tauri::command]
fn add_custom_mod(game_dir: String, source_path: String) -> Result<Vec<ModEntry>, String> {
    mods::add_mod(&game_dir, &source_path)
}

#[tauri::command]
fn toggle_instance_mod(
    game_dir: String,
    file_name: String,
    enabled: bool,
) -> Result<Vec<ModEntry>, String> {
    mods::toggle_mod(&game_dir, &file_name, enabled)
}

#[tauri::command]
fn remove_instance_mod(game_dir: String, file_name: String) -> Result<Vec<ModEntry>, String> {
    mods::remove_mod(&game_dir, &file_name)
}

#[tauri::command]
fn sync_scuffle_client_mod(game_dir: String) -> Result<String, String> {
    mods::sync_scuffle_mod(&game_dir)
}

#[tauri::command]
async fn install_modrinth_mod(
    game_dir: String,
    slug: String,
    mc_version: String,
) -> Result<Vec<ModEntry>, String> {
    mods::install_modrinth_optimization_mod(&game_dir, &slug, &mc_version).await
}

#[tauri::command]
fn open_mods_folder(game_dir: String) -> Result<(), String> {
    mods::open_mods_folder(&game_dir)
}

#[tauri::command]
async fn search_modrinth_mods(query: String) -> Result<Vec<ModSearchResult>, String> {
    mods::search_modrinth(&query).await
}

#[tauri::command]
async fn search_curseforge_mods(
    query: String,
    api_key: String,
) -> Result<Vec<ModSearchResult>, String> {
    mods::search_curseforge(&query, &api_key).await
}

#[tauri::command]
async fn install_curseforge_mod(
    game_dir: String,
    slug_or_url: String,
    mc_version: String,
    api_key: String,
) -> Result<Vec<ModEntry>, String> {
    mods::install_curseforge_mod(&game_dir, &slug_or_url, &mc_version, &api_key).await
}

#[tauri::command]
async fn launch_minecraft_instance(
    app: AppHandle,
    processes: State<'_, RunningProcesses>,
    logs: State<'_, InstanceLogs>,
    instance: McInstance,
    account: McAccount,
    customization: LauncherCustomization,
    backend_url: String,
) -> Result<u32, String> {
    let cache_root = data_root(&app)?.join("mc_cache");
    minecraft::launch_instance(
        &app,
        &cache_root,
        instance,
        account,
        customization,
        backend_url,
        &processes,
        &logs,
    )
    .await
}

#[tauri::command]
fn get_instance_logs(
    logs: State<'_, InstanceLogs>,
    instance_id: String,
) -> Result<Vec<String>, String> {
    let guard = logs
        .0
        .lock()
        .map_err(|_| "Logs lock poisoned".to_string())?;
    Ok(guard.get(&instance_id).cloned().unwrap_or_default())
}

#[tauri::command]
fn open_console_window(
    app: AppHandle,
    instance_id: String,
    instance_name: String,
) -> Result<(), String> {
    let label = format!("console_{}", instance_id.replace('-', ""));
    if let Some(existing) = app.get_webview_window(&label) {
        let _ = existing.set_focus();
        return Ok(());
    }
    let route = format!(
        "index.html?view=console&instanceId={}&name={}",
        instance_id,
        urlencoding_simple(&instance_name)
    );
    WebviewWindowBuilder::new(&app, label, WebviewUrl::App(route.into()))
        .title(format!("Client Console — {instance_name}"))
        .inner_size(900.0, 560.0)
        .center()
        .build()
        .map_err(|e| format!("Failed opening console window: {e}"))?;
    Ok(())
}

fn urlencoding_simple(s: &str) -> String {
    s.bytes()
        .map(|b| match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' => (b as char).to_string(),
            b' ' => "%20".to_string(),
            _ => format!("%{b:02X}"),
        })
        .collect()
}

#[tauri::command]
fn stop_minecraft_instance(
    processes: State<'_, RunningProcesses>,
    instance_id: String,
) -> Result<(), String> {
    let mut guard = processes
        .0
        .lock()
        .map_err(|_| "Process lock poisoned".to_string())?;
    if let Some(mut child) = guard.remove(&instance_id) {
        child
            .kill()
            .map_err(|e| format!("Failed stopping instance: {e}"))?;
    }
    Ok(())
}

#[tauri::command]
fn get_running_instance_ids(
    app: AppHandle,
    processes: State<'_, RunningProcesses>,
    logs: State<'_, InstanceLogs>,
) -> Result<Vec<String>, String> {
    use tauri::Emitter;
    let mut guard = processes
        .0
        .lock()
        .map_err(|_| "Process lock poisoned".to_string())?;
    let mut finished: Vec<(String, String)> = Vec::new();
    for (id, child) in guard.iter_mut() {
        if let Ok(Some(status)) = child.try_wait() {
            finished.push((id.clone(), format!("[ScuffleLauncher] Process exited with status: {status}")));
        }
    }
    for (id, msg) in finished {
        guard.remove(&id);
        if let Ok(mut lguard) = logs.0.lock() {
            lguard.entry(id.clone()).or_default().push(msg.clone());
        }
        let _ = app.emit(
            "mc-log",
            McLogEvent {
                instance_id: id,
                instance_name: String::new(),
                line: msg,
            },
        );
    }
    Ok(guard.keys().cloned().collect())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .manage(RunningProcesses(Mutex::new(HashMap::new())))
        .manage(InstanceLogs(Arc::new(Mutex::new(HashMap::new()))))
        .setup(|app| {
            if cfg!(debug_assertions) {
                app.handle().plugin(
                    tauri_plugin_log::Builder::default()
                        .level(log::LevelFilter::Info)
                        .build(),
                )?;
            }
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            load_launcher_state,
            save_launcher_state,
            get_default_game_dir,
            sign_in_with_microsoft,
            start_microsoft_device_auth,
            poll_microsoft_device_auth,
            list_instance_mods,
            add_custom_mod,
            toggle_instance_mod,
            remove_instance_mod,
            sync_scuffle_client_mod,
            install_modrinth_mod,
            open_mods_folder,
            search_modrinth_mods,
            search_curseforge_mods,
            install_curseforge_mod,
            launch_minecraft_instance,
            get_instance_logs,
            open_console_window,
            stop_minecraft_instance,
            get_running_instance_ids,
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
