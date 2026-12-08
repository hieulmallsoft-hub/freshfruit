// Security rules tests. Run with: npm test  (starts the Firestore + Storage emulators, no real project needed)
import { after, before, beforeEach, test } from "node:test";
import { readFileSync } from "node:fs";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc, deleteDoc, updateDoc } from "firebase/firestore";
import { ref, uploadBytes, getBytes } from "firebase/storage";

let env;
const HID = "home1";
const food = (id, extra = {}) => ({ id, name: "Milk", category: "DAIRY", quantity: 1, unit: "L", ...extra });

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-fridgefirst",
    firestore: { rules: readFileSync("../firestore.rules", "utf8"), host: "127.0.0.1", port: 8080 },
    storage: { rules: readFileSync("../storage.rules", "utf8"), host: "127.0.0.1", port: 9199 },
  });
});
after(async () => { await env?.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, `households/${HID}`), { members: ["alice", "bob"], memberNames: { alice: "Alice", bob: "Bob" } });
    await setDoc(doc(db, `households/${HID}/foods/f1`), food("f1"));
    await setDoc(doc(db, `users/alice`), { householdId: HID });
    await setDoc(doc(db, `invites/ABC234`), { householdId: HID });
  });
});

const as = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext());

test("members read and write their household's food", async () => {
  const db = as("bob").firestore();
  await assertSucceeds(getDoc(doc(db, `households/${HID}/foods/f1`)));
  await assertSucceeds(setDoc(doc(db, `households/${HID}/foods/f2`), food("f2")));
  await assertSucceeds(deleteDoc(doc(db, `households/${HID}/foods/f1`)));
  await assertSucceeds(setDoc(doc(db, `households/${HID}/shopping/s1`), { id: "s1", name: "Eggs" }));
  await assertSucceeds(setDoc(doc(db, `households/${HID}/logs/l1`), { id: "l1", type: "USED", name: "Milk" }));
});

test("strangers and signed-out users can't see or change anything", async () => {
  for (const ctx of [as("mallory"), as(null)]) {
    const db = ctx.firestore();
    await assertFails(getDoc(doc(db, `households/${HID}`)));
    await assertFails(getDoc(doc(db, `households/${HID}/foods/f1`)));
    await assertFails(setDoc(doc(db, `households/${HID}/foods/x`), food("x")));
    await assertFails(deleteDoc(doc(db, `households/${HID}/foods/f1`)));
  }
});

test("nobody can add themselves to a household from the app", async () => {
  const db = as("mallory").firestore();
  await assertFails(updateDoc(doc(db, `households/${HID}`), { members: ["alice", "bob", "mallory"] }));
  await assertFails(setDoc(doc(db, `households/evil`), { members: ["mallory"] }));
  // Even a member can't edit the member list directly (only Cloud Functions can).
  await assertFails(updateDoc(doc(as("alice").firestore(), `households/${HID}`), { members: ["alice"] }));
});

test("user pointer docs and invites are private", async () => {
  await assertSucceeds(getDoc(doc(as("alice").firestore(), "users/alice")));
  await assertFails(getDoc(doc(as("bob").firestore(), "users/alice")));
  await assertFails(setDoc(doc(as("alice").firestore(), "users/alice"), { householdId: "other" }));
  await assertFails(getDoc(doc(as("alice").firestore(), "invites/ABC234")));
  await assertFails(getDoc(doc(as("alice").firestore(), "usage/alice_2026-12-08")));
});

test("items must be well-formed", async () => {
  const db = as("alice").firestore();
  await assertFails(setDoc(doc(db, `households/${HID}/foods/f9`), food("other-id")));
  await assertFails(setDoc(doc(db, `households/${HID}/foods/f9`), food("f9", { name: "" })));
  await assertFails(setDoc(doc(db, `households/${HID}/foods/f9`), food("f9", { name: "x".repeat(121) })));
  // History can be added to but not rewritten.
  await assertSucceeds(setDoc(doc(db, `households/${HID}/logs/l2`), { id: "l2", type: "USED" }));
  await assertFails(updateDoc(doc(db, `households/${HID}/logs/l2`), { type: "ADDED" }));
});

test("photos are only for household members, images only, under 5 MB", async () => {
  const jpg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0]);
  const path = `households/${HID}/photos/p1.jpg`;
  await assertSucceeds(uploadBytes(ref(as("alice").storage(), path), jpg, { contentType: "image/jpeg" }));
  await assertSucceeds(getBytes(ref(as("bob").storage(), path)));
  await assertFails(getBytes(ref(as("mallory").storage(), path)));
  await assertFails(uploadBytes(ref(as("mallory").storage(), `households/${HID}/photos/p2.jpg`), jpg, { contentType: "image/jpeg" }));
  await assertFails(uploadBytes(ref(as("alice").storage(), `households/${HID}/photos/p3.txt`), jpg, { contentType: "text/plain" }));
  await assertFails(uploadBytes(ref(as("alice").storage(), `households/${HID}/photos/big.jpg`), new Uint8Array(5 * 1024 * 1024 + 1), { contentType: "image/jpeg" }));
});
