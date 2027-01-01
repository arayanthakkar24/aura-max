import { beforeEach, describe, expect, it } from 'vitest';
import {
  matchesWakeWord,
  stripThroughWakeWord,
  stripWakeAndFiller,
  stripWakePrefix,
} from './wake';
import { STOP_WORDS } from './echo';
import { parseCommand } from './commands';
import { parseTask } from './teach';
import { memoryCommand, wants } from './skills';
import { cameraCommand, lookCommand } from './phone';
import { transcriptStandbyHint } from './handsFree';

describe('shared Aura wake-word matcher', () => {
  beforeEach(() => {
    const store = new Map<string, string>();
    Object.defineProperty(globalThis, 'localStorage', {
      configurable: true,
      value: {
        getItem: (k: string) => store.get(k) ?? null,
        setItem: (k: string, v: string) => void store.set(k, v),
        removeItem: (k: string) => void store.delete(k),
        clear: () => store.clear(),
      },
    });
  });
  it.each([
    'Aura',
    'Hey Aura',
    'ok aura set a timer',
    'Hello Aura, what time is it?',
    'ora open youtube',
    'hey ora',
    'aara what is the weather',
    'hey aara',
    'ओरा',
    'हे ओरा समय क्या है',
    'ઓરા',
    'હે ઓરા ટાઇમ શું છે',
  ])('matches wake word in %j', (phrase) => {
    expect(matchesWakeWord(phrase)).toBe(true);
  });

  it.each([
    'aurora borealis looks nice',
    'oral exam tomorrow',
    'please set an alarm for 7 am',
    'ultron open camera',
  ])('does not false-match %j', (phrase) => {
    expect(matchesWakeWord(phrase)).toBe(false);
  });

  it('strips wake word and extracts command text', () => {
    expect(stripThroughWakeWord('Hey Aura, set a timer for 5 minutes')).toBe('set a timer for 5 minutes');
    expect(stripThroughWakeWord('हे ओरा, मौसम बताओ')).toBe('मौसम बताओ');
    expect(stripThroughWakeWord('હે ઓરા, શું સમય થયો')).toBe('શું સમય થયો');
    expect(stripWakePrefix('ok ora please open maps')).toBe('open maps');
    expect(stripWakeAndFiller('hey aara, open youtube please')).toBe('open youtube');
  });

  it('wires Aura wake word into commands, teach, skills, routines, echo, camera, look, and handsFree', () => {
    expect(parseCommand('Hey Aura, turn on the flashlight')).toEqual({ action: 'torch', number: 1 });
    expect(parseCommand('ora, turn off the torch')).toEqual({ action: 'torch', number: 0 });
    expect(parseCommand('ઓરા, what is my battery')).toEqual({ action: 'battery' });

    expect(parseTask('Hey Aura, teach you to open music', [])).toEqual({ do: 'learn', name: 'open music' });
    expect(memoryCommand('Hey Ora, remember that I like chai')).toBe('I’ll remember: I like chai.');
    expect(wants('Hey Aara, weather in Ahmedabad')?.kind).toBe('weather');

    expect(STOP_WORDS.test('Aura stop')).toBe(true);
    expect(STOP_WORDS.test('Hey ora wait')).toBe(true);
    expect(STOP_WORDS.test('ruko aura')).toBe(true);

    expect(cameraCommand('Hey Aura open front camera', 'back')).toBe('front');
    expect(lookCommand('ora switch to humanoid')).toBe('humanoid');
    expect(transcriptStandbyHint(true, true)).toContain('Aura');
    expect(transcriptStandbyHint(true, true)).not.toContain('Ultron');
  });
});
