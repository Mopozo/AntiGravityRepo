import { useState } from 'react';
import { UserPlus, Trash2, KeyRound, ExternalLink, CheckCircle2, ChevronDown } from 'lucide-react';
import type { McAccount } from '../types';
import {
  pollMicrosoftDeviceAuth,
  signInWithMicrosoft,
  startMicrosoftDeviceAuth,
  type DeviceCodeInfo,
} from '../api/tauri';

interface Props {
  accounts: McAccount[];
  msaClientId: string;
  onChangeClientId: (clientId: string) => void;
  onAddAccount: (account: McAccount) => void;
  onRemoveAccount: (id: string) => void;
}

export function AccountsTab({
  accounts,
  msaClientId,
  onChangeClientId,
  onAddAccount,
  onRemoveAccount,
}: Props) {
  const [deviceInfo, setDeviceInfo] = useState<DeviceCodeInfo | null>(null);
  const [authStatus, setAuthStatus] = useState<string>('');
  const [showAdvanced, setShowAdvanced] = useState(false);
  const [busy, setBusy] = useState(false);

  const handleDirectMicrosoftLogin = async () => {
    setBusy(true);
    setAuthStatus('Opening Microsoft Sign-In window...');
    try {
      const account = await signInWithMicrosoft();
      onAddAccount(account);
      setAuthStatus(`Signed in as ${account.username}!`);
    } catch (err) {
      setAuthStatus(`${String(err)}`);
    } finally {
      setBusy(false);
    }
  };

  const beginDeviceLogin = async () => {
    if (!msaClientId.trim()) {
      setAuthStatus('Enter a custom Azure Application (Client) ID first.');
      return;
    }
    setBusy(true);
    setAuthStatus('Requesting Microsoft device code...');
    try {
      const info = await startMicrosoftDeviceAuth(msaClientId.trim());
      setDeviceInfo(info);
      setAuthStatus('Open the URL below, enter the code, and click "Complete Sign-In".');
    } catch (err) {
      setAuthStatus(`Failed to start login: ${String(err)}`);
    } finally {
      setBusy(false);
    }
  };

  const completeDeviceLogin = async () => {
    if (!deviceInfo) return;
    setBusy(true);
    setAuthStatus('Checking Microsoft / Xbox Live / Minecraft authentication...');
    try {
      const account = await pollMicrosoftDeviceAuth(msaClientId.trim(), deviceInfo.device_code);
      if (!account) {
        setAuthStatus('Sign-in still pending in your browser. Finish approving and try again.');
      } else {
        onAddAccount(account);
        setDeviceInfo(null);
        setAuthStatus(`Signed in as ${account.username}!`);
      }
    } catch (err) {
      setAuthStatus(`Auth error: ${String(err)}`);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="stack">
      <div className="row-between">
        <div>
          <h2>Microsoft Accounts</h2>
          <p className="muted">
            Sign in directly with Microsoft and assign different accounts to separate profiles.
          </p>
        </div>
        <button className="btn btn-primary" onClick={handleDirectMicrosoftLogin} disabled={busy}>
          <UserPlus size={16} /> Sign in with Microsoft
        </button>
      </div>

      {authStatus && <div className="status-banner">{authStatus}</div>}

      <div className="grid-cards">
        {accounts.map((acc) => (
          <div key={acc.id} className="card row-between">
            <div className="row">
              <img
                className="avatar-img"
                style={{ width: 34, height: 34 }}
                src={`https://mc-heads.net/avatar/${acc.uuid}/34`}
                alt={acc.username}
              />
              <div className="stack" style={{ gap: 2 }}>
                <strong>{acc.username}</strong>
                <span className="muted" style={{ fontSize: 11.5 }}>
                  UUID: {acc.uuid}
                </span>
              </div>
            </div>
            <button
              className="btn btn-danger"
              onClick={() => onRemoveAccount(acc.id)}
              title="Remove account"
            >
              <Trash2 size={15} />
            </button>
          </div>
        ))}
        {accounts.length === 0 && (
          <div className="card">
            <p className="muted">
              No Microsoft accounts added yet. Click "Sign in with Microsoft" above to log in.
            </p>
          </div>
        )}
      </div>

      {/* Collapsible Advanced Device Code fallback */}
      <div className="card stack">
        <button
          type="button"
          className="row-between"
          style={{ background: 'transparent', color: 'inherit', width: '100%' }}
          onClick={() => setShowAdvanced((v) => !v)}
        >
          <span className="row muted">
            <KeyRound size={14} /> Advanced: Custom Azure Client ID / Device Code
          </span>
          <ChevronDown size={15} />
        </button>

        {showAdvanced && (
          <div className="stack">
            <div className="row">
              <input
                style={{ flex: 1 }}
                placeholder="Optional custom Azure App Client ID"
                value={msaClientId}
                onChange={(e) => onChangeClientId(e.target.value)}
              />
              <button className="btn btn-purple" onClick={beginDeviceLogin} disabled={busy}>
                Use Device Code
              </button>
            </div>
            {deviceInfo && (
              <div className="stack">
                <p className="muted">{deviceInfo.message}</p>
                <div className="row">
                  <span className="pill online">Code: {deviceInfo.user_code}</span>
                  <a
                    className="btn"
                    href={deviceInfo.verification_uri}
                    target="_blank"
                    rel="noreferrer"
                  >
                    <ExternalLink size={14} /> Open {deviceInfo.verification_uri}
                  </a>
                  <button className="btn btn-primary" onClick={completeDeviceLogin} disabled={busy}>
                    <CheckCircle2 size={14} /> Complete Sign-In
                  </button>
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
