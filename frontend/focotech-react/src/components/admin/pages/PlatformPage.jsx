import React, { useEffect, useState } from 'react';
import { Activity, Download, Eye, Megaphone, PencilLine, PlugZap, Save, Search, UserX } from 'lucide-react';
import { admAPI, label, rows, Status } from '../adminApi';
import { Details, Pager, TabbedPage } from '../common';
import { Confirm } from '../../instructor/common';
import { errorText } from '../../student/studentApi';
import { AsyncBlock, ErrorNote, Loading, Modal, Panel, fmtDateTime, useAsync, useToast } from './_ui';

// Page 25 — Platform & audit (FR-A29–A35: settings, communications, integrations, privacy, audit log).
const TABS = [{ id: 'settings', label: 'Settings' }, { id: 'communications', label: 'Communications' }, { id: 'integrations', label: 'Integrations' }, { id: 'privacy', label: 'Privacy & data' }, { id: 'audit', label: 'Audit log' }];

export default function PlatformPage({ tab }) {
  return (
    <TabbedPage eyebrow="System" title="Platform & audit" description="How the platform behaves, who it talks to, and the record of every admin change." tabs={TABS} tab={tab} base="platform">
      {(t) => ({ communications: <Communications />, integrations: <Integrations />, privacy: <Privacy />, audit: <Audit /> }[t] || <Settings />)}
    </TabbedPage>
  );
}

function Settings() {
  const toast = useToast();
  const s = useAsync(() => admAPI.settings(), []);
  const [f, setF] = useState(null); const [busy, setBusy] = useState(false);
  useEffect(() => { if (s.data) setF({ certificateIssuerName: s.data.certificateIssuerName || '', aiAssistantEnabled: !!s.data.aiAssistantEnabled, gamificationEnabled: !!s.data.gamificationEnabled }); }, [s.data]);
  const save = async () => {
    if (!f.certificateIssuerName.trim()) { toast('Certificates need an issuer name.', 'error'); return; }
    setBusy(true);
    try { await admAPI.saveSettings({ ...f, certificateIssuerName: f.certificateIssuerName.trim() }); toast('Settings saved.'); s.reload(); }
    catch (e) { toast(errorText(e, 'Settings could not be saved.'), 'error'); } finally { setBusy(false); }
  };
  return (
    <Panel title="Platform settings">
      {s.loading && !f ? <Loading rows={3} /> : s.error ? <ErrorNote error={s.error} onRetry={s.reload} /> : f && (
        <div style={{ display: 'grid', gap: 14, maxWidth: 620 }}>
          <div className="sp-field"><label htmlFor="st-issuer">Certificate issuer name</label><input id="st-issuer" className="sp-input" value={f.certificateIssuerName} onChange={(e) => setF({ ...f, certificateIssuerName: e.target.value })} /><span className="sp-hint">Printed on every certificate issued from now on.</span></div>
          <label className="adm-switch"><input type="checkbox" checked={f.aiAssistantEnabled} onChange={(e) => setF({ ...f, aiAssistantEnabled: e.target.checked })} /><span><strong>AI study assistant</strong><span className="sp-muted sp-small">Lets students ask questions about their course material.</span></span></label>
          <label className="adm-switch"><input type="checkbox" checked={f.gamificationEnabled} onChange={(e) => setF({ ...f, gamificationEnabled: e.target.checked })} /><span><strong>Points, streaks and badges</strong><span className="sp-muted sp-small">Instructors can still switch them off for their own courses.</span></span></label>
          <div><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save settings'}</button></div>
        </div>
      )}
    </Panel>
  );
}

const AUDIENCE = { ALL: 'Everyone', STUDENTS: 'All students', INSTRUCTORS: 'All instructors', ADMINS: 'Admins', COURSE: 'One course' };
function Communications() {
  const toast = useToast();
  const ann = useAsync(() => admAPI.announcements(), []);
  const tpl = useAsync(() => admAPI.templates(), []);
  const [compose, setCompose] = useState(false); const [edit, setEdit] = useState(null); const [preview, setPreview] = useState(null);
  return (
    <div className="sp-grid sp-grid-2">
      <Panel title="Announcements" actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setCompose(true)}><Megaphone size={14} aria-hidden="true" />New announcement</button>}>
        <AsyncBlock state={{ ...ann, data: ann.data && rows(ann.data) }} emptyTitle="No announcements sent" rows={3}>
          {(items) => (
            <ul className="sp-list">{items.map((a) => (
              <li key={a.id} className="sp-list-item"><div className="sp-grow"><strong>{a.title}</strong><span className="sp-muted sp-small">{AUDIENCE[a.targetSegment] || label(a.targetSegment)} · {a.recipientCount ?? 0} people{a.sentAt ? ` · ${fmtDateTime(a.sentAt)}` : ''}</span></div><Status value={a.status} /></li>
            ))}</ul>
          )}
        </AsyncBlock>
      </Panel>
      <Panel title="Notification templates" description="The emails the platform sends automatically.">
        <AsyncBlock state={{ ...tpl, data: tpl.data && rows(tpl.data) }} emptyTitle="No templates" rows={3}>
          {(items) => (
            <ul className="sp-list">{items.map((t) => (
              <li key={t.templateKey || t.id} className="sp-list-item"><div className="sp-grow"><strong>{t.name}</strong><span className="sp-muted sp-small">{label(t.channel)} · {t.subject || 'No subject'}</span></div>
                <Status value={t.active ? 'ACTIVE' : 'INACTIVE'}>{t.active ? 'On' : 'Off'}</Status>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 32, height: 32 }} aria-label={`Preview ${t.name}`} title="Preview" onClick={() => setPreview(t)}><Eye size={15} /></button>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 32, height: 32 }} aria-label={`Edit ${t.name}`} title="Edit" onClick={() => setEdit(t)}><PencilLine size={15} /></button></li>
            ))}</ul>
          )}
        </AsyncBlock>
      </Panel>
      {compose && <Announce onClose={(ok) => { setCompose(false); if (ok) { ann.reload(); toast('Announcement published.'); } }} />}
      {edit && <TemplateDialog tpl={edit} onClose={(ok) => { setEdit(null); if (ok) { tpl.reload(); toast('Template saved.'); } }} />}
      {preview && <PreviewDialog tpl={preview} onClose={() => setPreview(null)} />}
    </div>
  );
}

function Announce({ onClose }) {
  const [f, setF] = useState({ title: '', content: '', targetSegment: 'ALL', targetCourseId: '', sendEmail: false });
  const [step, setStep] = useState('write'); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const check = () => {
    if (!f.title.trim() || !f.content.trim()) return setError('Add a title and a message.');
    if (f.targetSegment === 'COURSE' && !(Number(f.targetCourseId) > 0)) return setError('Enter the course ID for a course audience.');
    setError(''); setStep('confirm');
  };
  const publish = async () => {
    setBusy(true); setError('');
    try { await admAPI.publishAnnouncement({ title: f.title.trim(), content: f.content.trim(), targetSegment: f.targetSegment, targetCourseId: f.targetSegment === 'COURSE' ? Number(f.targetCourseId) : null, sendEmail: f.sendEmail }); onClose(true); }
    catch (e) { setError(errorText(e, 'The announcement could not be published.')); setStep('write'); } finally { setBusy(false); }
  };
  return (
    <Modal title={step === 'confirm' ? 'Publish this announcement?' : 'New announcement'} onClose={() => onClose(false)} labelledBy="an-dlg"
      footer={step === 'confirm'
        ? <><button type="button" className="sp-btn sp-btn-ghost" onClick={() => setStep('write')} disabled={busy}>Edit</button><button type="button" className="sp-btn sp-btn-primary" onClick={publish} disabled={busy}>{busy ? 'Publishing…' : 'Publish now'}</button></>
        : <><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={check}>Review</button></>}>
      {step === 'confirm' ? (
        <div style={{ display: 'grid', gap: 10 }}>
          <p className="sp-small">It goes to <strong>{f.targetSegment === 'COURSE' ? `everyone in course #${f.targetCourseId}` : AUDIENCE[f.targetSegment].toLowerCase()}</strong>{f.sendEmail ? ' in the app and by email' : ' in the app'}. It cannot be unsent.</p>
          <div className="sp-thread"><h3>{f.title}</h3><p className="sp-small" style={{ whiteSpace: 'pre-wrap', margin: 0 }}>{f.content}</p></div>
        </div>
      ) : (
        <>
          <div className="sp-field"><label htmlFor="an-t">Title</label><input id="an-t" className="sp-input" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
          <div className="sp-field"><label htmlFor="an-c">Message</label><textarea id="an-c" className="sp-textarea" value={f.content} onChange={(e) => setF({ ...f, content: e.target.value })} /></div>
          <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
            <div className="sp-field"><label htmlFor="an-a">Audience</label><select id="an-a" className="sp-select" value={f.targetSegment} onChange={(e) => setF({ ...f, targetSegment: e.target.value })}>{Object.entries(AUDIENCE).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></div>
            {f.targetSegment === 'COURSE' && <div className="sp-field"><label htmlFor="an-cid">Course ID</label><input id="an-cid" className="sp-input sp-num" type="number" min="1" value={f.targetCourseId} onChange={(e) => setF({ ...f, targetCourseId: e.target.value })} /></div>}
          </div>
          <label className="sp-check sp-small"><input type="checkbox" checked={f.sendEmail} onChange={(e) => setF({ ...f, sendEmail: e.target.checked })} />Also send it by email</label>
        </>
      )}
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function TemplateDialog({ tpl, onClose }) {
  const [f, setF] = useState({ name: tpl.name || '', subject: tpl.subject || '', bodyTemplate: tpl.bodyTemplate || '', active: !!tpl.active });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async () => {
    if (!f.name.trim() || !f.bodyTemplate.trim()) return setError('A template needs a name and a body.');
    setBusy(true); setError('');
    try { await admAPI.saveTemplate(tpl.templateKey, { ...f, channel: tpl.channel, placeholders: tpl.placeholders }); onClose(true); }
    catch (e) { setError(errorText(e, 'The template could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={`Edit “${tpl.name}”`} onClose={() => onClose(false)} labelledBy="tp-dlg" wide
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Saving…' : 'Save template'}</button></>}>
      <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
        <div className="sp-field"><label htmlFor="tp-n">Name</label><input id="tp-n" className="sp-input" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></div>
        <div className="sp-field"><label htmlFor="tp-s">Subject</label><input id="tp-s" className="sp-input" value={f.subject} onChange={(e) => setF({ ...f, subject: e.target.value })} /></div>
      </div>
      <div className="sp-field"><label htmlFor="tp-b">Body</label><textarea id="tp-b" className="sp-textarea" style={{ minHeight: 160, fontFamily: 'ui-monospace, monospace', fontSize: 14 }} value={f.bodyTemplate} onChange={(e) => setF({ ...f, bodyTemplate: e.target.value })} />{(Array.isArray(tpl.placeholders) ? tpl.placeholders.length > 0 : !!tpl.placeholders) && <span className="sp-hint">Placeholders you can use: {Array.isArray(tpl.placeholders) ? tpl.placeholders.join(', ') : tpl.placeholders}</span>}</div>
      <label className="sp-check sp-small"><input type="checkbox" checked={f.active} onChange={(e) => setF({ ...f, active: e.target.checked })} />Send this email</label>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function PreviewDialog({ tpl, onClose }) {
  const p = useAsync(() => admAPI.previewTemplate(tpl.templateKey), [tpl.templateKey]);
  const d = p.data || {};
  return (
    <Modal title={`Preview · ${tpl.name}`} onClose={onClose} labelledBy="pv-tpl" wide>
      {p.loading ? <Loading rows={3} /> : p.error ? <p className="sp-error">{errorText(p.error, 'The preview could not be loaded.')}</p> : (d.subject || d.body || d.renderedBody) ? (
        <div className="adm-email"><div className="adm-email-head"><span className="sp-muted sp-small">Subject</span><strong>{d.subject || tpl.subject}</strong></div><div className="adm-email-body" style={{ whiteSpace: 'pre-wrap' }}>{d.body || d.renderedBody}</div></div>
      ) : <Details data={p.data} />}
    </Modal>
  );
}

function Integrations() {
  const toast = useToast();
  const list = useAsync(() => admAPI.integrations(), []);
  const [edit, setEdit] = useState(null); const [busy, setBusy] = useState(null);
  const check = async (i) => { setBusy(i.integrationType); try { await admAPI.checkIntegration(i.integrationType); toast(`${label(i.integrationType)} check finished.`); list.reload(); } catch (e) { toast(errorText(e, 'The check could not run.'), 'error'); } finally { setBusy(null); } };
  return (
    <>
      <AsyncBlock state={{ ...list, data: list.data && rows(list.data) }} emptyTitle="No integrations configured" rows={3}>
        {(items) => (
          <div className="adm-cards">{items.map((i) => (
            <article key={i.integrationType} className={`sp-panel adm-card ${i.enabled ? '' : 'is-off'}`}>
              <div className="sp-between"><h3><PlugZap size={17} aria-hidden="true" style={{ verticalAlign: '-3px', marginRight: 6 }} />{label(i.integrationType)}</h3><Status value={i.status} /></div>
              <dl className="adm-facts"><div><dt>Provider</dt><dd>{i.providerName || '—'}</dd></div><div><dt>Enabled</dt><dd>{i.enabled ? 'Yes' : 'No'}</dd></div><div><dt>Last checked</dt><dd>{i.lastCheckedAt ? fmtDateTime(i.lastCheckedAt) : 'Never'}</dd></div></dl>
              <div className="adm-card-foot"><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={busy === i.integrationType} onClick={() => check(i)}><Activity size={14} aria-hidden="true" />{busy === i.integrationType ? 'Checking…' : 'Check health'}</button><span className="adm-spacer" /><button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setEdit(i)}>Edit</button></div>
            </article>
          ))}</div>
        )}
      </AsyncBlock>
      {edit && <IntegrationDialog it={edit} onClose={(ok) => { setEdit(null); if (ok) { list.reload(); toast('Integration saved.'); } }} />}
    </>
  );
}

function IntegrationDialog({ it, onClose }) {
  const [f, setF] = useState({ providerName: it.providerName || '', endpointUrl: it.endpointUrl || '', apiKey: '', enabled: !!it.enabled });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async () => {
    if (!f.providerName.trim()) return setError('Enter the provider name.');
    if (f.endpointUrl && !/^https?:\/\//.test(f.endpointUrl)) return setError('Endpoints must start with http:// or https://');
    setBusy(true); setError('');
    const body = { providerName: f.providerName.trim(), endpointUrl: f.endpointUrl.trim() || null, enabled: f.enabled, ...(f.apiKey ? { apiKey: f.apiKey } : {}) };
    try { await admAPI.saveIntegration(it.integrationType, body); onClose(true); } catch (e) { setError(errorText(e, 'The integration could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={`${label(it.integrationType)} integration`} onClose={() => onClose(false)} labelledBy="it-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Saving…' : 'Save'}</button></>}>
      <div className="sp-field"><label htmlFor="it-p">Provider</label><input id="it-p" className="sp-input" value={f.providerName} onChange={(e) => setF({ ...f, providerName: e.target.value })} /></div>
      <div className="sp-field"><label htmlFor="it-u">Endpoint URL</label><input id="it-u" className="sp-input" type="url" value={f.endpointUrl} onChange={(e) => setF({ ...f, endpointUrl: e.target.value })} placeholder="https://" /></div>
      <div className="sp-field"><label htmlFor="it-k">New API key</label><input id="it-k" className="sp-input" type="password" autoComplete="off" value={f.apiKey} onChange={(e) => setF({ ...f, apiKey: e.target.value })} /><span className="sp-hint">Leave empty to keep the current key. Keys are never shown after saving.</span></div>
      <label className="sp-check sp-small"><input type="checkbox" checked={f.enabled} onChange={(e) => setF({ ...f, enabled: e.target.checked })} />Enabled</label>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

const DAY_FIELDS = [['userAccountRetentionDays', 'Inactive accounts'], ['deletedUserPurgeDays', 'Deleted accounts, before purge'], ['examMonitoringLogRetentionDays', 'Exam monitoring logs'], ['auditLogRetentionDays', 'Audit log']];
function Privacy() {
  const toast = useToast();
  const r = useAsync(() => admAPI.retention(), []);
  const [f, setF] = useState(null); const [busy, setBusy] = useState(false);
  const [uid, setUid] = useState(''); const [anon, setAnon] = useState(null); const [exp, setExp] = useState(false);
  useEffect(() => { if (r.data) setF({ ...r.data }); }, [r.data]);
  const save = async () => {
    if (DAY_FIELDS.some(([k]) => !(Number(f[k]) >= 1 && Number(f[k]) <= 36500))) { toast('Each period must be between 1 and 36,500 days.', 'error'); return; }
    setBusy(true);
    try { await admAPI.saveRetention({ ...Object.fromEntries(DAY_FIELDS.map(([k]) => [k, Number(f[k])])), requireExplicitConsent: !!f.requireExplicitConsent, autoAnonymizeOnDelete: !!f.autoAnonymizeOnDelete }); toast('Retention rules saved.'); r.reload(); }
    catch (e) { toast(errorText(e, 'Retention rules could not be saved.'), 'error'); } finally { setBusy(false); }
  };
  const id = Number(uid); const validId = Number.isSafeInteger(id) && id > 0;
  const exportData = async () => {
    setExp(true);
    try { const d = await admAPI.exportUserData(id); const url = URL.createObjectURL(new Blob([JSON.stringify(d, null, 2)], { type: 'application/json' })); const a = document.createElement('a'); a.href = url; a.download = `user-${id}-data.json`; a.click(); setTimeout(() => URL.revokeObjectURL(url), 1000); toast('User data downloaded.'); }
    catch (e) { toast(errorText(e, 'The data could not be exported.'), 'error'); } finally { setExp(false); }
  };
  return (
    <div className="sp-grid sp-grid-main">
      <Panel title="How long data is kept">
        {r.loading && !f ? <Loading rows={3} /> : r.error ? <ErrorNote error={r.error} onRetry={r.reload} /> : f && (
          <div style={{ display: 'grid', gap: 12 }}>
            <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
              {DAY_FIELDS.map(([k, l]) => <div key={k} className="sp-field"><label htmlFor={`rt-${k}`}>{l} (days)</label><input id={`rt-${k}`} className="sp-input sp-num" type="number" min="1" max="36500" value={f[k] ?? ''} onChange={(e) => setF({ ...f, [k]: e.target.value })} /></div>)}
            </div>
            <label className="adm-switch"><input type="checkbox" checked={!!f.requireExplicitConsent} onChange={(e) => setF({ ...f, requireExplicitConsent: e.target.checked })} /><span><strong>Ask for explicit consent</strong><span className="sp-muted sp-small">Before optional data processing, such as exam monitoring.</span></span></label>
            <label className="adm-switch"><input type="checkbox" checked={!!f.autoAnonymizeOnDelete} onChange={(e) => setF({ ...f, autoAnonymizeOnDelete: e.target.checked })} /><span><strong>Anonymise on deletion</strong><span className="sp-muted sp-small">Replace personal details when an account is deleted.</span></span></label>
            <div><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save rules'}</button></div>
          </div>
        )}
      </Panel>
      <Panel title="Data requests" description="Handle a person’s request to see or erase their data.">
        <div style={{ display: 'grid', gap: 10 }}>
          <div className="sp-field"><label htmlFor="pr-id">User ID</label><input id="pr-id" className="sp-input sp-num" type="number" min="1" value={uid} onChange={(e) => setUid(e.target.value)} /></div>
          <div className="sp-row">
            <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={!validId || exp} onClick={exportData}><Download size={14} aria-hidden="true" />{exp ? 'Exporting…' : 'Export their data'}</button>
            <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" disabled={!validId} onClick={() => setAnon(id)}><UserX size={14} aria-hidden="true" />Anonymise</button>
          </div>
          <p className="sp-hint">Exports download as a JSON file. Anonymising cannot be undone.</p>
        </div>
      </Panel>
      {anon && <Confirm title={`Anonymise user #${anon}?`} confirmLabel="Anonymise permanently" onClose={() => setAnon(null)} onConfirm={async () => { try { await admAPI.anonymizeUser(anon); toast('User anonymised.'); setUid(''); } catch (e) { toast(errorText(e), 'error'); } }}>Their name, email and other personal details are replaced for good. Financial and audit records keep only what the law requires.</Confirm>}
    </div>
  );
}

const ACTIONS = ['INSTRUCTOR_APPROVED', 'INSTRUCTOR_REJECTED', 'USER_SUSPENDED', 'USER_ACTIVATED', 'USER_DELETED', 'COURSE_APPROVED', 'COURSE_REJECTED', 'COURSE_CHANGES_REQUESTED', 'COURSE_UNPUBLISHED', 'COURSE_DELETED', 'ANNOUNCEMENT_PUBLISHED'];
const TARGETS = ['USER', 'COURSE', 'PLATFORM', 'ANNOUNCEMENT'];
const toneOf = (a = '') => (/APPROVED|ACTIVATED|PUBLISHED/.test(a) && !a.includes('UNPUBLISHED') ? 'green' : /REJECTED|SUSPENDED|DELETED/.test(a) ? 'red' : 'blue');
const dayFmt = new Intl.DateTimeFormat(undefined, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
const timeFmt = new Intl.DateTimeFormat(undefined, { timeStyle: 'short' });

function Audit() {
  const [f, setF] = useState({ page: 0, action: '', targetType: '', search: '' }); const [q, setQ] = useState('');
  const logs = useAsync(() => admAPI.auditLogs({ page: f.page, size: 15, sortBy: 'createdAt', sortDir: 'desc', action: f.action || undefined, targetType: f.targetType || undefined, search: f.search || undefined }), [f.page, f.action, f.targetType, f.search]);
  const items = rows(logs.data);
  const days = new Map();
  items.forEach((l) => { const d = new Date(l.createdAt); const k = Number.isFinite(d.getTime()) ? dayFmt.format(d) : 'Date unavailable'; if (!days.has(k)) days.set(k, []); days.get(k).push(l); });
  const set = (c) => setF((x) => ({ ...x, page: 0, ...c }));
  return (
    <Panel title="Audit log" description="Who changed what, and when. Records cannot be edited or deleted from here.">
      <form className="adm-filters" onSubmit={(e) => { e.preventDefault(); set({ search: q.trim() }); }}>
        <div className="sp-field adm-grow"><label htmlFor="al-q">Search</label><div className="adm-inline"><input id="al-q" type="search" className="sp-input" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Person, record or detail" /><button type="submit" className="sp-btn sp-btn-ghost sp-icon-btn" aria-label="Search"><Search size={16} /></button></div></div>
        <div className="sp-field"><label htmlFor="al-a">Action</label><select id="al-a" className="sp-select" value={f.action} onChange={(e) => set({ action: e.target.value })}><option value="">All actions</option>{ACTIONS.map((a) => <option key={a} value={a}>{label(a)}</option>)}</select></div>
        <div className="sp-field"><label htmlFor="al-t">Record type</label><select id="al-t" className="sp-select" value={f.targetType} onChange={(e) => set({ targetType: e.target.value })}><option value="">All</option>{TARGETS.map((t) => <option key={t} value={t}>{label(t)}</option>)}</select></div>
      </form>
      <AsyncBlock state={{ ...logs, data: logs.data && items }} emptyTitle="No events match" rows={5}>
        {() => (
          <>
            <p className="sp-muted sp-small" role="status">{logs.data?.totalElements ?? items.length} events</p>
            {[...days].map(([day, list]) => (
              <section key={day} className="adm-day">
                <h3>{day}</h3>
                <ol className="adm-events">{list.map((l) => (
                  <li key={l.id} className="adm-event" data-tone={toneOf(l.action)}>
                    <time dateTime={l.createdAt}>{Number.isFinite(new Date(l.createdAt).getTime()) ? timeFmt.format(new Date(l.createdAt)) : ''}</time>
                    <div className="adm-event-body">
                      <p><strong>{l.actorName || 'An administrator'}</strong> {label(l.action).toLowerCase()} <strong>{l.targetName || (l.targetId != null ? `#${l.targetId}` : 'a record')}</strong></p>
                      {(l.previousState || l.newState) && <p className="adm-state"><span>{l.previousState || 'none'}</span><span aria-label="changed to">→</span><b>{l.newState || 'none'}</b></p>}
                      {l.details && <p className="sp-muted sp-small">{l.details}</p>}
                      <span className="sp-muted sp-small">{label(l.targetType)}{l.targetId != null ? ` #${l.targetId}` : ''}{l.actorEmail ? ` · ${l.actorEmail}` : ''} · event #{l.id}</span>
                    </div>
                  </li>
                ))}</ol>
              </section>
            ))}
            <Pager page={f.page} pages={logs.data?.totalPages} onPage={(p) => setF((x) => ({ ...x, page: p }))} label="Audit log" />
          </>
        )}
      </AsyncBlock>
    </Panel>
  );
}
