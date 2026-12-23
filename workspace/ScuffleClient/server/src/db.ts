import { DatabaseSync } from 'node:sqlite';

export interface StoredMessage {
  id: string;
  from: string;
  to: string;
  text: string;
  timestamp: number;
}

export interface StoredRequest {
  from: string;
  timestamp: number;
}

export class SocialDb {
  private db: DatabaseSync;

  constructor(dbPath = 'scuffle-social.db') {
    this.db = new DatabaseSync(dbPath);
    this.init();
  }

  private init() {
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS users (
        username TEXT PRIMARY KEY,
        uuid TEXT NOT NULL,
        last_seen INTEGER NOT NULL
      );

      CREATE TABLE IF NOT EXISTS friendships (
        user_a TEXT NOT NULL,
        user_b TEXT NOT NULL,
        created_at INTEGER NOT NULL,
        PRIMARY KEY (user_a, user_b)
      );

      CREATE TABLE IF NOT EXISTS friend_requests (
        from_user TEXT NOT NULL,
        to_user TEXT NOT NULL,
        created_at INTEGER NOT NULL,
        PRIMARY KEY (from_user, to_user)
      );

      CREATE TABLE IF NOT EXISTS messages (
        id TEXT PRIMARY KEY,
        from_user TEXT NOT NULL,
        to_user TEXT NOT NULL,
        text TEXT NOT NULL,
        timestamp INTEGER NOT NULL
      );
    `);
  }

  upsertUser(username: string, uuid: string) {
    this.db
      .prepare(
        `INSERT INTO users (username, uuid, last_seen) VALUES (?, ?, ?)
         ON CONFLICT(username) DO UPDATE SET uuid = excluded.uuid, last_seen = excluded.last_seen`
      )
      .run(username, uuid, Date.now());
  }

  getUserUuid(username: string): string | undefined {
    const row = this.db
      .prepare('SELECT uuid FROM users WHERE LOWER(username) = LOWER(?)')
      .get(username) as { uuid: string } | undefined;
    return row?.uuid;
  }

  getFriends(username: string): string[] {
    const rows = this.db
      .prepare(
        `SELECT user_b AS friend FROM friendships WHERE LOWER(user_a) = LOWER(?)
         UNION
         SELECT user_a AS friend FROM friendships WHERE LOWER(user_b) = LOWER(?)`
      )
      .all(username, username) as Array<{ friend: string }>;
    return rows.map((r) => r.friend);
  }

  getIncomingRequests(username: string): StoredRequest[] {
    const rows = this.db
      .prepare(
        `SELECT from_user AS "from", created_at AS timestamp
         FROM friend_requests WHERE LOWER(to_user) = LOWER(?)`
      )
      .all(username) as Array<{ from: string; timestamp: number }>;
    return rows;
  }

  createFriendRequest(fromUser: string, toUser: string) {
    const [a, b] = [fromUser, toUser].sort((x, y) => x.localeCompare(y));
    const already = this.db
      .prepare('SELECT 1 FROM friendships WHERE LOWER(user_a) = LOWER(?) AND LOWER(user_b) = LOWER(?)')
      .get(a, b);
    if (already) return;

    this.db
      .prepare(
        `INSERT OR IGNORE INTO friend_requests (from_user, to_user, created_at) VALUES (?, ?, ?)`
      )
      .run(fromUser, toUser, Date.now());
  }

  acceptFriendRequest(fromUser: string, toUser: string) {
    this.db
      .prepare(
        'DELETE FROM friend_requests WHERE LOWER(from_user) = LOWER(?) AND LOWER(to_user) = LOWER(?)'
      )
      .run(fromUser, toUser);

    const [a, b] = [fromUser, toUser].sort((x, y) => x.localeCompare(y));
    this.db
      .prepare(
        `INSERT OR IGNORE INTO friendships (user_a, user_b, created_at) VALUES (?, ?, ?)`
      )
      .run(a, b, Date.now());
  }

  declineFriendRequest(fromUser: string, toUser: string) {
    this.db
      .prepare(
        'DELETE FROM friend_requests WHERE LOWER(from_user) = LOWER(?) AND LOWER(to_user) = LOWER(?)'
      )
      .run(fromUser, toUser);
  }

  removeFriendship(user1: string, user2: string) {
    this.db
      .prepare(
        `DELETE FROM friendships
         WHERE (LOWER(user_a) = LOWER(?) AND LOWER(user_b) = LOWER(?))
            OR (LOWER(user_a) = LOWER(?) AND LOWER(user_b) = LOWER(?))`
      )
      .run(user1, user2, user2, user1);
  }

  saveMessage(msg: StoredMessage) {
    this.db
      .prepare(
        `INSERT INTO messages (id, from_user, to_user, text, timestamp) VALUES (?, ?, ?, ?, ?)`
      )
      .run(msg.id, msg.from, msg.to, msg.text, msg.timestamp);
  }

  getHistory(user1: string, user2: string, limit = 100): StoredMessage[] {
    const rows = this.db
      .prepare(
        `SELECT id, from_user AS "from", to_user AS "to", text, timestamp
         FROM messages
         WHERE (LOWER(from_user) = LOWER(?) AND LOWER(to_user) = LOWER(?))
            OR (LOWER(from_user) = LOWER(?) AND LOWER(to_user) = LOWER(?))
         ORDER BY timestamp ASC
         LIMIT ?`
      )
      .all(user1, user2, user2, user1, limit) as unknown as StoredMessage[];
    return rows;
  }
}
