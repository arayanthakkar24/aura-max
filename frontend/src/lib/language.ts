/** Hindi words people type or say in Latin letters (Hinglish). */
const HINGLISH =
  /\b(kya|kyu|kyun|kyon|hai|hain|nahi|nahin|mujhe|mera|meri|mere|tum|tumhara|aap|aapka|kaise|kaisa|kaun|kahan|kab|karo|karna|kar|raha|rahi|rahe|batao|bata|chahiye|accha|acha|theek|thik|haan|abhi|yaar|bhai|kitna|kitne|aur|mein|hoon|gaya|dikhao|chalao|kholo|bolo|suno|aaj|kal|mausam)\b/gi;

/** Gujarati words people type or say in Latin letters (Gujlish). */
const GUJLISH =
  /\b(che|chhe|nathi|kem|cho|shu|shun|kyaare|kyare|kyathi|tame|tamne|tamaro|tamari|tamaru|mane|maro|mari|maru|hoy|hatu|hati|hata|thase|thay|karvu|karish|aavo|aavjo|jau|jajo|saru|saro|sari|bahu|bahuj|thodu|etle|ane|kevi|kevu|keva|aaje|kaale|vaat|khabar|joie|joiye|batavo|kaho|samay|ekdam|maja)\b/gi;

/** Is this sentence Hindi (Devanagari)? */
export function isHindi(text: string): boolean {
  const words = text.match(/[\p{L}\p{M}]+/gu) ?? [];
  const deva = words.filter((w) => /[\u0900-\u097f]/.test(w)).length;
  return deva > 0 && deva >= words.length / 3;
}

/** Is this sentence Gujarati script? */
export function isGujarati(text: string): boolean {
  const words = text.match(/[\p{L}\p{M}]+/gu) ?? [];
  const gu = words.filter((w) => /[\u0a80-\u0aff]/.test(w)).length;
  return gu > 0 && gu >= words.length / 3;
}

export type DetectedLang = 'en' | 'hi' | 'hinglish' | 'gu' | 'gujlish' | 'other';

/** Detect language and script style of every user message automatically. */
export function detectMessageLanguage(said: string): DetectedLang {
  const words = said.match(/[\p{L}\p{M}]+/gu) ?? [];
  if (!words.length) return 'en';
  if (isGujarati(said)) return 'gu';
  if (isHindi(said)) return 'hi';
  if (words.some((w) => /[^\p{Script=Latin}\p{M}\u0900-\u097f\u0a80-\u0aff]/u.test(w))) return 'other';

  const guHits = said.match(GUJLISH)?.length ?? 0;
  const hiHits = said.match(HINGLISH)?.length ?? 0;
  if ((guHits >= 2 && guHits >= hiHits && guHits >= words.length / 4) || (guHits === 1 && hiHits === 0 && words.length <= 3)) {
    return 'gujlish';
  }
  if ((hiHits >= 2 && hiHits >= words.length / 4) || (hiHits === 1 && words.length <= 3)) {
    return 'hinglish';
  }
  return 'en';
}

/** Base language rule for the system prompt. */
export function replyLanguage(lang: string, brief = false): string {
  if (lang === 'pt-BR') return 'Always reply in Brazilian Portuguese, whatever language the request is in.';
  if (lang === 'es-ES') return 'Always reply in Spanish, whatever language the request is in.';
  if (lang === 'it-IT') return 'Always reply in Italian, whatever language the request is in.';
  if (lang === 'hi-IN') return 'Match the user’s language and script: Hindi script gets Hindi, Hinglish (Latin letters) gets Hinglish, English gets English.';
  if (brief) return 'Automatically match the language and script of each user message (English, Hindi, Hinglish, Gujarati, Gujlish, etc.).';
  return (
    'Automatically match the language and script of every message the user sends: ' +
    'English gets English; Hindi (Devanagari) gets Hindi (Devanagari); ' +
    'Hinglish (Hindi in Latin letters) gets natural Hinglish in Latin letters; ' +
    'Gujarati script gets Gujarati script; Gujlish (Gujarati in Latin letters) gets natural Gujlish in Latin letters; ' +
    'any other supported language gets a reply in that same language.'
  );
}

/** Per-message override so earlier messages in another language never bias the current reply. */
export function replyIn(said: string, _lang: string): string {
  const detected = detectMessageLanguage(said);
  switch (detected) {
    case 'hi':
      return ' The user just wrote in Hindi (Devanagari): reply in simple Hindi in Devanagari script.';
    case 'hinglish':
      return ' The user just wrote in Hinglish (Hindi in Latin letters): reply naturally in Hinglish using Latin letters only.';
    case 'gu':
      return ' The user just wrote in Gujarati script: reply in simple Gujarati in Gujarati script.';
    case 'gujlish':
      return ' The user just wrote in Gujlish (Gujarati in Latin letters): reply naturally in Gujlish using Latin letters only.';
    case 'other':
      return ' Reply in the exact language and script of the user’s last message.';
    default:
      return ' The user just wrote in English: reply in English only, whatever language was used earlier.';
  }
}
