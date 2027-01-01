import { describe, expect, it } from 'vitest';
import { detectMessageLanguage, isGujarati, isHindi, replyIn, replyLanguage } from './language';

describe('isHindi and isGujarati', () => {
  it('detects Devanagari Hindi script', () => {
    expect(isHindi('आज मौसम अच्छा है')).toBe(true);
    expect(isHindi('नमस्ते')).toBe(true);
    expect(isHindi('Good morning, sir')).toBe(false);
  });

  it('detects Gujarati script', () => {
    expect(isGujarati('આજે હવામાન કેવું છે')).toBe(true);
    expect(isGujarati('નમસ્તે')).toBe(true);
    expect(isGujarati('Good morning')).toBe(false);
  });
});

describe('auto reply language detection', () => {
  it('detects English, Hindi, Hinglish, Gujarati, and Gujlish', () => {
    expect(detectMessageLanguage('What is the weather today?')).toBe('en');
    expect(detectMessageLanguage('आज मौसम कैसा है')).toBe('hi');
    expect(detectMessageLanguage('aaj mausam kaisa hai')).toBe('hinglish');
    expect(detectMessageLanguage('આજે શું સમય છે')).toBe('gu');
    expect(detectMessageLanguage('kem cho tame')).toBe('gujlish');
  });

  it('generates matching per-message reply directives', () => {
    expect(replyIn('आज मौसम कैसा है', 'en-IN')).toMatch(/Hindi \(Devanagari\)/);
    expect(replyIn('aaj mausam kaisa hai', 'en-IN')).toMatch(/Hinglish/);
    expect(replyIn('આજે શું સમય છે', 'en-IN')).toMatch(/Gujarati script/);
    expect(replyIn('kem cho tame', 'en-IN')).toMatch(/Gujlish/);
    expect(replyIn('What is the weather?', 'hi-IN')).toMatch(/English only/);
  });

  it('keeps base system prompt auto-matching across supported Indian languages', () => {
    expect(replyLanguage('en-IN')).toMatch(/Gujarati/);
    expect(replyLanguage('en-IN')).toMatch(/Hinglish/);
    expect(replyLanguage('en-IN', true)).toMatch(/Gujarati/);
    expect(replyLanguage('pt-BR')).toContain('Brazilian Portuguese');
  });
});
