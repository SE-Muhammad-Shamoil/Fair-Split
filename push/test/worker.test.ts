import { test } from "node:test";
import assert from "node:assert/strict";
import { decode, signJwt, verifyIdToken, type Jwk } from "../src/google.ts";
import { activityPushes, clean, guestName, dutyPushes, excusePushes, expensePushes, money, parseRequest, paymentPushes, type Ctx } from "../src/logic.ts";

const NOW = 1_800_000_000_000;
const ctx = (caller: string, over: Partial<Ctx> = {}): Ctx => ({
  caller, members: ["a", "b", "c"], currency: "PKR", now: NOW,
  name: (u) => ({ a: "Ali", b: "Bilal", c: "Sara" } as Record<string, string>)[u] ?? "Someone",
  ledgerTitle: () => "Flat", ...over,
});

test("parseRequest accepts only known events and strict paths", () => {
  assert.deepEqual(parseRequest({ event: "expense", path: "flats/F1/groups/g1/expenses/e1" }),
    { event: "expense", path: "flats/F1/groups/g1/expenses/e1", flatId: "F1", to: [] });
  assert.equal(typeof parseRequest({ event: "expense", path: "flats/F1/groups/g1/expenses/e1/../x" }), "string");
  assert.equal(typeof parseRequest({ event: "expense", path: "users/a/personal/x" }), "string");
  assert.equal(typeof parseRequest({ event: "expense", path: "flats/F1/excuses/e1" }), "string");
  assert.equal(typeof parseRequest({ event: "hack", path: "flats/F1/excuses/e1" }), "string");
  assert.equal(typeof parseRequest({ event: "duty", path: "flats/F1/dutyLogs/l", to: ["a", "b", "c", "d", "e"] }), "string");
  assert.equal(typeof parseRequest({ event: "duty", path: "flats/F1/dutyLogs/l", to: ["a/b"] }), "string");
  assert.deepEqual((parseRequest({ event: "duty", path: "flats/F1/dutyLogs/l", to: ["a", "a"] }) as { to: string[] }).to, ["a"]);
  assert.equal(typeof parseRequest(null), "string");
  assert.equal((parseRequest({ event: "activity", path: "flats/F1/activity/x" }) as { flatId: string }).flatId, "F1");
});

test("money and clean", () => {
  assert.equal(money(125000, "PKR"), "Rs 1,250");
  assert.equal(money(1250, "USD"), "$ 12.50");
  assert.equal(money(5, "XXX"), "Rs 0.05");
  assert.equal(clean("Hi‮evil\u0000  there"), "Hievil there");
  assert.equal(clean("x".repeat(100), 10).length, 10);
  assert.equal(clean(42), "");
});

const expense = { createdBy: "a", createdAt: NOW - 1000, title: "Groceries", amount: 90000, payers: { a: 90000 }, shares: { a: 30000, b: 30000, c: 30000 } };

test("expense tells each other person their share", () => {
  const p = expensePushes(expense, "p", ctx("a"));
  assert.ok(Array.isArray(p));
  assert.deepEqual(p.map((x) => x.uid).sort(), ["b", "c"]);
  assert.equal(p[0].body, "Ali added Groceries · you owe Rs 300");
});

test("expense refuses someone else's, old, or duty-cover items, and outsiders get nothing", () => {
  assert.equal(expensePushes(expense, "p", ctx("b")), "not yours");
  assert.equal(expensePushes({ ...expense, createdAt: NOW - 3_600_000 }, "p", ctx("a")), "not new");
  assert.equal(expensePushes({ ...expense, kind: "DUTY_COVER" }, "p", ctx("a")), "duty cover");
  const p = expensePushes({ ...expense, shares: { a: 1, z: 1 } }, "p", ctx("a"));
  assert.deepEqual(p, []);
});

test("edits by anyone notify the others, stamped with the editor", () => {
  const edited = { ...expense, createdAt: NOW - 86_400_000, updatedBy: "b", updatedAt: NOW - 1000 };
  const p = expensePushes(edited, "p", ctx("b"));
  assert.ok(Array.isArray(p));
  assert.deepEqual(p.map((x) => x.uid).sort(), ["a", "c"]);
  assert.ok(p[0].body.startsWith("Bilal edited Groceries"));
  assert.equal(expensePushes(edited, "p", ctx("a")), "not yours");
  assert.equal(expensePushes({ ...edited, updatedAt: NOW - 3_600_000 }, "p", ctx("b")), "not new");
});

test("payments recorded by anyone tell payer and receiver, not the recorder", () => {
  const s = { from: "b", to: "a", amount: 50000, status: "CONFIRMED", createdAt: NOW, createdBy: "c" };
  const p = paymentPushes(s, "p", ctx("c"));
  assert.ok(Array.isArray(p));
  assert.deepEqual(p.map((x) => x.uid).sort(), ["a", "b"]);
  assert.equal(p.find((x) => x.uid === "a")!.body, "Bilal paid you Rs 500 (recorded by Sara)");
  const own = paymentPushes({ ...s, createdBy: "b" }, "p", ctx("b"));
  assert.ok(Array.isArray(own) && own.length === 1 && own[0].body === "Bilal paid you Rs 500");
  assert.equal(paymentPushes(s, "p", ctx("a")), "not yours");
  assert.equal(paymentPushes({ ...s, createdAt: 0 }, "p", ctx("c")), "not new");
});

test("an edited payment notifies both people, stamped with the editor", () => {
  const s = { from: "b", to: "a", amount: 70000, status: "CONFIRMED", createdAt: 0, createdBy: "b", updatedBy: "c", updatedAt: NOW };
  const p = paymentPushes(s, "p", ctx("c"));
  assert.ok(Array.isArray(p));
  assert.equal(p.find((x) => x.uid === "a")!.body, "Bilal paid you Rs 700 (edited by Sara)");
  assert.equal(paymentPushes(s, "p", ctx("b")), "not yours");
  assert.equal(paymentPushes({ ...s, updatedAt: 0 }, "p", ctx("c")), "not new");
});

test("removals go through the activity line, to the people it names", () => {
  const a = { uid: "a", at: NOW, text: "deleted Groceries (Rs 900)", people: ["a", "b", "zz"] };
  const p = activityPushes(a, "Flat 4", "p", ctx("a"));
  assert.ok(Array.isArray(p));
  assert.deepEqual(p.map((x) => x.uid), ["b"]);
  assert.equal(p[0].body, "Ali deleted Groceries (Rs 900)");
  const all = activityPushes({ ...a, people: [] }, "Flat 4", "p", ctx("a"));
  assert.ok(Array.isArray(all) && all.length === 2);
  assert.equal(activityPushes(a, "Flat 4", "p", ctx("b")), "not yours");
  assert.equal(activityPushes({ ...a, text: "" }, "Flat 4", "p", ctx("a")), "empty");
});

test("excuse and duty", () => {
  const x = excusePushes({ uid: "c", createdAt: NOW, reason: "Going home" }, "p", ctx("c"));
  assert.ok(Array.isArray(x));
  assert.deepEqual(x.map((p) => p.uid).sort(), ["a", "b"]);
  const d = dutyPushes({ by: "a", at: NOW }, "Water", ["b", "zz", "a"], "flats/F/dutyLogs/l", ctx("a"));
  assert.ok(Array.isArray(d));
  assert.deepEqual(d.map((p) => p.uid), ["b"]);
  assert.equal(d[0].title, "Your turn: Water");
  assert.equal(dutyPushes({ by: "b", at: NOW }, "Water", ["c"], "p", ctx("a")), "not yours");
});

test("Firestore value decoding", () => {
  assert.deepEqual(decode({ mapValue: { fields: { a: { integerValue: "5" }, b: { arrayValue: { values: [{ stringValue: "x" }] } }, c: { booleanValue: false } } } }),
    { a: 5, b: ["x"], c: false });
  assert.deepEqual(decode({ arrayValue: {} }), []);
});

test("ID token verification: accepts a valid token, rejects tampering, wrong project and expiry", async () => {
  const pair = await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" }, true, ["sign", "verify"]);
  const pkcs8 = Buffer.from(await crypto.subtle.exportKey("pkcs8", pair.privateKey)).toString("base64");
  const pub = await crypto.subtle.exportKey("jwk", pair.publicKey);
  const keys = async (): Promise<Jwk[]> => [{ kid: "k1", kty: "RSA", n: pub.n!, e: pub.e! }];
  const sa = { client_email: "x", private_key: `-----BEGIN PRIVATE KEY-----\n${pkcs8}\n-----END PRIVATE KEY-----\n` };
  const t = Math.floor(NOW / 1000);
  const claims = { aud: "proj", iss: "https://securetoken.google.com/proj", sub: "uid1", iat: t - 10, auth_time: t - 10, exp: t + 3000 };
  const sign = async (c: object, kid = "k1") => {
    const tok = await signJwt(sa, c as Record<string, unknown>);
    const [, body, sig] = tok.split(".");
    const head = Buffer.from(JSON.stringify({ alg: "RS256", kid })).toString("base64url");
    // Re-sign with the kid header.
    const data = new TextEncoder().encode(`${head}.${body}`);
    const s = Buffer.from(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", pair.privateKey, data)).toString("base64url");
    void sig;
    return `${head}.${body}.${s}`;
  };
  assert.equal(await verifyIdToken(await sign(claims), "proj", keys, NOW), "uid1");
  assert.equal(await verifyIdToken(await sign(claims), "other", keys, NOW), null);
  assert.equal(await verifyIdToken(await sign({ ...claims, exp: t - 1 }), "proj", keys, NOW), null);
  assert.equal(await verifyIdToken(await sign(claims, "unknown"), "proj", keys, NOW), null);
  const good = await sign(claims);
  const [h, , s] = good.split(".");
  const forged = Buffer.from(JSON.stringify({ ...claims, sub: "victim" })).toString("base64url");
  assert.equal(await verifyIdToken(`${h}.${forged}.${s}`, "proj", keys, NOW), null);
  assert.equal(await verifyIdToken("garbage", "proj", keys, NOW), null);
});

test("virtual people are always named as virtual", () => {
  assert.equal(guestName("g_x1", { x1: "Zara" }), "Zara (virtual)");
  assert.equal(guestName("g_zz", {}), "Someone (virtual)");
  assert.equal(guestName("a1b2", { x1: "Zara" }), null);
});
