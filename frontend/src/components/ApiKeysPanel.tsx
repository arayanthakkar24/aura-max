import { useCallback, useEffect, useState } from 'react';
import { ArrowDown, ArrowUp, CheckCircle2, KeyRound, Plus, ShieldCheck, Trash2, XCircle, Zap } from 'lucide-react';
import { authHeaders } from '../lib/api';

type ProviderId = 'gemini' | 'groq' | 'openrouter' | 'custom';

interface SavedKey {
  id: string;
  provider: ProviderId;
  label: string;
  last4: string;
  base_url: string;
  model: string;
  enabled: boolean;
  encrypted: boolean;
}

interface ProviderMeta {
  label: string;
  base_url: string;
  default_model: string;
}

interface TestState {
  state: 'testing' | 'ok' | 'fail';
  message?: string;
}

const PROVIDER_OPTIONS: { id: ProviderId; name: string; hint: string }[] = [
  { id: 'gemini', name: 'Google Gemini', hint: 'AIza...' },
  { id: 'groq', name: 'Groq', hint: 'gsk_...' },
  { id: 'openrouter', name: 'OpenRouter', hint: 'sk-or-v1-...' },
  { id: 'custom', name: 'Custom OpenAI-compatible', hint: 'sk-...' },
];

export function ApiKeysPanel() {
  const [keys, setKeys] = useState<SavedKey[]>([]);
  const [providers, setProviders] = useState<Record<string, ProviderMeta>>({});
  const [encryption, setEncryption] = useState('local secure storage');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Form state
  const [provider, setProvider] = useState<ProviderId>('gemini');
  const [apiKey, setApiKey] = useState('');
  const [label, setLabel] = useState('');
  const [baseUrl, setBaseUrl] = useState('');
  const [model, setModel] = useState('');
  const [saving, setSaving] = useState(false);

  const [tests, setTests] = useState<Record<string, TestState>>({});

  const refresh = useCallback(async () => {
    try {
      const r = await fetch('/v1/keys', { headers: authHeaders() });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      const data = await r.json();
      setKeys(data.keys || []);
      setProviders(data.providers || {});
      if (data.storage?.encryption) setEncryption(data.storage.encryption);
      setError('');
    } catch (e: any) {
      setError(e?.message || 'Could not load saved API keys');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const handleAdd = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!apiKey.trim()) return;
    setSaving(true);
    setError('');
    try {
      const r = await fetch('/v1/keys', {
        method: 'POST',
        headers: authHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({
          provider,
          api_key: apiKey.trim(),
          label: label.trim(),
          base_url: provider === 'custom' ? baseUrl.trim() : '',
          model: model.trim(),
        }),
      });
      if (!r.ok) {
        const d = await r.json().catch(() => ({}));
        throw new Error(d.detail || `HTTP ${r.status}`);
      }
      setApiKey('');
      setLabel('');
      setModel('');
      if (provider === 'custom') setBaseUrl('');
      await refresh();
    } catch (err: any) {
      setError(err?.message || 'Failed to save API key');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id: string) => {
    setError('');
    try {
      const r = await fetch(`/v1/keys/${encodeURIComponent(id)}`, {
        method: 'DELETE',
        headers: authHeaders(),
      });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      setKeys((prev) => prev.filter((k) => k.id !== id));
    } catch (err: any) {
      setError(err?.message || 'Failed to delete key');
    }
  };

  const handleMove = async (index: number, delta: -1 | 1) => {
    const nextIdx = index + delta;
    if (nextIdx < 0 || nextIdx >= keys.length) return;
    const next = [...keys];
    [next[index], next[nextIdx]] = [next[nextIdx], next[index]];
    setKeys(next);
    try {
      const r = await fetch('/v1/keys/reorder', {
        method: 'POST',
        headers: authHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({ ids: next.map((k) => k.id) }),
      });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
    } catch {
      await refresh();
    }
  };

  const handleTest = async (id: string) => {
    setTests((prev) => ({ ...prev, [id]: { state: 'testing' } }));
    try {
      const r = await fetch(`/v1/keys/${encodeURIComponent(id)}/test`, {
        method: 'POST',
        headers: authHeaders(),
      });
      const data = await r.json();
      setTests((prev) => ({
        ...prev,
        [id]: { state: data.ok ? 'ok' : 'fail', message: data.message },
      }));
    } catch (err: any) {
      setTests((prev) => ({
        ...prev,
        [id]: { state: 'fail', message: err?.message || 'Test failed' },
      }));
    }
  };

  const handleToggle = async (k: SavedKey) => {
    try {
      const r = await fetch(`/v1/keys/${encodeURIComponent(k.id)}`, {
        method: 'PATCH',
        headers: authHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({ enabled: !k.enabled }),
      });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      setKeys((prev) => prev.map((item) => (item.id === k.id ? { ...item, enabled: !k.enabled } : item)));
    } catch (err: any) {
      setError(err?.message || 'Failed to update key');
    }
  };

  const meta = providers[provider];

  return (
    <div id="api-keys" className="space-y-4">
      <div
        className="flex items-start gap-2.5 px-3.5 py-2.5 rounded-xl text-xs"
        style={{
          background: 'var(--color-accent-subtle)',
          border: '1px solid var(--color-border)',
          color: 'var(--color-text-secondary)',
        }}
      >
        <ShieldCheck size={15} className="shrink-0 mt-0.5" style={{ color: 'var(--color-accent)' }} />
        <div>
          Stored securely on this device ({encryption}) outside the code repository. Only the last 4 characters are ever shown.
          Aura tries keys from <strong>#1 down</strong> and automatically falls over to the next key on failure or rate limit.
        </div>
      </div>

      {error && (
        <div
          className="px-3.5 py-2 rounded-lg text-xs"
          style={{ background: 'rgba(255, 107, 107, 0.12)', border: '1px solid rgba(255, 107, 107, 0.35)', color: 'var(--color-error)' }}
        >
          {error}
        </div>
      )}

      {/* Saved keys list */}
      <div className="space-y-2">
        {loading ? (
          <div className="text-xs py-3" style={{ color: 'var(--color-text-tertiary)' }}>Loading saved keys...</div>
        ) : keys.length === 0 ? (
          <div
            className="text-xs py-4 px-4 rounded-xl text-center"
            style={{ background: 'var(--color-input-bg)', border: '1px dashed var(--color-border)', color: 'var(--color-text-tertiary)' }}
          >
            No API keys added yet. Add Gemini, Groq, OpenRouter, or any custom OpenAI-compatible URL below.
          </div>
        ) : (
          keys.map((k, idx) => {
            const test = tests[k.id];
            const provName = providers[k.provider]?.label || k.provider;
            return (
              <div
                key={k.id}
                className="flex flex-wrap items-center gap-3 px-3.5 py-2.5 rounded-xl"
                style={{
                  background: 'var(--color-input-bg)',
                  border: '1px solid var(--color-border)',
                  opacity: k.enabled ? 1 : 0.55,
                }}
              >
                <span
                  className="text-[11px] font-mono font-semibold px-2 py-0.5 rounded-full"
                  style={{ background: 'var(--color-accent-subtle)', color: 'var(--color-accent)' }}
                >
                  #{idx + 1}
                </span>

                <div className="flex-1 min-w-[180px]">
                  <div className="flex items-center gap-2 text-sm font-medium" style={{ color: 'var(--color-text)' }}>
                    <KeyRound size={13} style={{ color: 'var(--color-accent)' }} />
                    <span>{k.label || provName}</span>
                    <span className="text-[11px] font-normal px-1.5 py-0.5 rounded" style={{ background: 'var(--color-bg-tertiary)', color: 'var(--color-text-secondary)' }}>
                      {provName}
                    </span>
                    <span className="text-xs font-mono" style={{ color: 'var(--color-text-tertiary)' }}>
                      ••••{k.last4}
                    </span>
                  </div>
                  <div className="text-[11px] mt-0.5 truncate" style={{ color: 'var(--color-text-tertiary)' }}>
                    {k.model || providers[k.provider]?.default_model || 'default model'}
                    {k.provider === 'custom' && k.base_url ? ` · ${k.base_url}` : ''}
                    {test?.state === 'ok' && (
                      <span className="ml-2 inline-flex items-center gap-1" style={{ color: 'var(--color-success)' }}>
                        <CheckCircle2 size={11} /> {test.message}
                      </span>
                    )}
                    {test?.state === 'fail' && (
                      <span className="ml-2 inline-flex items-center gap-1" style={{ color: 'var(--color-error)' }}>
                        <XCircle size={11} /> {test.message}
                      </span>
                    )}
                  </div>
                </div>

                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => void handleToggle(k)}
                    className="px-2 py-1 rounded-lg text-[11px] cursor-pointer"
                    style={{
                      background: k.enabled ? 'var(--color-accent-subtle)' : 'var(--color-bg-tertiary)',
                      color: k.enabled ? 'var(--color-accent)' : 'var(--color-text-tertiary)',
                      border: '1px solid var(--color-border)',
                    }}
                    title={k.enabled ? 'Disable key' : 'Enable key'}
                  >
                    {k.enabled ? 'On' : 'Off'}
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleTest(k.id)}
                    disabled={test?.state === 'testing'}
                    className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-[11px] font-medium cursor-pointer"
                    style={{
                      background: 'var(--color-bg-tertiary)',
                      color: 'var(--color-text)',
                      border: '1px solid var(--color-border)',
                    }}
                  >
                    <Zap size={11} />
                    {test?.state === 'testing' ? 'Testing...' : 'Test'}
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleMove(idx, -1)}
                    disabled={idx === 0}
                    className="p-1.5 rounded-lg cursor-pointer disabled:opacity-30"
                    style={{ background: 'var(--color-bg-tertiary)', color: 'var(--color-text)', border: '1px solid var(--color-border)' }}
                    aria-label="Move up"
                    title="Move up (higher priority)"
                  >
                    <ArrowUp size={12} />
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleMove(idx, 1)}
                    disabled={idx === keys.length - 1}
                    className="p-1.5 rounded-lg cursor-pointer disabled:opacity-30"
                    style={{ background: 'var(--color-bg-tertiary)', color: 'var(--color-text)', border: '1px solid var(--color-border)' }}
                    aria-label="Move down"
                    title="Move down (lower priority)"
                  >
                    <ArrowDown size={12} />
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleDelete(k.id)}
                    className="p-1.5 rounded-lg cursor-pointer"
                    style={{ background: 'rgba(255, 107, 107, 0.12)', color: 'var(--color-error)', border: '1px solid rgba(255, 107, 107, 0.25)' }}
                    aria-label="Delete key"
                    title="Delete key"
                  >
                    <Trash2 size={12} />
                  </button>
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* Add key form */}
      <form
        onSubmit={handleAdd}
        className="grid grid-cols-1 md:grid-cols-2 gap-2.5 p-3.5 rounded-xl"
        style={{ background: 'var(--color-surface)', border: '1px solid var(--color-border)' }}
      >
        <div className="flex flex-col gap-1">
          <label className="text-[11px]" style={{ color: 'var(--color-text-secondary)' }}>Provider</label>
          <select
            value={provider}
            onChange={(e) => setProvider(e.target.value as ProviderId)}
            className="px-3 py-2 rounded-lg text-xs outline-none"
            style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
          >
            {PROVIDER_OPTIONS.map((p) => (
              <option key={p.id} value={p.id}>{p.name}</option>
            ))}
          </select>
        </div>

        <div className="flex flex-col gap-1">
          <label className="text-[11px]" style={{ color: 'var(--color-text-secondary)' }}>API Key</label>
          <input
            type="password"
            autoComplete="off"
            value={apiKey}
            onChange={(e) => setApiKey(e.target.value)}
            placeholder={PROVIDER_OPTIONS.find((p) => p.id === provider)?.hint || 'Paste key...'}
            className="px-3 py-2 rounded-lg text-xs outline-none"
            style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label className="text-[11px]" style={{ color: 'var(--color-text-secondary)' }}>Label (optional)</label>
          <input
            type="text"
            value={label}
            onChange={(e) => setLabel(e.target.value)}
            placeholder="e.g. Primary, Backup 1"
            className="px-3 py-2 rounded-lg text-xs outline-none"
            style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label className="text-[11px]" style={{ color: 'var(--color-text-secondary)' }}>
            Model (optional{meta?.default_model ? `, default: ${meta.default_model}` : ''})
          </label>
          <input
            type="text"
            value={model}
            onChange={(e) => setModel(e.target.value)}
            placeholder={meta?.default_model || 'model-id'}
            className="px-3 py-2 rounded-lg text-xs outline-none"
            style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
          />
        </div>

        {provider === 'custom' && (
          <div className="flex flex-col gap-1 md:col-span-2">
            <label className="text-[11px]" style={{ color: 'var(--color-text-secondary)' }}>Base URL (OpenAI-compatible)</label>
            <input
              type="url"
              value={baseUrl}
              onChange={(e) => setBaseUrl(e.target.value)}
              placeholder="https://api.example.com/v1"
              className="px-3 py-2 rounded-lg text-xs outline-none"
              style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-input-border)', color: 'var(--color-text)' }}
            />
          </div>
        )}

        <div className="md:col-span-2 flex justify-end pt-1">
          <button
            type="submit"
            disabled={saving || !apiKey.trim() || (provider === 'custom' && !baseUrl.trim())}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg text-xs font-semibold cursor-pointer disabled:opacity-40"
            style={{ background: 'var(--color-accent)', color: 'var(--color-on-accent)' }}
          >
            <Plus size={14} />
            {saving ? 'Saving...' : 'Add key'}
          </button>
        </div>
      </form>
    </div>
  );
}
