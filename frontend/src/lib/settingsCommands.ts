/**
 * Voice commands to change Aura's name (callMe), accent color, look (Neural / Web / Humanoid),
 * and voice (male / female) — works in English, Hindi, Hinglish, Gujarati, and Gujlish.
 */
import { stripWakeAndFiller } from './wake';

export type LookChoice = 'neural' | 'classic' | 'humanoid';
export type AccentChoice = 'aura' | 'neon' | 'arc' | 'violet' | 'emerald' | 'gold' | 'ultron';

export type SettingChange =
  | { kind: 'name'; value: string; say: string }
  | { kind: 'color'; value: AccentChoice; say: string }
  | { kind: 'look'; value: LookChoice; say: string }
  | { kind: 'voice'; male: boolean; say: string };

const COLOR_MAP: Array<[RegExp, AccentChoice, string]> = [
  [/\b(?:pink|rose|magenta|gulabi|ગુલાબી)\b/i, 'arc', 'Switched color to rose pink.'],
  [/\b(?:violet|purple|lavender|jamuni)\b/i, 'violet', 'Switched color to violet.'],
  [/\b(?:emerald|green|mint|hara|લીલો)\b/i, 'emerald', 'Switched color to emerald.'],
  [/\b(?:gold|golden|yellow|amber|sona|પીળો)\b/i, 'gold', 'Switched color to gold.'],
  [/\b(?:red|crimson|lal|લાલ)\b/i, 'ultron', 'Switched color to crimson red.'],
  [/\b(?:neon|sky blue|light blue)\b/i, 'neon', 'Switched color to neon blue.'],
  [/\b(?:blue|aura blue|cyan|nila|વાદળી)\b/i, 'aura', 'Switched color to Aura blue.'],
];

export function parseSettingsCommand(raw: string): SettingChange | null {
  const s = stripWakeAndFiller(raw);
  if (!s || s.length > 80) return null;
  if (/^(?:what|why|how|who|when|which|is|are|does|do|did)\b/i.test(s)) return null;

  // Name: "call me Yash", "change my name to Dev", "mera naam Raj hai", "maru naam Dev che"
  let m = s.match(/^(?:(?:please )?(?:call me|change my name to|set my name to|my name is)|mera naam|maru naam)\s+([\p{L}][\p{L} .'-]{0,28}?)(?:\s+(?:hai|he|che|chhe|rakho))?$/iu);
  if (m) {
    const name = m[1].trim();
    if (name && !/^(?:what|who|how|it|that|this)$/i.test(name)) {
      return { kind: 'name', value: name, say: `Okay, I’ll call you ${name}.` };
    }
  }

  // Color: "change color to pink", "set theme violet", "color gold karo", "pink mode"
  if (/\b(?:colou?r|theme|rang|રંગ|accent)\b/i.test(s) || /^(?:switch|change|set|make)(?: (?:it|to))?\s+(?:pink|rose|violet|purple|emerald|green|gold|yellow|red|crimson|neon|blue|cyan)\b/i.test(s)) {
    for (const [rx, value, say] of COLOR_MAP) {
      if (rx.test(s)) return { kind: 'color', value, say };
    }
  }

  // Look: "neural orb", "web orb", "classic orb", "humanoid mode"
  if (/\b(?:neural|particle)\s*(?:orb|mode)?\b/i.test(s) && /\b(?:orb|look|mode|switch|change|use|show)\b/i.test(s)) {
    return { kind: 'look', value: 'neural', say: 'Switched to Neural orb.' };
  }
  if (/\b(?:web|classic|filament)\s*(?:orb|mode)\b/i.test(s) || /^(?:switch|change|use|show)\s+(?:the\s+)?(?:web|classic)(?:\s+orb)?$/i.test(s)) {
    return { kind: 'look', value: 'classic', say: 'Switched to Web orb.' };
  }
  if (/^(?:switch|change|use|show|go|turn on)(?: to)?\s+(?:the\s+)?humanoid(?:\s+mode|\s+form|\s+look)?$/i.test(s)) {
    return { kind: 'look', value: 'humanoid', say: 'Switched to Humanoid.' };
  }

  // Voice: "male voice", "female voice", "change voice to female", "ladki ki awaaz"
  if (/\b(?:female|girl|woman|lady|ladki|mahila)\b/i.test(s) && /\b(?:voice|awaaz|awaz|sound|અવાજ)\b/i.test(s)) {
    return { kind: 'voice', male: false, say: 'Switched to female voice.' };
  }
  if (/\b(?:male|boy|man|ladka|purush)\b/i.test(s) && /\b(?:voice|awaaz|awaz|sound|અવાજ)\b/i.test(s)) {
    return { kind: 'voice', male: true, say: 'Switched to male voice.' };
  }

  return null;
}
