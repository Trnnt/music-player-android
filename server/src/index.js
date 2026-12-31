'use strict';
const { MongoClient } = require('mongodb');
const admin = require('firebase-admin');
const { createApp } = require('./app');

async function main() {
  const uri = process.env.MONGODB_URI;
  if (!uri) throw new Error('MONGODB_URI env var is required (see server/.env.example)');
  const dbName = process.env.MONGODB_DB || 'muzik';
  const ownerEmail = process.env.OWNER_EMAIL || '';

  // Firebase Admin: verify ID tokens issued by Firebase Auth.
  if (process.env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    admin.initializeApp({
      credential: admin.credential.cert(JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON)),
    });
  } else if (process.env.FIREBASE_PROJECT_ID) {
    admin.initializeApp({ projectId: process.env.FIREBASE_PROJECT_ID });
  } else {
    throw new Error('Set FIREBASE_SERVICE_ACCOUNT_JSON or FIREBASE_PROJECT_ID');
  }
  const verifyToken = (token) => admin.auth().verifyIdToken(token);

  const client = new MongoClient(uri, { maxPoolSize: 10 });
  await client.connect();
  const mongo = client.db(dbName);
  const db = { users: mongo.collection('users'), events: mongo.collection('events') };
  await Promise.all([
    db.users.createIndex({ uid: 1 }, { unique: true }),
    db.users.createIndex({ lastActiveAt: -1 }),
    db.events.createIndex({ uid: 1, at: -1 }),
    db.events.createIndex({ type: 1, at: -1 }),
  ]);

  const app = createApp({ db, verifyToken, ownerEmail });
  const port = Number(process.env.PORT || 8080);
  app.listen(port, () => console.log(`muzik-api listening on ${port}`));
}

main().catch((e) => { console.error(e.message); process.exit(1); });
