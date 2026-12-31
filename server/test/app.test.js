'use strict';
const { test, before, after } = require('node:test');
const assert = require('node:assert');
const { createApp } = require('../src/app');

// Minimal in-memory fake of the Mongo collection surface app.js uses.
function fakeCollection() {
  const docs = [];
  const match = (d, q) => Object.entries(q).every(([k, v]) => {
    if (v && typeof v === 'object' && '$gt' in v) return d[k] > v.$gt;
    return d[k] === v;
  });
  return {
    docs,
    async updateOne(q, update, opts = {}) {
      let d = docs.find((x) => match(x, q));
      if (!d) {
        if (!opts.upsert) return { matchedCount: 0 };
        d = { ...q, ...(update.$setOnInsert || {}) };
        docs.push(d);
      }
      Object.assign(d, update.$set || {});
      for (const [k, v] of Object.entries(update.$inc || {})) d[k] = (d[k] || 0) + v;
      return { matchedCount: 1 };
    },
    async findOne(q) { return docs.find((x) => match(x, q)) || null; },
    async insertMany(list) { docs.push(...list); return { insertedCount: list.length }; },
    async countDocuments(q) { return docs.filter((x) => match(x, q)).length; },
  };
}

const TOKENS = {
  'user-token': { uid: 'u1', email: 'a@example.com', email_verified: true, name: 'Asha' },
  'owner-token': { uid: 'owner', email: 'satroug36@gmail.com', email_verified: true },
  'unverified-owner': { uid: 'x', email: 'satroug36@gmail.com', email_verified: false },
};
const verifyToken = async (t) => {
  if (!TOKENS[t]) throw new Error('bad token');
  return TOKENS[t];
};

let server, base;
before(async () => {
  const db = { users: fakeCollection(), events: fakeCollection() };
  const app = createApp({ db, verifyToken, ownerEmail: 'satroug36@gmail.com' });
  await new Promise((r) => { server = app.listen(0, r); });
  base = `http://127.0.0.1:${server.address().port}`;
});
after(() => server.close());

const call = (path, token, body) => fetch(base + path, {
  method: body ? 'POST' : 'GET',
  headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}) },
  body: body ? JSON.stringify(body) : undefined,
});

test('health is public, api requires token', async () => {
  assert.equal((await call('/health')).status, 200);
  assert.equal((await call('/api/me')).status, 401);
  assert.equal((await call('/api/me', 'nope')).status, 401);
});

test('sync upserts profile from token identity, ignores body uid', async () => {
  const r = await call('/api/users/sync', 'user-token',
    { uid: 'HACKED', name: 'Asha K', appVersion: '1.8.1', deviceModel: 'Pixel' });
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.equal(j.user.uid, 'u1');
  assert.equal(j.user.email, 'a@example.com');
  const me = await (await call('/api/me', 'user-token')).json();
  assert.equal(me.user.name, 'Asha K');
});

test('events validated and counted', async () => {
  assert.equal((await call('/api/events', 'user-token', { events: [{ type: 'drop-table' }] })).status, 400);
  assert.equal((await call('/api/events', 'user-token', { events: [] })).status, 400);
  const r = await call('/api/events', 'user-token', {
    events: [
      { type: 'play', songId: 42, title: 'Song', artist: 'Artist' },
      { type: 'like', songId: 42, title: 'Song', artist: 'Artist' },
    ],
  });
  assert.equal(r.status, 200);
  const me = await (await call('/api/me', 'user-token')).json();
  assert.equal(me.user.playCount, 1);
  assert.equal(me.user.likeCount, 1);
});

test('admin stats owner + verified only', async () => {
  assert.equal((await call('/api/admin/stats', 'user-token')).status, 403);
  assert.equal((await call('/api/admin/stats', 'unverified-owner')).status, 403);
  const r = await call('/api/admin/stats', 'owner-token');
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.equal(j.registered, 1);
  assert.equal(j.active24h, 1);
  assert.equal(j.totalPlays, 1);
});
