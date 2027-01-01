/**
 * Voice command router for EVERY Aura Android feature (EN / HI / GU / Hinglish / Gujlish).
 * Allows turning every feature on, off, or running it by voice without opening menus.
 */
import {
  checkNeuralTtsServer,
  getBriefing,
  getDeviceState,
  getHeadlines,
  getLiveVoiceCapabilities,
  getOcrStatus,
  hideCursor,
  listFacts,
  moveCursor,
  openDocumentPicker,
  openPhotoPicker,
  readScreenText,
  rememberFact,
  runMacro,
  saveMistakeCorrection,
  setAutoScroll,
  setAutoSkipAds,
  setFloatingOrb,
  setReelsPilot,
  stopAutoScroll,
  tapAtCursor,
  tapByName,
  tapNumber,
  toggleShowNumbers,
  toggleTorch,
  trySkipAd,
  windowAction,
} from './auraExtras';
import { stripWakeAndFiller } from './wake';

export type FeatureAction =
  | { kind: 'orb'; on: boolean }
  | { kind: 'numbers'; on: boolean }
  | { kind: 'tapNumber'; number: number }
  | { kind: 'tapName'; name: string }
  | { kind: 'skipAds'; on: boolean }
  | { kind: 'skipAdNow' }
  | { kind: 'scroll'; direction: 'down' | 'up' | 'left' | 'right' | 'stop' }
  | { kind: 'reels'; on: boolean }
  | { kind: 'cursor'; mode: 'show' | 'hide' | 'tap' }
  | { kind: 'macro'; id: 'builtin_focus' | 'builtin_cinema' | 'builtin_night' | 'builtin_clean' }
  | { kind: 'window'; action: 'split_screen' | 'maximize' | 'home' | 'back' | 'recents' | 'notifications' | 'quick_settings' | 'lock' }
  | { kind: 'torch' }
  | { kind: 'deviceState' }
  | { kind: 'memoryList' }
  | { kind: 'memorySave'; key: string; value: string }
  | { kind: 'briefing' }
  | { kind: 'pickFile' }
  | { kind: 'pickPhoto' }
  | { kind: 'readScreen' }
  | { kind: 'voiceCheck' }
  | { kind: 'ttsServerCheck' }
  | { kind: 'mistake'; text: string };

const SMALL_NUMS: Record<string, number> = {
  one: 1, two: 2, three: 3, four: 4, five: 5, six: 6, seven: 7, eight: 8, nine: 9, ten: 10,
  ek: 1, do: 2, teen: 3, char: 4, paanch: 5, panch: 5, chhe: 6, saat: 7, aath: 8, nau: 9, das: 10,
  'एक': 1, 'दो': 2, 'तीन': 3, 'चार': 4, 'पांच': 5, 'पाँच': 5, 'छह': 6, 'सात': 7, 'आठ': 8, 'नौ': 9, 'दस': 10,
  'એક': 1, 'બે': 2, 'ત્રણ': 3, 'ચાર': 4, 'પાંચ': 5, 'છ': 6, 'સાત': 7, 'આઠ': 8, 'નવ': 9, 'દસ': 10,
};

const isOff = (s: string) => /\b(off|hide|stop|close|disable|band|band karo|hatao|rok|roko)\b|बंद|रोक|હટાવો|બંધ|રોકો/i.test(s);

export function parseFeatureVoice(raw: string): FeatureAction | null {
  const s = stripWakeAndFiller(raw).replace(/[.!?।॥]+$/g, '').trim();
  const low = s.toLowerCase();
  if (!s) return null;

  // Mistake rule learning
  if (/(?:wrong (?:button|tab|click|option)|galat (?:button|click)|dobara mat|don'?t repeat|गलत बटन|ખોટું બટન)/i.test(low)) {
    return { kind: 'mistake', text: s };
  }

  // Floating orb
  if (/\b(?:floating )?orb\b|ઓર્બ|ओर्ब/i.test(low)) {
    return { kind: 'orb', on: !isOff(low) };
  }

  // Show numbers / tap number N
  if (/(?:show|hide|turn off|band) numbers?|numbers? (?:dikhao|batao|band|hatao|off)|नंबर दिखाओ|નંબર બતાવો/i.test(low)) {
    return { kind: 'numbers', on: !isOff(low) };
  }
  const numHit = low.match(/^(?:tap|click|press|select)?\s*(?:on )?(?:number|no\.?|नंबर|નંબર)\s+(\S+)/iu);
  if (numHit) {
    const rawNum = numHit[1];
    const n = SMALL_NUMS[rawNum] ?? (/^\d+$/.test(rawNum) ? Number(rawNum) : NaN);
    if (Number.isInteger(n) && n >= 1 && n <= 48) return { kind: 'tapNumber', number: n };
  }

  // Tap by name ("tap settings", "click search") — only when explicitly framed as tap/click
  const tapNamed = s.match(/^(?:tap|click)\s+(?:on\s+)?(?:the\s+)?(.{2,40})$/i);
  if (tapNamed && !/^(?:here|there|cursor|it|this|that|number)\b/i.test(tapNamed[1])) {
    return { kind: 'tapName', name: tapNamed[1].trim() };
  }

  // Auto-skip ads
  if (/(?:auto[- ]?)?skip ads?|ad skip|विज्ञापन छोड़/i.test(low)) {
    if (/\b(?:now|this)\b/i.test(low)) return { kind: 'skipAdNow' };
    return { kind: 'skipAds', on: !isOff(low) };
  }

  // Reels / Shorts Pilot
  if (/(?:reels?|shorts?)(?: auto)?(?: pilot| scroll| mode)?/i.test(low)) {
    return { kind: 'reels', on: !isOff(low) };
  }

  // Auto-scroll
  if (/(?:stop|pause|band|roko|off)\s+(?:auto[- ]?)?scroll|scroll\s+(?:stop|off|band|roko)|(?:ऑटो[- ]?स्क्रॉल|ઑટો[- ]?સ્ક્રોલ)\s*(?:रोको|बंद|રોકો|બંધ)/i.test(low)) {
    return { kind: 'scroll', direction: 'stop' };
  }
  if (/(?:auto[- ]?)?scroll|ऑटो[- ]?स्क्रॉल|ઑટો[- ]?સ્ક્રોલ/i.test(low)) {
    if (/\bup\b|ऊपर|ઉપર/i.test(low)) return { kind: 'scroll', direction: 'up' };
    if (/\bleft\b/i.test(low)) return { kind: 'scroll', direction: 'left' };
    if (/\bright\b/i.test(low)) return { kind: 'scroll', direction: 'right' };
    return { kind: 'scroll', direction: 'down' };
  }

  // Pointer cursor
  if (/tap (?:here|at cursor)|yahan (?:par )?(?:click|tap)|यहाँ क्लिक|અહીં ક્લિક/i.test(low)) {
    return { kind: 'cursor', mode: 'tap' };
  }
  if (/(?:pointer )?cursor|कर्सर|કર્સર/i.test(low)) {
    return { kind: 'cursor', mode: isOff(low) ? 'hide' : 'show' };
  }

  // Macros
  if (/focus mode|study mode|deep work|फोकस मोड/i.test(low)) return { kind: 'macro', id: 'builtin_focus' };
  if (/cinema mode|movie mode|सिनेमा मोड/i.test(low)) return { kind: 'macro', id: 'builtin_cinema' };
  if (/night (?:mode|wind[- ]?down)|bedtime mode|नाइट मोड/i.test(low)) return { kind: 'macro', id: 'builtin_night' };
  if (/clean desk|clear workspace|क्लीन डेस्क/i.test(low)) return { kind: 'macro', id: 'builtin_clean' };

  // Window controls
  if (/split[- ]?screen/i.test(low)) return { kind: 'window', action: 'split_screen' };
  if (/(?:full[- ]?screen|exit split)/i.test(low)) return { kind: 'window', action: 'maximize' };
  if (/^(?:open |show )?recents?(?: apps)?$/i.test(low)) return { kind: 'window', action: 'recents' };
  if (/^(?:open |show )?quick settings$/i.test(low)) return { kind: 'window', action: 'quick_settings' };
  if (/^lock (?:the )?(?:screen|phone)$/i.test(low)) return { kind: 'window', action: 'lock' };

  // Device status / flashlight toggle fallback
  if (/(?:device|phone|system) status|free storage|how much storage/i.test(low)) return { kind: 'deviceState' };
  if (/^toggle (?:the )?(?:torch|flashlight)$/i.test(low)) return { kind: 'torch' };

  // Memory DB
  if (/^(?:show|list|read) (?:my )?(?:memory|memories|saved facts)$/i.test(low)) return { kind: 'memoryList' };
  const remMatch = s.match(/^remember\s+([a-z0-9 _-]{2,32})\s+is\s+(.{1,120})$/i);
  if (remMatch) return { kind: 'memorySave', key: remMatch[1].trim(), value: remMatch[2].trim() };

  // Briefing & headlines
  if (/(?:top |latest )?headlines|news briefing|morning briefing/i.test(low)) return { kind: 'briefing' };

  // File & photo pickers
  if (/(?:open |pick )?(?:a )?file(?:s| picker)?|open document picker/i.test(low)) return { kind: 'pickFile' };
  if (/(?:open |pick )?(?:a )?photo(?: picker)?/i.test(low)) return { kind: 'pickPhoto' };

  // Screen text / OCR adapter
  if (/read (?:this |the )?screen|screen text|run ocr/i.test(low)) return { kind: 'readScreen' };

  // Hardware & custom neural TTS server checks
  if (/(?:live )?voice (?:hardware )?check|check (?:echo|mic) hardware/i.test(low)) return { kind: 'voiceCheck' };
  if (/(?:check |status )?(?:custom |neural )?tts server/i.test(low)) return { kind: 'ttsServerCheck' };

  return null;
}

export async function runFeatureVoice(action: FeatureAction, accentHex: string, orbStyle: 'neural' | 'classic'): Promise<string> {
  switch (action.kind) {
    case 'orb': {
      const r = await setFloatingOrb(action.on, accentHex, orbStyle);
      if (action.on && r.needsPermission) return 'Please allow Display over other apps in Android settings.';
      return action.on ? 'Floating orb turned on.' : 'Floating orb turned off.';
    }
    case 'numbers': {
      const r = await toggleShowNumbers();
      if (!r) return 'Enable Aura Pilot in Android Accessibility settings first.';
      return r.on ? 'Show Numbers turned on.' : 'Show Numbers turned off.';
    }
    case 'tapNumber':
      return tapNumber(action.number);
    case 'tapName':
      return tapByName(action.name);
    case 'skipAds': {
      const r = await setAutoSkipAds(action.on);
      return r.enabled ? 'Auto-Skip Ads turned on.' : 'Auto-Skip Ads turned off.';
    }
    case 'skipAdNow':
      return trySkipAd();
    case 'scroll': {
      if (action.direction === 'stop') {
        await stopAutoScroll();
        return 'Auto-Scroll stopped.';
      }
      const r = await setAutoScroll(action.direction);
      return r.running ? `Auto-Scrolling ${action.direction}. Touch the screen to pause.` : 'Enable Aura Pilot in Accessibility first.';
    }
    case 'reels': {
      const r = await setReelsPilot(action.on, 15);
      return action.on ? (r.running ? 'Reels Pilot started.' : 'Enable Aura Pilot in Accessibility first.') : 'Reels Pilot stopped.';
    }
    case 'cursor':
      if (action.mode === 'hide') { await hideCursor(); return 'Pointer cursor hidden.'; }
      if (action.mode === 'tap') return tapAtCursor();
      await moveCursor(500, 500);
      return 'Pointer cursor shown.';
    case 'macro':
      return runMacro(action.id);
    case 'window':
      return windowAction(action.action);
    case 'torch':
      return (await toggleTorch()).said;
    case 'deviceState': {
      const d = await getDeviceState();
      return d ? `Battery ${d.batteryPercent}%${d.charging ? ', charging' : ''}. ${d.wifi ? 'Wi-Fi' : d.connected ? 'Mobile data' : 'Offline'}. Volume ${d.volumePercent}%. Free storage ${d.freeStorageGb} GB.` : 'Unable to read device status.';
    }
    case 'memoryList': {
      const facts = await listFacts();
      return facts.length ? facts.slice(0, 4).map((f) => `${f.key}: ${f.value}`).join('. ') : 'No saved memory facts yet.';
    }
    case 'memorySave':
      return (await rememberFact('note', action.key, action.value)).said;
    case 'briefing': {
      const [b, h] = await Promise.all([getBriefing(), getHeadlines()]);
      return [b, ...h.slice(0, 3)].filter(Boolean).join('. ') || 'Unable to load briefing.';
    }
    case 'pickFile':
      return openDocumentPicker();
    case 'pickPhoto':
      return openPhotoPicker();
    case 'readScreen': {
      const [st, txt] = await Promise.all([getOcrStatus(), readScreenText()]);
      return st && !st.mlKitBundled ? `${txt} (ML Kit image OCR not bundled.)` : txt;
    }
    case 'voiceCheck': {
      const c = await getLiveVoiceCapabilities();
      return c ? `16 kHz audio. Echo cancel: ${c.aecAvailable ? 'yes' : 'no'}. Noise suppress: ${c.nsAvailable ? 'yes' : 'no'}. Auto gain: ${c.agcAvailable ? 'yes' : 'no'}.` : 'Unable to check audio hardware.';
    }
    case 'ttsServerCheck': {
      const r = await checkNeuralTtsServer();
      return r.url ? (r.reachable ? `Neural TTS connected at ${r.url}.` : `Neural TTS offline at ${r.url}.`) : 'No custom neural TTS server configured.';
    }
    case 'mistake': {
      const r = await saveMistakeCorrection(action.text);
      return r.saved ? `Saved mistake rule: ${r.summary}` : 'No recent tap found to correct.';
    }
  }
}
