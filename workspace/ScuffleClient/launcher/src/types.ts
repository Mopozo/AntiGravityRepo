export interface McAccount {
  id: string;
  username: string;
  uuid: string;
  accessToken: string;
  refreshToken: string;
  expiresAt: number;
}

export interface ModEntry {
  fileName: string;
  name: string;
  enabled: boolean;
  isScuffleClient?: boolean;
}

export interface McInstance {
  id: string;
  name: string;
  mcVersion: string;
  loaderVersion: string;
  accountId: string | null;
  ramMb: number;
  javaPath: string;
  jvmArgs: string;
  gameDir: string;
  mods: ModEntry[];
  lastPlayed?: number;
}

export type ThemePreset = 'scuffle' | 'royal_navy' | 'retro_forge' | 'arcade_quest';

export interface PvpModulesConfig {
  toggleSprint: boolean;
  cpsCounter: boolean;
  keystrokes: boolean;
  armorHud: boolean;
  fullbright: boolean;
  fpsCoords: boolean;
}

export interface CrosshairConfig {
  enabled: boolean;
  style: 'cross' | 'dot' | 't_shape' | 'box';
  color: string;
  size: number;
  gap: number;
  thickness: number;
}

export interface OptimizationsConfig {
  fpsBoost: boolean;
  lowParticles: boolean;
  lowFire: boolean;
  clearWeather: boolean;
  fullbright: boolean;
}

export type ConsoleBehavior = 'switch_tab' | 'new_window' | 'off';

export interface LauncherCustomization {
  preset: ThemePreset;
  accentColor: string;
  secondaryAccent: string;
  compactSidebar: boolean;
  borderRadius: 'sharp' | 'rounded' | 'pill';
  backgroundOpacity: number;
  customTitle: string;
  inGameHudEnabled: boolean;
  inGameCustomMenu: boolean;
  pvpModules?: PvpModulesConfig;
  crosshair?: CrosshairConfig;
  optimizations?: OptimizationsConfig;
  consoleBehavior?: ConsoleBehavior;
  menuAnimations?: boolean;
}

export interface Friend {
  id: string;
  username: string;
  uuid?: string;
  status: 'online' | 'in-game' | 'offline';
  currentInstance?: string;
}

export interface ChatMessage {
  id: string;
  from: string;
  to: string;
  text: string;
  timestamp: number;
}

export type NavTab = 'home' | 'instances' | 'mods' | 'servers' | 'accounts' | 'friends' | 'console' | 'customize';
