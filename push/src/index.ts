// FairSplit push Worker.
//
// After the app saves something others should hear about, it calls POST /notify with the user's
// Firebase ID token and the path of what it saved. This Worker never trusts the message itself:
//   1. it verifies the ID token (who is asking),
//   2. reads the saved document from Firestore with a read-only service account,
//   3. checks the caller created it, it's new, and the recipients are members of that home,
//   4. writes the notification text itself and sends it with Firebase Cloud Messaging.
// So a modified app can't send arbitrary text, spam people outside its home, or replay old items.

import { accessToken, Firestore, googleKeys, sendFcm, verifyIdToken, type ServiceAccount } from "./google.ts";
import {
  activityPushes, clean, guestName, dutyPushes, excusePushes, expensePushes, ledgerOf, MAX_BODY, parseRequest, paymentPushes, strList,
  type Ctx, type Push,
} from "./logic.ts";

interface Env {
  FIREBASE_PROJECT_ID: string;
  SERVICE_ACCOUNT: string;
}

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });

// Per-caller rate limit (per Worker instance): at most 20 requests in 10 minutes.
const hits = new Map<string, number[]>();
function limited(uid: string, now: number): boolean {
  const recent = (hits.get(uid) ?? []).filter((t) => now - t < 10 * 60 * 1000);
  recent.push(now);
  hits.set(uid, recent);
  if (hits.size > 5000) hits.clear();
  return recent.length > 20;
}

// Each saved item notifies once, even if the app retries (cached for a day in this data centre).
declare const caches: { default: Cache };
const dedupeKey = (path: string, status: string) => new Request(`https://dedupe.fairsplit.invalid/${path}/${status}`);

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/" && request.method === "GET") return new Response("FairSplit push\n");
    if (url.pathname !== "/notify") return json(404, { error: "not found" });
    if (request.method !== "POST") return json(405, { error: "method" });

    const auth = request.headers.get("authorization") ?? "";
    const uid = auth.startsWith("Bearer ") ? await verifyIdToken(auth.slice(7), env.FIREBASE_PROJECT_ID, googleKeys) : null;
    if (!uid) return json(401, { error: "auth" });
    const now = Date.now();
    if (limited(uid, now)) return json(429, { error: "slow down" });

    const text = await request.text();
    if (text.length > MAX_BODY) return json(413, { error: "too big" });
    let raw: unknown;
    try { raw = JSON.parse(text); } catch { return json(400, { error: "json" }); }
    const req = parseRequest(raw);
    if (typeof req === "string") return json(400, { error: req });

    let sa: ServiceAccount;
    try { sa = JSON.parse(env.SERVICE_ACCOUNT); } catch { return json(500, { error: "config" }); }
    const db = new Firestore(env.FIREBASE_PROJECT_ID, () => accessToken(sa));

    const [flat, doc] = await Promise.all([db.get(`flats/${req.flatId}`), db.get(req.path)]);
    if (!flat || !doc) return json(404, { error: "missing" });
    const members = strList(flat.memberIds);
    if (!members.includes(uid)) return json(403, { error: "not a member" });

    // Each version of an item notifies once (an edit later on is a new version).
    const status = [doc.status, doc.updatedAt, doc.createdAt, doc.at].map((v) => String(v ?? "")).join(".");
    const cached = await caches.default.match(dedupeKey(req.path, status));
    if (cached) return json(200, { sent: 0, duplicate: true });

    // Names of everyone in the home, plus the ledger's own details.
    const memberDocs = await db.getAll(members.map((m) => `flats/${req.flatId}/members/${m}`));
    // Group guests are virtual people (not on FairSplit): their names always say so.
    let guests: Record<string, unknown> = {};
    const name = (u: string) => guestName(u, guests) ?? (clean(memberDocs.get(`flats/${req.flatId}/members/${u}`)?.name, 40) || "Someone");
    const ledger = ledgerOf(req.path);
    let ledgerTitle = (_: string) => clean(flat.name, 40) || "FairSplit";
    if (ledger?.kind === "groups") {
      const g = await db.get(ledger.base);
      if (!g) return json(404, { error: "missing" });
      if (typeof g.guests === "object" && g.guests !== null) guests = g.guests as Record<string, unknown>;
      ledgerTitle = () => clean(g.name, 40) || "Group";
    } else if (ledger?.kind === "pairs") {
      const pairMembers = ledger.id.split("_");
      if (!pairMembers.includes(uid)) return json(403, { error: "not in this ledger" });
      ledgerTitle = () => `You and ${name(uid)}`;
    }

    const ctx: Ctx = { caller: uid, members, currency: typeof flat.currency === "string" ? flat.currency : "PKR", name, ledgerTitle, now };
    let pushes: Push[] | string;
    switch (req.event) {
      case "expense": pushes = expensePushes(doc, req.path, ctx); break;
      case "payment": pushes = paymentPushes(doc, req.path, ctx); break;
      case "excuse": pushes = excusePushes(doc, req.path, ctx); break;
      case "activity": pushes = activityPushes(doc, typeof flat.name === "string" ? flat.name : "", req.path, ctx); break;
      case "duty": {
        const type = typeof doc.typeId === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(doc.typeId)
          ? await db.get(`flats/${req.flatId}/dutyTypes/${doc.typeId}`) : null;
        pushes = dutyPushes(doc, clean(type?.name, 40), req.to, req.path, ctx);
        break;
      }
    }
    if (typeof pushes === "string") return json(403, { error: pushes });

    // Device tokens live on each person's private user document; people can switch push off.
    const users = await db.getAll([...new Set(pushes.map((p) => p.uid))].map((u) => `users/${u}`));
    const bearer = await accessToken(sa);
    let sent = 0;
    await Promise.all(pushes.flatMap((p) => {
      const u = users.get(`users/${p.uid}`);
      if (!u || u.notify === false || u.flatId !== req.flatId) return [];
      return strList(u.fcm).slice(0, 5).map(async (token) => {
        if (await sendFcm(env.FIREBASE_PROJECT_ID, token, { ...p, data: { event: req.event, path: req.path } }, bearer)) sent++;
      });
    }));

    await caches.default.put(dedupeKey(req.path, status), new Response("1", { headers: { "cache-control": "max-age=86400" } }));
    return json(200, { sent });
  },
};
