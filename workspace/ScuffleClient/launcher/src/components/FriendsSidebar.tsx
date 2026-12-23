import { useEffect, useState } from 'react';
import { UserPlus, Send, Check, X, Copy, Wifi, WifiOff, MessageSquare } from 'lucide-react';
import type { ChatMessage, Friend, McAccount } from '../types';
import { FriendsClient, type FriendRequestItem } from '../api/friendsClient';

interface Props {
  activeAccount: McAccount | undefined;
  backendUrl: string;
  friendsClient: FriendsClient;
  onOpenFullFriends: () => void;
}

export function FriendsSidebar({
  activeAccount,
  backendUrl,
  friendsClient,
  onOpenFullFriends,
}: Props) {
  const [connected, setConnected] = useState(friendsClient.connected);
  const [friends, setFriends] = useState<Friend[]>([]);
  const [requests, setRequests] = useState<FriendRequestItem[]>([]);
  const [showAdd, setShowAdd] = useState(false);
  const [friendName, setFriendName] = useState('');
  const [selectedPeer, setSelectedPeer] = useState<string | null>(null);
  const [messagesByUser, setMessagesByUser] = useState<Record<string, ChatMessage[]>>({});
  const [draft, setDraft] = useState('');
  const [copiedServer, setCopiedServer] = useState(false);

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
      }
    });
    return () => {
      unsubStatus();
      unsubEvents();
    };
  }, [friendsClient, activeAccount?.username]);

  const onlineCount = friends.filter((f) => f.status !== 'offline').length;

  const connectSocial = () => {
    if (!activeAccount) return;
    friendsClient.connect(backendUrl, activeAccount.username, activeAccount.uuid);
  };

  const handleAddFriend = (e: React.FormEvent) => {
    e.preventDefault();
    if (!friendName.trim()) return;
    friendsClient.sendFriendRequest(friendName.trim());
    setFriendName('');
    setShowAdd(false);
  };

  const handleSend = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedPeer || !draft.trim()) return;
    friendsClient.sendDirectMessage(selectedPeer, draft.trim());
    setDraft('');
  };

  const copyScuffleIp = () => {
    void navigator.clipboard.writeText('Scufflemc.net');
    setCopiedServer(true);
    setTimeout(() => setCopiedServer(false), 1500);
  };

  const activeMsgs = selectedPeer ? messagesByUser[selectedPeer] ?? [] : [];

  return (
    <aside className="friends-rail">
      {/* ONLY Recommended Server Quick-Join Card */}
      <div className="friends-rail-server">
        <div className="row" style={{ gap: 8 }}>
          <img
            src="/scuffle-logo.png"
            alt="ScuffleMC"
            style={{ width: 24, height: 24, objectFit: 'contain' }}
          />
          <div className="stack" style={{ gap: 0 }}>
            <strong style={{ fontSize: 12.5 }}>Scufflemc.net</strong>
            <span className="muted" style={{ fontSize: 10.5 }}>
              Recommended Server
            </span>
          </div>
        </div>
        <button
          className="btn btn-primary"
          style={{ padding: '4px 9px', fontSize: 11 }}
          onClick={copyScuffleIp}
          title="Copy Scufflemc.net"
        >
          {copiedServer ? <Check size={12} /> : <Copy size={12} />}
          {copiedServer ? 'Copied' : 'IP'}
        </button>
      </div>

      {/* Friends Header */}
      <div className="row-between">
        <div className="row" style={{ gap: 6 }}>
          <strong style={{ fontSize: 14 }}>Friends</strong>
          <span className="muted">({onlineCount} online)</span>
        </div>
        <div className="row" style={{ gap: 4 }}>
          <button
            className="btn"
            style={{ padding: 5 }}
            title="Add Friend"
            onClick={() => setShowAdd((v) => !v)}
          >
            <UserPlus size={13} />
          </button>
          <button
            className="btn"
            style={{ padding: 5 }}
            title="Open Full Friends & Chat"
            onClick={onOpenFullFriends}
          >
            <MessageSquare size={13} />
          </button>
          <button
            className="btn"
            style={{ padding: 5 }}
            title={connected ? 'Connected' : 'Connect to Friends Server'}
            onClick={connectSocial}
          >
            {connected ? <Wifi size={13} color="#22c55e" /> : <WifiOff size={13} color="#94a3b8" />}
          </button>
        </div>
      </div>

      {showAdd && (
        <form className="row" onSubmit={handleAddFriend}>
          <input
            style={{ flex: 1, minWidth: 0, fontSize: 12, padding: '6px 8px' }}
            placeholder="Friend username..."
            value={friendName}
            onChange={(e) => setFriendName(e.target.value)}
          />
          <button type="submit" className="btn btn-primary" style={{ padding: '6px 10px' }}>
            Add
          </button>
        </form>
      )}

      {requests.length > 0 && (
        <div className="stack" style={{ gap: 6 }}>
          <span className="muted" style={{ fontSize: 11 }}>
            Friend Requests
          </span>
          {requests.map((r) => (
            <div key={r.from} className="row-between card" style={{ padding: 8 }}>
              <span style={{ fontSize: 12.5 }}>{r.from}</span>
              <div className="row" style={{ gap: 4 }}>
                <button
                  className="btn btn-primary"
                  style={{ padding: 4 }}
                  onClick={() => friendsClient.acceptFriendRequest(r.from)}
                >
                  <Check size={12} />
                </button>
                <button
                  className="btn btn-danger"
                  style={{ padding: 4 }}
                  onClick={() => friendsClient.declineFriendRequest(r.from)}
                >
                  <X size={12} />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Friends List */}
      <div className="stack" style={{ flex: 1, minHeight: 0, overflowY: 'auto', gap: 6 }}>
        {friends.length === 0 ? (
          <div
            className="stack"
            style={{
              alignItems: 'center',
              justifyContent: 'center',
              textAlign: 'center',
              padding: '28px 10px',
              opacity: 0.85,
            }}
          >
            <img
              src="/scuffle-logo.png"
              alt=""
              style={{ width: 42, height: 42, opacity: 0.25, marginBottom: 4 }}
            />
            <strong style={{ fontSize: 13 }}>No friends online</strong>
            <span className="muted" style={{ fontSize: 11.5 }}>
              {connected
                ? 'Click + above to invite a friend.'
                : activeAccount
                ? 'Click the Wi-Fi icon to connect to Friends.'
                : 'Add a Microsoft account to use Friends.'}
            </span>
          </div>
        ) : (
          friends.map((f) => (
            <button
              key={f.username}
              type="button"
              className="row-between card"
              style={{
                padding: '8px 10px',
                textAlign: 'left',
                borderColor: selectedPeer === f.username ? 'var(--accent)' : undefined,
              }}
              onClick={() => {
                setSelectedPeer(f.username);
                friendsClient.fetchHistory(f.username);
              }}
            >
              <div className="row" style={{ gap: 8 }}>
                <span className={`status-dot ${f.status === 'offline' ? 'offline' : ''}`} />
                <div className="stack" style={{ gap: 0 }}>
                  <strong style={{ fontSize: 12.5 }}>{f.username}</strong>
                  <span className="muted" style={{ fontSize: 10.5 }}>
                    {f.status === 'in-game' && f.currentInstance
                      ? `Playing ${f.currentInstance}`
                      : f.status}
                  </span>
                </div>
              </div>
            </button>
          ))
        )}
      </div>

      {/* Inline Quick-Chat */}
      {selectedPeer && (
        <div className="stack" style={{ height: 220, gap: 6 }}>
          <div className="row-between">
            <strong style={{ fontSize: 12 }}>Chat: {selectedPeer}</strong>
            <button
              className="btn"
              style={{ padding: '2px 6px', fontSize: 11 }}
              onClick={() => setSelectedPeer(null)}
            >
              Close
            </button>
          </div>
          <div className="chat-messages">
            {activeMsgs.map((m) => (
              <div
                key={m.id}
                className={`msg-bubble ${m.from === activeAccount?.username ? 'me' : ''}`}
              >
                {m.text}
              </div>
            ))}
          </div>
          <form className="row" onSubmit={handleSend} style={{ gap: 6 }}>
            <input
              style={{ flex: 1, minWidth: 0, fontSize: 12, padding: '6px 8px' }}
              placeholder={`Message ${selectedPeer}...`}
              value={draft}
              onChange={(e) => setDraft(e.target.value)}
            />
            <button type="submit" className="btn btn-primary" style={{ padding: '6px 9px' }}>
              <Send size={13} />
            </button>
          </form>
        </div>
      )}
    </aside>
  );
}
