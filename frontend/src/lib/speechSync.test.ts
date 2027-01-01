import { describe, expect, it } from 'vitest';
import {
  createRevealBuffer,
  flushStreamRemainder,
  pushStreamDelta,
  revealNextSentence,
} from './speechSync';

describe('speechSync progressive reveal', () => {
  it('splits streamed sentences across English, Hindi, and Gujarati', () => {
    const buf = createRevealBuffer();
    expect(pushStreamDelta(buf, 'Hello! ')).toEqual(['Hello!']);
    expect(pushStreamDelta(buf, 'मैं ठीक हूँ। ')).toEqual(['मैं ठीक हूँ।']);
    expect(pushStreamDelta(buf, 'હું તૈયાર છું')).toEqual([]);
    expect(flushStreamRemainder(buf)).toBe('હું તૈયાર છું');
    expect(flushStreamRemainder(buf)).toBeNull();
  });

  it('reveals text strictly in step with each spoken sentence', () => {
    const buf = createRevealBuffer();
    pushStreamDelta(buf, 'First sentence. Second sentence. ');
    expect(buf.revealed).toBe('');
    expect(revealNextSentence(buf, 'First sentence.')).toBe('First sentence.');
    expect(revealNextSentence(buf, 'Second sentence.')).toBe('First sentence. Second sentence.');
  });
});
