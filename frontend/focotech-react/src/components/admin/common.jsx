import React, { useState } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { Modal, PageHead, Tabs, go } from '../student/ui';

// Page heading + tabs routed as #dashboard/<base>/<tab>.
export function TabbedPage({ eyebrow, title, description, actions, tabs, tab, base, children }) {
  const current = tabs.some((t) => t.id === tab) ? tab : tabs[0].id;
  return (
    <>
      <PageHead eyebrow={eyebrow} title={title} description={description} actions={actions} />
      <Tabs label={`${title} sections`} value={current} onChange={(id) => go(`${base}/${id}`)} tabs={tabs} />
      {children(current)}
    </>
  );
}

export function Pager({ page, pages, onPage, label }) {
  if (!pages || pages <= 1) return null;
  return (
    <nav className="adm-pager" aria-label={`${label} pages`}>
      <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={page <= 0} onClick={() => onPage(page - 1)}><ChevronLeft size={15} aria-hidden="true" />Previous</button>
      <span className="sp-small">Page {page + 1} of {pages}</span>
      <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={page + 1 >= pages} onClick={() => onPage(page + 1)}>Next<ChevronRight size={15} aria-hidden="true" /></button>
    </nav>
  );
}

// Dialog that asks for a written reason before running an action (holds, rejections, overrides).
export function ReasonDialog({ title, intro, label = 'Reason', confirmLabel, danger = false, minLength = 5, onSubmit, onClose, children }) {
  const [reason, setReason] = useState(''); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const submit = async () => {
    if (reason.trim().length < minLength) { setError(`Write at least ${minLength} characters. This is kept in the audit record.`); return; }
    setBusy(true); setError('');
    try { await onSubmit(reason.trim()); onClose(true); } catch (e) { setError(e?.response?.data?.message || e?.message || 'That did not go through.'); } finally { setBusy(false); }
  };
  return (
    <Modal title={title} onClose={() => !busy && onClose(false)} labelledBy="adm-reason"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)} disabled={busy}>Cancel</button><button type="button" className={`sp-btn ${danger ? 'sp-btn-danger' : 'sp-btn-primary'}`} onClick={submit} disabled={busy}>{busy ? 'Saving…' : confirmLabel}</button></>}>
      {intro && <p className="sp-small">{intro}</p>}
      {children}
      <div className="sp-field"><label htmlFor="adm-reason-text">{label}</label><textarea id="adm-reason-text" className="sp-textarea" value={reason} onChange={(e) => setReason(e.target.value)} maxLength={1000} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

// Read-only key/value list for "details" views (evidence, timelines, previews).
export function Details({ data }) {
  if (data == null) return <p className="sp-muted sp-small">No details.</p>;
  if (typeof data !== 'object') return <p className="sp-small">{String(data)}</p>;
  const entries = Array.isArray(data) ? data.map((v, i) => [`#${i + 1}`, v]) : Object.entries(data);
  return (
    <dl className="adm-details">
      {entries.map(([k, v]) => (
        <div key={k}><dt>{String(k).replace(/([A-Z])/g, ' $1').replace(/^./, (c) => c.toUpperCase())}</dt>
          <dd>{v != null && typeof v === 'object' ? <Details data={v} /> : v === true ? 'Yes' : v === false ? 'No' : v == null || v === '' ? '—' : String(v)}</dd></div>
      ))}
    </dl>
  );
}

export function Stat({ label, value, hint, tone }) {
  return <div className={`sp-stat ${tone ? `sp-stat-${tone}` : ''}`}><span className="sp-label">{label}</span><strong className="sp-num">{value}</strong>{hint && <span className="sp-muted sp-small">{hint}</span>}</div>;
}
