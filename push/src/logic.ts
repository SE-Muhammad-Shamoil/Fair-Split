// Pure logic for the push Worker: request parsing, checks and message wording.
// No network or crypto here, so it's unit-tested directly (test/logic.test.ts).

export type Event = "expense" | "payment" | "excuse" | "duty" | "activity";

export interface NotifyRequest {
  event: Event;
  path: string;
  flatId: string;
  /** Duty only: who is up next (the app works this out; the Worker checks they're members). */
  to: string[];
}

export interface Push {
  uid: string;
  title: string;
  body: string;
  /** Same tag replaces an older notification about the same thing. */
  tag: string;
}

const ID = "[A-Za-z0-9_-]{1,128}";
const PATHS: Record<Event, RegExp> = {
  expense: new RegExp(`^flats/(${ID})/(groups|pairs)/(${ID})/expenses/(${ID})$`),
  payment: new RegExp(`^flats/(${ID})/(groups|pairs)/(${ID})/settlements/(${ID})$`),
  excuse: new RegExp(`^flats/(${ID})/excuses/(${ID})$`),
  duty: new RegExp(`^flats/(${ID})/dutyLogs/(${ID})$`),
  activity: new RegExp(`^flats/(${ID})/activity/(${ID})$`),
};

export const MAX_BODY = 2048;
/** New items only: something added more than this long ago doesn't notify anyone. */
export const FRESH_MS = 30 * 60 * 1000;

/** Validates the JSON body. Returns the request or an error message. */
export function parseRequest(raw: unknown): NotifyRequest | string {
  if (typeof raw !== "object" || raw === null) return "bad body";
  const o = raw as Record<string, unknown>;
  const event = o.event;
  if (event !== "expense" && event !== "payment" && event !== "excuse" && event !== "duty" && event !== "activity") return "bad event";
  const path = o.path;
  if (typeof path !== "string" || path.length > 400) return "bad path";
  const m = PATHS[event].exec(path);
  if (!m) return "bad path";
  let to: string[] = [];
  if (event === "duty") {
    if (!Array.isArray(o.to) || o.to.length > 4) return "bad to";
    if (!o.to.every((u) => typeof u === "string" && new RegExp(`^${ID}$`).test(u))) return "bad to";
    to = [...new Set(o.to as string[])];
  }
  return { event, path, flatId: m[1], to };
}

/** For ledger paths: "groups" or "pairs", and the group id or pair key. */
export function ledgerOf(path: string): { kind: "groups" | "pairs"; id: string; base: string } | null {
  const m = /^(flats\/[^/]+\/(groups|pairs)\/([^/]+))\//.exec(path);
  return m ? { kind: m[2] as "groups" | "pairs", id: m[3], base: m[1] } : null;
}

const CONTROL = /[\u0000-\u001F\u007F‎‏‪-‮⁦-⁩]/g;

/** Strips control and direction-override characters and caps length, so text can't disguise itself. */
export function clean(s: unknown, max = 80): string {
  if (typeof s !== "string") return "";
  const t = s.replace(CONTROL, "").replace(/\s+/g, " ").trim();
  return t.length > max ? t.slice(0, max - 1) + "…" : t;
}

const SYMBOLS: Record<string, string> = {
  PKR: "Rs", INR: "₹", USD: "$", EUR: "€", GBP: "£", AED: "AED", SAR: "SAR", BDT: "৳",
  CAD: "CA$", AUD: "A$", TRY: "₺", MYR: "RM",
};

/** Paisa (cents) to "Rs 1,250" or "Rs 12.50". */
export function money(paisa: number, currency: string): string {
  const sym = SYMBOLS[currency] ?? "Rs";
  const neg = paisa < 0;
  const abs = Math.abs(Math.trunc(paisa));
  const whole = Math.floor(abs / 100).toLocaleString("en-US");
  const cents = abs % 100;
  return `${neg ? "-" : ""}${sym} ${whole}${cents ? "." + String(cents).padStart(2, "0") : ""}`;
}

export interface Ctx {
  caller: string;
  members: string[];
  currency: string;
  name: (uid: string) => string;
  /** "Flat expenses" for a group, or "You and Ali" style text built per recipient for a pair. */
  ledgerTitle: (recipient: string) => string;
  now: number;
}

type Doc = Record<string, unknown>;
const num = (v: unknown) => (typeof v === "number" && Number.isFinite(v) ? v : 0);
const str = (v: unknown) => (typeof v === "string" ? v : "");
const numMap = (v: unknown): Record<string, number> => {
  if (typeof v !== "object" || v === null) return {};
  const out: Record<string, number> = {};
  for (const [k, x] of Object.entries(v as Record<string, unknown>)) out[k] = num(x);
  return out;
};
const strList = (v: unknown): string[] => (Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : []);

const others = (ids: Iterable<string>, ctx: Ctx) =>
  [...new Set(ids)].filter((u) => u !== ctx.caller && ctx.members.includes(u));

/**
 * A shared expense was added or edited (anyone in a ledger can edit any expense). Tells each
 * other person in it what it now means for them.
 */
export function expensePushes(e: Doc, path: string, ctx: Ctx): Push[] | string {
  const edited = str(e.updatedBy) !== "";
  const actor = edited ? str(e.updatedBy) : str(e.createdBy);
  const when = edited ? num(e.updatedAt) : num(e.createdAt);
  if (actor !== ctx.caller) return "not yours";
  if (ctx.now - when > FRESH_MS) return "not new";
  if (str(e.kind) === "DUTY_COVER") return "duty cover";
  const payers = numMap(e.payers);
  const shares = numMap(e.shares);
  const who = clean(ctx.name(ctx.caller), 40);
  const title = clean(e.title, 60);
  return others([...Object.keys(payers), ...Object.keys(shares)], ctx).map((uid) => {
    const impact = (payers[uid] ?? 0) - (shares[uid] ?? 0);
    const tail = impact < 0 ? `you owe ${money(-impact, ctx.currency)}`
      : impact > 0 ? `you're owed ${money(impact, ctx.currency)}`
      : `total ${money(num(e.amount), ctx.currency)}`;
    return { uid, title: ctx.ledgerTitle(uid), body: `${who} ${edited ? "edited" : "added"} ${title} · ${tail}`, tag: path };
  });
}

/**
 * A payment was recorded. Anyone in the ledger can record one between any two people, and it
 * counts at once, so the payer and receiver are both told (except whoever recorded it).
 */
export function paymentPushes(s: Doc, path: string, ctx: Ctx): Push[] | string {
  const from = str(s.from), to = str(s.to);
  const edited = str(s.updatedBy) !== "";
  const actor = edited ? str(s.updatedBy) : (str(s.createdBy) || from);
  const when = edited ? num(s.updatedAt) : num(s.createdAt);
  if (actor !== ctx.caller) return "not yours";
  if (ctx.now - when > FRESH_MS) return "not new";
  const amount = money(num(s.amount), ctx.currency);
  const by = clean(ctx.name(ctx.caller), 40);
  const tail = edited ? ` (edited by ${by})` : (ctx.caller === from || ctx.caller === to) ? "" : ` (recorded by ${by})`;
  return others([from, to], ctx).map((uid) => ({
    uid, title: ctx.ledgerTitle(uid), tag: path,
    body: uid === to
      ? `${clean(ctx.name(from), 40)} paid you ${amount}${tail}`
      : `You paid ${clean(ctx.name(to), 40)} ${amount}${tail}`,
  }));
}

/**
 * Something was removed (an expense or a payment). The deleted item can't be read any more, so
 * the app writes a short line to the home's activity feed and this sends that line to the people
 * it names (or the whole home). The caller must have written it, just now.
 */
export function activityPushes(a: Doc, homeName: string, path: string, ctx: Ctx): Push[] | string {
  if (str(a.uid) !== ctx.caller) return "not yours";
  if (ctx.now - num(a.at) > FRESH_MS) return "not new";
  const text = clean(a.text, 160);
  if (!text) return "empty";
  const people = strList(a.people);
  return others(people.length ? people : ctx.members, ctx).map((uid) => ({
    uid, title: clean(homeName, 40) || "FairSplit", tag: path,
    body: `${clean(ctx.name(ctx.caller), 40)} ${text}`,
  }));
}

/** An excuse request: everyone else in the home can vote. */
export function excusePushes(x: Doc, path: string, ctx: Ctx): Push[] | string {
  if (str(x.uid) !== ctx.caller) return "not yours";
  if (ctx.now - num(x.createdAt) > FRESH_MS) return "not new";
  const reason = clean(x.reason, 80);
  return others(ctx.members, ctx).map((uid) => ({
    uid, title: "Excuse request", tag: path,
    body: `${clean(ctx.name(ctx.caller), 40)} asked to be excused from duties${reason ? `: ${reason}` : ""}. Tap to vote.`,
  }));
}

/** A duty marked done: the people up next are told it's their turn. */
export function dutyPushes(log: Doc, typeName: string, next: string[], path: string, ctx: Ctx): Push[] | string {
  if (str(log.by) !== ctx.caller) return "not yours";
  if (ctx.now - num(log.at) > FRESH_MS) return "not new";
  const duty = clean(typeName, 40) || "a duty";
  return others(next, ctx).map((uid) => ({
    uid, title: `Your turn: ${duty}`, tag: `turn/${path.split("/")[1]}/${duty}`,
    body: `${clean(ctx.name(ctx.caller), 40)} marked ${duty} done. You're up next.`,
  }));
}

export { strList };

/** "Zara (virtual)" for a group guest key ("g_<id>"), or null for anyone else. */
export function guestName(u: string, guests: Record<string, unknown>): string | null {
  if (!u.startsWith("g_")) return null;
  const n = clean(guests[u.slice(2)], 40);
  return `${n || "Someone"} (virtual)`;
}
