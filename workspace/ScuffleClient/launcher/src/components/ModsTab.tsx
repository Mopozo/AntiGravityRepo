import { useEffect, useState } from 'react';
import {
  PackagePlus,
  Trash2,
  Sparkles,
  RefreshCw,
  Download,
  Zap,
  FolderOpen,
  Search,
} from 'lucide-react';
import type { McInstance, ModEntry } from '../types';
import {
  addCustomMod,
  installCurseforgeMod,
  installModrinthMod,
  listInstanceMods,
  openModsFolder,
  removeInstanceMod,
  searchCurseforgeMods,
  searchModrinthMods,
  syncScuffleClientMod,
  toggleInstanceMod,
  type ModSearchResult,
} from '../api/tauri';
import { MinecraftBlockIcon } from './SkygenArt';

interface Props {
  instances: McInstance[];
  curseforgeApiKey: string;
  onChangeCurseforgeApiKey: (key: string) => void;
  onUpdateInstance: (updated: McInstance) => void;
}

type ModsView = 'installed' | 'modrinth' | 'curseforge' | 'fps';

const OPTIMIZATION_MODS = [
  {
    slug: 'sodium',
    name: 'Sodium',
    desc: 'Modern rendering engine for massive FPS boosts',
    block: 'emerald' as const,
  },
  {
    slug: 'lithium',
    name: 'Lithium',
    desc: 'Optimizes game physics, ticks & chunk loading',
    block: 'amethyst' as const,
  },
  {
    slug: 'ferrite-core',
    name: 'FerriteCore',
    desc: 'Significantly reduces Minecraft memory (RAM) usage',
    block: 'generator' as const,
  },
  {
    slug: 'entityculling',
    name: 'Entity Culling',
    desc: 'Skips rendering hidden entities behind walls',
    block: 'island' as const,
  },
  {
    slug: 'immediatelyfast',
    name: 'ImmediatelyFast',
    desc: 'Speeds up HUD, text & immediate-mode rendering',
    block: 'emerald' as const,
  },
  {
    slug: 'dynamic-fps',
    name: 'Dynamic FPS',
    desc: 'Cuts GPU/CPU usage when Minecraft is unfocused',
    block: 'amethyst' as const,
  },
];

export function ModsTab({
  instances,
  curseforgeApiKey,
  onChangeCurseforgeApiKey,
  onUpdateInstance,
}: Props) {
  const [selectedId, setSelectedId] = useState<string>(instances[0]?.id ?? '');
  const [view, setView] = useState<ModsView>('installed');
  const [jarPathInput, setJarPathInput] = useState('');
  const [status, setStatus] = useState('');
  const [installingId, setInstallingId] = useState<string | null>(null);

  // Modrinth search state
  const [mrQuery, setMrQuery] = useState('');
  const [mrResults, setMrResults] = useState<ModSearchResult[]>([]);

  // CurseForge search / URL state
  const [cfQuery, setCfQuery] = useState('');
  const [cfSlugInput, setCfSlugInput] = useState('');
  const [cfResults, setCfResults] = useState<ModSearchResult[]>([]);

  const selected = instances.find((i) => i.id === selectedId) ?? instances[0];

  const refreshMods = async (inst: McInstance) => {
    try {
      const mods = await listInstanceMods(inst.gameDir);
      onUpdateInstance({ ...inst, mods });
    } catch (err) {
      setStatus(`Failed to read mods folder: ${String(err)}`);
    }
  };

  useEffect(() => {
    if (!selected) return;
    void refreshMods(selected);
    const onFocus = () => void refreshMods(selected);
    window.addEventListener('focus', onFocus);
    return () => window.removeEventListener('focus', onFocus);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selected?.id]);

  const handleOpenFolder = async () => {
    if (!selected) return;
    try {
      await openModsFolder(selected.gameDir);
      setStatus('Opened mods folder! Drop any .jar files inside — the list auto-refreshes.');
    } catch (err) {
      setStatus(`Could not open folder: ${String(err)}`);
    }
  };

  const handleAddJar = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected || !jarPathInput.trim()) return;
    try {
      const mods = await addCustomMod(selected.gameDir, jarPathInput.trim());
      onUpdateInstance({ ...selected, mods });
      setJarPathInput('');
      setStatus('Custom mod added!');
    } catch (err) {
      setStatus(`Error adding mod: ${String(err)}`);
    }
  };

  const handleToggle = async (mod: ModEntry) => {
    if (!selected) return;
    const mods = await toggleInstanceMod(selected.gameDir, mod.fileName, !mod.enabled);
    onUpdateInstance({ ...selected, mods });
  };

  const handleRemove = async (mod: ModEntry) => {
    if (!selected) return;
    const mods = await removeInstanceMod(selected.gameDir, mod.fileName);
    onUpdateInstance({ ...selected, mods });
  };

  const handleSyncScuffle = async () => {
    if (!selected) return;
    try {
      const msg = await syncScuffleClientMod(selected.gameDir);
      await refreshMods(selected);
      setStatus(msg);
    } catch (err) {
      setStatus(`Could not install ScuffleClient mod: ${String(err)}`);
    }
  };

  const handleInstallModrinth = async (slugOrUrl: string, displayName: string) => {
    if (!selected) return;
    setInstallingId(slugOrUrl);
    setStatus(`Downloading ${displayName} from Modrinth for MC ${selected.mcVersion}...`);
    try {
      const mods = await installModrinthMod(selected.gameDir, slugOrUrl, selected.mcVersion);
      onUpdateInstance({ ...selected, mods });
      setStatus(`Installed ${displayName} into ${selected.name}!`);
    } catch (err) {
      setStatus(`Failed installing ${displayName}: ${String(err)}`);
    } finally {
      setInstallingId(null);
    }
  };

  const handleInstallAllOptimizations = async () => {
    if (!selected) return;
    for (const m of OPTIMIZATION_MODS) {
      setInstallingId(m.slug);
      setStatus(`Installing ${m.name}...`);
      try {
        const mods = await installModrinthMod(selected.gameDir, m.slug, selected.mcVersion);
        onUpdateInstance({ ...selected, mods });
      } catch {
        // Continue remaining optimization mods
      }
    }
    setInstallingId(null);
    setStatus('Finished installing recommended optimization mods!');
  };

  const handleSearchModrinth = async (e: React.FormEvent) => {
    e.preventDefault();
    setStatus('Searching Modrinth...');
    try {
      const hits = await searchModrinthMods(mrQuery);
      setMrResults(hits);
      setStatus(`Found ${hits.length} Fabric mods on Modrinth.`);
    } catch (err) {
      setStatus(`Modrinth search error: ${String(err)}`);
    }
  };

  const handleSearchCurseforge = async (e: React.FormEvent) => {
    e.preventDefault();
    setStatus('Searching CurseForge...');
    try {
      const hits = await searchCurseforgeMods(cfQuery, curseforgeApiKey);
      setCfResults(hits);
      setStatus(`Found ${hits.length} Fabric mods on CurseForge.`);
    } catch (err) {
      setStatus(`${String(err)}`);
    }
  };

  const handleInstallCurseforge = async (slugOrUrl: string, label?: string) => {
    if (!selected || !slugOrUrl.trim()) return;
    setInstallingId(slugOrUrl);
    setStatus(`Downloading ${label ?? slugOrUrl} from CurseForge...`);
    try {
      const mods = await installCurseforgeMod(
        selected.gameDir,
        slugOrUrl.trim(),
        selected.mcVersion,
        curseforgeApiKey
      );
      onUpdateInstance({ ...selected, mods });
      setCfSlugInput('');
      setStatus(`Installed ${label ?? slugOrUrl} from CurseForge!`);
    } catch (err) {
      setStatus(`${String(err)}`);
    } finally {
      setInstallingId(null);
    }
  };

  if (!selected) {
    return (
      <div className="card">
        <p className="muted">Create a profile first to manage custom, Modrinth, and CurseForge mods.</p>
      </div>
    );
  }

  return (
    <div className="stack">
      <div className="row-between">
        <div>
          <h2>Mods Manager</h2>
          <p className="muted">
            Drop custom `.jar` mods into your mods folder or install any Modrinth & CurseForge mod.
          </p>
        </div>
        <div className="row">
          <select value={selected.id} onChange={(e) => setSelectedId(e.target.value)}>
            {instances.map((i) => (
              <option key={i.id} value={i.id}>
                {i.name}
              </option>
            ))}
          </select>
          <button className="btn btn-purple" onClick={handleOpenFolder}>
            <FolderOpen size={15} /> Open Mods Folder
          </button>
          <button className="btn" onClick={() => refreshMods(selected)}>
            <RefreshCw size={15} /> Refresh
          </button>
          <button className="btn btn-primary" onClick={handleSyncScuffle}>
            <Sparkles size={15} /> Sync ScuffleClient
          </button>
        </div>
      </div>

      {/* Sub-navigation tabs */}
      <div className="row">
        <button
          className={`btn ${view === 'installed' ? 'btn-primary' : ''}`}
          onClick={() => setView('installed')}
        >
          Installed ({selected.mods.length})
        </button>
        <button
          className={`btn ${view === 'modrinth' ? 'btn-primary' : ''}`}
          onClick={() => {
            setView('modrinth');
            if (mrResults.length === 0) {
              void searchModrinthMods('').then(setMrResults).catch(() => {});
            }
          }}
        >
          Browse Modrinth
        </button>
        <button
          className={`btn ${view === 'curseforge' ? 'btn-primary' : ''}`}
          onClick={() => setView('curseforge')}
        >
          CurseForge Mods
        </button>
        <button
          className={`btn ${view === 'fps' ? 'btn-primary' : ''}`}
          onClick={() => setView('fps')}
        >
          <Zap size={14} /> FPS Packs
        </button>
      </div>

      {status && <div className="status-banner">{status}</div>}

      {/* INSTALLED VIEW */}
      {view === 'installed' && (
        <div className="stack">
          <div className="card row-between">
            <div className="stack" style={{ gap: 2 }}>
              <strong>Add Custom .jar Mods</strong>
              <span className="muted">
                Click "Open Mods Folder" to drop .jar files straight in, or paste a file path below.
              </span>
            </div>
            <button className="btn btn-primary" onClick={handleOpenFolder}>
              <FolderOpen size={15} /> Open Mods Folder
            </button>
          </div>

          <form className="card row" onSubmit={handleAddJar}>
            <input
              style={{ flex: 1 }}
              placeholder="Or paste full path to .jar (e.g. C:\Mods\my-mod.jar)"
              value={jarPathInput}
              onChange={(e) => setJarPathInput(e.target.value)}
            />
            <button type="submit" className="btn btn-primary">
              <PackagePlus size={16} /> Copy .jar
            </button>
          </form>

          {selected.mods.length === 0 ? (
            <div className="card">
              <p className="muted">No mods installed in {selected.gameDir}\mods yet.</p>
            </div>
          ) : (
            selected.mods.map((mod) => (
              <div key={mod.fileName} className="card row-between">
                <div className="row">
                  <input
                    type="checkbox"
                    checked={mod.enabled}
                    onChange={() => handleToggle(mod)}
                  />
                  <div>
                    <strong>{mod.name}</strong>
                    <div className="muted" style={{ fontSize: 12 }}>
                      {mod.fileName}
                    </div>
                  </div>
                </div>
                <div className="row">
                  {mod.isScuffleClient && <span className="pill in-game">ScuffleClient</span>}
                  <button className="btn btn-danger" onClick={() => handleRemove(mod)}>
                    <Trash2 size={15} />
                  </button>
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {/* MODRINTH BROWSER */}
      {view === 'modrinth' && (
        <div className="stack">
          <form className="card row" onSubmit={handleSearchModrinth}>
            <input
              style={{ flex: 1 }}
              placeholder="Search any Fabric mod on Modrinth (e.g. sodium, modmenu, zoomify, replaymod)..."
              value={mrQuery}
              onChange={(e) => setMrQuery(e.target.value)}
            />
            <button type="submit" className="btn btn-primary">
              <Search size={15} /> Search Modrinth
            </button>
          </form>

          <div className="grid-cards">
            {mrResults.map((mod) => (
              <div key={mod.id} className="card stack" style={{ padding: 13 }}>
                <div className="row-between">
                  <div className="row" style={{ gap: 10, minWidth: 0 }}>
                    {mod.iconUrl ? (
                      <img
                        src={mod.iconUrl}
                        alt=""
                        style={{ width: 32, height: 32, borderRadius: 6, flexShrink: 0 }}
                      />
                    ) : (
                      <MinecraftBlockIcon variant="emerald" size={28} />
                    )}
                    <div className="stack" style={{ gap: 1, minWidth: 0 }}>
                      <strong
                        style={{
                          fontSize: 13.5,
                          whiteSpace: 'nowrap',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis',
                        }}
                      >
                        {mod.title}
                      </strong>
                      <span className="muted" style={{ fontSize: 11 }}>
                        by {mod.author} • {mod.downloads.toLocaleString()} downloads
                      </span>
                    </div>
                  </div>
                  <button
                    className="btn btn-primary"
                    style={{ padding: '6px 10px', fontSize: 12 }}
                    disabled={installingId !== null}
                    onClick={() => handleInstallModrinth(mod.slug, mod.title)}
                  >
                    {installingId === mod.slug ? '...' : 'Install'}
                  </button>
                </div>
                <span className="muted" style={{ fontSize: 12 }}>
                  {mod.description}
                </span>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* CURSEFORGE BROWSER & URL/SLUG INSTALLER */}
      {view === 'curseforge' && (
        <div className="stack">
          <form
            className="card stack"
            onSubmit={(e) => {
              e.preventDefault();
              void handleInstallCurseforge(cfSlugInput);
            }}
          >
            <strong>Direct CurseForge Install (No API Key Required)</strong>
            <span className="muted">
              Paste any CurseForge mod URL, slug, or project ID (e.g. `https://www.curseforge.com/minecraft/mc-mods/jei` or `sodium`).
            </span>
            <div className="row">
              <input
                style={{ flex: 1 }}
                placeholder="CurseForge mod URL, slug, or project ID..."
                value={cfSlugInput}
                onChange={(e) => setCfSlugInput(e.target.value)}
              />
              <button
                type="submit"
                className="btn btn-primary"
                disabled={installingId !== null}
              >
                <Download size={15} /> Install from CurseForge
              </button>
            </div>
          </form>

          <form className="card stack" onSubmit={handleSearchCurseforge}>
            <strong>Search CurseForge Catalog (Optional API Key)</strong>
            <div className="row">
              <input
                style={{ width: 240 }}
                type="password"
                placeholder="CurseForge API Key (optional)"
                value={curseforgeApiKey}
                onChange={(e) => onChangeCurseforgeApiKey(e.target.value)}
              />
              <input
                style={{ flex: 1 }}
                placeholder="Search CurseForge Fabric mods..."
                value={cfQuery}
                onChange={(e) => setCfQuery(e.target.value)}
              />
              <button type="submit" className="btn btn-purple">
                <Search size={15} /> Search
              </button>
            </div>
          </form>

          {cfResults.length > 0 && (
            <div className="grid-cards">
              {cfResults.map((mod) => (
                <div key={mod.id} className="card stack" style={{ padding: 13 }}>
                  <div className="row-between">
                    <div className="row" style={{ gap: 10, minWidth: 0 }}>
                      {mod.iconUrl ? (
                        <img
                          src={mod.iconUrl}
                          alt=""
                          style={{ width: 32, height: 32, borderRadius: 6, flexShrink: 0 }}
                        />
                      ) : (
                        <MinecraftBlockIcon variant="amethyst" size={28} />
                      )}
                      <div className="stack" style={{ gap: 1, minWidth: 0 }}>
                        <strong style={{ fontSize: 13.5 }}>{mod.title}</strong>
                        <span className="muted" style={{ fontSize: 11 }}>
                          by {mod.author}
                        </span>
                      </div>
                    </div>
                    <button
                      className="btn btn-primary"
                      style={{ padding: '6px 10px', fontSize: 12 }}
                      disabled={installingId !== null}
                      onClick={() => handleInstallCurseforge(mod.id, mod.title)}
                    >
                      {installingId === mod.id ? '...' : 'Install'}
                    </button>
                  </div>
                  <span className="muted" style={{ fontSize: 12 }}>
                    {mod.description}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* POPULAR OPTIMIZATION MODS */}
      {view === 'fps' && (
        <div className="card stack">
          <div className="row-between">
            <div className="row">
              <Zap size={18} color="#4ade80" />
              <div>
                <h3>Popular Optimization Mods</h3>
                <span className="muted">One-click Fabric FPS & RAM optimizers from Modrinth</span>
              </div>
            </div>
            <button
              className="btn btn-purple"
              disabled={installingId !== null}
              onClick={handleInstallAllOptimizations}
            >
              <Download size={14} /> Install All Recommended
            </button>
          </div>

          <div className="grid-cards">
            {OPTIMIZATION_MODS.map((m) => {
              const installed = selected.mods.some(
                (mod) =>
                  mod.fileName.toLowerCase().includes(m.slug.replace('-', '')) ||
                  mod.fileName.toLowerCase().includes(m.slug)
              );
              return (
                <div key={m.slug} className="card row-between" style={{ padding: 12 }}>
                  <div className="row" style={{ gap: 10 }}>
                    <MinecraftBlockIcon variant={m.block} size={24} />
                    <div className="stack" style={{ gap: 2 }}>
                      <strong style={{ fontSize: 13.5 }}>{m.name}</strong>
                      <span className="muted" style={{ fontSize: 11.5 }}>
                        {m.desc}
                      </span>
                    </div>
                  </div>
                  <button
                    className={`btn ${installed ? '' : 'btn-primary'}`}
                    style={{ padding: '6px 10px', fontSize: 12 }}
                    disabled={installingId !== null}
                    onClick={() => handleInstallModrinth(m.slug, m.name)}
                  >
                    {installingId === m.slug ? '...' : installed ? 'Reinstall' : 'Add'}
                  </button>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
