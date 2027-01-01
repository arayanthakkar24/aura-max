/**
 * Single shared wake-word matcher for Aura (English, Hindi, Gujarati + common STT mis-hearings).
 * Used across wake detection, instant commands, routines, skills, teach/replay, echo stop words,
 * camera/look commands, and hands-free hints.
 *
 * Uses Unicode-aware boundaries instead of ASCII `\b` so Devanagari (ओरा) and Gujarati (ઓરા) match reliably.
 */

export const WAKE_VARIANTS = [
  // English / Latin + common speech-to-text mis-hearings
  'aura',
  'auraa',
  'aurah',
  'ora',
  'orra',
  'oura',
  'aora',
  'awra',
  'aara',
  'aaraa',
  'o ra',
  'a ra',
  // Devanagari (Hindi)
  'ओरा',
  'औरा',
  'आरा',
  'ओर',
  'आउरा',
  'एओरा',
  // Gujarati
  'ઓરા',
  'ઔરા',
  'આરા',
  'આઉરા',
] as const;

const GREETINGS = '(?:hey|ok|okay|hi|hello|हे|ओके|હે|ઓકે)';

/** Source alternation (longest first so multi-word variants win cleanly). */
export const WAKE_WORD_SOURCE = [...WAKE_VARIANTS]
  .sort((a, b) => b.length - a.length)
  .map((w) => w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'))
  .join('|');

/** Matches Aura anywhere as a standalone token (Unicode-safe for Hindi & Gujarati). */
export const WAKE_PATTERN = new RegExp(
  `(?<![\\p{L}\\p{M}\\p{N}])(?:${GREETINGS}\\s+)?(?:${WAKE_WORD_SOURCE})(?![\\p{L}\\p{M}\\p{N}])`,
  'iu',
);

const LEADING_WAKE = new RegExp(
  `^[^\\p{L}\\p{M}\\p{N}+]*(?:${GREETINGS}\\s+)?(?:${WAKE_WORD_SOURCE})(?:[\\s,.!?:;]+|$)`,
  'iu',
);

const LEADING_CALL = new RegExp(
  `^[^\\p{L}\\p{M}\\p{N}+]*(?:(?:${GREETINGS}\\s+)?(?:${WAKE_WORD_SOURCE})[\\s,.!?:;]+|(?:${GREETINGS})\\s+)*(?:(?:please|can you|could you|plz)\\s+)*`,
  'iu',
);

const TRAILING_CALL = new RegExp(
  `(?:[\\s,]+(?:please|sir|${WAKE_WORD_SOURCE}))*[^\\p{L}\\p{M}\\p{N}%]*$`,
  'iu',
);

/** True if `text` contains "Aura", "Hey Aura", or a recognized mis-hearing. */
export function matchesWakeWord(text: string): boolean {
  return WAKE_PATTERN.test(text);
}

/** Strips everything up through the first wake-word match (used when wake-word mode is ON). */
export function stripThroughWakeWord(text: string): string {
  const m = WAKE_PATTERN.exec(text);
  if (!m) return text.trim();
  return text
    .slice(m.index + m[0].length)
    .replace(/^[\s,.!?:;]+/, '')
    .trim();
}

/** Strips optional leading greeting + Aura + polite filler ("hey Aura, can you ..."). */
export function stripWakePrefix(text: string): string {
  return text.trim().replace(LEADING_CALL, '').trim();
}

/** Strips optional leading wake word only (keeps trailing punctuation intact for callers). */
export function stripLeadingWakeOnly(text: string): string {
  return text.trim().replace(LEADING_WAKE, '').trim();
}

/** Strips optional trailing ", Aura" / "please" / "sir" and trailing punctuation. */
export function stripWakeTrailing(text: string): string {
  return text.replace(TRAILING_CALL, '').trim();
}

/** Full clean for command / routine / skill / teach parsers. */
export function stripWakeAndFiller(text: string): string {
  return stripWakeTrailing(stripWakePrefix(text));
}

/** Regex snippet matching optional trailing/leading Aura in stop-word checks. */
export const WAKE_OPTIONAL_RE = `(?:(?:${GREETINGS}\\s+)?(?:${WAKE_WORD_SOURCE})\\s+)?`;
export const WAKE_TRAILING_RE = `(?:[\\s,]+(?:${WAKE_WORD_SOURCE}|please|sir))?`;
