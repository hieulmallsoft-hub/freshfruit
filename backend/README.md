# FridgeFirst backend (Firebase)

What it adds to the app: Google sign-in, cloud sync across phones, a shared family fridge
(invite codes), food photos in Cloud Storage, and the Claude-powered fridge assistant.
Without `app/google-services.json` the Android app builds and runs fully offline, as before.

## Layout

| Path | What |
|---|---|
| `firestore.rules`, `storage.rules` | Security: only members of a household can see or change it |
| `functions/src/index.ts` | Callable functions: `ensureHousehold`, `createInvite`, `joinHousehold`, `leaveHousehold`, `deleteAccount`, `assistant` |
| `functions/src/logic.ts` | Pure helpers (invite codes, fridge summary for the model), unit tested |
| `rules-test/` | Emulator tests: security rules and the full family flow |

Data: `households/{hid}` (members, written only by functions) with `foods`, `shopping`, `logs`
subcollections; `users/{uid}` points at the household; `invites/{code}` and `usage/{uid}_{day}` are server-only.

## One-time setup

1. Create a project at https://console.firebase.google.com and upgrade it to the **Blaze** plan
   (Cloud Functions and secrets need it; the free quota still applies).
2. Add an **Android app** with package `com.fridgefirst.app`, add your SHA-1
   (`./gradlew signingReport`), download `google-services.json` into `app/`.
3. Enable **Authentication → Google**, create a **Firestore** database and **Storage** bucket.
4. Install the CLI and deploy:
   ```bash
   npm install -g firebase-tools
   firebase login
   cd backend
   firebase use --add            # pick your project
   firebase functions:secrets:set ANTHROPIC_API_KEY   # key from https://platform.claude.com
   (cd functions && npm install)
   firebase deploy --only firestore:rules,storage,functions
   ```
5. Rebuild the app. The Profile screen now shows "Sync & share with family".

The assistant model is set in `functions/.env` (`ASSISTANT_MODEL`). Each user gets 30 assistant
questions a day (`AI_DAILY_LIMIT` in `logic.ts`).

## Tests

```bash
cd functions && npm test                      # unit tests
cd rules-test && npm install && npm test      # security rules on the emulator
cd rules-test && npm run test:flow            # sign-in → invite → join → leave → delete account
```
The emulators need Java 21+ (Android Studio's `jbr` works). `functions/.secret.local` holds a placeholder key for the emulator.
