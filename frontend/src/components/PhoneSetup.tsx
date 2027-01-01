import { useEffect, useState } from 'react';
import { ArrowLeft, Check, KeyRound, Monitor, Smartphone, X } from 'lucide-react';
import { cloudNames, copyPcKeys, errorText, forgetPaidPcKeys, FREE, gemmaDelete, gemmaGet, gemmaPause, gemmaResume, gemmaState, gemmaSwitch, keyOwner, openKeyPage, pasteKey, pcKeys, tryKey, type GemmaState, type OfflineModelInfo, type Paid, type Provider } from '../lib/brain';
import type { PhoneLink } from '../lib/phone';

export type SetupStep = 'start' | 'key' | 'gemma';
const NAMES: Record<Provider, string> = { openrouter: 'OpenRouter', nvidia: 'NVIDIA', google: 'Google', claude: 'Claude', openai: 'OpenAI' };
const BRAINS: (Provider | 'other')[] = ['openrouter', 'nvidia', 'google', 'claude', 'openai', 'other'];
const SIGN_IN: Record<Provider, string> = {
  openrouter: 'It’s free, no card needed.',
  nvidia: 'It’s free; it may ask for your phone number.',
  google: 'It’s free, no card needed, and good with photos. On the free plan Google may use what you send to improve its products. If you turned on billing there, it costs you.',
  claude: 'You pay Anthropic for what you use.',
  openai: 'You pay OpenAI for what you use.',
};
const MAKE: Record<Provider, string> = { openrouter: 'Create Key', nvidia: 'Generate API Key', google: 'Create API key', claude: 'Create Key', openai: 'Create new secret key' };

/** Gemma's download, looked at every second. */
export function useGemma(): GemmaState | null {
  const [gemma, setGemma] = useState<GemmaState | null>(null);
  useEffect(() => {
    const look = () => void gemmaState().then(setGemma);
    look();
    const id = setInterval(look, 1000);
    return () => clearInterval(id);
  }, []);
  return gemma;
}

/** First run on the phone: three ways, none needs the others. Later the same steps are pages in Settings. */
export function PhoneSetup(p: { link: PhoneLink; step: SetupStep; onStep: (s: SetupStep) => void; onSave: (l: PhoneLink) => void; onScan: () => void; onClose: () => void }) {
  const { link, step, onStep: setStep } = p;
  const gemma = useGemma();
  const clouds = cloudNames(link);
  const ready = clouds.length > 0 || gemma?.state === 'ready';
  return (
    <div className="pu" role="dialog" aria-modal="true" aria-label="Set up Aura">
      <header>
        {step === 'start' ? <span /> : <button className="ph-ico" onClick={() => setStep('start')} aria-label="Back"><ArrowLeft size={24} /></button>}
        <button className="ph-ico" onClick={p.onClose} aria-label="Close setup"><X size={24} /></button>
      </header>
      {step === 'start' && (
        <>
          <h2>How should I think?</h2>
          <p>Pick one. Each has a free way, and you can add the others later.</p>
          <button className="pu-way" onClick={p.onScan}>
            <Monitor size={26} aria-hidden />
            <span><b>Link my PC</b><small>Already use Aura there? Scan its code. Your AI keys and OmniRoute come along.</small></span>
          </button>
          <button className="pu-way" onClick={() => setStep('key')}>
            {clouds.length ? <Check size={26} aria-hidden /> : <KeyRound size={26} aria-hidden />}
            <span><b>AI key</b><small>{clouds.length ? `Ready: ${clouds.join(', ')}` : 'Free from OpenRouter, NVIDIA or Google. Or your own Claude or OpenAI.'}</small></span>
          </button>
          <button className="pu-way" onClick={() => setStep('gemma')}>
            {gemma?.state === 'ready' ? <Check size={26} aria-hidden /> : <Smartphone size={26} aria-hidden />}
            <span><b>On this phone</b><small>{gemma?.state === 'ready' ? 'Ready: Google Gemma' : 'Google Gemma. No key, private, works offline. 2.5 GB.'}</small></span>
          </button>
          <button className={ready ? 'jv-reset jv-go' : 'jv-reset'} onClick={p.onClose}>{ready ? 'Done' : 'Later'}</button>
        </>
      )}
      {step === 'key' && (
        <>
          <h2>Your AI keys</h2>
          <KeyStep link={link} onSave={p.onSave} />
        </>
      )}
      {step === 'gemma' && (
        <>
          <h2>Gemma on this phone</h2>
          <GemmaStep link={link} gemma={gemma} onSave={p.onSave} onDone={() => setStep('start')} />
        </>
      )}
      <style>{SETUP_CSS}</style>
    </div>
  );
}

/** Every AI service in its own section: its key, and a switch once it has one. A paid one asks before it goes on. */
export function KeyStep({ link, onSave }: { link: PhoneLink; onSave: (l: PhoneLink) => void }) {
  const [open, setOpen] = useState<Provider | null>(null);
  const [asking, setAsking] = useState<Paid | null>(null);
  const [key, setKey] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [paidBusy, setPaidBusy] = useState(false);
  const [paidNote, setPaidNote] = useState('');
  const pc = pcKeys();
  const show = (p: Provider | null) => (setOpen(p), setKey(''), setNote(''));

  const add = async (raw: string) => {
    const k = raw.trim();
    const owner = keyOwner(k);
    setKey(k);
    if (!owner) return setNote('That isn’t an AI key. Keys start like this: OpenRouter sk-or-, NVIDIA nvapi-, Google AQ. or AIza, Claude sk-ant-api, OpenAI sk-proj-.');
    setBusy(true);
    setNote('Checking…');
    const problem = await tryKey(link, owner, k);
    setBusy(false);
    if (problem) return setNote(problem);
    onSave({ ...link, [owner]: k });
    show(null);
    if (!FREE.includes(owner)) setAsking(owner as Paid);
  };
  const flip = (b: Provider | 'other', on: boolean) => {
    if (FREE.includes(b as Provider)) onSave({ ...link, off: on ? link.off.filter((x) => x !== b) : [...link.off, b as Provider] });
    else if (on) {
      setPaidNote('');
      setAsking(b as Paid);
    } else {
      forgetPaidPcKeys();
      onSave({ ...link, paid: '' });
    }
  };
  const enablePaid = async (b: Paid) => {
    setPaidNote('');
    const cur = pcKeys();
    const hasOwn = b === 'other' ? !!link.cloudKey : !!link[b];
    const hasCopied = b === 'other' ? !!cur.other : !!cur[b];
    if (!hasOwn && !hasCopied) {
      if (!link.address || !link.key) {
        return setPaidNote('Link your PC first to copy its key, or add one below.');
      }
      setPaidBusy(true);
      const ok = await copyPcKeys(link.address, link.key, true);
      setPaidBusy(false);
      const latest = pcKeys();
      const copied = ok && (b === 'other' ? !!latest.other : !!latest[b]);
      if (!copied) {
        return setPaidNote(`Connect to your PC first to copy its ${b === 'other' ? 'AI' : NAMES[b]} key, or add one below.`);
      }
    }
    onSave({ ...link, paid: b });
    setAsking(null);
  };

  return (
    <>
      <p>Free ones take turns when one is busy. A paid one is used only while you switch it on, and it then answers first.</p>
      {BRAINS.map((b) => {
        const free = FREE.includes(b as Provider);
        const pcHasAvail = !free && !!pc.paid_available?.includes(b as Paid);
        const mine = b === 'other' ? link.cloudKey : link[b];
        const hasCopied = !!(mine || pc[b]);
        const has = hasCopied || pcHasAvail;
        if (b === 'other' && !has) return null; // added in Settings, AI and keys, "Another AI"
        const name = b === 'other' ? 'Another AI' : NAMES[b];
        const on = hasCopied && (free ? !link.off.includes(b as Provider) : link.paid === b);
        const keySource = mine ? 'Key added' : pc[b] ? 'Key from your PC' : 'Key on your PC';
        return (
          <section key={b} className="pu-ai" aria-label={name}>
            <div>
              <button onClick={() => b !== 'other' && show(open === b ? null : b)} aria-expanded={open === b}>
                <b>{name}</b>
                <small>{free ? 'Free' : 'Paid'} · {!has ? 'Add a key' : `${keySource}, ${on ? 'on' : 'off'}`}</small>
              </button>
              {has && <input type="checkbox" role="switch" checked={on} onChange={(e) => flip(b, e.target.checked)} aria-label={`Use ${name}`} />}
            </div>
            {asking === b && (
              <div className="pu-cost" role="alertdialog" aria-label={`Use ${name}?`}>
                <p><b>This will cost you money.</b> {name} is a paid API: every answer is charged to your account there. Make sure you have enough credits.</p>
                <button className="jv-reset jv-go" disabled={paidBusy} onClick={() => void enablePaid(b as Paid)}>
                  {paidBusy ? 'Copying key from PC…' : `Yes, use ${name}`}
                </button>
                <button className="jv-reset" disabled={paidBusy} onClick={() => (setAsking(null), setPaidNote(''))}>Keep it off</button>
                {paidNote && <p role="status">{paidNote}</p>}
              </div>
            )}
            {open === b && (
              <>
                <ol>
                  <li>
                    Open {name} and sign in. {SIGN_IN[b]}
                    <button className="jv-reset jv-go" onClick={() => void openKeyPage(b).catch((e) => setNote(errorText(e)))}>Open {name}</button>
                  </li>
                  <li>Tap <b>{MAKE[b]}</b>, give it any name, then copy the key.</li>
                  <li>
                    Come back here and paste it.
                    <button className="jv-reset jv-go" disabled={busy} onClick={() => void pasteKey().then(add).catch((e) => setNote(errorText(e)))}>Paste my key</button>
                  </li>
                </ol>
                <form onSubmit={(e) => (e.preventDefault(), void add(key))}>
                  <input type="password" value={key} onChange={(e) => setKey(e.target.value)} placeholder="Or type it here" aria-label="AI key" autoComplete="off" />
                  {key && <button className="jv-reset" disabled={busy}>Add</button>}
                </form>
                <p role="status">{note || 'The key stays on this phone and goes only to that service.'}</p>
                {mine && <button className="jv-reset" onClick={() => (onSave({ ...link, [b]: '', paid: link.paid === b ? '' : link.paid }), show(null))}>Remove this key</button>}
              </>
            )}
          </section>
        );
      })}
    </>
  );
}

const FALLBACK_MODELS: OfflineModelInfo[] = [
  { id: 'qwen3-0.6b-lite', family: 'Qwen', displayName: 'Qwen 3 · 0.6B Fast', description: 'Fastest everyday offline replies.', sizeLabel: '328 MB', totalBytes: 343_490_560, minRamGb: 4, supportsVision: false, lowRam: false, bytes: 0, done: 0, state: 'none', error: '' },
  { id: 'qwen3-0.6b', family: 'Qwen', displayName: 'Qwen 3 · 0.6B', description: 'Sharper Qwen 3 quality for compact offline chat.', sizeLabel: '585 MB', totalBytes: 613_722_264, minRamGb: 4, supportsVision: false, lowRam: false, bytes: 0, done: 0, state: 'none', error: '' },
  { id: 'qwen2.5-1.5b', family: 'Qwen', displayName: 'Qwen 2.5 · 1.5B', description: 'Stronger multilingual, Hindi & Hinglish reasoning.', sizeLabel: '1.49 GB', totalBytes: 1_597_922_856, minRamGb: 6, supportsVision: false, lowRam: false, bytes: 0, done: 0, state: 'none', error: '' },
  { id: 'gemma-4-e2b', family: 'Gemma', displayName: 'Gemma 4 · E2B', description: 'Google Gemma 4 with text & camera vision support.', sizeLabel: '2.48 GB', totalBytes: 2_481_831_936, minRamGb: 6, supportsVision: true, lowRam: false, bytes: 0, done: 0, state: 'none', error: '' },
];

export function GemmaStep({ link, gemma, onSave, onDone }: { link: PhoneLink; gemma: GemmaState | null; onSave: (l: PhoneLink) => void; onDone?: () => void }) {
  const [note, setNote] = useState('');
  const [confirmMeteredFor, setConfirmMeteredFor] = useState<string | null>(null);
  const models = gemma?.models?.length ? gemma.models : FALLBACK_MODELS;
  const activeId = gemma?.activeModelId || models.find((m) => m.state === 'ready')?.id || '';
  const anyReady = models.some((m) => m.state === 'ready');

  const startDl = (m: OfflineModelInfo, allowMetered: boolean) => {
    setNote('');
    setConfirmMeteredFor(null);
    void gemmaGet(allowMetered, m.id).catch((e) => {
      const msg = errorText(e);
      if (msg === 'METERED_CONFIRM_REQUIRED') setConfirmMeteredFor(m.id);
      else setNote(msg);
    });
  };
  const resumeDl = (m: OfflineModelInfo, allowMetered: boolean) => {
    setNote('');
    setConfirmMeteredFor(null);
    void gemmaResume(allowMetered, m.id).catch((e) => {
      const msg = errorText(e);
      if (msg === 'METERED_CONFIRM_REQUIRED') setConfirmMeteredFor(m.id);
      else setNote(msg);
    });
  };

  return (
    <>
      <p>Run private AI models directly on this phone with zero internet. Choose a lighter Qwen model for speed or Gemma 4 for vision + richer replies.</p>

      {anyReady && (
        <label className="pu-check">
          <input type="checkbox" checked={link.gemmaFirst} onChange={(e) => onSave({ ...link, gemmaFirst: e.target.checked })} />
          <span><b>Always use offline model first</b><small>Off: steps in when there is no internet or no cloud key.</small></span>
        </label>
      )}

      {models.map((m) => {
        const pct = Math.min(100, Math.round(m.done * 100));
        const mbDone = Math.round(m.bytes / 1_000_000);
        const mbTotal = Math.round(m.totalBytes / 1_000_000);
        const isActive = m.state === 'ready' && activeId === m.id;
        const askingMetered = confirmMeteredFor === m.id;
        const busyOther = !!gemma?.downloadingModelId && gemma.downloadingModelId !== m.id;
        return (
          <section key={m.id} className="pu-ai" style={{ padding: '14px 18px', gap: 10 }}>
            <div>
              <div style={{ flex: 1 }}>
                <b>{m.displayName}{isActive ? ' · Active' : ''}</b>
                <small>{m.sizeLabel} · {m.minRamGb} GB RAM{m.supportsVision ? ' · Vision' : ' · Text'}</small>
                <small>{m.description}</small>
              </div>
            </div>
            {m.lowRam && m.state !== 'ready' && (
              <p className="pu-warn" style={{ fontSize: 13 }}>May run slowly on this device (recommends {m.minRamGb} GB RAM).</p>
            )}
            {askingMetered && (
              <div className="pu-cost">
                <p><b>Mobile data / metered network detected.</b> {m.displayName} is <b>{m.sizeLabel}</b> ({Math.max(1, mbTotal - mbDone)} MB left). Download on mobile data?</p>
                <button className="jv-reset jv-go" onClick={() => (m.state === 'paused' ? resumeDl(m, true) : startDl(m, true))}>
                  {m.state === 'paused' ? `Resume on mobile data` : `Download (${m.sizeLabel})`}
                </button>
                <button className="jv-reset" onClick={() => setConfirmMeteredFor(null)}>Wait for Wi‑Fi</button>
              </div>
            )}
            {(m.state === 'none' || m.state === 'failed') && !askingMetered && (
              <>
                {m.error && <p className="pu-warn" role="alert" style={{ fontSize: 13 }}>{m.error}</p>}
                <button
                  className="jv-reset jv-go"
                  disabled={busyOther}
                  onClick={() => (gemma?.isMetered ? setConfirmMeteredFor(m.id) : startDl(m, false))}
                >
                  {m.state === 'failed' ? `Retry (${Math.max(1, mbTotal - mbDone)} MB left)` : `Download (${m.sizeLabel})`}
                </button>
              </>
            )}
            {(m.state === 'loading' || m.state === 'waiting' || m.state === 'checking') && (
              <>
                <progress max={100} value={m.state === 'checking' ? 100 : pct} aria-label={`${m.displayName} download`} />
                <p role="status" style={{ fontSize: 13 }}>
                  {m.state === 'checking' ? 'Verifying checksum…' : `${pct}% (${mbDone} / ${mbTotal} MB)`}
                </p>
                {m.state === 'loading' && (
                  <button className="jv-reset" onClick={() => void gemmaPause(m.id).catch((e) => setNote(errorText(e)))}>Pause</button>
                )}
              </>
            )}
            {m.state === 'paused' && !askingMetered && (
              <>
                <progress max={100} value={pct} aria-label={`${m.displayName} paused`} />
                <p role="status" style={{ fontSize: 13 }}>Paused at {pct}% ({mbDone} / ${mbTotal} MB).</p>
                <button className="jv-reset jv-go" disabled={busyOther} onClick={() => (gemma?.isMetered ? setConfirmMeteredFor(m.id) : resumeDl(m, false))}>Resume</button>
              </>
            )}
            {m.state === 'ready' && !isActive && (
              <button className="jv-reset jv-go" onClick={() => void gemmaSwitch(m.id).catch((e) => setNote(errorText(e)))}>Use this model</button>
            )}
            {m.state !== 'none' && m.state !== 'checking' && (
              <button className="jv-reset" onClick={() => (setConfirmMeteredFor(null), void gemmaDelete(m.id))}>
                {m.state === 'ready' ? `Delete (frees ${m.sizeLabel})` : 'Cancel & delete partial file'}
              </button>
            )}
          </section>
        );
      })}
      {onDone && anyReady && <button className="jv-reset jv-go" onClick={onDone}>Done</button>}
      <p role="alert">{note}</p>
    </>
  );
}

export const SETUP_CSS = `
.pu{position:absolute;inset:0;z-index:11;display:flex;flex-direction:column;gap:16px;overflow-y:auto;padding:max(env(safe-area-inset-top),36px) 20px max(env(safe-area-inset-bottom),28px);background:rgba(5, 13, 28, 0.96);color:var(--text);font:400 16px/1.45 "Geist Variable",sans-serif}
.pu>header{display:flex;justify-content:space-between;flex:none}
.pu h2{margin:0 0 -4px;font-size:32px;font-weight:300;line-height:1.15;letter-spacing:-.02em}
.pu p{margin:0;color:var(--muted)}.pu p:empty{display:none}.pu .pu-warn{color:#ffb4a0}
.pu-way{display:flex;align-items:center;gap:18px;flex:none;min-height:96px;padding:18px 20px;border:1px solid var(--edge);border-radius:28px;background:rgba(10, 26, 52, 0.62);color:var(--text);text-align:left;font:inherit}
.pu-way:active{background:#2c1010}.pu-way svg{flex:none;color:var(--acc)}
.pu b{font-weight:500}.pu-way b{font-size:18px}.pu small{display:block;margin-top:2px;font-size:15px;line-height:1.4;color:var(--muted)}
.pu .jv-reset{flex:none;width:100%;min-height:52px;border:1px solid var(--edge);border-radius:26px;background:none;color:var(--text);font:500 16px "Geist Variable",sans-serif}
.pu .jv-go{border-color:var(--acc);background:color-mix(in srgb,var(--acc) 22%,transparent)}.pu .jv-reset:disabled{opacity:.5}
.pu-ai{flex:none;display:flex;flex-direction:column;gap:16px;padding:6px 20px;border:1px solid var(--edge);border-radius:28px;background:rgba(10, 26, 52, 0.62)}
.pu-ai>div:first-child{display:flex;align-items:center;gap:16px}.pu-ai>div:first-child>button{flex:1;min-height:60px;padding:0;border:0;background:none;color:var(--text);text-align:left;font:inherit}
.pu-ai>:last-child:not(:first-child){margin-bottom:14px}.pu-cost{display:flex;flex-direction:column;gap:12px}.pu-cost p{color:#ffb4a0}
.pu ol{margin:0;padding:0;list-style:none;counter-reset:s;display:flex;flex-direction:column;gap:18px}
.pu li{position:relative;padding-left:42px;counter-increment:s}
.pu li::before{content:counter(s);position:absolute;left:0;top:-3px;width:28px;height:28px;border-radius:50%;background:rgba(255,255,255,.1);text-align:center;font-size:15px;line-height:28px}
.pu li .jv-reset{margin-top:12px}
.pu form{display:flex;gap:10px}.pu form .jv-reset{width:auto;padding:0 22px}
.pu input[type=password]{flex:1;min-width:0;height:52px;padding:0 18px;border:1px solid var(--edge);border-radius:26px;background:rgba(10, 26, 52, 0.62);color:var(--text);font:inherit}
.pu progress{width:100%;height:8px;accent-color:var(--acc)}
.pu-check{display:flex;gap:16px;align-items:center;min-height:56px}.pu-check input{flex:none;width:24px;height:24px;accent-color:var(--acc)}
`;
