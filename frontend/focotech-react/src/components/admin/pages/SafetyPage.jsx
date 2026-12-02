import React, { useMemo, useState } from 'react';
import { Activity, CalendarClock, Flag, Search, TriangleAlert } from 'lucide-react';
import { admAPI, label, rows, Status } from '../adminApi';
import { Details, ReasonDialog, TabbedPage } from '../common';
import { errorText } from '../../student/studentApi';
import { AsyncBlock, Loading, Modal, Panel, fmtDateTime, useAsync, useToast } from './_ui';

// Page 22 — Exams & safety (FR-A16–A21, DR-07: monitoring flags are evidence, not verdicts).
const TABS = [{ id: 'reports', label: 'Content reports' }, { id: 'questions', label: 'Question reports' }, { id: 'exams', label: 'Exam schedules' }, { id: 'attempts', label: 'Flagged attempts' }];
const SEV = { HIGH: 'sp-pill-red', MEDIUM: 'sp-pill-yellow', LOW: '' };

export default function SafetyPage({ tab }) {
  return (
    <TabbedPage eyebrow="Exams & safety" title="Exams & safety" description="Reports from students and monitoring signals from exams. Look at the evidence before you act." tabs={TABS} tab={tab} base="safety">
      {(t) => ({ questions: <Questions />, exams: <Exams />, attempts: <Attempts /> }[t] || <Reports />)}
    </TabbedPage>
  );
}

function useFilter(items, keys) {
  const [q, setQ] = useState(''); const [s, setS] = useState('');
  const list = useMemo(() => items.filter((r) => (!s || String(r.status ?? r.reviewStatus) === s) && (!q || keys.some((k) => String(r[k] ?? '').toLowerCase().includes(q.toLowerCase())))), [items, q, s]); // eslint-disable-line react-hooks/exhaustive-deps
  const statuses = [...new Set(items.map((r) => r.status ?? r.reviewStatus).filter(Boolean))];
  const bar = items.length > 0 && (
    <div className="adm-filters adm-filters-bare">
      <div className="sp-field adm-grow"><label htmlFor="sf-q">Search</label><div className="adm-inline"><input id="sf-q" type="search" className="sp-input" value={q} onChange={(e) => setQ(e.target.value)} /><Search size={16} aria-hidden="true" className="adm-inline-icon" /></div></div>
      {statuses.length > 1 && <div className="sp-field"><label htmlFor="sf-s">Status</label><select id="sf-s" className="sp-select" value={s} onChange={(e) => setS(e.target.value)}><option value="">All</option>{statuses.map((x) => <option key={x} value={x}>{label(x)}</option>)}</select></div>}
      <span className="sp-muted sp-small adm-clear" role="status">{list.length} of {items.length}</span>
    </div>
  );
  return [list, bar];
}

function Reports() {
  const data = useAsync(() => admAPI.moderationQueue(), []);
  const [list, bar] = useFilter(rows(data.data), ['contentPreview', 'reason', 'targetType']);
  const [open, setOpen] = useState(null);
  return (
    <Panel title="Content reports" description="Discussion posts, replies and reviews flagged by students.">
      {bar}
      <AsyncBlock state={{ ...data, data: data.data && list }} emptyTitle="Nothing reported" rows={3}>
        {() => (
          <ul className="sp-list">{list.map((r) => (
            <li key={r.id} className="sp-list-item" style={{ alignItems: 'flex-start' }}>
              <span className="sp-chip-icon" aria-hidden="true" style={{ background: 'var(--sp-yellow-soft)' }}><Flag size={16} /></span>
              <div className="sp-grow"><strong style={{ whiteSpace: 'normal' }}>“{r.contentPreview}”</strong><span className="sp-muted sp-small">{label(r.targetType)} · reported for {String(r.reason || 'no reason given').toLowerCase()}</span></div>
              {r.severity && <span className={`sp-pill ${SEV[String(r.severity).toUpperCase()] || ''}`}>{label(r.severity)}</span>}
              <Status value={r.status} />
              {['PENDING', 'OPEN'].includes(String(r.status).toUpperCase()) && <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setOpen(r)}>Review</button>}
            </li>
          ))}</ul>
        )}
      </AsyncBlock>
      {open && <ModerateDialog report={open} onClose={(ok) => { setOpen(null); if (ok) data.reload(); }} />}
    </Panel>
  );
}

function ModerateDialog({ report, onClose }) {
  const toast = useToast();
  const [f, setF] = useState({ action: 'DISMISS', reason: '', editedTitle: '', editedContent: '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async () => {
    if (f.reason.trim().length < 5) return setError('Write a short reason. It is kept in the audit record.');
    if (f.action === 'EDIT' && !f.editedContent.trim()) return setError('Write the replacement content.');
    setBusy(true); setError('');
    try { await admAPI.moderate(report.id, { ...f, reason: f.reason.trim() }); toast({ DISMISS: 'Report dismissed.', EDIT: 'Content edited.', REMOVE: 'Content removed.' }[f.action]); onClose(true); }
    catch (e) { setError(errorText(e, 'The decision could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title="Review reported content" onClose={() => onClose(false)} labelledBy="mod-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className={`sp-btn ${f.action === 'REMOVE' ? 'sp-btn-danger' : 'sp-btn-primary'}`} onClick={save} disabled={busy}>{busy ? 'Saving…' : { DISMISS: 'Dismiss report', EDIT: 'Save edit', REMOVE: 'Remove content' }[f.action]}</button></>}>
      <blockquote className="adm-quote">{report.contentPreview}</blockquote>
      <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
        <legend className="sp-label" style={{ marginBottom: 4 }}>Decision</legend>
        {[['DISMISS', 'Keep it', 'The content is fine.'], ['EDIT', 'Edit it', 'Replace the text, for example to remove personal details.'], ['REMOVE', 'Remove it', 'Hide the content from everyone.']].map(([v, t, d]) => (
          <label key={v} className="sp-option"><input type="radio" name="mod" checked={f.action === v} onChange={() => setF({ ...f, action: v })} /><span><strong>{t}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>{d}</span></span></label>
        ))}
      </fieldset>
      {f.action === 'EDIT' && <><div className="sp-field"><label htmlFor="mod-t">New title (optional)</label><input id="mod-t" className="sp-input" value={f.editedTitle} onChange={(e) => setF({ ...f, editedTitle: e.target.value })} /></div><div className="sp-field"><label htmlFor="mod-c">New content</label><textarea id="mod-c" className="sp-textarea" value={f.editedContent} onChange={(e) => setF({ ...f, editedContent: e.target.value })} /></div></>}
      <div className="sp-field"><label htmlFor="mod-r">Reason</label><textarea id="mod-r" className="sp-textarea" style={{ minHeight: 70 }} value={f.reason} onChange={(e) => setF({ ...f, reason: e.target.value })} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function Questions() {
  const data = useAsync(() => admAPI.escalatedQuestions(), []);
  const [list, bar] = useFilter(rows(data.data), ['questionText', 'assessmentTitle', 'courseTitle']);
  const [open, setOpen] = useState(null);
  return (
    <Panel title="Question reports escalated to you" description="Instructors did not resolve these in time, or asked for an admin decision.">
      {bar}
      <AsyncBlock state={{ ...data, data: data.data && list }} emptyTitle="No escalated questions" rows={3}>
        {() => (
          <ul className="sp-list">{list.map((r) => (
            <li key={r.id} className="sp-list-item" style={{ alignItems: 'flex-start' }}>
              <span className="sp-chip-icon" aria-hidden="true"><TriangleAlert size={16} /></span>
              <div className="sp-grow"><strong style={{ whiteSpace: 'normal' }}>{r.questionText}</strong><span className="sp-muted sp-small">{r.assessmentTitle} · {r.courseTitle} · {r.reportCount} report{r.reportCount === 1 ? '' : 's'}</span></div>
              <Status value={r.status} />
              {String(r.status).toUpperCase() === 'ESCALATED' && <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setOpen(r)}>Decide</button>}
            </li>
          ))}</ul>
        )}
      </AsyncBlock>
      {open && <QuestionDialog report={open} onClose={(ok) => { setOpen(null); if (ok) data.reload(); }} />}
    </Panel>
  );
}

function QuestionDialog({ report, onClose }) {
  const toast = useToast();
  const [f, setF] = useState({ action: 'INVALIDATE', comment: '', applyRegrade: true, notifyStudents: true });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async () => {
    if (f.comment.trim().length < 5) return setError('Write a short comment for the instructor and students.');
    setBusy(true); setError('');
    try { await admAPI.overrideQuestion(report.id, { ...f, comment: f.comment.trim() }); toast(f.action === 'INVALIDATE' ? 'Question invalidated.' : 'Report dismissed.'); onClose(true); }
    catch (e) { setError(errorText(e, 'The decision could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title="Decide on a reported question" onClose={() => onClose(false)} labelledBy="q-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Saving…' : f.action === 'INVALIDATE' ? 'Invalidate question' : 'Dismiss report'}</button></>}>
      <blockquote className="adm-quote">{report.questionText}</blockquote>
      <div className="sp-row">{[['INVALIDATE', 'Invalidate the question'], ['DISMISS', 'Dismiss the report']].map(([v, t]) => <label key={v} className="sp-check"><input type="radio" name="qd" checked={f.action === v} onChange={() => setF({ ...f, action: v })} />{t}</label>)}</div>
      {f.action === 'INVALIDATE' && <div style={{ display: 'grid', gap: 6 }}><label className="sp-check sp-small"><input type="checkbox" checked={f.applyRegrade} onChange={(e) => setF({ ...f, applyRegrade: e.target.checked })} />Regrade every affected attempt</label><label className="sp-check sp-small"><input type="checkbox" checked={f.notifyStudents} onChange={(e) => setF({ ...f, notifyStudents: e.target.checked })} />Tell affected students</label></div>}
      <div className="sp-field"><label htmlFor="q-c">Comment</label><textarea id="q-c" className="sp-textarea" style={{ minHeight: 70 }} value={f.comment} onChange={(e) => setF({ ...f, comment: e.target.value })} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function Exams() {
  const data = useAsync(() => admAPI.examSchedules(), []);
  const [list, bar] = useFilter(rows(data.data), ['title', 'courseTitle']);
  const [logs, setLogs] = useState(null);
  return (
    <Panel title="Exam schedules" description="Every scheduled exam on the platform, with its time zone.">
      {bar}
      <AsyncBlock state={{ ...data, data: data.data && list }} emptyTitle="No exams scheduled" rows={3}>
        {() => (
          <div className="sp-table-wrap">
            <table className="sp-table">
              <thead><tr><th scope="col">Exam</th><th scope="col">Window</th><th scope="col">Attempts</th><th scope="col">Status</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead>
              <tbody>{list.map((e) => (
                <tr key={e.examId}><td><strong>{e.title}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>{e.courseTitle}</span></td>
                  <td className="sp-small"><CalendarClock size={13} aria-hidden="true" style={{ verticalAlign: '-2px' }} /> {e.startWindow ? `${fmtDateTime(e.startWindow)} – ${fmtDateTime(e.endWindow)}` : 'Not set'}<span className="sp-muted" style={{ display: 'block' }}>{e.timeZone}</span></td>
                  <td className="sp-num">{e.attemptCount ?? 0}</td><td><Status value={e.status} /></td>
                  <td><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setLogs(e)}><Activity size={14} aria-hidden="true" />Monitoring log</button></td></tr>
              ))}</tbody>
            </table>
          </div>
        )}
      </AsyncBlock>
      {logs && <Inspect title={`Monitoring log · ${logs.title}`} load={() => admAPI.examLogs(logs.examId)} onClose={() => setLogs(null)} />}
    </Panel>
  );
}

function Attempts() {
  const toast = useToast();
  const data = useAsync(() => admAPI.flaggedAttempts(), []);
  const [list, bar] = useFilter(rows(data.data), ['examTitle', 'studentName']);
  const [timeline, setTimeline] = useState(null); const [invalidate, setInvalidate] = useState(null);
  return (
    <Panel title="Flagged exam attempts" description="Tab switches and fullscreen exits can have innocent causes. Read the timeline first.">
      {bar}
      <AsyncBlock state={{ ...data, data: data.data && list }} emptyTitle="No flagged attempts" rows={3}>
        {() => (
          <div className="sp-table-wrap">
            <table className="sp-table">
              <thead><tr><th scope="col">Student</th><th scope="col">Exam</th><th scope="col">Tab switches</th><th scope="col">Fullscreen exits</th><th scope="col">Review</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead>
              <tbody>{list.map((a) => (
                <tr key={a.attemptId}><td><strong>{a.studentName}</strong></td><td>{a.examTitle}</td><td className="sp-num">{a.tabSwitchCount ?? 0}</td><td className="sp-num">{a.fullscreenExitCount ?? 0}</td><td><Status value={a.reviewStatus} /></td>
                  <td><div className="adm-actions"><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setTimeline(a)}>Timeline</button>{a.reviewStatus !== 'INVALIDATED' && <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" onClick={() => setInvalidate(a)}>Invalidate</button>}</div></td></tr>
              ))}</tbody>
            </table>
          </div>
        )}
      </AsyncBlock>
      {timeline && <Inspect title={`Timeline · ${timeline.studentName}`} load={() => admAPI.attemptTimeline(timeline.attemptId)} onClose={() => setTimeline(null)} />}
      {invalidate && <ReasonDialog title={`Invalidate ${invalidate.studentName}’s attempt?`} danger confirmLabel="Invalidate attempt" minLength={10}
        intro="The attempt stops counting towards the student’s result. They are told, along with your reason."
        onSubmit={(r) => admAPI.invalidateAttempt(invalidate.attemptId, r).then(() => toast('Attempt invalidated.'))} onClose={(ok) => { setInvalidate(null); if (ok) data.reload(); }} />}
    </Panel>
  );
}

// Shows a monitoring log or timeline as a readable event list (falls back to a key/value view).
function Inspect({ title, load, onClose }) {
  const d = useAsync(load, []);
  const events = rows(d.data?.events ?? d.data?.logs ?? d.data);
  return (
    <Modal title={title} onClose={onClose} labelledBy="insp-dlg" wide>
      {d.loading ? <Loading rows={3} /> : d.error ? <p className="sp-error">{errorText(d.error, 'These details could not be loaded.')}</p> : events.length > 0 && events[0]?.eventType ? (
        <ol className="sp-list adm-timeline">{events.map((ev, i) => (
          <li key={ev.id || i} className="sp-list-item"><span className="sp-chip-icon" aria-hidden="true"><TriangleAlert size={14} /></span><div className="sp-grow"><strong>{label(ev.eventType)}</strong><span className="sp-muted sp-small">{fmtDateTime(ev.eventTimestamp || ev.createdAt)}{ev.durationSeconds ? ` · ${ev.durationSeconds}s away` : ''}{ev.studentName ? ` · ${ev.studentName}` : ''}</span></div>{ev.severity && <span className={`sp-pill ${SEV[String(ev.severity).toUpperCase()] || ''}`}>{label(ev.severity)}</span>}</li>
        ))}</ol>
      ) : <Details data={d.data} />}
    </Modal>
  );
}
