import { useEffect, useMemo, useState } from 'react';
import { listen } from '@tauri-apps/api/event';
import {
  Home,
  Boxes,
  Package,
  Server,
  Users,
  Palette,
  MessageSquare,
  Terminal,
  ChevronRight,
} from 'lucide-react';
import './App.css';
import type { LauncherCustomization, McAccount, McInstance, NavTab } from './types';
import { applyThemeToDocument, DEFAULT_CUSTOMIZATION } from './themes';
import {
  getDefaultGameDir,
  getInstanceLogs,
  getRunningInstanceIds,
  launchMinecraftInstance,
  loadLauncherState,
  openConsoleWindow,
  saveLauncherState,
  stopMinecraftInstance,
} from './api/tauri';
import { FriendsClient } from './api/friendsClient';
import { HomeTab } from './components/HomeTab';
import { InstancesTab } from './components/InstancesTab';
import { ModsTab } from './components/ModsTab';
import { ServersTab } from './components/ServersTab';
import { AccountsTab } from './components/AccountsTab';
import { FriendsTab } from './components/FriendsTab';
import { ConsoleTab } from './components/ConsoleTab';
import { CustomizeTab } from './components/CustomizeTab';
import { FriendsSidebar } from './components/FriendsSidebar';

export function App() {
  const urlParams = useMemo(() => new URLSearchParams(window.location.search), []);
  const isStandaloneConsole = urlParams.get('view') === 'console';
  const standaloneInstanceId = urlParams.get('instanceId') ?? '';

  const [tab, setTab] = useState<NavTab>('home');
  const [accounts, setAccounts] = useState<McAccount[]>([]);
  const [selectedAccountId, setSelectedAccountId] = useState<string>('');
  const [instances, setInstances] = useState<McInstance[]>([]);
  const [customization, setCustomization] = useState<LauncherCustomization>(DEFAULT_CUSTOMIZATION);
  const [msaClientId, setMsaClientId] = useState('');
  const [backendUrl, setBackendUrl] = useState('ws://localhost:4040');
  const [curseforgeApiKey, setCurseforgeApiKey] = useState('');
  const [runningIds, setRunningIds] = useState<string[]>([]);
  const [consoleInstanceId, setConsoleInstanceId] = useState<string>(standaloneInstanceId);
  const [logsByInstance, setLogsByInstance] = useState<Record<string, string[]>>({});
  const [loaded, setLoaded] = useState(false);
  const [banner, setBanner] = useState('');

  const friendsClient = useMemo(() => new FriendsClient(), []);
  const activeAccount =
    accounts.find((a) => a.id === selectedAccountId) ?? accounts[0];

  useEffect(() => {
    applyThemeToDocument(customization);
  }, [customization]);

  useEffect(() => {
    loadLauncherState()
      .then((state) => {
        setAccounts(state.accounts ?? []);
        setInstances(state.instances ?? []);
        setCustomization(state.customization ?? DEFAULT_CUSTOMIZATION);
        setMsaClientId(state.msaClientId ?? '');
        setBackendUrl(state.backendUrl || 'ws://localhost:4040');
        setCurseforgeApiKey(state.curseforgeApiKey ?? '');
        if (!standaloneInstanceId && state.instances?.[0]) {
          setConsoleInstanceId(state.instances[0].id);
        }
      })
      .catch(() => {})
      .finally(() => setLoaded(true));
  }, [standaloneInstanceId]);

  useEffect(() => {
    if (!loaded || isStandaloneConsole) return;
    void saveLauncherState({
      accounts,
      instances,
      customization,
      msaClientId,
      backendUrl,
      curseforgeApiKey,
    }).catch(() => {});
  }, [loaded, isStandaloneConsole, accounts, instances, customization, msaClientId, backendUrl, curseforgeApiKey]);

  useEffect(() => {
    if (isStandaloneConsole && standaloneInstanceId) {
      void getInstanceLogs(standaloneInstanceId)
        .then((lines) =>
          setLogsByInstance((prev) => ({ ...prev, [standaloneInstanceId]: lines }))
        )
        .catch(() => {});
    }
  }, [isStandaloneConsole, standaloneInstanceId]);

  useEffect(() => {
    const unlistenLog = listen<{ instanceId: string; instanceName: string; line: string }>(
      'mc-log',
      (ev) => {
        const { instanceId, line } = ev.payload;
        setLogsByInstance((prev) => {
          const cur = prev[instanceId] ?? [];
          const next = cur.length >= 1500 ? [...cur.slice(-1200), line] : [...cur, line];
          return { ...prev, [instanceId]: next };
        });
      }
    );

    const unlistenProgress = listen<{ instanceId: string; stage: string }>(
      'launch-progress',
      (ev) => {
        setBanner(ev.payload.stage);
      }
    );

    return () => {
      void unlistenLog.then((f) => f());
      void unlistenProgress.then((f) => f());
    };
  }, []);

  useEffect(() => {
    const timer = setInterval(() => {
      void getRunningInstanceIds()
        .then(setRunningIds)
        .catch(() => {});
    }, 2500);
    return () => clearInterval(timer);
  }, []);

  const handleCreateInstance = async (draft: {
    name: string;
    mcVersion: string;
    loaderVersion: string;
    accountId: string | null;
    ramMb: number;
    javaPath: string;
    jvmArgs: string;
  }) => {
    const id = crypto.randomUUID();
    let gameDir = `./instances/${id}`;
    try {
      gameDir = await getDefaultGameDir(id);
    } catch {}
    const newInst: McInstance = {
      id,
      name: draft.name,
      mcVersion: draft.mcVersion,
      loaderVersion: draft.loaderVersion,
      accountId: draft.accountId,
      ramMb: draft.ramMb,
      javaPath: draft.javaPath,
      jvmArgs: draft.jvmArgs,
      gameDir,
      mods: [],
    };
    setInstances((prev) => [...prev, newInst]);
  };

  const handleLaunchInstance = async (instance: McInstance) => {
    const account = accounts.find((a) => a.id === instance.accountId) ?? activeAccount;
    if (!account) {
      setBanner('Sign in with a Microsoft account first to launch.');
      return;
    }

    setConsoleInstanceId(instance.id);
    setLogsByInstance((prev) => ({ ...prev, [instance.id]: [] }));
    const behavior = customization.consoleBehavior ?? 'switch_tab';
    if (behavior === 'switch_tab') {
      setTab('console');
    } else if (behavior === 'new_window') {
      void openConsoleWindow(instance.id, instance.name).catch(() => {});
    }

    setBanner(`Launching ${instance.name} as ${account.username}...`);
    try {
      await launchMinecraftInstance({
        instance,
        account,
        customization,
        backendUrl,
      });
      setRunningIds((prev) => (prev.includes(instance.id) ? prev : [...prev, instance.id]));
      if (friendsClient.connected) {
        friendsClient.setPresence('in-game', instance.name);
      }
      setBanner(`${instance.name} launched!`);
    } catch (err) {
      setBanner(`Launch failed: ${String(err)}`);
    }
  };

  const handleStopInstance = async (instanceId: string) => {
    await stopMinecraftInstance(instanceId);
    setRunningIds((prev) => prev.filter((id) => id !== instanceId));
    if (friendsClient.connected) {
      friendsClient.setPresence('online');
    }
  };

  if (isStandaloneConsole) {
    return (
      <ConsoleTab
        standalone
        instances={instances}
        activeInstanceId={standaloneInstanceId}
        onSelectInstance={setConsoleInstanceId}
        logsByInstance={logsByInstance}
        runningIds={runningIds}
        onClearLogs={(id) => setLogsByInstance((prev) => ({ ...prev, [id]: [] }))}
        onStopInstance={handleStopInstance}
      />
    );
  }

  const primaryNav: { id: NavTab; label: string; icon: React.ReactNode }[] = [
    { id: 'home', label: 'Home', icon: <Home size={17} /> },
    { id: 'instances', label: 'Profiles', icon: <Boxes size={17} /> },
    { id: 'mods', label: 'Mods', icon: <Package size={17} /> },
    { id: 'servers', label: 'Servers', icon: <Server size={17} /> },
    { id: 'accounts', label: 'Accounts', icon: <Users size={17} /> },
    { id: 'friends', label: 'Friends & Chat', icon: <MessageSquare size={17} /> },
    { id: 'console', label: 'Console', icon: <Terminal size={17} /> },
  ];

  const allNav = [
    ...primaryNav,
    { id: 'customize' as NavTab, label: 'Customize', icon: <Palette size={17} /> },
  ];

  return (
    <div className={`app-shell ${customization.compactSidebar ? 'compact' : ''}`}>
      {/* Left Navigation Sidebar */}
      <aside className={`sidebar ${customization.compactSidebar ? 'compact' : ''}`}>
        <div className="brand">
          <img src="/scuffle-logo.png" alt="ScuffleClient" className="brand-logo" />
          {!customization.compactSidebar && (
            <div className="stack" style={{ gap: 0, minWidth: 0 }}>
              <span className="brand-title">{customization.customTitle}</span>
              <span className="brand-sub">Skygens Client</span>
            </div>
          )}
        </div>

        {primaryNav.map((item) => (
          <button
            key={item.id}
            className={`nav-btn ${tab === item.id ? 'active' : ''}`}
            onClick={() => setTab(item.id)}
            title={item.label}
          >
            {item.icon}
            {!customization.compactSidebar && <span>{item.label}</span>}
          </button>
        ))}

        <div className="sidebar-bottom">
          <button
            className={`nav-btn ${tab === 'customize' ? 'active' : ''}`}
            onClick={() => setTab('customize')}
            title="Customize"
          >
            <Palette size={17} />
            {!customization.compactSidebar && <span>Customize</span>}
          </button>
        </div>
      </aside>

      {/* Top Header Bar */}
      <header className="topbar">
        <div className="breadcrumb">
          <span>{customization.customTitle}</span>
          <ChevronRight size={14} />
          <strong>{allNav.find((n) => n.id === tab)?.label}</strong>
        </div>

        <div className="row">
          {accounts.length > 0 ? (
            <div className="account-pill">
              <img
                className="avatar-img"
                src={`https://mc-heads.net/avatar/${activeAccount?.uuid}/24`}
                alt=""
              />
              <select
                style={{
                  background: 'transparent',
                  border: 'none',
                  padding: 0,
                  fontSize: 13,
                  fontWeight: 700,
                }}
                value={activeAccount?.id ?? ''}
                onChange={(e) => setSelectedAccountId(e.target.value)}
              >
                {accounts.map((a) => (
                  <option key={a.id} value={a.id} style={{ background: '#110c21' }}>
                    {a.username}
                  </option>
                ))}
              </select>
              <span className="status-dot" />
            </div>
          ) : (
            <button className="account-pill" onClick={() => setTab('accounts')}>
              <span className="status-dot offline" />
              <span>Sign In</span>
            </button>
          )}
        </div>
      </header>

      {/* Center Workspace */}
      <main className="content">
        {banner && (
          <div className="status-banner row-between">
            <span>{banner}</span>
            <button className="btn" onClick={() => setBanner('')}>
              Dismiss
            </button>
          </div>
        )}

        {tab === 'home' && (
          <HomeTab
            instances={instances}
            accounts={accounts}
            runningIds={runningIds}
            activeAccount={activeAccount}
            customization={customization}
            onChangeCustomization={setCustomization}
            onLaunchInstance={handleLaunchInstance}
            onStopInstance={handleStopInstance}
            onNavigate={setTab}
          />
        )}

        {tab === 'instances' && (
          <InstancesTab
            instances={instances}
            accounts={accounts}
            runningIds={runningIds}
            onCreateInstance={handleCreateInstance}
            onUpdateInstance={(upd) =>
              setInstances((prev) => prev.map((i) => (i.id === upd.id ? upd : i)))
            }
            onDeleteInstance={(id) =>
              setInstances((prev) => prev.filter((i) => i.id !== id))
            }
            onLaunchInstance={handleLaunchInstance}
            onStopInstance={handleStopInstance}
          />
        )}

        {tab === 'mods' && (
          <ModsTab
            instances={instances}
            curseforgeApiKey={curseforgeApiKey}
            onChangeCurseforgeApiKey={setCurseforgeApiKey}
            onUpdateInstance={(upd) =>
              setInstances((prev) => prev.map((i) => (i.id === upd.id ? upd : i)))
            }
          />
        )}

        {tab === 'servers' && (
          <ServersTab
            instances={instances}
            accounts={accounts}
            onLaunchInstance={handleLaunchInstance}
          />
        )}

        {tab === 'accounts' && (
          <AccountsTab
            accounts={accounts}
            msaClientId={msaClientId}
            onChangeClientId={setMsaClientId}
            onAddAccount={(acc) =>
              setAccounts((prev) => [...prev.filter((a) => a.uuid !== acc.uuid), acc])
            }
            onRemoveAccount={(id) =>
              setAccounts((prev) => prev.filter((a) => a.id !== id))
            }
          />
        )}

        {tab === 'friends' && (
          <FriendsTab
            accounts={accounts}
            backendUrl={backendUrl}
            onChangeBackendUrl={setBackendUrl}
            friendsClient={friendsClient}
          />
        )}

        {tab === 'console' && (
          <ConsoleTab
            instances={instances}
            activeInstanceId={consoleInstanceId}
            onSelectInstance={setConsoleInstanceId}
            logsByInstance={logsByInstance}
            runningIds={runningIds}
            onClearLogs={(id) => setLogsByInstance((prev) => ({ ...prev, [id]: [] }))}
            onPopOut={(id, name) => void openConsoleWindow(id, name)}
            onStopInstance={handleStopInstance}
          />
        )}

        {tab === 'customize' && (
          <CustomizeTab customization={customization} onChange={setCustomization} />
        )}
      </main>

      {/* Right Persistent Friends Sidebar */}
      <FriendsSidebar
        activeAccount={activeAccount}
        backendUrl={backendUrl}
        friendsClient={friendsClient}
        onOpenFullFriends={() => setTab('friends')}
      />
    </div>
  );
}

export default App;
