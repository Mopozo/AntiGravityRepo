import { DEFAULT_CROSSHAIR, DEFAULT_OPTIMIZATIONS, THEME_PRESETS } from '../themes';
import type {
  ConsoleBehavior,
  CrosshairConfig,
  LauncherCustomization,
  OptimizationsConfig,
  ThemePreset,
} from '../types';

interface Props {
  customization: LauncherCustomization;
  onChange: (next: LauncherCustomization) => void;
}

export function CustomizeTab({ customization, onChange }: Props) {
  const crosshair = customization.crosshair ?? DEFAULT_CROSSHAIR;
  const opts = customization.optimizations ?? DEFAULT_OPTIMIZATIONS;

  const selectPreset = (preset: ThemePreset) => {
    onChange({
      ...customization,
      preset,
      accentColor: THEME_PRESETS[preset].defaultAccent,
      secondaryAccent: THEME_PRESETS[preset].secondaryAccent,
    });
  };

  const updateCrosshair = (patch: Partial<CrosshairConfig>) => {
    onChange({
      ...customization,
      crosshair: { ...crosshair, ...patch },
    });
  };

  const updateOpt = (patch: Partial<OptimizationsConfig>) => {
    onChange({
      ...customization,
      optimizations: { ...opts, ...patch },
    });
  };

  return (
    <div className="stack">
      <div>
        <h2>Built-In Customization & Crosshair</h2>
        <p className="muted">
          Customize launcher appearance, custom in-game crosshair, and FPS optimization features.
        </p>
      </div>

      {/* Custom Crosshair Designer */}
      <div className="card stack">
        <div className="row-between">
          <div>
            <h3>Custom Crosshair</h3>
            <span className="muted">Replaces the vanilla crosshair inside Minecraft</span>
          </div>
          <label className="row">
            <input
              type="checkbox"
              checked={crosshair.enabled}
              onChange={(e) => updateCrosshair({ enabled: e.target.checked })}
            />
            <span>Enabled</span>
          </label>
        </div>

        <div className="row" style={{ gap: 20, alignItems: 'stretch' }}>
          {/* Live Crosshair Preview */}
          <div
            style={{
              width: 112,
              height: 112,
              borderRadius: 8,
              border: '2px solid var(--border-color)',
              background:
                'linear-gradient(135deg, #1b1033 0%, #0d1d17 100%)',
              display: 'grid',
              placeItems: 'center',
              position: 'relative',
              flexShrink: 0,
            }}
          >
            {crosshair.style === 'dot' && (
              <div
                style={{
                  width: crosshair.thickness + 2,
                  height: crosshair.thickness + 2,
                  background: crosshair.color,
                }}
              />
            )}
            {(crosshair.style === 'cross' || crosshair.style === 't_shape') && (
              <div style={{ position: 'relative', width: 1, height: 1 }}>
                {crosshair.style === 'cross' && (
                  <div
                    style={{
                      position: 'absolute',
                      left: -crosshair.thickness / 2,
                      bottom: crosshair.gap,
                      width: crosshair.thickness,
                      height: crosshair.size,
                      background: crosshair.color,
                    }}
                  />
                )}
                <div
                  style={{
                    position: 'absolute',
                    left: -crosshair.thickness / 2,
                    top: crosshair.gap,
                    width: crosshair.thickness,
                    height: crosshair.size,
                    background: crosshair.color,
                  }}
                />
                <div
                  style={{
                    position: 'absolute',
                    top: -crosshair.thickness / 2,
                    right: crosshair.gap,
                    width: crosshair.size,
                    height: crosshair.thickness,
                    background: crosshair.color,
                  }}
                />
                <div
                  style={{
                    position: 'absolute',
                    top: -crosshair.thickness / 2,
                    left: crosshair.gap,
                    width: crosshair.size,
                    height: crosshair.thickness,
                    background: crosshair.color,
                  }}
                />
              </div>
            )}
            {crosshair.style === 'box' && (
              <div
                style={{
                  width: crosshair.size * 2 + crosshair.gap,
                  height: crosshair.size * 2 + crosshair.gap,
                  border: `${crosshair.thickness}px solid ${crosshair.color}`,
                }}
              />
            )}
          </div>

          <div className="grid-cards" style={{ flex: 1 }}>
            <label className="stack">
              <span className="muted">Crosshair Style</span>
              <select
                value={crosshair.style}
                onChange={(e) =>
                  updateCrosshair({ style: e.target.value as CrosshairConfig['style'] })
                }
              >
                <option value="cross">Cross (+)</option>
                <option value="dot">Dot (.)</option>
                <option value="t_shape">T-Shape (T)</option>
                <option value="box">Hollow Box</option>
              </select>
            </label>

            <label className="stack">
              <span className="muted">Crosshair Color</span>
              <input
                type="color"
                value={crosshair.color}
                style={{ height: 38, padding: 4 }}
                onChange={(e) => updateCrosshair({ color: e.target.value })}
              />
            </label>

            <label className="stack">
              <span className="muted">Size ({crosshair.size}px)</span>
              <input
                type="range"
                min={3}
                max={14}
                value={crosshair.size}
                onChange={(e) => updateCrosshair({ size: Number(e.target.value) })}
              />
            </label>

            <label className="stack">
              <span className="muted">Gap ({crosshair.gap}px)</span>
              <input
                type="range"
                min={0}
                max={8}
                value={crosshair.gap}
                onChange={(e) => updateCrosshair({ gap: Number(e.target.value) })}
              />
            </label>

            <label className="stack">
              <span className="muted">Thickness ({crosshair.thickness}px)</span>
              <input
                type="range"
                min={1}
                max={4}
                value={crosshair.thickness}
                onChange={(e) => updateCrosshair({ thickness: Number(e.target.value) })}
              />
            </label>
          </div>
        </div>
      </div>

      {/* Built-in Optimization Features */}
      <div className="card stack">
        <h3>Built-In Optimization Features</h3>
        <p className="muted">
          Synced directly into each profile's ScuffleClient mod settings on launch.
        </p>
        <div className="grid-cards">
          <label className="row">
            <input
              type="checkbox"
              checked={opts.fpsBoost}
              onChange={(e) => updateOpt({ fpsBoost: e.target.checked })}
            />
            <span>FPS Boost & Frame Pacing</span>
          </label>
          <label className="row">
            <input
              type="checkbox"
              checked={opts.lowFire}
              onChange={(e) => updateOpt({ lowFire: e.target.checked })}
            />
            <span>Low Fire / Clean PvP View</span>
          </label>
          <label className="row">
            <input
              type="checkbox"
              checked={opts.lowParticles}
              onChange={(e) => updateOpt({ lowParticles: e.target.checked })}
            />
            <span>Reduced Heavy Particles</span>
          </label>
          <label className="row">
            <input
              type="checkbox"
              checked={opts.clearWeather}
              onChange={(e) => updateOpt({ clearWeather: e.target.checked })}
            />
            <span>Clear Skies (Hide Rain/Snow)</span>
          </label>
          <label className="row">
            <input
              type="checkbox"
              checked={opts.fullbright}
              onChange={(e) => updateOpt({ fullbright: e.target.checked })}
            />
            <span>Fullbright Gamma Boost</span>
          </label>
        </div>
      </div>

      {/* Launcher Appearance */}
      <div className="card stack">
        <h3>Launcher Appearance</h3>
        <div className="row">
          {(Object.keys(THEME_PRESETS) as ThemePreset[]).map((key) => (
            <button
              key={key}
              className={`btn ${customization.preset === key ? 'btn-primary' : ''}`}
              onClick={() => selectPreset(key)}
            >
              {THEME_PRESETS[key].label}
            </button>
          ))}
        </div>

        <div className="grid-cards">
          <label className="stack">
            <span className="muted">Custom Title</span>
            <input
              value={customization.customTitle}
              onChange={(e) => onChange({ ...customization, customTitle: e.target.value })}
            />
          </label>

          <label className="stack">
            <span className="muted">Primary Accent Color</span>
            <input
              type="color"
              value={customization.accentColor}
              style={{ height: 40, padding: 4 }}
              onChange={(e) => onChange({ ...customization, accentColor: e.target.value })}
            />
          </label>

          <label className="stack">
            <span className="muted">Secondary Glow Color</span>
            <input
              type="color"
              value={customization.secondaryAccent ?? '#a855f7'}
              style={{ height: 40, padding: 4 }}
              onChange={(e) => onChange({ ...customization, secondaryAccent: e.target.value })}
            />
          </label>
          <label className="row">
            <input
              type="checkbox"
              checked={customization.menuAnimations !== false}
              onChange={(e) => onChange({ ...customization, menuAnimations: e.target.checked })}
            />
            <span>Enable UI & Hover Animations</span>
          </label>
        </div>

        <label className="stack">
          <span className="muted">When Minecraft Opens (Client Console Behavior)</span>
          <select
            value={customization.consoleBehavior ?? 'switch_tab'}
            onChange={(e) =>
              onChange({
                ...customization,
                consoleBehavior: e.target.value as ConsoleBehavior,
              })
            }
          >
            <option value="switch_tab">Turn launcher into Client Console tab</option>
            <option value="new_window">Open Client Console in a new window</option>
            <option value="off">Stay on current screen</option>
          </select>
        </label>

        <label className="row">
          <input
            type="checkbox"
            checked={customization.compactSidebar}
            onChange={(e) => onChange({ ...customization, compactSidebar: e.target.checked })}
          />
          <span>Compact icon-only sidebar</span>
        </label>
        <label className="row">
          <input
            type="checkbox"
            checked={customization.inGameCustomMenu}
            onChange={(e) => onChange({ ...customization, inGameCustomMenu: e.target.checked })}
          />
          <span>Enable custom ScuffleClient Main Menu inside Minecraft</span>
        </label>
        <label className="row">
          <input
            type="checkbox"
            checked={customization.inGameHudEnabled}
            onChange={(e) => onChange({ ...customization, inGameHudEnabled: e.target.checked })}
          />
          <span>Enable in-game ScuffleClient HUD & Friends overlay</span>
        </label>
      </div>
    </div>
  );
}
