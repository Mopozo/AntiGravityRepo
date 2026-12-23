import { useEffect, useState } from 'react';
import { Send, UserPlus, Check, X, Trash2, Wifi, WifiOff } from 'lucide-react';
import type { ChatMessage, Friend, McAccount } from '../types';
import { FriendsClient, type FriendRequestItem } from '../api/friendsClient';

interface Props {
  accounts: McAccount[];
  backendUrl: string;
  onChangeBackendUrl: (url: string) => void;
  friendsClient: FriendsClient;
}

export function FriendsTab({
  accounts,
  backendUrl,
  onChangeBackendUrl,
  friendsClient,
}: Props) {
  const [activeAccountId, setActiveAccountId] = useState<string>(accounts[0]?.id ?? '');
  const [connected, setConnected] = useState(friendsClient.connected);
  const [friends, setFriends] = useState<Friend[]>([]);
  const [requests, setRequests] = useState<FriendRequestItem[]>([]);
  const [selectedFriend, setSelectedFriend] = useState<string | null>(null);
  const [messagesByUser, setMessagesByUser] = useState<Record<string, ChatMessage[]>>({});
  const [friendUsernameInput, setFriendUsernameInput] = useState('');
  const [draftMessage, setDraftMessage] = useState('');
  const [notice, setNotice] = useState('');

  const activeAccount = accounts.find((a) => a.id === activeAccountId) ?? accounts[0];

  useEffect(() => {
    const unsubStatus = friendsClient.onStatus(setConnected);
    const unsubEvents = friendsClient.subscribe((ev) => {
      if (ev.type === 'friends_sync') {
        setFriends(ev.friends);
        setRequests(ev.requests);
      } else if (ev.type === 'history') {
        setMessagesByUser((prev) => ({ ...prev, [ev.withUser]: ev.messages }));
      } else if (ev.type === 'dm') {
        const peer =
          ev.message.from === activeAccount?.username ? ev.message.to : ev.message.from;
        setMessagesByUser((prev) => ({
          ...prev,
          [peer]: [...(prev[peer] ?? []), ev.message],
        }));
      } else if (ev.type === 'error') {
        setNotice(ev.message);
      }
    });
    return () => {
      unsubStatus();
      unsubEvents();
    };
  }, [friendsClient, activeAccount?.username]);

  const handleConnect = () => {
    if (!activeAccount) {
      setNotice('Sign into a Microsoft account first to connect to Friends & Messaging.');
      return;
    }
    setNotice('');
    friendsClient.connect(backendUrl, activeAccount.username, activeAccount.uuid);
  };

  const selectChat = (username: string) => {
    setSelectedFriend(username);
    friendsClient.fetchHistory(username);
  };

  const handleAddFriend = (e: React.FormEvent) => {
    e.preventDefault();
    if (!friendUsernameInput.trim()) return;
    friendsClient.sendFriendRequest(friendUsernameInput.trim());
    setFriendUsernameInput('');
    setNotice('Friend request sent.');
  };

  const handleSendMsg = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedFriend || !draftMessage.trim()) return;
    friendsClient.sendDirectMessage(selectedFriend, draftMessage.trim());
    setDraftMessage('');
  };

  const activeMessages = selectedFriend ? messagesByUser[selectedFriend] ?? [] : [];

  return (
    <div className="stack">
      <div className="card row-between">
        <div className="row">
          {connected ? <Wifi size={16} color="#34d399" /> : <WifiOff size={16} color="#f87171" />}
          <strong>{connected ? 'Connected' : 'Disconnected'}</strong>
          <input
            style={{ width: 250 }}
            value={backendUrl}
            onChange={(e) => onChangeBackendUrl(e.target.value)}
            placeholder="ws://localhost:4040"
          />
          <select value={activeAccount?.id ?? ''} onChange={(e) => setActiveAccountId(e.target.value)}>
            <option value="">-- Select Account --</option>
            {accounts.map((a) => (
              <option key={a.id} value={a.id}>
                {a.username}
              </option>
            ))}
          </select>
        </div>
        <button className="btn btn-primary" onClick={handleConnect}>
          {connected ? 'Reconnect' : 'Connect'}
        </button>
      </div>

      {notice && <div className="status-banner">{notice}</div>}

      <div className="chat-layout">
        <div className="card stack" style={{ overflowY: 'auto' }}>
          <form className="row" onSubmit={handleAddFriend}>
            <input
              style={{ flex: 1, minWidth: 0 }}
              placeholder="Add friend username..."
              value={friendUsernameInput}
              onChange={(e) => setFriendUsernameInput(e.target.value)}
            />
            <button type="submit" className="btn btn-primary" title="Send friend request">
              <UserPlus size={15} />
            </button>
          </form>

          {requests.length > 0 && (
            <div className="stack">
              <span className="muted">Pending Requests</span>
              {requests.map((req) => (
                <div key={req.from} className="row-between card" style={{ padding: 10 }}>
                  <span>{req.from}</span>
                  <div className="row">
                    <button
                      className="btn btn-primary"
                      onClick={() => friendsClient.acceptFriendRequest(req.from)}
                    >
                      <Check size={14} />
                    </button>
                    <button
                      className="btn btn-danger"
                      onClick={() => friendsClient.declineFriendRequest(req.from)}
                    >
                      <X size={14} />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}

          <span className="muted">Friends ({friends.length})</span>
          <div className="stack">
            {friends.map((f) => (
              <div
                key={f.username}
                className="row-between card"
                style={{
                  padding: 10,
                  cursor: 'pointer',
                  borderColor: selectedFriend === f.username ? 'var(--accent)' : undefined,
                }}
                onClick={() => selectChat(f.username)}
              >
                <div className="stack" style={{ gap: 2 }}>
                  <strong>{f.username}</strong>
                  <span className={`pill ${f.status}`}>
                    {f.status === 'in-game' && f.currentInstance
                      ? `In-Game: ${f.currentInstance}`
                      : f.status}
                  </span>
                </div>
                <button
                  className="btn btn-danger"
                  onClick={(e) => {
                    e.stopPropagation();
                    friendsClient.removeFriend(f.username);
                  }}
                >
                  <Trash2 size={13} />
                </button>
              </div>
            ))}
          </div>
        </div>

        <div className="card stack" style={{ minHeight: 0 }}>
          {selectedFriend ? (
            <>
              <div className="row-between">
                <h3>Chat with {selectedFriend}</h3>
              </div>
              <div className="chat-messages">
                {activeMessages.map((m) => (
                  <div
                    key={m.id}
                    className={`msg-bubble ${m.from === activeAccount?.username ? 'me' : ''}`}
                  >
                    <div style={{ fontSize: 11, opacity: 0.75, marginBottom: 2 }}>{m.from}</div>
                    <div>{m.text}</div>
                  </div>
                ))}
              </div>
              <form className="row" onSubmit={handleSendMsg}>
                <input
                  style={{ flex: 1 }}
                  placeholder={`Message ${selectedFriend}...`}
                  value={draftMessage}
                  onChange={(e) => setDraftMessage(e.target.value)}
                />
                <button type="submit" className="btn btn-primary">
                  <Send size={15} /> Send
                </button>
              </form>
            </>
          ) : (
            <div className="muted">Select a friend on the left to start messaging.</div>
          )}
        </div>
      </div>
    </div>
  );
}
