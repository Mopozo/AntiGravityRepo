import type {
  CrosshairConfig,
  LauncherCustomization,
  OptimizationsConfig,
  PvpModulesConfig,
  ThemePreset,
} from './types';

export const THEME_PRESETS: Record<
  ThemePreset,
  {
    label: string;
    uiThemeId: string;
    bgPrimary: string;
    bgSecondary: string;
    bgTertiary: string;
    borderColor: string;
    borderBright: string;
    defaultAccent: string;
    secondaryAccent: string;
  }
> = {
  scuffle: {
    label: 'Skygens Blend',
    uiThemeId: 'SKYGENS_BLEND',
    bgPrimary: '#07050f',
    bgSecondary: '#110c21',
    bgTertiary: '#1c1436',
    borderColor: '#4c1d95',
    borderBright: '#22c55e',
    defaultAccent: '#22c55e',
    secondaryAccent: '#a855f7',
  },
  royal_navy: {
    label: 'Royal Navy (Gilded)',
    uiThemeId: 'ROYAL_NAVY',
    bgPrimary: '#080e18',
    bgSecondary: '#0f1828',
    bgTertiary: '#16243b',
    borderColor: '#8a6b33',
    borderBright: '#e5b85c',
    defaultAccent: '#e5b85c',
    secondaryAccent: '#3d73b0',
  },
  retro_forge: {
    label: 'Retro Forge (RPG)',
    uiThemeId: 'RETRO_FORGE',
    bgPrimary: '#121014',
    bgSecondary: '#1b191e',
    bgTertiary: '#28252b',
    borderColor: '#6b5340',
    borderBright: '#d99b52',
    defaultAccent: '#4ade80',
    secondaryAccent: '#d99b52',
  },
  arcade_quest: {
    label: 'Arcade Quest (Cyber)',
    uiThemeId: 'ARCADE_QUEST',
    bgPrimary: '#06040e',
    bgSecondary: '#0d091c',
    bgTertiary: '#181130',
    borderColor: '#5b21b6',
    borderBright: '#22c55e',
    defaultAccent: '#22c55e',
    secondaryAccent: '#c084fc',
  },
};

export const DEFAULT_PVP_MODULES: PvpModulesConfig = {
  toggleSprint: true,
  cpsCounter: true,
  keystrokes: true,
  armorHud: true,
  fullbright: true,
  fpsCoords: true,
};

export const DEFAULT_CROSSHAIR: CrosshairConfig = {
  enabled: true,
  style: 'cross',
  color: '#22c55e',
  size: 7,
  gap: 2,
  thickness: 2,
};

export const DEFAULT_OPTIMIZATIONS: OptimizationsConfig = {
  fpsBoost: true,
  lowParticles: false,
  lowFire: true,
  clearWeather: false,
  fullbright: true,
};

export const DEFAULT_CUSTOMIZATION: LauncherCustomization = {
  preset: 'scuffle',
  accentColor: '#22c55e',
  secondaryAccent: '#a855f7',
  compactSidebar: false,
  borderRadius: 'rounded',
  backgroundOpacity: 1,
  customTitle: 'Scuffle Client',
  inGameHudEnabled: true,
  inGameCustomMenu: true,
  pvpModules: DEFAULT_PVP_MODULES,
  crosshair: DEFAULT_CROSSHAIR,
  optimizations: DEFAULT_OPTIMIZATIONS,
  consoleBehavior: 'switch_tab',
  menuAnimations: true,
};

export function applyThemeToDocument(c: LauncherCustomization) {
  const preset = THEME_PRESETS[c.preset] ?? THEME_PRESETS.scuffle;
  const root = document.documentElement;
  root.style.setProperty('--bg-primary', preset.bgPrimary);
  root.style.setProperty('--bg-secondary', preset.bgSecondary);
  root.style.setProperty('--bg-tertiary', preset.bgTertiary);
  root.style.setProperty('--border-color', preset.borderColor);
  root.style.setProperty('--border-bright', preset.borderBright);
  root.style.setProperty('--accent', c.accentColor || preset.defaultAccent);
  root.style.setProperty('--accent-2', c.secondaryAccent || preset.secondaryAccent);
  root.dataset.theme = c.preset;
  root.dataset.anim = c.menuAnimations === false ? 'off' : 'on';

  const radius =
    c.borderRadius === 'sharp' ? '4px' : c.borderRadius === 'pill' ? '14px' : '8px';
  root.style.setProperty('--radius', radius);
}
