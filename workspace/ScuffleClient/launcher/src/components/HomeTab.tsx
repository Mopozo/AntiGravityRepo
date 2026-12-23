import { useState } from 'react';
import { Play, Square, Settings, Copy, Check, ArrowRight } from 'lucide-react';
import type { LauncherCustomization, McAccount, McInstance, NavTab, PvpModulesConfig } from '../types';
import { DEFAULT_PVP_MODULES } from '../themes';
import { MinecraftBlockIcon, SkygenIslandArt } from './SkygenArt';

interface Props {
  instances: McInstance[];
  accounts: McAccount[];
  runningIds: string[];
  activeAccount: McAccount | undefined;
  customization: LauncherCustomization;
  onChangeCustomization: (next: LauncherCustomization) => void;
  onLaunchInstance: (instance: McInstance) => Promise<void>;
  onStopInstance: (instanceId: string) => Promise<void>;
  onNavigate: (tab: NavTab) => void;
}

const MODULE_LABELS: {
  key: keyof PvpModulesConfig;
  label: string;
  block: 'emerald' | 'amethyst' | 'generator' | 'island';
}[] = [
  { key: 'toggleSprint', label: 'Toggle Sprint', block: 'emerald' },
  { key: 'cpsCounter', label: 'CPS Counter', block: 'amethyst' },
  { key: 'keystrokes', label: 'Keystrokes HUD', block: 'generator' },
  { key: 'armorHud', label: 'Armor & Potions', block: 'island' },
  { key: 'fullbright', label: 'Fullbright', block: 'emerald' },
  { key: 'fpsCoords', label: 'FPS & Coords', block: 'amethyst' },
];

export function HomeTab({
  instances,
  accounts,
  runningIds,
  activeAccount,
  customization,
  onChangeCustomization,
  onLaunchInstance,
  onStopInstance,
  onNavigate,
}: Props) {
  const [selectedId, setSelectedId] = useState<string>(instances[0]?.id ?? '');
  const [copiedIp, setCopiedIp] = useState(false);

  const selectedInstance = instances.find((i) => i.id === selectedId) ?? instances[0];
  const assignedAccount =
    accounts.find((a) => a.id === selectedInstance?.accountId) ?? activeAccount;
  const isRunning = selectedInstance ? runningIds.includes(selectedInstance.id) : false;

  const pvpModules = customization.pvpModules ?? DEFAULT_PVP_MODULES;
  const toggleModule = (key: keyof PvpModulesConfig) => {
    onChangeCustomization({
      ...customization,
      pvpModules: {
        ...pvpModules,
        [key]: !pvpModules[key],
      },
    });
  };

  const copyScuffleIp = () => {
    void navigator.clipboard.writeText('Scufflemc.net');
    setCopiedIp(true);
    setTimeout(() => setCopiedIp(false), 1600);
  };

  return (
    <div className="stack" style={{ gap: 18 }}>
      {/* Welcome Header */}
      <div className="row-between">
        <div className="row">
          {activeAccount ? (
            <img
              className="avatar-img"
              style={{ width: 32, height: 32 }}
              src={`https://mc-heads.net/avatar/${activeAccount.uuid}/32`}
              alt={activeAccount.username}
            />
          ) : (
            <MinecraftBlockIcon variant="generator" size={30} />
          )}
          <h2 style={{ fontSize: 20, fontWeight: 900 }}>
            {activeAccount
              ? `Welcome back, ${activeAccount.username}`
              : 'Welcome to ScuffleMC Skygens'}
          </h2>
        </div>
        <span className="pill online">{runningIds.length} Playing</span>
      </div>

      {/* Skygens Hero Banner */}
      <div className="hero-banner">
        <div className="hero-island-wrap">
          <SkygenIslandArt size={160} />
        </div>

        <div>
          <div className="row" style={{ marginBottom: 6 }}>
            <span className="pill in-game">Skygens Edition</span>
            <span className="pill online">Scufflemc.net</span>
          </div>
          <div className="hero-headline">Skygens PvP. Built for the Void.</div>
          <div className="hero-sub">
            Right Shift opens the Scuffle menu in game • Press O for Friends & Chat
          </div>
        </div>

        <div className="hero-actions">
          {selectedInstance && isRunning ? (
            <button
              className="btn btn-danger"
              style={{ padding: '13px 24px', fontSize: 14 }}
              onClick={() => onStopInstance(selectedInstance.id)}
            >
              <Square size={16} /> STOP CLIENT
            </button>
          ) : (
            <button
              className="launch-btn-lunar"
              disabled={!selectedInstance || !assignedAccount}
              onClick={() => selectedInstance && onLaunchInstance(selectedInstance)}
              title={
                !selectedInstance
                  ? 'Create a profile first'
                  : !assignedAccount
                  ? 'Sign in with a Microsoft account first'
                  : `Launch ${selectedInstance.name} as ${assignedAccount.username}`
              }
            >
              <Play size={18} fill="currentColor" /> LAUNCH GAME
            </button>
          )}

          {selectedInstance ? (
            <div className="profile-chip-select">
              <MinecraftBlockIcon variant="emerald" size={20} />
              <select
                value={selectedInstance.id}
                onChange={(e) => setSelectedId(e.target.value)}
              >
                {instances.map((i) => (
                  <option key={i.id} value={i.id} style={{ background: '#110c21' }}>
                    {i.name} • MC {i.mcVersion} (Fabric)
                  </option>
                ))}
              </select>
            </div>
          ) : (
            <button className="btn btn-purple" onClick={() => onNavigate('instances')}>
              Create First Profile <ArrowRight size={14} />
            </button>
          )}

          <button
            className="btn"
            style={{ padding: 10 }}
            title="Customize Launcher & Skygens Menu"
            onClick={() => onNavigate('customize')}
          >
            <Settings size={16} />
          </button>
        </div>
      </div>

      {/* Skygens & Featured Server Cards */}
      <div className="stack" style={{ gap: 10 }}>
        <div className="row-between">
          <h3 style={{ fontSize: 15, fontWeight: 900 }}>ScuffleMC Skygens & Features</h3>
          <button
            className="btn"
            style={{ padding: '5px 10px', fontSize: 12 }}
            onClick={() => onNavigate('servers')}
          >
            Scufflemc.net <ArrowRight size={13} />
          </button>
        </div>

        <div className="news-grid">
          {/* Card 1: ONLY Recommended Server -> Scufflemc.net */}
          <div className="news-card">
            <div className="news-banner">
              <div className="row-between">
                <span className="pill online">Recommended Server</span>
                <MinecraftBlockIcon variant="generator" size={24} />
              </div>
              <strong style={{ fontSize: 18 }}>Scufflemc.net</strong>
            </div>
            <div className="news-body">
              <strong>Skygens Network</strong>
              <span className="muted">
                Upgrade generators, defend your floating island, and dominate Skygens PvP.
              </span>
              <div className="row" style={{ marginTop: 6 }}>
                <button className="btn btn-primary" style={{ flex: 1 }} onClick={copyScuffleIp}>
                  {copiedIp ? <Check size={14} /> : <Copy size={14} />}
                  {copiedIp ? 'Copied Scufflemc.net' : 'Copy Scufflemc.net'}
                </button>
              </div>
            </div>
          </div>

          {/* Card 2: Multi-Account Profiles */}
          <div className="news-card" style={{ cursor: 'pointer' }} onClick={() => onNavigate('instances')}>
            <div className="news-banner">
              <div className="row-between">
                <span className="pill in-game">Multi-Account</span>
                <MinecraftBlockIcon variant="amethyst" size={24} />
              </div>
              <strong style={{ fontSize: 17 }}>Island Alt & Main Profiles</strong>
            </div>
            <div className="news-body">
              <strong>Run Multiple Accounts</strong>
              <span className="muted">
                Bind different Microsoft accounts and custom mods to separate profiles at once.
              </span>
            </div>
          </div>

          {/* Card 3: Built-in Custom Mods & HUD */}
          <div className="news-card" style={{ cursor: 'pointer' }} onClick={() => onNavigate('mods')}>
            <div className="news-banner">
              <div className="row-between">
                <span className="pill online">Fabric 26.3</span>
                <MinecraftBlockIcon variant="emerald" size={24} />
              </div>
              <strong style={{ fontSize: 17 }}>Custom Mods & Menu</strong>
            </div>
            <div className="news-body">
              <strong>Sync ScuffleClient Mod</strong>
              <span className="muted">
                Add custom .jar mods per profile and customize your in-game Skygens menu & HUD.
              </span>
            </div>
          </div>
        </div>
      </div>

      {/* Skygens Block Modules */}
      <div className="card stack">
        <div className="row-between">
          <div className="row">
            <MinecraftBlockIcon variant="island" size={24} />
            <div>
              <h3>In-Game Skygens & PvP Modules</h3>
              <span className="muted">Synced to each launched instance's ScuffleClient config</span>
            </div>
          </div>
          <span className="pill in-game">
            {Object.values(pvpModules).filter(Boolean).length}/6 Active
          </span>
        </div>
        <div className="pvp-modules-grid">
          {MODULE_LABELS.map((m) => {
            const on = pvpModules[m.key];
            return (
              <button
                key={m.key}
                type="button"
                className={`pvp-module-chip ${on ? 'enabled' : ''}`}
                onClick={() => toggleModule(m.key)}
              >
                <div className="row" style={{ gap: 7 }}>
                  <MinecraftBlockIcon variant={m.block} size={18} />
                  <span>{m.label}</span>
                </div>
                <span className={`pill ${on ? 'online' : ''}`}>{on ? 'ON' : 'OFF'}</span>
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}
