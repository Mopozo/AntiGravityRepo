import type { ChatMessage, Friend } from '../types';

export interface FriendRequestItem {
  from: string;
  timestamp: number;
}

export type ServerEvent =
  | { type: 'auth_ok'; username: string }
  | { type: 'friends_sync'; friends: Friend[]; requests: FriendRequestItem[] }
  | { type: 'history'; withUser: string; messages: ChatMessage[] }
  | { type: 'dm'; message: ChatMessage }
  | { type: 'error'; message: string };

export class FriendsClient {
  private ws: WebSocket | null = null;
  private listeners = new Set<(event: ServerEvent) => void>();
  private statusListeners = new Set<(connected: boolean) => void>();
  public connected = false;

  subscribe(fn: (event: ServerEvent) => void): () => void {
    this.listeners.add(fn);
    return () => this.listeners.delete(fn);
  }

  onStatus(fn: (connected: boolean) => void): () => void {
    this.statusListeners.add(fn);
    fn(this.connected);
    return () => this.statusListeners.delete(fn);
  }

  connect(url: string, username: string, uuid: string) {
    this.disconnect();
    const ws = new WebSocket(url);
    this.ws = ws;

    ws.onopen = () => {
      this.connected = true;
      this.statusListeners.forEach((fn) => fn(true));
      this.send({ type: 'auth', username, uuid, client: 'launcher' });
    };

    ws.onmessage = (ev) => {
      try {
        const parsed = JSON.parse(String(ev.data)) as ServerEvent;
        this.listeners.forEach((fn) => fn(parsed));
      } catch {
        // Ignore malformed server frames
      }
    };

    ws.onclose = () => {
      this.connected = false;
      this.statusListeners.forEach((fn) => fn(false));
    };

    ws.onerror = () => {
      this.connected = false;
      this.statusListeners.forEach((fn) => fn(false));
    };
  }

  disconnect() {
    if (this.ws) {
      this.ws.close();
      this.ws = null;
    }
    this.connected = false;
  }

  send(payload: Record<string, unknown>) {
    if (this.ws && this.ws.readyState === WebSocket.OPEN) {
      this.ws.send(JSON.stringify(payload));
    }
  }

  setPresence(status: 'online' | 'in-game' | 'offline', currentInstance?: string) {
    this.send({ type: 'presence', status, currentInstance });
  }

  sendFriendRequest(targetUsername: string) {
    this.send({ type: 'friend_request', targetUsername });
  }

  acceptFriendRequest(fromUsername: string) {
    this.send({ type: 'friend_accept', fromUsername });
  }

  declineFriendRequest(fromUsername: string) {
    this.send({ type: 'friend_decline', fromUsername });
  }

  removeFriend(targetUsername: string) {
    this.send({ type: 'friend_remove', targetUsername });
  }

  fetchHistory(withUser: string) {
    this.send({ type: 'get_history', withUser });
  }

  sendDirectMessage(to: string, text: string) {
    this.send({ type: 'dm', to, text });
  }
}
