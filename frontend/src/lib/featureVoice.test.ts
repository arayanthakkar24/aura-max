import { beforeEach, expect, it, vi } from 'vitest';

vi.mock('@tauri-apps/api/core', () => ({ Channel: class {}, invoke: async () => undefined }));
import { parseFeatureVoice } from './featureVoice';

beforeEach(() => {
  const map = new Map<string, string>();
  vi.stubGlobal('localStorage', { getItem: (k: string) => map.get(k) ?? null, setItem: (k: string, v: string) => map.set(k, v), removeItem: (k: string) => map.delete(k) });
});

it('parses every Android feature voice command', () => {
  expect(parseFeatureVoice('turn on floating orb')).toEqual({ kind: 'orb', on: true });
  expect(parseFeatureVoice('turn off floating orb')).toEqual({ kind: 'orb', on: false });
  expect(parseFeatureVoice('show numbers')).toEqual({ kind: 'numbers', on: true });
  expect(parseFeatureVoice('hide numbers')).toEqual({ kind: 'numbers', on: false });
  expect(parseFeatureVoice('tap number three')).toEqual({ kind: 'tapNumber', number: 3 });
  expect(parseFeatureVoice('number 5')).toEqual({ kind: 'tapNumber', number: 5 });
  expect(parseFeatureVoice('tap Settings')).toEqual({ kind: 'tapName', name: 'Settings' });
  expect(parseFeatureVoice('turn on auto skip ads')).toEqual({ kind: 'skipAds', on: true });
  expect(parseFeatureVoice('turn off auto skip ads')).toEqual({ kind: 'skipAds', on: false });
  expect(parseFeatureVoice('skip ad now')).toEqual({ kind: 'skipAdNow' });
  expect(parseFeatureVoice('auto scroll down')).toEqual({ kind: 'scroll', direction: 'down' });
  expect(parseFeatureVoice('auto scroll up')).toEqual({ kind: 'scroll', direction: 'up' });
  expect(parseFeatureVoice('stop scrolling')).toEqual({ kind: 'scroll', direction: 'stop' });
  expect(parseFeatureVoice('start reels pilot')).toEqual({ kind: 'reels', on: true });
  expect(parseFeatureVoice('stop reels pilot')).toEqual({ kind: 'reels', on: false });
  expect(parseFeatureVoice('show cursor')).toEqual({ kind: 'cursor', mode: 'show' });
  expect(parseFeatureVoice('hide cursor')).toEqual({ kind: 'cursor', mode: 'hide' });
  expect(parseFeatureVoice('tap here')).toEqual({ kind: 'cursor', mode: 'tap' });
  expect(parseFeatureVoice('focus mode')).toEqual({ kind: 'macro', id: 'builtin_focus' });
  expect(parseFeatureVoice('cinema mode')).toEqual({ kind: 'macro', id: 'builtin_cinema' });
  expect(parseFeatureVoice('night mode')).toEqual({ kind: 'macro', id: 'builtin_night' });
  expect(parseFeatureVoice('clean desk')).toEqual({ kind: 'macro', id: 'builtin_clean' });
  expect(parseFeatureVoice('split screen')).toEqual({ kind: 'window', action: 'split_screen' });
  expect(parseFeatureVoice('device status')).toEqual({ kind: 'deviceState' });
  expect(parseFeatureVoice('show memory')).toEqual({ kind: 'memoryList' });
  expect(parseFeatureVoice('remember parking is level 3')).toEqual({ kind: 'memorySave', key: 'parking', value: 'level 3' });
  expect(parseFeatureVoice('top headlines')).toEqual({ kind: 'briefing' });
  expect(parseFeatureVoice('open file picker')).toEqual({ kind: 'pickFile' });
  expect(parseFeatureVoice('pick a photo')).toEqual({ kind: 'pickPhoto' });
  expect(parseFeatureVoice('read screen')).toEqual({ kind: 'readScreen' });
  expect(parseFeatureVoice('voice hardware check')).toEqual({ kind: 'voiceCheck' });
  expect(parseFeatureVoice('check neural tts server')).toEqual({ kind: 'ttsServerCheck' });
  expect(parseFeatureVoice('wrong button')).toEqual({ kind: 'mistake', text: 'wrong button' });
});

it('handles Hindi and Gujarati commands', () => {
  expect(parseFeatureVoice('नंबर दिखाओ')).toEqual({ kind: 'numbers', on: true });
  expect(parseFeatureVoice('નંબર બતાવો')).toEqual({ kind: 'numbers', on: true });
  expect(parseFeatureVoice('નંબર બે')).toEqual({ kind: 'tapNumber', number: 2 });
  expect(parseFeatureVoice('ऑटो स्क्रॉल रोको')).toEqual({ kind: 'scroll', direction: 'stop' });
  expect(parseFeatureVoice('auto scroll roko')).toEqual({ kind: 'scroll', direction: 'stop' });
});
