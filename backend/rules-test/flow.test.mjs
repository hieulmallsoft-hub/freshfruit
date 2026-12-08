// End-to-end test of the Cloud Functions on the emulators (auth, firestore, storage, functions).
// Run with: npm run test:flow
import { after, before, test } from "node:test";
import assert from "node:assert/strict";
import { deleteApp, getApps, initializeApp } from "firebase/app";
import { connectAuthEmulator, createUserWithEmailAndPassword, getAuth, updateProfile } from "firebase/auth";
import { connectFirestoreEmulator, doc, getDoc, getDocs, collection, setDoc, getFirestore } from "firebase/firestore";
import { connectFunctionsEmulator, getFunctions, httpsCallable } from "firebase/functions";

const PROJECT = "demo-fridgefirst";
const FS = `http://127.0.0.1:8080/v1/projects/${PROJECT}/databases/(default)/documents`;

/** One signed-in phone. */
async function phone(name) {
  const app = initializeApp({ projectId: PROJECT, apiKey: "fake-key", storageBucket: `${PROJECT}.appspot.com` }, name);
  const auth = getAuth(app);
  connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
  const db = getFirestore(app);
  connectFirestoreEmulator(db, "127.0.0.1", 8080);
  const fns = getFunctions(app, "us-central1");
  connectFunctionsEmulator(fns, "127.0.0.1", 5001);
  const cred = await createUserWithEmailAndPassword(auth, `${name}@example.com`, "secret123");
  await updateProfile(cred.user, { displayName: name });
  await cred.user.getIdToken(true);
  const call = async (fn, data = {}) => (await httpsCallable(fns, fn)(data)).data;
  return { uid: cred.user.uid, db, call };
}

/** Reads a document bypassing security rules (emulator admin access). */
async function adminGet(path) {
  const r = await fetch(`${FS}/${path}`, { headers: { Authorization: "Bearer owner" } });
  return r.status === 404 ? null : r.json();
}

let alice, bob;
before(async () => {
  alice = await phone("alice");
  bob = await phone("bob");
});
after(async () => {
  await Promise.all(getApps().map((a) => deleteApp(a)));
});

test("family flow: create, invite, join with items, leave, delete account", async () => {
  // Each person gets a personal household, and asking again returns the same one.
  const { householdId: hA } = await alice.call("ensureHousehold");
  assert.equal((await alice.call("ensureHousehold")).householdId, hA);
  const { householdId: hB } = await bob.call("ensureHousehold");
  assert.notEqual(hA, hB);

  await setDoc(doc(alice.db, `households/${hA}/foods/a1`), { id: "a1", name: "Milk" });
  await setDoc(doc(bob.db, `households/${hB}/foods/b1`), { id: "b1", name: "Eggs" });
  await setDoc(doc(bob.db, `households/${hB}/shopping/s1`), { id: "s1", name: "Bread" });

  // Alice invites; Bob joins typing the code sloppily and brings his things.
  const { code } = await alice.call("createInvite");
  assert.match(code, /^[A-Z2-9]{6}$/);
  const sloppy = code.slice(0, 3).toLowerCase() + "-" + code.slice(3);
  const joined = await bob.call("joinHousehold", { code: sloppy, bringItems: true });
  assert.equal(joined.householdId, hA);
  assert.equal(joined.copied, 2);

  const home = (await getDoc(doc(alice.db, `households/${hA}`))).data();
  assert.deepEqual(home.members.sort(), [alice.uid, bob.uid].sort());
  assert.equal(home.memberNames[bob.uid], "bob");
  const foods = (await getDocs(collection(bob.db, `households/${hA}/foods`))).docs.map((d) => d.id).sort();
  assert.deepEqual(foods, ["a1", "b1"]);
  assert.equal(await adminGet(`households/${hB}`), null, "Bob's empty old household is deleted");

  // Wrong code, already a member.
  await assert.rejects(bob.call("joinHousehold", { code: "ZZZZZZ" }), /wrong or has expired/);
  await assert.rejects(bob.call("joinHousehold", { code: "nope" }), /doesn't look right/);
  assert.equal((await alice.call("joinHousehold", { code })).householdId, hA);

  // Bob leaves: fresh household for him, Alice keeps everything.
  const { householdId: hC } = await bob.call("leaveHousehold");
  assert.notEqual(hC, hA);
  assert.deepEqual((await getDoc(doc(alice.db, `households/${hA}`))).data().members, [alice.uid]);
  assert.equal((await getDocs(collection(alice.db, `households/${hA}/foods`))).size, 2);
  await assert.rejects(getDoc(doc(bob.db, `households/${hA}/foods/a1`)), /permission/i);
  // Alone in your own household, leaving changes nothing.
  assert.equal((await alice.call("leaveHousehold")).householdId, hA);

  // Deleting the account removes the user's data when nobody else shares it.
  await setDoc(doc(bob.db, `households/${hC}/foods/c1`), { id: "c1", name: "Tofu" });
  assert.deepEqual(await bob.call("deleteAccount"), { ok: true });
  assert.equal(await adminGet(`households/${hC}`), null);
  assert.equal(await adminGet(`households/${hC}/foods/c1`), null);
  assert.equal(await adminGet(`users/${bob.uid}`), null);
});

test("assistant validates input before spending anything", async () => {
  await assert.rejects(alice.call("assistant", { question: "   " }), /Ask something/);
});
