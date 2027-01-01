/**
 * Progressive sentence-by-sentence speech/text synchronizer.
 * Splits streamed tokens into speakable sentences and reveals each sentence on screen
 * right when its audio begins playing — never dumping the full reply ahead of the voice.
 */

export type RevealBuffer = {
  pending: string;
  revealed: string;
  queued: string[];
};

export function createRevealBuffer(): RevealBuffer {
  return { pending: '', revealed: '', queued: [] };
}

/**
 * Feeds newly arrived stream delta text into `buf` and returns any newly completed
 * sentences (including Devanagari danda `।`, Gujarati danda, and sentence punctuation).
 */
export function pushStreamDelta(buf: RevealBuffer, delta: string): string[] {
  buf.pending += delta;
  const ready: string[] = [];
  let m: RegExpMatchArray | null;
  while ((m = buf.pending.match(/^([\s\S]*?[.!?…।॥])(\s+)/))) {
    const sentence = m[1].trim();
    buf.pending = buf.pending.slice(m[0].length);
    if (sentence) {
      buf.queued.push(sentence);
      ready.push(sentence);
    }
  }
  return ready;
}

/** Flushes the trailing partial sentence when the stream finishes. */
export function flushStreamRemainder(buf: RevealBuffer): string | null {
  const tail = buf.pending.trim();
  buf.pending = '';
  if (!tail) return null;
  buf.queued.push(tail);
  return tail;
}

/** Marks `sentence` as starting speech now and returns the full text to display so far. */
export function revealNextSentence(buf: RevealBuffer, sentence: string): string {
  const trimmed = sentence.trim();
  if (!trimmed) return buf.revealed;
  buf.revealed = buf.revealed ? `${buf.revealed} ${trimmed}` : trimmed;
  return buf.revealed;
}
