# MuZik MongoDB Backend — Setup (user, one time, ~15 minutes)

## Why a backend server?
The Android app must NEVER connect to MongoDB directly: anything inside an
APK can be extracted, so a database password in the app = anyone can read or
delete every user's data. Instead:

```
MuZik app ──Firebase ID token──▶ server/ (Node + Express) ──MONGODB_URI──▶ MongoDB Atlas
              server verifies token with Firebase Admin,
              uid/email come only from the verified token
```

Code is ready in v1.8.1 (`server/` + `MuzikApiClient`). Until the steps below
are done, MongoDB sync is honestly disabled in the app (no fake success) and
Firestore owner stats keep working.

## 1. MongoDB Atlas (free)
1. mongodb.com/atlas → sign up → **Create cluster → M0 Free** → region
   Mumbai (ap-south-1) if offered.
2. **Database Access → Add new database user**: username `muzik-api`,
   generate a strong password, role **Read and write to any database**
   (or scoped to `muzik`). Save the password in your password manager.
3. **Network Access → Add IP address → Allow access from anywhere**
   (0.0.0.0/0 — required because free hosts use changing IPs; the strong
   password + TLS still protect it).
4. **Database → Connect → Drivers → Node.js** → copy the connection string.
   It looks like `mongodb+srv://muzik-api:<password>@cluster0.xxxx.mongodb.net/...`
   Replace `<password>`. This is your `MONGODB_URI`. **Never commit it,
   never WhatsApp it.**

## 2. Firebase service account (for token verification)
1. console.firebase.google.com → your MuZik project → Project settings →
   **Service accounts → Generate new private key** → downloads a JSON file.
   Keep it private like a password.
2. (Alternative: skip the file and set only `FIREBASE_PROJECT_ID` on the
   server — token signatures are still verified against Google's keys.)

## 3. Deploy the server (free)
**Render:** render.com → New → **Web Service** → connect GitHub repo
`Trnnt/music-player-android` → Root Directory `server` → Build
`npm install` → Start `npm start` → Instance type **Free**.
**Railway:** railway.app → New Project → Deploy from GitHub repo → set
Root Directory `server`, start command `npm start`.

Environment variables on the host (dashboard → Environment):
| Name | Value |
|---|---|
| `MONGODB_URI` | Atlas connection string from step 1 |
| `MONGODB_DB` | `muzik` |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | whole JSON file content, one line (or `FIREBASE_PROJECT_ID`) |
| `OWNER_EMAIL` | `satroug36@gmail.com` |

Deploy, then open `https://<your-service>.onrender.com/health` →
must show `{"ok":true,"service":"muzik-api"}`.
Note: Render free tier sleeps when idle; first request after sleep takes
~30-60s. The app tolerates this (events batch, stats fall back to Firestore).

## 4. Point the app at it
GitHub repo → Settings → Secrets and variables → Actions → New secret:
`MUZIK_API_BASE_URL` = `https://<your-service>.onrender.com` (no trailing /).
Also make sure your pasted workflow passes it to the build step:
`env: { MUZIK_API_BASE_URL: "${{ secrets.MUZIK_API_BASE_URL }}" }`
(already in `docs/WORKFLOW-build-apk.yml`).
Next build embeds it; login then syncs profile + play/like events to
MongoDB, and owner stats read from MongoDB (with total plays).

## What is stored (MongoDB `muzik` db)
- `users`: uid, email, name, createdAt, lastActiveAt, appVersion,
  deviceModel, playCount, likeCount. (No passwords — Firebase Auth only.)
- `events`: uid, type (play/like/unlike), songId, title, artist, at.

## Security model
- Every `/api/*` route requires a valid Firebase ID token; identity comes
  from the token, never the request body (a hacked app cannot impersonate).
- `/api/admin/stats` requires the verified owner email.
- Helmet headers, rate limit 120 req/min/IP, 64kb body cap, validated events.
- Secrets live only in host env vars + GitHub Secrets. `.env` is gitignored.
