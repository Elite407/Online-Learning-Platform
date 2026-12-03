import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { TriangleAlert, Inbox, X } from 'lucide-react';
import { errorText } from './studentApi';

// ---------------------------------------------------------------------------
// Data loading
// ---------------------------------------------------------------------------
// useAsync(loader, deps) → { data, error, loading, reload, setData }
// `loader` returns a promise. Errors are kept as Axios errors so callers can
// decide whether a 404 means "feature not available" or a real failure.
export function useAsync(loader, deps = [], { enabled = true } = {}) {
  const [state, setState] = useState({ data: undefined, error: null, loading: enabled });
  const seq = useRef(0);
  const run = useCallback(() => {
    if (!enabled) { setState((s) => ({ ...s, loading: false })); return Promise.resolve(); }
    const id = ++seq.current;
    setState((s) => ({ ...s, loading: true, error: null }));
    return Promise.resolve()
      .then(loader)
      .then((data) => { if (id === seq.current) setState({ data, error: null, loading: false }); })
      .catch((error) => { if (id === seq.current) setState({ data: undefined, error, loading: false }); });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [enabled, ...deps]);
  useEffect(() => { run(); }, [run]);
  const setData = useCallback((updater) => setState((s) => ({ ...s, data: typeof updater === 'function' ? updater(s.data) : updater })), []);
  return { ...state, reload: run, setData };
}

export const asList = (value) => (Array.isArray(value) ? value : []);

// ---------------------------------------------------------------------------
// Formatting
// ---------------------------------------------------------------------------
// Backend LocalDateTime values have no zone; they are stored as UTC per DR-ED08
// only where documented, so we display them in the viewer's zone and label it.
const TZ = (() => { try { return Intl.DateTimeFormat().resolvedOptions().timeZone; } catch { return ''; } })();
const tzShort = (() => {
  try { return new Intl.DateTimeFormat(undefined, { timeZoneName: 'short' }).formatToParts(new Date()).find((p) => p.type === 'timeZoneName')?.value || TZ; }
  catch { return TZ; }
})();
export const timeZoneLabel = tzShort;
const toDate = (v) => (v ? new Date(v) : null);
export function fmtDate(v, opts = { day: 'numeric', month: 'short', year: 'numeric' }) {
  const d = toDate(v); if (!d || Number.isNaN(d.getTime())) return '—';
  return d.toLocaleDateString(undefined, opts);
}
export function fmtDateTime(v, withZone = false) {
  const d = toDate(v); if (!d || Number.isNaN(d.getTime())) return '—';
  const s = d.toLocaleString(undefined, { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' });
  return withZone ? `${s} ${tzShort}` : s;
}
export function fmtPct(v, digits = 0) {
  if (v === null || v === undefined || Number.isNaN(Number(v))) return '—';
  return `${Number(v).toFixed(digits)}%`;
}
export function fmtMarks(a, b) {
  if (a === null || a === undefined) return '—';
  const n = (x) => Number(x).toLocaleString(undefined, { maximumFractionDigits: 2 });
  return b === null || b === undefined ? n(a) : `${n(a)} / ${n(b)}`;
}
export function fmtMoney(v, currency = 'INR') {
  if (v === null || v === undefined) return '—';
  try { return new Intl.NumberFormat('en-IN', { style: 'currency', currency }).format(Number(v)); }
  catch { return `₹${Number(v).toFixed(2)}`; }
}
export function fmtDuration(totalSeconds) {
  const s = Math.max(0, Math.floor(totalSeconds || 0));
  const h = Math.floor(s / 3600); const m = Math.floor((s % 3600) / 60); const r = s % 60;
  const pad = (x) => String(x).padStart(2, '0');
  return h > 0 ? `${h}:${pad(m)}:${pad(r)}` : `${pad(m)}:${pad(r)}`;
}
export const HONORIFIC = /^(dr|prof|mr|mrs|ms|mx)\.?\s+/i;
export const initials = (name = '') => String(name || '').replace(HONORIFIC, '').split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0]?.toUpperCase()).join('') || 'S';
export const TONES = ['blue', 'yellow', 'green', 'sand'];
export const toneFor = (id) => TONES[Math.abs(Number(id) || 0) % TONES.length];

// ---------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------
export function PageHead({ eyebrow, title, description, actions }) {
  return (
    <header className="sp-page-head">
      <div>
        {eyebrow && <div className="sp-eyebrow">{eyebrow}</div>}
        <h1>{title}</h1>
        {description && <p>{description}</p>}
      </div>
      {actions && <div className="sp-row">{actions}</div>}
    </header>
  );
}

export function Panel({ title, description, actions, children, className = '', as: Tag = 'section', id }) {
  const headingId = id ? `${id}-title` : undefined;
  return (
    <Tag className={`sp-panel ${className}`} aria-labelledby={title ? headingId : undefined} id={id}>
      {(title || actions) && (
        <div className="sp-panel-head">
          <div>
            {title && <h2 id={headingId}>{title}</h2>}
            {description && <p>{description}</p>}
          </div>
          {actions && <div className="sp-row">{actions}</div>}
        </div>
      )}
      {children}
    </Tag>
  );
}

export function Empty({ title, children, action }) {
  return (
    <div className="sp-empty">
      <Inbox size={20} aria-hidden="true" />
      <strong>{title}</strong>
      {children && <p>{children}</p>}
      {action}
    </div>
  );
}

export function ErrorNote({ error, onRetry, fallback }) {
  if (!error) return null;
  return (
    <div className="sp-error" role="alert">
      <TriangleAlert size={18} aria-hidden="true" style={{ flex: 'none', marginTop: 1 }} />
      <span>{errorText(error, fallback)}</span>
      {onRetry && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={onRetry}>Try again</button>}
    </div>
  );
}

export function Skeleton({ height = 16, width = '100%', style }) {
  return <div className="sp-skel" style={{ height, width, ...style }} aria-hidden="true" />;
}

export function Loading({ rows = 3, label = 'Loading' }) {
  return (
    <div role="status" aria-live="polite" style={{ display: 'grid', gap: 10 }}>
      <span className="sr-only">{label}…</span>
      {Array.from({ length: rows }).map((_, i) => <Skeleton key={i} height={i === 0 ? 20 : 14} width={i === 0 ? '60%' : `${90 - i * 12}%`} />)}
    </div>
  );
}

// Renders loading / error / empty / content for one async block.
export function AsyncBlock({ state, empty, emptyTitle = 'Nothing here yet', emptyAction, rows, children, fallbackError }) {
  if (state.loading && state.data === undefined) return <Loading rows={rows} />;
  if (state.error) return <ErrorNote error={state.error} onRetry={state.reload} fallback={fallbackError} />;
  const isEmpty = typeof empty === 'function' ? empty(state.data) : (Array.isArray(state.data) && state.data.length === 0);
  if (isEmpty) return <Empty title={emptyTitle} action={emptyAction}>{typeof empty === 'string' ? empty : null}</Empty>;
  return children(state.data);
}

export function Progress({ value, tone, label }) {
  const v = Math.max(0, Math.min(100, Number(value) || 0));
  return (
    <div className={`sp-progress ${tone === 'blue' ? 'sp-progress-blue' : ''}`} role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(v)} aria-label={label}>
      <span style={{ width: `${v}%` }} />
    </div>
  );
}

export function Tabs({ tabs, value, onChange, label }) {
  return (
    <div className="sp-tabs" role="tablist" aria-label={label}>
      {tabs.map((t) => (
        <button key={t.id} type="button" role="tab" aria-selected={value === t.id} onClick={() => onChange(t.id)}>
          {t.label}{t.count != null ? ` (${t.count})` : ''}
        </button>
      ))}
    </div>
  );
}

export function Modal({ title, onClose, children, footer, labelledBy = 'sp-modal-title', wide = false }) {
  const ref = useRef(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;
  useEffect(() => {
    const prev = document.activeElement;
    const node = ref.current;
    const focusable = () => node?.querySelectorAll('button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])') || [];
    focusable()[0]?.focus();
    const onKey = (e) => {
      if (e.key === 'Escape') onCloseRef.current?.();
      if (e.key === 'Tab') {
        const items = Array.from(focusable()); if (!items.length) return;
        const first = items[0]; const last = items[items.length - 1];
        if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
        else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
      }
    };
    document.addEventListener('keydown', onKey);
    return () => { document.removeEventListener('keydown', onKey); prev?.focus?.(); };
  }, []);
  return (
    <div className="sp-modal-backdrop" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose(); }}>
      <div className={`sp-modal${wide ? ' sp-modal-wide' : ''}`} role="dialog" aria-modal="true" aria-labelledby={labelledBy} ref={ref}>
        <div className="sp-between">
          <h2 id={labelledBy}>{title}</h2>
          <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" onClick={onClose} aria-label="Close dialog"><X size={18} /></button>
        </div>
        {children}
        {footer && <div className="sp-row" style={{ justifyContent: 'flex-end' }}>{footer}</div>}
      </div>
    </div>
  );
}

// ---------------------------------------------------------------------------
// Toasts
// ---------------------------------------------------------------------------
const ToastContext = createContext(() => {});
export const useToast = () => useContext(ToastContext);
export function ToastProvider({ children }) {
  const [toast, setToast] = useState(null);
  const timer = useRef(null);
  const show = useCallback((message, tone = 'info') => {
    clearTimeout(timer.current);
    setToast({ message, tone });
    timer.current = setTimeout(() => setToast(null), 4200);
  }, []);
  return (
    <ToastContext.Provider value={show}>
      {children}
      <div className="sp sp-layer" aria-live="polite" role="status">
        {toast && <div className="sp-toast" data-tone={toast.tone}>{toast.message}</div>}
      </div>
    </ToastContext.Provider>
  );
}

// ---------------------------------------------------------------------------
// Hash routing inside #dashboard
// ---------------------------------------------------------------------------
// #dashboard                      → overview
// #dashboard/course/12            → course workspace
// #dashboard/assessments/12       → assessments for course 12
// #dashboard/attempt/quiz/5       → quiz attempt   (exam: attempt/exam/7)
// #dashboard/results              → results & performance (?course=12)
// #dashboard/billing/wallet       → billing tab
// #dashboard/profile              → profile & settings
export function parsePortalHash(hash = window.location.hash) {
  const raw = hash.replace(/^#/, '');
  const [path, query = ''] = raw.split('?');
  const parts = path.split('/').filter(Boolean);
  if (parts[0] !== 'dashboard') return { page: 'overview', params: {}, query: new URLSearchParams(query) };
  const [, page = 'overview', a, b] = parts;
  return { page, params: { a, b }, query: new URLSearchParams(query) };
}
export function go(path) {
  const target = `#dashboard${path ? `/${path}` : ''}`;
  if (window.location.hash !== target) window.location.hash = target;
  window.scrollTo({ top: 0, behavior: 'smooth' });
}
export function usePortalRoute() {
  const [route, setRoute] = useState(() => parsePortalHash());
  useEffect(() => {
    const onHash = () => setRoute(parsePortalHash());
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);
  return route;
}

// Downloads or opens a blob response without exposing tokens in URLs.
export function saveBlob(response, filename, open = false) {
  const type = response.headers?.['content-type'] || 'application/octet-stream';
  const url = URL.createObjectURL(new Blob([response.data], { type }));
  if (open) window.open(url, '_blank', 'noopener');
  else {
    const link = document.createElement('a');
    link.href = url; link.download = filename; document.body.appendChild(link); link.click(); link.remove();
  }
  setTimeout(() => URL.revokeObjectURL(url), 60000);
}
