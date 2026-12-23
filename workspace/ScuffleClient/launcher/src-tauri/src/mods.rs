use crate::models::ModEntry;
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;

const EMBEDDED_SCUFFLE_MOD: &[u8] = include_bytes!("../../../build/libs/scuffleclient-1.0.0.jar");

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ModSearchResult {
    pub source: String,
    pub id: String,
    pub slug: String,
    pub title: String,
    pub description: String,
    pub author: String,
    pub downloads: u64,
    pub icon_url: Option<String>,
}

#[derive(Deserialize)]
struct ModrinthSearchResponse {
    hits: Vec<ModrinthHit>,
}

#[derive(Deserialize)]
struct ModrinthHit {
    project_id: String,
    slug: String,
    title: String,
    description: String,
    author: String,
    downloads: u64,
    icon_url: Option<String>,
}

#[derive(Deserialize)]
struct ModrinthVersion {
    files: Vec<ModrinthFile>,
}

#[derive(Deserialize)]
struct ModrinthFile {
    url: String,
    filename: String,
    primary: bool,
}

#[derive(Deserialize)]
struct CfWidgetMod {
    id: u64,
    title: String,
    files: Vec<CfWidgetFile>,
}

#[derive(Deserialize)]
struct CfWidgetFile {
    id: u64,
    name: String,
    versions: Vec<String>,
}

#[derive(Deserialize)]
struct CfApiSearchResponse {
    data: Vec<CfApiMod>,
}

#[derive(Deserialize)]
struct CfApiMod {
    id: u64,
    slug: String,
    name: String,
    summary: String,
    #[serde(rename = "downloadCount")]
    download_count: f64,
    authors: Option<Vec<CfApiAuthor>>,
    logo: Option<CfApiLogo>,
}

#[derive(Deserialize)]
struct CfApiAuthor {
    name: String,
}

#[derive(Deserialize)]
struct CfApiLogo {
    #[serde(rename = "thumbnailUrl")]
    thumbnail_url: Option<String>,
}

#[derive(Deserialize)]
struct CfApiFilesResponse {
    data: Vec<CfApiFile>,
}

#[derive(Deserialize)]
struct CfApiFile {
    id: u64,
    #[serde(rename = "fileName")]
    file_name: String,
    #[serde(rename = "downloadUrl")]
    download_url: Option<String>,
    #[serde(rename = "gameVersions")]
    game_versions: Vec<String>,
}

fn mods_dir(game_dir: &str) -> PathBuf {
    Path::new(game_dir).join("mods")
}

pub fn open_mods_folder(game_dir: &str) -> Result<(), String> {
    let dir = mods_dir(game_dir);
    fs::create_dir_all(&dir).map_err(|e| format!("Failed creating mods dir: {e}"))?;
    #[cfg(target_os = "windows")]
    {
        Command::new("explorer")
            .arg(&dir)
            .spawn()
            .map_err(|e| format!("Failed opening mods folder: {e}"))?;
    }
    #[cfg(not(target_os = "windows"))]
    {
        Command::new("xdg-open")
            .arg(&dir)
            .spawn()
            .map_err(|e| format!("Failed opening mods folder: {e}"))?;
    }
    Ok(())
}

pub async fn search_modrinth(query: &str) -> Result<Vec<ModSearchResult>, String> {
    let client = reqwest::Client::builder()
        .user_agent("ScuffleClientLauncher/0.1.0")
        .build()
        .map_err(|e| format!("HTTP client error: {e}"))?;

    let encoded_q: String = query
        .bytes()
        .map(|b| match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' => (b as char).to_string(),
            b' ' => "+".to_string(),
            _ => format!("%{b:02X}"),
        })
        .collect();

    let url = format!(
        "https://api.modrinth.com/v2/search?query={encoded_q}&facets=%5B%5B%22categories%3Afabric%22%5D%2C%5B%22project_type%3Amod%22%5D%5D&limit=15"
    );

    let res: ModrinthSearchResponse = client
        .get(&url)
        .send()
        .await
        .map_err(|e| format!("Modrinth search failed: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Modrinth HTTP error: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Invalid Modrinth search JSON: {e}"))?;

    Ok(res
        .hits
        .into_iter()
        .map(|h| ModSearchResult {
            source: "modrinth".to_string(),
            id: h.project_id,
            slug: h.slug,
            title: h.title,
            description: h.description,
            author: h.author,
            downloads: h.downloads,
            icon_url: h.icon_url,
        })
        .collect())
}

pub async fn search_curseforge(query: &str, api_key: &str) -> Result<Vec<ModSearchResult>, String> {
    let key = api_key.trim();
    if key.is_empty() {
        return Err("Enter a CurseForge API key to search by keyword, or paste any CurseForge mod URL/slug below.".to_string());
    }

    let client = reqwest::Client::new();
    let encoded_q: String = query
        .bytes()
        .map(|b| match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' => (b as char).to_string(),
            b' ' => "%20".to_string(),
            _ => format!("%{b:02X}"),
        })
        .collect();

    // gameId=432 (Minecraft), classId=6 (Mods), modLoaderType=4 (Fabric)
    let url = format!(
        "https://api.curseforge.com/v1/mods/search?gameId=432&classId=6&modLoaderType=4&pageSize=15&searchFilter={encoded_q}"
    );

    let res: CfApiSearchResponse = client
        .get(&url)
        .header("x-api-key", key)
        .send()
        .await
        .map_err(|e| format!("CurseForge search failed: {e}"))?
        .error_for_status()
        .map_err(|e| format!("CurseForge API error (check API key): {e}"))?
        .json()
        .await
        .map_err(|e| format!("Invalid CurseForge JSON: {e}"))?;

    Ok(res
        .data
        .into_iter()
        .map(|m| ModSearchResult {
            source: "curseforge".to_string(),
            id: m.id.to_string(),
            slug: m.slug,
            title: m.name,
            description: m.summary,
            author: m
                .authors
                .and_then(|a| a.into_iter().next())
                .map(|a| a.name)
                .unwrap_or_else(|| "CurseForge".to_string()),
            downloads: m.download_count as u64,
            icon_url: m.logo.and_then(|l| l.thumbnail_url),
        })
        .collect())
}

pub async fn install_curseforge_mod(
    game_dir: &str,
    slug_or_url: &str,
    mc_version: &str,
    api_key: &str,
) -> Result<Vec<ModEntry>, String> {
    let client = reqwest::Client::builder()
        .user_agent("ScuffleClientLauncher/0.1.0")
        .build()
        .map_err(|e| format!("HTTP client error: {e}"))?;

    let cleaned = slug_or_url
        .trim()
        .trim_end_matches('/')
        .split('/')
        .last()
        .unwrap_or(slug_or_url.trim())
        .to_string();

    let (file_name, download_url) = if !api_key.trim().is_empty() && cleaned.chars().all(|c| c.is_ascii_digit()) {
        let url = format!("https://api.curseforge.com/v1/mods/{cleaned}/files?modLoaderType=4");
        let files_res: CfApiFilesResponse = client
            .get(&url)
            .header("x-api-key", api_key.trim())
            .send()
            .await
            .map_err(|e| format!("CurseForge files lookup failed: {e}"))?
            .error_for_status()
            .map_err(|e| format!("CurseForge API error: {e}"))?
            .json()
            .await
            .map_err(|e| format!("Invalid CurseForge files JSON: {e}"))?;

        let chosen = files_res
            .data
            .iter()
            .find(|f| f.file_name.ends_with(".jar") && f.game_versions.iter().any(|v| v == mc_version))
            .or_else(|| files_res.data.iter().find(|f| f.file_name.ends_with(".jar")))
            .ok_or_else(|| format!("No Fabric .jar file found for CurseForge mod {cleaned}"))?;

        let dl = chosen.download_url.clone().unwrap_or_else(|| {
            format!(
                "https://edge.forgecdn.net/files/{}/{}/{}",
                chosen.id / 1000,
                chosen.id % 1000,
                chosen.file_name
            )
        });
        (chosen.file_name.clone(), dl)
    } else {
        // Public cfwidget lookup by slug or numeric ID (works without API key!)
        let widget_url = if cleaned.chars().all(|c| c.is_ascii_digit()) {
            format!("https://api.cfwidget.com/{cleaned}")
        } else {
            format!("https://api.cfwidget.com/minecraft/mc-mods/{cleaned}")
        };

        let widget: CfWidgetMod = client
            .get(&widget_url)
            .send()
            .await
            .map_err(|e| format!("CurseForge lookup failed for '{cleaned}': {e}"))?
            .error_for_status()
            .map_err(|e| format!("CurseForge mod '{cleaned}' not found: {e}"))?
            .json()
            .await
            .map_err(|e| format!("Invalid CurseForge widget response: {e}"))?;

        let chosen = widget
            .files
            .iter()
            .find(|f| {
                f.name.ends_with(".jar")
                    && f.versions.iter().any(|v| v == mc_version)
                    && f.versions.iter().any(|v| v.eq_ignore_ascii_case("Fabric"))
            })
            .or_else(|| {
                widget.files.iter().find(|f| {
                    f.name.ends_with(".jar")
                        && f.versions.iter().any(|v| v.eq_ignore_ascii_case("Fabric"))
                })
            })
            .or_else(|| widget.files.iter().find(|f| f.name.ends_with(".jar")))
            .ok_or_else(|| format!("No .jar found for CurseForge mod '{}'", widget.title))?;

        let dl = format!(
            "https://edge.forgecdn.net/files/{}/{}/{}",
            chosen.id / 1000,
            chosen.id % 1000,
            chosen.name
        );
        (chosen.name.clone(), dl)
    };

    let dir = mods_dir(game_dir);
    fs::create_dir_all(&dir).map_err(|e| format!("Failed creating mods dir: {e}"))?;
    let bytes = client
        .get(&download_url)
        .send()
        .await
        .map_err(|e| format!("Failed downloading {file_name}: {e}"))?
        .error_for_status()
        .map_err(|e| format!("CurseForge CDN HTTP error for {file_name}: {e}"))?
        .bytes()
        .await
        .map_err(|e| format!("Failed reading bytes for {file_name}: {e}"))?;

    fs::write(dir.join(&file_name), &bytes)
        .map_err(|e| format!("Failed saving {file_name}: {e}"))?;

    list_mods(game_dir)
}

pub async fn install_modrinth_optimization_mod(
    game_dir: &str,
    slug: &str,
    mc_version: &str,
) -> Result<Vec<ModEntry>, String> {
    let client = reqwest::Client::builder()
        .user_agent("ScuffleClientLauncher/0.1.0")
        .build()
        .map_err(|e| format!("HTTP client error: {e}"))?;

    let cleaned_slug = slug
        .trim()
        .trim_end_matches('/')
        .split('/')
        .last()
        .unwrap_or(slug.trim());

    let exact_url = format!(
        "https://api.modrinth.com/v2/project/{cleaned_slug}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22{mc_version}%22%5D"
    );
    let mut versions: Vec<ModrinthVersion> = client
        .get(&exact_url)
        .send()
        .await
        .map_err(|e| format!("Modrinth lookup failed for {cleaned_slug}: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Invalid Modrinth response for {cleaned_slug}: {e}"))?;

    if versions.is_empty() {
        let fallback_url = format!(
            "https://api.modrinth.com/v2/project/{cleaned_slug}/version?loaders=%5B%22fabric%22%5D"
        );
        versions = client
            .get(&fallback_url)
            .send()
            .await
            .map_err(|e| format!("Modrinth fallback lookup failed for {cleaned_slug}: {e}"))?
            .json()
            .await
            .map_err(|e| format!("Invalid Modrinth fallback response for {cleaned_slug}: {e}"))?;
    }

    let first_version = versions
        .into_iter()
        .next()
        .ok_or_else(|| format!("No Fabric release found on Modrinth for {cleaned_slug}"))?;

    let file = first_version
        .files
        .iter()
        .find(|f| f.primary && f.filename.ends_with(".jar"))
        .or_else(|| first_version.files.iter().find(|f| f.filename.ends_with(".jar")))
        .ok_or_else(|| format!("No .jar file found for {cleaned_slug}"))?;

    let dir = mods_dir(game_dir);
    fs::create_dir_all(&dir).map_err(|e| format!("Failed creating mods dir: {e}"))?;
    let bytes = client
        .get(&file.url)
        .send()
        .await
        .map_err(|e| format!("Failed downloading {cleaned_slug}: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Download HTTP error for {cleaned_slug}: {e}"))?
        .bytes()
        .await
        .map_err(|e| format!("Failed reading bytes for {cleaned_slug}: {e}"))?;

    fs::write(dir.join(&file.filename), &bytes)
        .map_err(|e| format!("Failed saving {}: {e}", file.filename))?;

    list_mods(game_dir)
}

pub fn list_mods(game_dir: &str) -> Result<Vec<ModEntry>, String> {
    let dir = mods_dir(game_dir);
    fs::create_dir_all(&dir).map_err(|e| format!("Failed creating mods dir: {e}"))?;

    let mut entries = Vec::new();
    let rd = fs::read_dir(&dir).map_err(|e| format!("Failed reading mods dir: {e}"))?;
    for entry in rd.flatten() {
        let path = entry.path();
        if !path.is_file() {
            continue;
        }
        let file_name = entry.file_name().to_string_lossy().to_string();
        if file_name.ends_with(".jar") {
            let clean = file_name.trim_end_matches(".jar").to_string();
            let is_scuffle = file_name.to_lowercase().starts_with("scuffleclient");
            entries.push(ModEntry {
                file_name,
                name: clean,
                enabled: true,
                is_scuffle_client: Some(is_scuffle),
            });
        } else if file_name.ends_with(".jar.disabled") {
            let clean = file_name.trim_end_matches(".jar.disabled").to_string();
            let is_scuffle = file_name.to_lowercase().starts_with("scuffleclient");
            entries.push(ModEntry {
                file_name,
                name: clean,
                enabled: false,
                is_scuffle_client: Some(is_scuffle),
            });
        }
    }
    entries.sort_by(|a, b| a.name.to_lowercase().cmp(&b.name.to_lowercase()));
    Ok(entries)
}

pub fn add_mod(game_dir: &str, source_path: &str) -> Result<Vec<ModEntry>, String> {
    let src = Path::new(source_path);
    if !src.is_file() {
        return Err(format!("Mod file not found: {source_path}"));
    }
    let file_name = src
        .file_name()
        .ok_or("Invalid mod file path")?
        .to_string_lossy()
        .to_string();
    if !file_name.ends_with(".jar") {
        return Err("Custom mod must be a .jar file".to_string());
    }

    let dir = mods_dir(game_dir);
    fs::create_dir_all(&dir).map_err(|e| format!("Failed creating mods dir: {e}"))?;
    fs::copy(src, dir.join(&file_name)).map_err(|e| format!("Failed copying mod: {e}"))?;
    list_mods(game_dir)
}

pub fn toggle_mod(game_dir: &str, file_name: &str, enabled: bool) -> Result<Vec<ModEntry>, String> {
    let dir = mods_dir(game_dir);
    let current = dir.join(file_name);
    if !current.exists() {
        return Err(format!("Mod not found: {file_name}"));
    }

    let next_name = if enabled {
        if file_name.ends_with(".jar.disabled") {
            file_name.trim_end_matches(".disabled").to_string()
        } else {
            file_name.to_string()
        }
    } else if file_name.ends_with(".jar") {
        format!("{file_name}.disabled")
    } else {
        file_name.to_string()
    };

    if next_name != file_name {
        fs::rename(&current, dir.join(&next_name))
            .map_err(|e| format!("Failed toggling mod: {e}"))?;
    }
    list_mods(game_dir)
}

pub fn remove_mod(game_dir: &str, file_name: &str) -> Result<Vec<ModEntry>, String> {
    let path = mods_dir(game_dir).join(file_name);
    if path.exists() {
        fs::remove_file(path).map_err(|e| format!("Failed removing mod: {e}"))?;
    }
    list_mods(game_dir)
}

pub fn sync_scuffle_mod(game_dir: &str) -> Result<String, String> {
    let target_dir = mods_dir(game_dir);
    fs::create_dir_all(&target_dir).map_err(|e| format!("Failed creating mods dir: {e}"))?;

    let candidates = [
        PathBuf::from("../../build/libs"),
        PathBuf::from("../build/libs"),
        PathBuf::from("build/libs"),
    ];

    for dir in &candidates {
        if let Ok(rd) = fs::read_dir(dir) {
            for entry in rd.flatten() {
                let name = entry.file_name().to_string_lossy().to_string();
                if name.starts_with("scuffleclient-")
                    && name.ends_with(".jar")
                    && !name.ends_with("-sources.jar")
                {
                    fs::copy(entry.path(), target_dir.join(&name))
                        .map_err(|e| format!("Failed copying ScuffleClient mod: {e}"))?;
                    return Ok(format!("Installed {name} into instance mods folder."));
                }
            }
        }
    }

    let file_name = "scuffleclient-1.0.0.jar";
    fs::write(target_dir.join(file_name), EMBEDDED_SCUFFLE_MOD)
        .map_err(|e| format!("Failed writing embedded ScuffleClient mod: {e}"))?;

    Ok(format!("Installed {file_name} into instance mods folder."))
}
