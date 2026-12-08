// Pure helpers with no Firebase dependency, so they can be unit-tested with `node --test`.

/** Invite codes avoid look-alike characters (0/O, 1/I/L) so they can be read out loud or typed from a screenshot. */
export const INVITE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
export const INVITE_LENGTH = 6;
export const INVITE_TTL_MS = 48 * 60 * 60 * 1000;
export const MAX_MEMBERS = 10;
export const AI_DAILY_LIMIT = 30;

export function newInviteCode(random: () => number = Math.random): string {
  let code = "";
  for (let i = 0; i < INVITE_LENGTH; i++) code += INVITE_ALPHABET[Math.floor(random() * INVITE_ALPHABET.length)];
  return code;
}

/** Accepts what people actually type: lower case, spaces, dashes. Returns null if it can't be a code. */
export function normalizeInviteCode(input: unknown): string | null {
  if (typeof input !== "string") return null;
  const code = input.toUpperCase().replace(/[\s-]/g, "");
  if (code.length !== INVITE_LENGTH) return null;
  for (const c of code) if (!INVITE_ALPHABET.includes(c)) return null;
  return code;
}

export interface FoodDoc {
  name?: string;
  quantity?: number;
  unit?: string;
  storage?: string;
  expiry?: string; // ISO date
  opened?: string; // ISO date
  category?: string;
}

export interface ShoppingDoc {
  name?: string;
  quantity?: number;
  unit?: string;
  bought?: boolean;
}

function daysBetween(fromIso: string, toIso: string): number {
  const a = Date.parse(fromIso + "T00:00:00Z");
  const b = Date.parse(toIso + "T00:00:00Z");
  return Math.round((b - a) / 86_400_000);
}

/**
 * The fridge as compact text for the model: one line per item, soonest-expiring first.
 * [today] is the user's local date (ISO), sent by the phone so "days left" matches what the app shows.
 */
export function describeFridge(foods: FoodDoc[], shopping: ShoppingDoc[], today: string): string {
  const lines = foods
    .filter((f) => f.name && f.expiry)
    .map((f) => ({ f, days: daysBetween(today, f.expiry!) }))
    .sort((a, b) => a.days - b.days)
    .slice(0, 150)
    .map(({ f, days }) => {
      const when = days < 0 ? `expired ${-days}d ago` : days === 0 ? "expires today" : `${days}d left`;
      const opened = f.opened ? ", opened" : "";
      return `- ${f.name} | ${f.quantity ?? 1} ${f.unit ?? ""} | ${(f.storage ?? "FRIDGE").toLowerCase()} | ${when}${opened}`;
    });
  const toBuy = shopping.filter((s) => s.name && !s.bought).slice(0, 60).map((s) => `- ${s.name}`);
  return [
    `Today: ${today}`,
    `Food at home (${lines.length}):`,
    lines.length ? lines.join("\n") : "(empty)",
    `Shopping list (${toBuy.length}):`,
    toBuy.length ? toBuy.join("\n") : "(empty)",
  ].join("\n");
}

export const ASSISTANT_SYSTEM = `You are the assistant inside FridgeFirst, an app that tracks the food people have at home and when it expires.
You help with: what to eat first, what to cook from what they have, what to buy, how to store food, and whether something is still OK to eat.
Rules:
- Base answers on the user's fridge data below when it is relevant; name the actual items.
- Prioritise food that expires soonest so less gets thrown away.
- Food safety: when unsure whether something is safe, say so and lean to caution ("when in doubt, throw it out" for high-risk foods like meat, seafood, dairy, cooked leftovers). Never claim spoiled food is safe.
- Keep replies short for a phone screen: at most about 120 words, plain text, simple lists with "-" are fine, no markdown headings or tables.
- Reply in the language given in "Reply language".
- Politely decline topics unrelated to food, cooking, groceries or the kitchen.`;

export function isIsoDate(s: unknown): s is string {
  return typeof s === "string" && /^\d{4}-\d{2}-\d{2}$/.test(s) && !Number.isNaN(Date.parse(s));
}
