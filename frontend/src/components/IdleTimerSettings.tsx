import { useCallback, useEffect, useState } from 'react';
import { Clock, Moon, Play } from 'lucide-react';
import { authHeaders } from '../lib/api';

interface IdlePrefs {
  enabled: boolean;
  minutes: number;
  quiet_enabled: boolean;
  quiet_start: string;
  quiet_end: string;
  message: string;
}

const DEFAULT_PREFS: IdlePrefs = {
  enabled: false,
  minutes: 30,
  quiet_enabled: true,
  quiet_start: '22:00',
  quiet_end: '08:00',
  message: 'Hey, still around? Let me know if you need anything.',
};

export function IdleTimerSettings() {
  const [prefs, setPrefs] = useState<IdlePrefs>(DEFAULT_PREFS);
  const [quietNow, setQuietNow] = useState(false);
  const [savedMsg, setSavedMsg] = useState('');
  const [testing, setTesting] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    try {
      const r = await fetch('/v1/ultron/idle', { headers: authHeaders() });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      const d = await r.json();
      if (d.prefs) setPrefs(d.prefs);
      setQuietNow(Boolean(d.quiet_now));
      setError('');
    } catch (e: any) {
      setError(e?.message || 'Could not load idle timer settings');
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const persist = async (next: IdlePrefs) => {
    setPrefs(next);
    setError('');
    setSavedMsg('');
    try {
      const r = await fetch('/v1/ultron/idle', {
        method: 'POST',
        headers: authHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify(next),
      });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      const d = await r.json();
      if (d.prefs) setPrefs(d.prefs);
      setQuietNow(Boolean(d.quiet_now));
      setSavedMsg('Saved');
      setTimeout(() => setSavedMsg(''), 1800);
    } catch (e: any) {
      setError(e?.message || 'Failed to save idle timer settings');
    }
  };

  const testCheckIn = async () => {
    setTesting(true);
    setError('');
    try {
      const r = await fetch('/v1/ultron/speak', {
        method: 'POST',
        headers: authHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({ text: prefs.message || DEFAULT_PREFS.message }),
      });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      const blob = await r.blob();
      const url = URL.createObjectURL(blob);
      const audio = new Audio(url);
      audio.onended = () => URL.revokeObjectURL(url);
      await audio.play();
    } catch (e: any) {
      setError(e?.message || 'Could not play test check-in');
    } finally {
      setTesting(false);
    }
  };

  return (
    <div className="space-y-3">
      {error && (
        <div
          className="px-3 py-2 rounded-lg text-xs"
          style={{ background: 'rgba(255, 107, 107, 0.12)', border: '1px solid rgba(255, 107, 107, 0.35)', color: 'var(--color-error)' }}
        >
          {error}
        </div>
      )}

      {/* Enable toggle (off by default) */}
      <div
        className="flex items-center justify-between px-3.5 py-2.5 rounded-xl"
        style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-border)' }}
      >
        <div className="flex items-center gap-2.5">
          <Clock size={15} style={{ color: 'var(--color-accent)' }} />
          <div>
            <div className="text-sm font-medium" style={{ color: 'var(--color-text)' }}>
              Idle check-in (speak first)
            </div>
            <div className="text-[11px]" style={{ color: 'var(--color-text-tertiary)' }}>
              Off by default. When enabled, Aura checks in after you’ve been idle while the HUD is open.
            </div>
          </div>
        </div>
        <button
          type="button"
          role="switch"
          aria-checked={prefs.enabled}
          onClick={() => void persist({ ...prefs, enabled: !prefs.enabled })}
          className="w-11 h-6 rounded-full transition-colors relative cursor-pointer shrink-0"
          style={{ background: prefs.enabled ? 'var(--color-accent)' : 'var(--color-disabled-bg)' }}
        >
          <span
            className="absolute top-0.5 left-0.5 w-5 h-5 rounded-full bg-white transition-transform"
            style={{ transform: prefs.enabled ? 'translateX(20px)' : 'translateX(0)' }}
          />
        </button>
      </div>

      {/* Interval + quiet hours */}
      <div
        className="grid grid-cols-1 md:grid-cols-2 gap-3 p-3.5 rounded-xl"
        style={{ background: 'var(--color-surface)', border: '1px solid var(--color-border)', opacity: prefs.enabled ? 1 : 0.7 }}
      >
        <div className="flex flex-col gap-1">
          <label className="text-[11px]" style={{ color: 'var(--color-text-secondary)' }}>
            Speak after idle (minutes)
          </label>
          <div className="flex gap-2">
            <input
              type="number"
              min={1}
              max={480}
              value={prefs.minutes}
              onChange={(e) => setPrefs({ ...prefs, minutes: Math.max(1, Math.min(480, Number(e.target.value) || 1)) })}
              onBlur={() => void persist(prefs)}
              className="w-24 px-3 py-1.5 rounded-lg text-xs outline-none"
              style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
            />
            <div className="flex flex-wrap gap-1">
              {[5, 15, 30, 60].map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => void persist({ ...prefs, minutes: m })}
                  className="px-2 py-1 rounded-lg text-[11px] cursor-pointer"
                  style={{
                    background: prefs.minutes === m ? 'var(--color-accent)' : 'var(--color-bg-tertiary)',
                    color: prefs.minutes === m ? 'var(--color-on-accent)' : 'var(--color-text-secondary)',
                    border: '1px solid var(--color-border)',
                  }}
                >
                  {m}m
                </button>
              ))}
            </div>
          </div>
        </div>

        <div className="flex flex-col gap-1">
          <div className="flex items-center justify-between">
            <label className="text-[11px] inline-flex items-center gap-1.5" style={{ color: 'var(--color-text-secondary)' }}>
              <Moon size={12} style={{ color: 'var(--color-accent)' }} />
              Quiet hours {quietNow && prefs.quiet_enabled ? '(active now)' : ''}
            </label>
            <button
              type="button"
              onClick={() => void persist({ ...prefs, quiet_enabled: !prefs.quiet_enabled })}
              className="text-[11px] px-2 py-0.5 rounded-md cursor-pointer"
              style={{
                background: prefs.quiet_enabled ? 'var(--color-accent-subtle)' : 'var(--color-bg-tertiary)',
                color: prefs.quiet_enabled ? 'var(--color-accent)' : 'var(--color-text-tertiary)',
                border: '1px solid var(--color-border)',
              }}
            >
              {prefs.quiet_enabled ? 'On' : 'Off'}
            </button>
          </div>
          <div className="flex items-center gap-2">
            <input
              type="time"
              value={prefs.quiet_start}
              disabled={!prefs.quiet_enabled}
              onChange={(e) => void persist({ ...prefs, quiet_start: e.target.value })}
              className="px-2.5 py-1.5 rounded-lg text-xs outline-none disabled:opacity-40"
              style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
            />
            <span className="text-xs" style={{ color: 'var(--color-text-tertiary)' }}>to</span>
            <input
              type="time"
              value={prefs.quiet_end}
              disabled={!prefs.quiet_enabled}
              onChange={(e) => void persist({ ...prefs, quiet_end: e.target.value })}
              className="px-2.5 py-1.5 rounded-lg text-xs outline-none disabled:opacity-40"
              style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
            />
          </div>
        </div>

        <div className="md:col-span-2 flex flex-col gap-1">
          <label className="text-[11px]" style={{ color: 'var(--color-text-secondary)' }}>
            Check-in message
          </label>
          <div className="flex gap-2">
            <input
              type="text"
              maxLength={300}
              value={prefs.message}
              onChange={(e) => setPrefs({ ...prefs, message: e.target.value })}
              onBlur={() => void persist(prefs)}
              className="flex-1 px-3 py-1.5 rounded-lg text-xs outline-none"
              style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
            />
            <button
              type="button"
              onClick={() => void testCheckIn()}
              disabled={testing}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg text-xs font-medium cursor-pointer shrink-0"
              style={{ background: 'var(--color-bg-tertiary)', color: 'var(--color-text)', border: '1px solid var(--color-border)' }}
            >
              <Play size={11} fill="currentColor" />
              {testing ? 'Playing...' : 'Test'}
            </button>
          </div>
          {savedMsg && <span className="text-[11px]" style={{ color: 'var(--color-success)' }}>{savedMsg}</span>}
        </div>
      </div>
    </div>
  );
}
