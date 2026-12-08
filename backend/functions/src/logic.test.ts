import { test } from "node:test";
import assert from "node:assert/strict";
import { describeFridge, isIsoDate, newInviteCode, normalizeInviteCode, INVITE_ALPHABET } from "./logic";

test("invite codes use the safe alphabet and round-trip through normalisation", () => {
  for (let i = 0; i < 200; i++) {
    const code = newInviteCode();
    assert.equal(code.length, 6);
    for (const c of code) assert.ok(INVITE_ALPHABET.includes(c));
    assert.equal(normalizeInviteCode(code.toLowerCase().slice(0, 3) + "-" + code.slice(3)), code);
  }
});

test("bad invite input is rejected", () => {
  assert.equal(normalizeInviteCode("ABC"), null);
  assert.equal(normalizeInviteCode("ABCDE0"), null); // 0 is not in the alphabet
  assert.equal(normalizeInviteCode(42), null);
});

test("fridge description lists soonest first with days left", () => {
  const text = describeFridge(
    [
      { name: "Yogurt", expiry: "2026-12-12", quantity: 2, unit: "pcs", storage: "FRIDGE" },
      { name: "Milk", expiry: "2026-12-07", quantity: 1, unit: "L", storage: "FRIDGE", opened: "2026-12-05" },
      { name: "Bread", expiry: "2026-12-08", quantity: 1, unit: "packs", storage: "PANTRY" },
    ],
    [{ name: "Eggs" }, { name: "Done", bought: true }],
    "2026-12-08",
  );
  const milk = text.indexOf("Milk"), bread = text.indexOf("Bread"), yog = text.indexOf("Yogurt");
  assert.ok(milk < bread && bread < yog);
  assert.match(text, /Milk .*expired 1d ago, opened/);
  assert.match(text, /Bread .*expires today/);
  assert.match(text, /Yogurt .*4d left/);
  assert.match(text, /Shopping list \(1\):\n- Eggs/);
});

test("iso date check", () => {
  assert.ok(isIsoDate("2026-12-08"));
  assert.ok(!isIsoDate("08/12/2026"));
  assert.ok(!isIsoDate(undefined));
});
