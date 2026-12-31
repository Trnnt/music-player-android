# MuZik Accounts — Firebase Setup (user, one time, ~10 minutes)

Code is ready in v1.8. Live login needs YOUR Firebase console steps —
until then the app honestly shows "Accounts not set up yet" and guest mode
works fully. No fake login.

## Steps
1. console.firebase.google.com → your existing MuZik project (or create one).
2. **Authentication → Sign-in method → Email/Password → Enable → Save.**
3. **Firestore Database → Create database → Production mode** → region
   asia-south1 (Mumbai) → Enable.
4. **Firestore → Rules** → delete existing → paste all of
   `docs/firestore.rules` → **Publish**.
5. **Project settings → Your apps → Android**: register package
   `com.nishantkumar.muzik` (new in v1.8). Add SHA-1/SHA-256 of the upload
   keystore (fingerprint in your signing secrets file / `keytool -list`).
   Download `google-services.json` — OR keep the current programmatic config:
   put the project's API key, project ID, app ID, database URL into GitHub
   Secrets `FIREBASE_API_KEY`, `FIREBASE_PROJECT_ID`,
   `FIREBASE_APPLICATION_ID`, `FIREBASE_DATABASE_URL` (CI already injects).
6. Register yourself in the app with **satroug36@gmail.com**, verify the
   email Firebase sends (owner stats require verified email per rules),
   then Profile → MuZik Account shows Registered / Active 24h / Active 7d.

## What gets stored per user (Firestore `users/{uid}`)
uid, name, email, createdAt, lastActiveAt, appVersion, deviceModel.
Likes/playback state sync per-user via Realtime Database `users/{uid}`.
Owner sees counts in-app; full list in Firebase Console → Firestore → users,
and Authentication → Users shows every registered account.

## Security notes
- Passwords are handled only by Firebase Auth; app never stores them
  (old mock local-password code removed in v1.8).
- Rules: users touch only their own doc; owner read-all for counts.
- Delete account button removes Firestore doc + Auth user.
