import { describe, expect, it } from 'vitest';
import { parseSettingsCommand } from './settingsCommands';

describe('parseSettingsCommand', () => {
  it('changes user name in English, Hinglish, and Gujlish', () => {
    expect(parseSettingsCommand('Hey Aura, call me Yash')).toEqual({
      kind: 'name',
      value: 'Yash',
      say: 'Okay, I’ll call you Yash.',
    });
    expect(parseSettingsCommand('mera naam Raj hai')).toEqual({
      kind: 'name',
      value: 'Raj',
      say: 'Okay, I’ll call you Raj.',
    });
    expect(parseSettingsCommand('maru naam Dev che')).toEqual({
      kind: 'name',
      value: 'Dev',
      say: 'Okay, I’ll call you Dev.',
    });
  });

  it('changes accent color including rose pink', () => {
    expect(parseSettingsCommand('change color to pink')).toMatchObject({ kind: 'color', value: 'arc' });
    expect(parseSettingsCommand('set theme violet')).toMatchObject({ kind: 'color', value: 'violet' });
    expect(parseSettingsCommand('change color to emerald')).toMatchObject({ kind: 'color', value: 'emerald' });
    expect(parseSettingsCommand('switch to gold color')).toMatchObject({ kind: 'color', value: 'gold' });
  });

  it('changes look across all three modes', () => {
    expect(parseSettingsCommand('switch to neural orb')).toMatchObject({ kind: 'look', value: 'neural' });
    expect(parseSettingsCommand('use web orb')).toMatchObject({ kind: 'look', value: 'classic' });
    expect(parseSettingsCommand('switch to humanoid mode')).toMatchObject({ kind: 'look', value: 'humanoid' });
  });

  it('switches male/female voice', () => {
    expect(parseSettingsCommand('change voice to female')).toEqual({
      kind: 'voice',
      male: false,
      say: 'Switched to female voice.',
    });
    expect(parseSettingsCommand('use male voice')).toEqual({
      kind: 'voice',
      male: true,
      say: 'Switched to male voice.',
    });
  });

  it('ignores normal questions', () => {
    expect(parseSettingsCommand('what color is the sky')).toBeNull();
    expect(parseSettingsCommand('explain neural networks')).toBeNull();
  });
});
