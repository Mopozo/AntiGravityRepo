import { randomUUID } from 'node:crypto';
import { WebSocketServer } from 'ws';
import { SocialDb } from './db.js';
const PORT = Number(process.env.PORT ?? 4040);
const db = new SocialDb(process.env.DB_PATH ?? 'scuffle-social.db');
const wss = new WebSocketServer({ port: PORT });
// username (lowercase) -> set of active sockets (launcher + in-game can both connect)
const sessions = new Map();
function sendJson(ws, payload) {
    if (ws.readyState === ws.OPEN) {
        ws.send(JSON.stringify(payload));
    }
}
function getPresenceFor(username) {
    const active = sessions.get(username.toLowerCase());
    if (!active || active.size === 0) {
        return { status: 'offline' };
    }
    for (const s of active) {
        if (s.status === 'in-game') {
            return { status: 'in-game', currentInstance: s.currentInstance };
        }
    }
    return { status: 'online' };
}
function syncFriendsFor(username) {
    const active = sessions.get(username.toLowerCase());
    if (!active || active.size === 0)
        return;
    const friendNames = db.getFriends(username);
    const friends = friendNames.map((name) => {
        const pres = getPresenceFor(name);
        return {
            id: name,
            username: name,
            uuid: db.getUserUuid(name),
            status: pres.status,
            currentInstance: pres.currentInstance,
        };
    });
    const requests = db.getIncomingRequests(username);
    for (const s of active) {
        sendJson(s.ws, { type: 'friends_sync', friends, requests });
    }
}
function notifyAllFriendsOf(username) {
    syncFriendsFor(username);
    for (const f of db.getFriends(username)) {
        syncFriendsFor(f);
    }
}
wss.on('connection', (ws) => {
    let currentSession = null;
    ws.on('message', (raw) => {
        let msg;
        try {
            msg = JSON.parse(String(raw));
        }
        catch {
            return;
        }
        const type = String(msg.type ?? '');
        if (type === 'auth') {
            const username = String(msg.username ?? '').trim();
            const uuid = String(msg.uuid ?? '').trim() || randomUUID();
            if (!username) {
                sendJson(ws, { type: 'error', message: 'Username is required' });
                return;
            }
            db.upsertUser(username, uuid);
            currentSession = {
                ws,
                username,
                uuid,
                status: msg.client === 'ingame' ? 'in-game' : 'online',
                currentInstance: msg.instanceName ? String(msg.instanceName) : undefined,
            };
            const key = username.toLowerCase();
            if (!sessions.has(key))
                sessions.set(key, new Set());
            sessions.get(key).add(currentSession);
            sendJson(ws, { type: 'auth_ok', username });
            notifyAllFriendsOf(username);
            return;
        }
        if (!currentSession) {
            sendJson(ws, { type: 'error', message: 'Not authenticated' });
            return;
        }
        const me = currentSession.username;
        if (type === 'presence') {
            const status = msg.status === 'in-game' ? 'in-game' : 'online';
            currentSession.status = status;
            currentSession.currentInstance = msg.currentInstance
                ? String(msg.currentInstance)
                : undefined;
            notifyAllFriendsOf(me);
        }
        else if (type === 'friend_request') {
            const target = String(msg.targetUsername ?? '').trim();
            if (!target || target.toLowerCase() === me.toLowerCase())
                return;
            db.createFriendRequest(me, target);
            syncFriendsFor(target);
        }
        else if (type === 'friend_accept') {
            const fromUser = String(msg.fromUsername ?? '').trim();
            if (!fromUser)
                return;
            db.acceptFriendRequest(fromUser, me);
            syncFriendsFor(me);
            syncFriendsFor(fromUser);
        }
        else if (type === 'friend_decline') {
            const fromUser = String(msg.fromUsername ?? '').trim();
            if (!fromUser)
                return;
            db.declineFriendRequest(fromUser, me);
            syncFriendsFor(me);
        }
        else if (type === 'friend_remove') {
            const target = String(msg.targetUsername ?? '').trim();
            if (!target)
                return;
            db.removeFriendship(me, target);
            syncFriendsFor(me);
            syncFriendsFor(target);
        }
        else if (type === 'get_history') {
            const withUser = String(msg.withUser ?? '').trim();
            if (!withUser)
                return;
            const messages = db.getHistory(me, withUser);
            sendJson(ws, { type: 'history', withUser, messages });
        }
        else if (type === 'dm') {
            const to = String(msg.to ?? '').trim();
            const text = String(msg.text ?? '').trim();
            if (!to || !text)
                return;
            const chatMsg = {
                id: randomUUID(),
                from: me,
                to,
                text,
                timestamp: Date.now(),
            };
            db.saveMessage(chatMsg);
            for (const recipient of [me.toLowerCase(), to.toLowerCase()]) {
                const active = sessions.get(recipient);
                if (active) {
                    for (const s of active) {
                        sendJson(s.ws, { type: 'dm', message: chatMsg });
                    }
                }
            }
        }
    });
    ws.on('close', () => {
        if (!currentSession)
            return;
        const key = currentSession.username.toLowerCase();
        const set = sessions.get(key);
        if (set) {
            set.delete(currentSession);
            if (set.size === 0)
                sessions.delete(key);
        }
        notifyAllFriendsOf(currentSession.username);
    });
});
console.log(`ScuffleClient Friends & Messaging server listening on ws://localhost:${PORT}`);
