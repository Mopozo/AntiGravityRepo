import { invoke } from '@tauri-apps/api/core';
import type { LauncherCustomization, McAccount, McInstance, ModEntry } from '../types';

export interface PersistedState {
  accounts: McAccount[];
  instances: McInstance[];
  customization: LauncherCustomization;
  msaClientId: string;
  backendUrl: string;
  curseforgeApiKey?: string;
}

export interface ModSearchResult {
  source: 'modrinth' | 'curseforge';
  id: string;
  slug: string;
  title: string;
  description: string;
  author: string;
  downloads: number;
  iconUrl?: string | null;
}

export interface DeviceCodeInfo {
  device_code: string;
  user_code: string;
  verification_uri: string;
  expires_in: number;
  interval: number;
  message: string;
}

export async function loadLauncherState(): Promise<PersistedState> {
  return invoke<PersistedState>('load_launcher_state');
}

export async function saveLauncherState(state: PersistedState): Promise<void> {
  return invoke('save_launcher_state', { state });
}

export async function signInWithMicrosoft(): Promise<McAccount> {
  return invoke<McAccount>('sign_in_with_microsoft');
}

export async function startMicrosoftDeviceAuth(clientId: string): Promise<DeviceCodeInfo> {
  return invoke<DeviceCodeInfo>('start_microsoft_device_auth', { clientId });
}

export async function pollMicrosoftDeviceAuth(
  clientId: string,
  deviceCode: string
): Promise<McAccount | null> {
  return invoke<McAccount | null>('poll_microsoft_device_auth', { clientId, deviceCode });
}

export async function listInstanceMods(gameDir: string): Promise<ModEntry[]> {
  return invoke<ModEntry[]>('list_instance_mods', { gameDir });
}

export async function addCustomMod(gameDir: string, sourcePath: string): Promise<ModEntry[]> {
  return invoke<ModEntry[]>('add_custom_mod', { gameDir, sourcePath });
}

export async function toggleInstanceMod(
  gameDir: string,
  fileName: string,
  enabled: boolean
): Promise<ModEntry[]> {
  return invoke<ModEntry[]>('toggle_instance_mod', { gameDir, fileName, enabled });
}

export async function removeInstanceMod(gameDir: string, fileName: string): Promise<ModEntry[]> {
  return invoke<ModEntry[]>('remove_instance_mod', { gameDir, fileName });
}

export async function syncScuffleClientMod(gameDir: string): Promise<string> {
  return invoke<string>('sync_scuffle_client_mod', { gameDir });
}

export async function installModrinthMod(
  gameDir: string,
  slug: string,
  mcVersion: string
): Promise<ModEntry[]> {
  return invoke<ModEntry[]>('install_modrinth_mod', { gameDir, slug, mcVersion });
}

export async function openModsFolder(gameDir: string): Promise<void> {
  return invoke('open_mods_folder', { gameDir });
}

export async function searchModrinthMods(query: string): Promise<ModSearchResult[]> {
  return invoke<ModSearchResult[]>('search_modrinth_mods', { query });
}

export async function searchCurseforgeMods(
  query: string,
  apiKey: string
): Promise<ModSearchResult[]> {
  return invoke<ModSearchResult[]>('search_curseforge_mods', { query, apiKey });
}

export async function installCurseforgeMod(
  gameDir: string,
  slugOrUrl: string,
  mcVersion: string,
  apiKey: string
): Promise<ModEntry[]> {
  return invoke<ModEntry[]>('install_curseforge_mod', {
    gameDir,
    slugOrUrl,
    mcVersion,
    apiKey,
  });
}

export async function launchMinecraftInstance(params: {
  instance: McInstance;
  account: McAccount;
  customization: LauncherCustomization;
  backendUrl: string;
}): Promise<number> {
  return invoke<number>('launch_minecraft_instance', {
    instance: params.instance,
    account: params.account,
    customization: params.customization,
    backendUrl: params.backendUrl,
  });
}

export async function stopMinecraftInstance(instanceId: string): Promise<void> {
  return invoke('stop_minecraft_instance', { instanceId });
}

export async function getInstanceLogs(instanceId: string): Promise<string[]> {
  return invoke<string[]>('get_instance_logs', { instanceId });
}

export async function openConsoleWindow(instanceId: string, instanceName: string): Promise<void> {
  return invoke('open_console_window', { instanceId, instanceName });
}

export async function getRunningInstanceIds(): Promise<string[]> {
  return invoke<string[]>('get_running_instance_ids');
}

export async function getDefaultGameDir(instanceId: string): Promise<string> {
  return invoke<string>('get_default_game_dir', { instanceId });
}
