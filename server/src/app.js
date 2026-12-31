'use strict';
const express = require('express');
const helmet = require('helmet');
const rateLimit = require('express-rate-limit');

const EVENT_TYPES = new Set(['play', 'like', 'unlike']);
const MAX_EVENTS_PER_REQUEST = 50;

function str(v, max) {
  return typeof v === 'string' ? v.trim().slice(0, max) : '';
}

/**
 * App factory — dependencies injected so tests run with an in-memory fake DB
 * and a fake token verifier (no live Atlas / Firebase needed).
 * db: { users, events } collections with the small Mongo surface used below.
 * verifyToken: async (idToken) => ({ uid, email, email_verified, name })
 */
function createApp({ db, verifyToken, ownerEmail }) {
  const app = express();
  app.disable('x-powered-by');
  app.use(helmet());
  app.use(express.json({ limit: '64kb' }));
  app.use(rateLimit({ windowMs: 60_000, limit: 120, standardHeaders: true, legacyHeaders: false }));

  app.get('/health', (req, res) => res.json({ ok: true, service: 'muzik-api' }));

  // Every /api route requires a valid Firebase ID token. Identity (uid/email)
  // comes ONLY from the verified token, never from the request body.
  app.use('/api', async (req, res, next) => {
    const header = req.get('authorization') || '';
    const token = header.startsWith('Bearer ') ? header.slice(7) : '';
    if (!token) return res.status(401).json({ error: 'missing bearer token' });
    try {
      const decoded = await verifyToken(token);
      if (!decoded || !decoded.uid) return res.status(401).json({ error: 'invalid token' });
      req.user = decoded;
      next();
    } catch {
      return res.status(401).json({ error: 'invalid token' });
    }
  });

  // Upsert own profile + activity heartbeat.
  app.post('/api/users/sync', async (req, res, next) => {
    try {
      const now = new Date();
      const name = str(req.body?.name, 80) || str(req.user.name, 80);
      const doc = {
        uid: req.user.uid,
        email: str(req.user.email, 200),
        name,
        appVersion: str(req.body?.appVersion, 20),
        deviceModel: str(req.body?.deviceModel, 80),
        lastActiveAt: now,
      };
      await db.users.updateOne(
        { uid: req.user.uid },
        { $set: doc, $setOnInsert: { createdAt: now, playCount: 0, likeCount: 0 } },
        { upsert: true }
      );
      const me = await db.users.findOne({ uid: req.user.uid });
      res.json({ ok: true, user: publicUser(me) });
    } catch (e) { next(e); }
  });

  app.get('/api/me', async (req, res, next) => {
    try {
      const me = await db.users.findOne({ uid: req.user.uid });
      if (!me) return res.status(404).json({ error: 'not synced yet' });
      res.json({ user: publicUser(me) });
    } catch (e) { next(e); }
  });

  // Batched play/like events from the app (throttled client-side).
  app.post('/api/events', async (req, res, next) => {
    try {
      const raw = Array.isArray(req.body?.events) ? req.body.events : null;
      if (!raw || raw.length === 0 || raw.length > MAX_EVENTS_PER_REQUEST) {
        return res.status(400).json({ error: `events must be an array of 1-${MAX_EVENTS_PER_REQUEST}` });
      }
      const now = new Date();
      const docs = [];
      for (const ev of raw) {
        if (!ev || !EVENT_TYPES.has(ev.type)) {
          return res.status(400).json({ error: 'event type must be play|like|unlike' });
        }
        docs.push({
          uid: req.user.uid,
          type: ev.type,
          songId: str(String(ev.songId ?? ''), 64),
          title: str(ev.title, 200),
          artist: str(ev.artist, 200),
          at: now,
        });
      }
      await db.events.insertMany(docs);
      const plays = docs.filter((d) => d.type === 'play').length;
      const likes = docs.filter((d) => d.type === 'like').length;
      await db.users.updateOne(
        { uid: req.user.uid },
        { $set: { lastActiveAt: now }, $inc: { playCount: plays, likeCount: likes } },
        { upsert: true }
      );
      res.json({ ok: true, accepted: docs.length });
    } catch (e) { next(e); }
  });

  // Owner-only aggregate stats. Requires verified owner email in the token.
  app.get('/api/admin/stats', async (req, res, next) => {
    try {
      if (!ownerEmail || req.user.email !== ownerEmail || req.user.email_verified !== true) {
        return res.status(403).json({ error: 'owner only' });
      }
      const now = Date.now();
      const day = 24 * 60 * 60 * 1000;
      const [registered, active24h, active7d, totalPlays] = await Promise.all([
        db.users.countDocuments({}),
        db.users.countDocuments({ lastActiveAt: { $gt: new Date(now - day) } }),
        db.users.countDocuments({ lastActiveAt: { $gt: new Date(now - 7 * day) } }),
        db.events.countDocuments({ type: 'play' }),
      ]);
      res.json({ registered, active24h, active7d, totalPlays });
    } catch (e) { next(e); }
  });

  app.use((req, res) => res.status(404).json({ error: 'not found' }));
  // eslint-disable-next-line no-unused-vars
  app.use((err, req, res, next) => {
    console.error('muzik-api error:', err.message);
    res.status(500).json({ error: 'server error' });
  });
  return app;
}

function publicUser(u) {
  if (!u) return null;
  return {
    uid: u.uid, email: u.email, name: u.name || '',
    createdAt: u.createdAt, lastActiveAt: u.lastActiveAt,
    playCount: u.playCount || 0, likeCount: u.likeCount || 0,
  };
}

module.exports = { createApp };
