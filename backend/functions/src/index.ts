import Anthropic from "@anthropic-ai/sdk";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { DocumentReference, FieldValue, getFirestore, Timestamp } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { setGlobalOptions } from "firebase-functions/v2";
import { CallableRequest, HttpsError, onCall } from "firebase-functions/v2/https";
import { defineSecret, defineString } from "firebase-functions/params";
import * as logger from "firebase-functions/logger";
import {
  AI_DAILY_LIMIT, ASSISTANT_SYSTEM, FoodDoc, INVITE_TTL_MS, MAX_MEMBERS, ShoppingDoc,
  describeFridge, isIsoDate, newInviteCode, normalizeInviteCode,
} from "./logic";

initializeApp();
const db = getFirestore();
setGlobalOptions({ region: "us-central1", maxInstances: 20 });

/** Set with: firebase functions:secrets:set ANTHROPIC_API_KEY */
const anthropicKey = defineSecret("ANTHROPIC_API_KEY");
/** Model for the in-app assistant; override in functions/.env (ASSISTANT_MODEL=...) without a code change. */
const assistantModel = defineString("ASSISTANT_MODEL", { default: "claude-opus-5-5" });

// ------------------------------------------------------------------ helpers

function uidOf(req: CallableRequest): string {
  const uid = req.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in first.");
  return uid;
}

function nameOf(req: CallableRequest): string {
  const t = req.auth?.token;
  const n = (t?.name as string | undefined) || (t?.email as string | undefined)?.split("@")[0] || "Member";
  return n.slice(0, 40);
}

const userRef = (uid: string) => db.doc(`users/${uid}`);
const householdRef = (hid: string) => db.doc(`households/${hid}`);

async function currentHousehold(uid: string): Promise<string> {
  const hid = (await userRef(uid).get()).get("householdId") as string | undefined;
  if (!hid) throw new HttpsError("failed-precondition", "No household yet. Call ensureHousehold first.");
  const h = await householdRef(hid).get();
  if (!h.exists || !(h.get("members") as string[]).includes(uid)) {
    throw new HttpsError("failed-precondition", "Not a member of this household.");
  }
  return hid;
}

/** Deletes a household that nobody belongs to any more: all its documents and photos. */
async function deleteIfEmpty(hid: string): Promise<void> {
  const ref = householdRef(hid);
  const snap = await ref.get();
  if (!snap.exists || (snap.get("members") as string[]).length > 0) return;
  await db.recursiveDelete(ref);
  await getStorage().bucket().deleteFiles({ prefix: `households/${hid}/` }).catch((e) => logger.warn("photo cleanup", e));
}

/** Copies foods and the shopping list (with photos) from one household into another. History stays behind. */
async function copyItems(fromHid: string, toHid: string): Promise<number> {
  const bucket = getStorage().bucket();
  let copied = 0;
  for (const col of ["foods", "shopping"]) {
    const docs = (await householdRef(fromHid).collection(col).get()).docs;
    for (let i = 0; i < docs.length; i += 400) {
      const batch = db.batch();
      for (const d of docs.slice(i, i + 400)) {
        const data = d.data();
        const ref = data.photoRef as string | undefined;
        if (ref && ref.startsWith(`households/${fromHid}/`)) {
          const target = ref.replace(`households/${fromHid}/`, `households/${toHid}/`);
          try {
            await bucket.file(ref).copy(bucket.file(target));
            data.photoRef = target;
          } catch (e) {
            logger.warn("photo copy failed", ref, e);
            delete data.photoRef;
          }
        }
        batch.set(householdRef(toHid).collection(col).doc(d.id), data);
        copied++;
      }
      await batch.commit();
    }
  }
  return copied;
}

async function newHouseholdFor(uid: string, name: string, tx: FirebaseFirestore.Transaction): Promise<DocumentReference> {
  const ref = db.collection("households").doc();
  tx.set(ref, { members: [uid], memberNames: { [uid]: name }, createdBy: uid, createdAt: FieldValue.serverTimestamp() });
  tx.set(userRef(uid), { householdId: ref.id, displayName: name }, { merge: true });
  return ref;
}

// ------------------------------------------------------------------ household

/**
 * Called after every sign-in. Returns the user's household, creating a personal one the first time.
 * Done on the server (in a transaction) so two phones signing in at once can't create two households.
 */
export const ensureHousehold = onCall(async (req) => {
  const uid = uidOf(req);
  const name = nameOf(req);
  const hid = await db.runTransaction(async (tx) => {
    const user = await tx.get(userRef(uid));
    const existing = user.get("householdId") as string | undefined;
    if (existing) {
      const h = await tx.get(householdRef(existing));
      if (h.exists && (h.get("members") as string[]).includes(uid)) {
        tx.update(h.ref, { [`memberNames.${uid}`]: name });
        return existing;
      }
    }
    return (await newHouseholdFor(uid, name, tx)).id;
  });
  return { householdId: hid };
});

/** A 6-character code, valid for 48 hours, that lets family members join this household. */
export const createInvite = onCall(async (req) => {
  const uid = uidOf(req);
  const hid = await currentHousehold(uid);
  for (let attempt = 0; attempt < 5; attempt++) {
    const code = newInviteCode();
    const ref = db.doc(`invites/${code}`);
    const expiresAt = Timestamp.fromMillis(Date.now() + INVITE_TTL_MS);
    const created = await ref.create({ householdId: hid, createdBy: uid, expiresAt }).then(() => true, () => false);
    if (created) return { code, expiresAt: expiresAt.toMillis() };
  }
  throw new HttpsError("internal", "Could not create an invite code. Try again.");
});

/**
 * Joins the household behind an invite code. With bringItems, the user's current food and shopping list
 * are copied in; their old household is deleted if nobody is left in it.
 */
export const joinHousehold = onCall(async (req) => {
  const uid = uidOf(req);
  const name = nameOf(req);
  const code = normalizeInviteCode(req.data?.code);
  if (!code) throw new HttpsError("invalid-argument", "That code doesn't look right.");
  const bringItems = req.data?.bringItems === true;

  const invite = await db.doc(`invites/${code}`).get();
  if (!invite.exists || (invite.get("expiresAt") as Timestamp).toMillis() < Date.now()) {
    throw new HttpsError("not-found", "This code is wrong or has expired.");
  }
  const target = invite.get("householdId") as string;

  const oldHid = await db.runTransaction(async (tx) => {
    const user = await tx.get(userRef(uid));
    const old = user.get("householdId") as string | undefined;
    const h = await tx.get(householdRef(target));
    if (!h.exists) throw new HttpsError("not-found", "This household no longer exists.");
    const members = h.get("members") as string[];
    if (members.includes(uid)) return null;
    if (members.length >= MAX_MEMBERS) throw new HttpsError("resource-exhausted", "This household is full.");
    if (old && old !== target) {
      tx.update(householdRef(old), { members: FieldValue.arrayRemove(uid), [`memberNames.${uid}`]: FieldValue.delete() });
    }
    tx.update(h.ref, { members: FieldValue.arrayUnion(uid), [`memberNames.${uid}`]: name });
    tx.set(userRef(uid), { householdId: target, displayName: name }, { merge: true });
    return old ?? null;
  });

  let copied = 0;
  if (oldHid && oldHid !== target) {
    if (bringItems) copied = await copyItems(oldHid, target);
    await deleteIfEmpty(oldHid);
  }
  return { householdId: target, copied };
});

/** Leaves a shared household and starts a fresh, empty one of your own. */
export const leaveHousehold = onCall(async (req) => {
  const uid = uidOf(req);
  const name = nameOf(req);
  const oldHid = await currentHousehold(uid);
  const members = (await householdRef(oldHid).get()).get("members") as string[];
  if (members.length <= 1) return { householdId: oldHid };

  const hid = await db.runTransaction(async (tx) => {
    tx.update(householdRef(oldHid), { members: FieldValue.arrayRemove(uid), [`memberNames.${uid}`]: FieldValue.delete() });
    return (await newHouseholdFor(uid, name, tx)).id;
  });
  return { householdId: hid };
});

/**
 * Deletes the account (required by Google Play for apps with sign-in): removes the user from their household,
 * deletes the household if they were the last member, then deletes their profile and login.
 */
export const deleteAccount = onCall(async (req) => {
  const uid = uidOf(req);
  const hid = (await userRef(uid).get()).get("householdId") as string | undefined;
  if (hid) {
    await householdRef(hid)
      .update({ members: FieldValue.arrayRemove(uid), [`memberNames.${uid}`]: FieldValue.delete() })
      .catch(() => undefined);
    await deleteIfEmpty(hid);
  }
  await userRef(uid).delete();
  const usage = await db.collection("usage").where("uid", "==", uid).get();
  await Promise.all(usage.docs.map((d) => d.ref.delete()));
  await getAuth().deleteUser(uid);
  return { ok: true };
});

// ------------------------------------------------------------------ assistant

interface Turn { fromUser: boolean; text: string }

/**
 * The fridge assistant. The phone sends the question (plus a few previous turns); the server reads the
 * household's food itself, so the model always sees current data and the API key never leaves the server.
 */
export const assistant = onCall({ secrets: [anthropicKey], timeoutSeconds: 60 }, async (req) => {
  const uid = uidOf(req);
  const question = typeof req.data?.question === "string" ? req.data.question.trim().slice(0, 500) : "";
  if (!question) throw new HttpsError("invalid-argument", "Ask something.");
  const lang = req.data?.lang === "vi" ? "Vietnamese" : "English";
  const today = isIsoDate(req.data?.today) ? req.data.today : new Date().toISOString().slice(0, 10);
  const history: Turn[] = Array.isArray(req.data?.history) ? req.data.history.slice(-6) : [];

  // Daily limit per user, so one account can't run up the bill.
  const usageRef = db.doc(`usage/${uid}_${today}`);
  await db.runTransaction(async (tx) => {
    const n = ((await tx.get(usageRef)).get("count") as number | undefined) ?? 0;
    if (n >= AI_DAILY_LIMIT) throw new HttpsError("resource-exhausted", "Daily limit reached. Try again tomorrow.");
    tx.set(usageRef, { uid, count: n + 1, day: today }, { merge: true });
  });

  const hid = await currentHousehold(uid);
  const [foods, shopping] = await Promise.all([
    householdRef(hid).collection("foods").limit(300).get(),
    householdRef(hid).collection("shopping").limit(100).get(),
  ]);
  const fridge = describeFridge(
    foods.docs.map((d) => d.data() as FoodDoc),
    shopping.docs.map((d) => d.data() as ShoppingDoc),
    today,
  );

  const messages: Anthropic.Beta.BetaMessageParam[] = [];
  for (const t of history) {
    if (typeof t?.text !== "string" || !t.text.trim()) continue;
    const role = t.fromUser ? "user" : "assistant";
    // The API needs alternating roles starting with the user.
    if (messages.length === 0 && role !== "user") continue;
    if (messages.length && messages[messages.length - 1].role === role) continue;
    messages.push({ role, content: t.text.slice(0, 1500) });
  }
  if (messages.length && messages[messages.length - 1].role === "user") messages.pop();
  messages.push({ role: "user", content: question });

  const client = new Anthropic({ apiKey: anthropicKey.value() });
  try {
    const response = await client.beta.messages.create({
      model: assistantModel.value(),
      max_tokens: 2000,
      // Chat replies don't need deep reasoning; low effort keeps them fast and cheap.
      output_config: { effort: "low" },
      // If a safety classifier declines, the API retries on a fallback model in the same call.
      betas: ["server-side-fallback-2026-07-01"],
      fallbacks: "default",
      system: `${ASSISTANT_SYSTEM}\n\nReply language: ${lang}\n\n${fridge}`,
      messages,
    });
    if (response.stop_reason === "refusal") {
      return { answer: lang === "Vietnamese" ? "Xin lỗi, mình không trả lời được câu này." : "Sorry, I can't help with that one." };
    }
    const answer = response.content
      .map((b) => (b.type === "text" ? b.text : ""))
      .join("")
      .trim();
    return { answer };
  } catch (e) {
    if (e instanceof Anthropic.RateLimitError) throw new HttpsError("resource-exhausted", "The assistant is busy. Try again in a minute.");
    if (e instanceof Anthropic.APIError) {
      logger.error("Claude API error", e.status, e.message);
      throw new HttpsError("unavailable", "The assistant is unavailable right now.");
    }
    throw e;
  }
});
