import { useState } from 'react';
import { Play, Square, Plus, Trash2, Search, Zap } from 'lucide-react';
import type { McAccount, McInstance } from '../types';
import { MinecraftBlockIcon } from './SkygenArt';

const OPTIMIZED_JVM_ARGS =
  '-XX:+UseG1GC -XX:MaxGCPauseMillis=50 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC';

interface Props {
  instances: McInstance[];
  accounts: McAccount[];
  runningIds: string[];
  onCreateInstance: (draft: {
    name: string;
    mcVersion: string;
    loaderVersion: string;
    accountId: string | null;
    ramMb: number;
    javaPath: string;
    jvmArgs: string;
  }) => Promise<void>;
  onUpdateInstance: (updated: McInstance) => void;
  onDeleteInstance: (id: string) => void;
  onLaunchInstance: (instance: McInstance) => Promise<void>;
  onStopInstance: (instanceId: string) => Promise<void>;
}

export function InstancesTab({
  instances,
  accounts,
  runningIds,
  onCreateInstance,
  onUpdateInstance,
  onDeleteInstance,
  onLaunchInstance,
  onStopInstance,
}: Props) {
  const [showNew, setShowNew] = useState(false);
  const [query, setQuery] = useState('');
  const [name, setName] = useState('');
  const [mcVersion, setMcVersion] = useState('26.3');
  const [loaderVersion, setLoaderVersion] = useState('0.20.1');
  const [accountId, setAccountId] = useState<string>(accounts[0]?.id ?? '');
  const [ramMb, setRamMb] = useState(4096);
  const [javaPath, setJavaPath] = useState('java');
  const [useOptimizedJvm, setUseOptimizedJvm] = useState(true);

  const filtered = instances.filter((i) =>
    i.name.toLowerCase().includes(query.trim().toLowerCase())
  );

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    await onCreateInstance({
      name: name.trim(),
      mcVersion: mcVersion.trim() || '26.3',
      loaderVersion: loaderVersion.trim() || '0.20.1',
      accountId: accountId || null,
      ramMb,
      javaPath: javaPath.trim() || 'java',
      jvmArgs: useOptimizedJvm ? OPTIMIZED_JVM_ARGS : '',
    });
    setName('');
    setShowNew(false);
  };

  return (
    <div className="stack" style={{ gap: 16 }}>
      {/* CurseForge-style Toolbar */}
      <div className="cf-toolbar">
        <div className="row" style={{ flex: 1 }}>
          <h2 style={{ marginRight: 8 }}>My Profiles</h2>
          <div className="row" style={{ position: 'relative', maxWidth: 280, flex: 1 }}>
            <Search size={14} style={{ position: 'absolute', left: 10, color: '#94a3b8' }} />
            <input
              style={{ width: '100%', paddingLeft: 30, fontSize: 13 }}
              placeholder="Search profiles..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
            />
          </div>
        </div>

        <button className="btn btn-primary" onClick={() => setShowNew((v) => !v)}>
          <Plus size={15} /> Create
        </button>
      </div>

      {showNew && (
        <form className="card stack" onSubmit={handleCreate}>
          <h3>Create Profile</h3>
          <div className="grid-cards">
            <label className="stack">
              <span className="muted">Profile Name</span>
              <input
                placeholder="e.g. Scuffle PvP Main"
                value={name}
                onChange={(e) => setName(e.target.value)}
                required
              />
            </label>
            <label className="stack">
              <span className="muted">Minecraft Version</span>
              <input value={mcVersion} onChange={(e) => setMcVersion(e.target.value)} />
            </label>
            <label className="stack">
              <span className="muted">Fabric Loader Version</span>
              <input value={loaderVersion} onChange={(e) => setLoaderVersion(e.target.value)} />
            </label>
            <label className="stack">
              <span className="muted">Assigned Account</span>
              <select value={accountId} onChange={(e) => setAccountId(e.target.value)}>
                <option value="">-- Select Microsoft Account --</option>
                {accounts.map((acc) => (
                  <option key={acc.id} value={acc.id}>
                    {acc.username}
                  </option>
                ))}
              </select>
            </label>
            <label className="stack">
              <span className="muted">Memory (MB)</span>
              <input
                type="number"
                min={1024}
                max={32768}
                step={512}
                value={ramMb}
                onChange={(e) => setRamMb(Number(e.target.value))}
              />
            </label>
            <label className="stack">
              <span className="muted">Java Executable</span>
              <input value={javaPath} onChange={(e) => setJavaPath(e.target.value)} />
            </label>
          </div>
          <label className="row">
            <input
              type="checkbox"
              checked={useOptimizedJvm}
              onChange={(e) => setUseOptimizedJvm(e.target.checked)}
            />
            <Zap size={14} color="#4ade80" />
            <span>Enable G1GC FPS & Low-Stutter JVM Optimization Flags</span>
          </label>
          <div className="row">
            <button type="submit" className="btn btn-primary">
              Create Profile
            </button>
            <button type="button" className="btn" onClick={() => setShowNew(false)}>
              Cancel
            </button>
          </div>
        </form>
      )}

      {/* CurseForge-style Square Tile Grid */}
      {filtered.length === 0 ? (
        <div className="card">
          <p className="muted">
            {instances.length === 0
              ? 'No profiles yet. Click "+ Create" to create your first PvP profile.'
              : 'No profiles match your search.'}
          </p>
        </div>
      ) : (
        <div className="cf-grid">
          {filtered.map((inst) => {
            const isRunning = runningIds.includes(inst.id);
            const assignedAccount = accounts.find((a) => a.id === inst.accountId);

            return (
              <div key={inst.id} className="cf-tile">
                <div className="cf-art">
                  <MinecraftBlockIcon variant="generator" size={58} />
                  <span className="cf-version-badge">Fabric {inst.mcVersion}</span>
                </div>

                <div className="cf-body">
                  <div className="row-between">
                    <strong
                      style={{
                        fontSize: 14,
                        whiteSpace: 'nowrap',
                        overflow: 'hidden',
                        textOverflow: 'ellipsis',
                      }}
                    >
                      {inst.name}
                    </strong>
                    {isRunning && <span className="pill in-game">Playing</span>}
                  </div>

                  <div className="row-between">
                    <span className="muted" style={{ fontSize: 11.5 }}>
                      {inst.mods.length} mods • {inst.ramMb} MB
                    </span>
                    <button
                      type="button"
                      className={`pill ${inst.jvmArgs ? 'online' : ''}`}
                      title="Toggle G1GC FPS JVM Flags"
                      onClick={() =>
                        onUpdateInstance({
                          ...inst,
                          jvmArgs: inst.jvmArgs ? '' : OPTIMIZED_JVM_ARGS,
                        })
                      }
                    >
                      {inst.jvmArgs ? 'FPS Flags ON' : 'FPS Flags OFF'}
                    </button>
                  </div>

                  <select
                    style={{ fontSize: 12, padding: '5px 8px' }}
                    value={inst.accountId ?? ''}
                    onChange={(e) =>
                      onUpdateInstance({ ...inst, accountId: e.target.value || null })
                    }
                  >
                    <option value="">-- Account --</option>
                    {accounts.map((acc) => (
                      <option key={acc.id} value={acc.id}>
                        {acc.username}
                      </option>
                    ))}
                  </select>

                  <div className="row-between" style={{ marginTop: 2 }}>
                    {isRunning ? (
                      <button
                        className="btn btn-danger"
                        style={{ flex: 1, padding: '6px 10px' }}
                        onClick={() => onStopInstance(inst.id)}
                      >
                        <Square size={13} /> Stop
                      </button>
                    ) : (
                      <button
                        className="btn btn-primary"
                        style={{ flex: 1, padding: '6px 10px' }}
                        disabled={!assignedAccount}
                        title={
                          assignedAccount
                            ? `Launch as ${assignedAccount.username}`
                            : 'Assign a Microsoft account first'
                        }
                        onClick={() => onLaunchInstance(inst)}
                      >
                        <Play size={13} fill="currentColor" /> Play
                      </button>
                    )}

                    <button
                      className="btn btn-danger"
                      style={{ padding: '6px 8px' }}
                      disabled={isRunning}
                      onClick={() => onDeleteInstance(inst.id)}
                      title="Delete profile"
                    >
                      <Trash2 size={13} />
                    </button>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
