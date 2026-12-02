import React, { useState } from 'react';
import { CircleCheck, Clock, Flag, History, ShieldAlert, TriangleAlert } from 'lucide-react';
import { useInstructor, statusLabel } from '../InstructorPortal';
import { insAPI } from '../instructorApi';
import { errorText } from '../../student/studentApi';
import { CoursePicker, num, setQueryCourse } from '../common';
import { AsyncBlock, Empty, ErrorNote, Loading, Modal, PageHead, Panel, Tabs, asList, fmtDateTime, fmtMarks, useAsync, useToast } from '../../student/ui';

// Page 15 — Review & grading (FR-I28–I38, DR-ED04, DR-07 evidence-only monitoring).
const TABS = [{ id: 'grading', label: 'Grading queue' }, { id: 'reported', label: 'Reported questions' }, { id: 'flagged', label: 'Flagged attempts' }, { id: 'publish', label: 'Publish results' }];
const GRADE_TONE = { PENDING: 'sp-pill-yellow', GRADED: 'sp-pill-blue', PUBLISHED: 'sp-pill-green', OVERRIDDEN: 'sp-pill-blue' };
const REVIEW_TONE = { PENDING: 'sp-pill-yellow', CLEARED: 'sp-pill-green', ESCALATED: 'sp-pill-red', NONE: '' };

export default function AssessmentReviewPage({ tab, courseId }) {
  const { courseList } = useInstructor();
  const current = TABS.some((t) => t.id === tab) ? tab : 'grading';
  const [cid, setCid] = useState(courseId || null);
  const change = (id) => { setCid(id); setQueryCourse('review', current, id); };
  return (
    <>
      <PageHead eyebrow="Review & grading" title="Grade, correct and publish" description="Every grade change is versioned. Monitoring flags are evidence for review, never an automatic penalty."
        actions={<CoursePicker value={cid} onChange={change} allowAll />} />
      <Tabs label="Review sections" value={current} onChange={(t) => setQueryCourse('review', t, cid)} tabs={TABS} />
      {current === 'grading' && <Grading courseId={cid} />}
      {current === 'reported' && <Reported courseId={cid} />}
      {current === 'flagged' && <Flagged courseId={cid} />}
      {current === 'publish' && <Publish courseId={cid || courseList[0]?.id} />}
    </>
  );
}

// ---------------------------------------------------------------------------
function Grading({ courseId }) {
  const [status, setStatus] = useState('PENDING');
  const [page, setPage] = useState(0);
  const queue = useAsync(() => insAPI.gradingQueue({ courseId: courseId || undefined, status: status || undefined, page, size: 15 }), [courseId, status, page]);
  const [open, setOpen] = useState(null);
  const rows = asList(queue.data?.content);
  return (
    <Panel title="Descriptive answers" description={queue.data ? `${queue.data.totalElements} answers` : 'Answers that need a person to mark them'}
      actions={<><label className="sr-only" htmlFor="gq-status">Status</label><select id="gq-status" className="sp-select" style={{ width: 'auto' }} value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}><option value="PENDING">Needs grading</option><option value="GRADED">Graded, not published</option><option value="PUBLISHED">Published</option><option value="">All</option></select></>}>
      <AsyncBlock state={queue} empty={() => rows.length === 0} emptyTitle={status === 'PENDING' ? 'Nothing waiting to be graded' : 'No answers here'} rows={4}>
        {() => (
          <>
            <div className="sp-table-wrap">
              <table className="sp-table">
                <thead><tr><th scope="col">Student</th><th scope="col">Assessment</th><th scope="col">Submitted</th><th scope="col">Marks</th><th scope="col">Status</th><th scope="col"><span className="sr-only">Action</span></th></tr></thead>
                <tbody>{rows.map((r) => (
                  <tr key={r.answerId}>
                    <td><strong>{r.studentName}</strong></td>
                    <td>{r.quizTitle}<span className="sp-muted sp-small" style={{ display: 'block' }}>{r.courseTitle}</span></td>
                    <td className="sp-small">{fmtDateTime(r.submittedAt)}</td>
                    <td className="sp-num">{r.awardedMarks != null ? fmtMarks(r.awardedMarks) : '—'} / {fmtMarks(r.maxMarks)}</td>
                    <td><span className={`sp-pill ${GRADE_TONE[r.gradingStatus] || ''}`}>{statusLabel(r.gradingStatus)}</span></td>
                    <td><button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setOpen(r)}>{r.gradingStatus === 'PENDING' ? 'Grade' : 'Review'}</button></td>
                  </tr>
                ))}</tbody>
              </table>
            </div>
            {queue.data?.totalPages > 1 && (
              <div className="sp-row" style={{ justifyContent: 'flex-end', marginTop: 10 }}>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
                <span className="sp-small">Page {page + 1} of {queue.data.totalPages}</span>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={queue.data.last} onClick={() => setPage(page + 1)}>Next</button>
              </div>
            )}
          </>
        )}
      </AsyncBlock>
      {open && <GradeDialog row={open} onClose={(saved) => { setOpen(null); if (saved) queue.reload(); }} />}
    </Panel>
  );
}

function GradeDialog({ row, onClose }) {
  const toast = useToast();
  const sub = useAsync(() => insAPI.submission(row.answerId), [row.answerId]);
  const versions = useAsync(() => insAPI.gradeVersions(row.answerId), [row.answerId]);
  const s = sub.data || row;
  const graded = s.gradingStatus && s.gradingStatus !== 'PENDING';
  const [marks, setMarks] = useState(row.awardedMarks ?? ''); const [feedback, setFeedback] = useState(row.feedback || '');
  const [justification, setJustification] = useState(''); const [publish, setPublish] = useState(false);
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async () => {
    const m = Number(marks);
    if (marks === '' || Number.isNaN(m)) return setError('Enter the marks awarded.');
    if (m < 0 || m > Number(s.maxMarks)) return setError(`Marks must be between 0 and ${fmtMarks(s.maxMarks)}.`);
    if (graded && justification.trim().length < 10) return setError('Changing a recorded grade needs a justification of at least 10 characters. It is kept in the audit history.');
    setBusy(true); setError('');
    try {
      if (graded) await insAPI.overrideGrade(row.answerId, { updatedMarks: m, justification: justification.trim(), publish });
      else await insAPI.gradeSubmission(row.answerId, { awardedMarks: m, feedback: feedback.trim() || null, publish, status: publish ? 'PUBLISHED' : 'GRADED' });
      toast(graded ? 'Grade changed and recorded in history.' : publish ? 'Graded and published to the student.' : 'Grade saved. Publish when ready.');
      onClose(true);
    } catch (e) { setError(errorText(e, 'The grade could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={`${row.studentName} · ${row.quizTitle}`} onClose={() => onClose(false)} labelledBy="grade-dlg" wide
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Saving…' : graded ? 'Save change' : 'Save grade'}</button></>}>
      {sub.error && <ErrorNote error={sub.error} onRetry={sub.reload} />}
      <div className="sp-thread" style={{ gap: 6 }}>
        <span className="sp-label">Question</span>
        <p style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{s.questionText || '—'}</p>
        {s.gradingRubric && <><span className="sp-label" style={{ marginTop: 6 }}>Rubric</span><p className="sp-small" style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{s.gradingRubric}</p></>}
      </div>
      <div className="sp-field"><span className="sp-label">Student answer</span><div className="sp-answer-box" style={{ whiteSpace: 'pre-wrap', background: '#fff', border: '1px solid var(--sp-line)', borderRadius: 10, padding: 12, maxHeight: 260, overflowY: 'auto' }}>{s.submittedAnswer || <em className="sp-muted">No answer submitted</em>}</div></div>
      <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
        <div className="sp-field"><label htmlFor="gd-m">Marks awarded (out of {fmtMarks(s.maxMarks)})</label><input id="gd-m" className="sp-input sp-num" type="number" min="0" max={s.maxMarks} step="0.5" value={marks} onChange={(e) => setMarks(e.target.value)} /></div>
        <label className="sp-check sp-small" style={{ alignSelf: 'end', paddingBottom: 10 }}><input type="checkbox" checked={publish} onChange={(e) => setPublish(e.target.checked)} />Publish to the student now</label>
      </div>
      {!graded && <div className="sp-field"><label htmlFor="gd-f">Feedback for the student</label><textarea id="gd-f" className="sp-textarea" value={feedback} onChange={(e) => setFeedback(e.target.value)} /></div>}
      {graded && <div className="sp-field"><label htmlFor="gd-j">Why are you changing this grade?</label><textarea id="gd-j" className="sp-textarea" style={{ minHeight: 70 }} value={justification} onChange={(e) => setJustification(e.target.value)} /><span className="sp-hint">Required. The previous grade and your reason are kept in the version history.</span></div>}
      {error && <p className="sp-error" role="alert">{error}</p>}
      {asList(versions.data).length > 0 && (
        <details>
          <summary className="sp-small" style={{ cursor: 'pointer', fontWeight: 700 }}><History size={13} aria-hidden="true" style={{ verticalAlign: '-2px', marginRight: 4 }} />Version history ({versions.data.length})</summary>
          <ul className="sp-list" style={{ marginTop: 6 }}>{versions.data.map((v) => (
            <li key={v.versionId} className="sp-list-item"><div className="sp-grow"><strong>v{v.versionNumber} · {v.previousMarks != null ? `${fmtMarks(v.previousMarks)} → ` : ''}{fmtMarks(v.newMarks)} / {fmtMarks(v.maxMarks)}</strong><span className="sp-muted sp-small">{v.instructorName} · {fmtDateTime(v.createdAt)}{v.justification ? ` · ${v.justification}` : ''}</span></div></li>
          ))}</ul>
        </details>
      )}
    </Modal>
  );
}

// ---------------------------------------------------------------------------
const REPORT_TONE = { PENDING: 'sp-pill-yellow', UNDER_REVIEW: 'sp-pill-blue', ESCALATED: 'sp-pill-red', RESOLVED_CORRECTED: 'sp-pill-green', RESOLVED_INVALIDATED: 'sp-pill-green', DISMISSED: '' };
function Reported({ courseId }) {
  const [status, setStatus] = useState('PENDING');
  const list = useAsync(() => insAPI.reportedQuestions({ courseId: courseId || undefined, status: status || undefined }), [courseId, status]);
  const [open, setOpen] = useState(null);
  return (
    <Panel title="Questions students reported" description="Unanswered reports escalate to admins automatically."
      actions={<><label className="sr-only" htmlFor="rq-status">Status</label><select id="rq-status" className="sp-select" style={{ width: 'auto' }} value={status} onChange={(e) => setStatus(e.target.value)}><option value="PENDING">Open</option><option value="UNDER_REVIEW">Under review</option><option value="ESCALATED">Escalated</option><option value="">All</option></select></>}>
      <AsyncBlock state={list} emptyTitle="No reported questions" rows={3}>
        {(items) => (
          <ul className="sp-list">
            {items.map((r) => (
              <li key={r.id} className="sp-list-item" style={{ alignItems: 'flex-start' }}>
                <span className="sp-chip-icon" aria-hidden="true" style={{ background: 'var(--sp-yellow-soft)' }}><Flag size={16} /></span>
                <div className="sp-grow"><strong style={{ whiteSpace: 'normal' }}>{r.questionText}</strong>
                  <span className="sp-muted sp-small">{r.assessmentTitle} · {r.courseTitle} · {r.reportCount} report{r.reportCount === 1 ? '' : 's'}{r.latestReason ? ` · “${r.latestReason}”` : ''}</span>
                  {r.escalateAt && ['PENDING', 'UNDER_REVIEW'].includes(r.status) && <span className="sp-small" style={{ color: 'var(--sp-red)' }}><Clock size={12} aria-hidden="true" style={{ verticalAlign: '-2px' }} /> Escalates {fmtDateTime(r.escalateAt)}</span>}
                </div>
                <span className={`sp-pill ${REPORT_TONE[r.status] || ''}`}>{statusLabel(r.status)}</span>
                <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setOpen(r)}>Review</button>
              </li>
            ))}
          </ul>
        )}
      </AsyncBlock>
      {open && <ReportDialog report={open} onClose={(changed) => { setOpen(null); if (changed) list.reload(); }} />}
    </Panel>
  );
}

function ReportDialog({ report, onClose }) {
  const toast = useToast();
  const detail = useAsync(() => insAPI.reportedQuestion(report.id), [report.id]);
  const d = detail.data || report;
  const [action, setAction] = useState('CORRECT'); const [comment, setComment] = useState('');
  const [policy, setPolicy] = useState('AWARD_FULL_MARKS'); const [notify, setNotify] = useState(true);
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const resolved = String(d.status || '').startsWith('RESOLVED') || d.status === 'DISMISSED';
  const submit = async () => {
    if (comment.trim().length < 5) return setError('Add a short comment. Students who reported the question can see it.');
    setBusy(true); setError('');
    try {
      await insAPI.reviewReport(report.id, action, comment.trim());
      if (action !== 'DISMISS') {
        const r = await insAPI.applyCorrection(report.id, { policy, justification: comment.trim(), notifyStudents: notify });
        toast(r?.message || `Correction applied to ${r?.affectedAttemptsCount ?? 0} attempts.`);
      } else toast('Report dismissed.');
      onClose(true);
    } catch (e) { setError(errorText(e, 'The review could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title="Reported question" onClose={() => onClose(false)} labelledBy="rq-dlg" wide
      footer={!resolved && <><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className={`sp-btn ${action === 'DISMISS' ? 'sp-btn-ghost' : 'sp-btn-primary'}`} onClick={submit} disabled={busy}>{busy ? 'Saving…' : action === 'DISMISS' ? 'Dismiss report' : 'Apply correction'}</button></>}>
      {detail.loading && !detail.data ? <Loading rows={3} /> : (
        <>
          <div className="sp-thread" style={{ gap: 6 }}>
            <span className="sp-muted sp-small">{d.assessmentTitle} · {d.courseTitle}</span>
            <p style={{ margin: 0, fontWeight: 600 }}>{d.questionText}</p>
            {d.correctAnswer && <span className="sp-small">Recorded answer: <strong>{d.correctAnswer}</strong></span>}
            {d.affectedAttemptsCount != null && <span className="sp-small">{d.affectedAttemptsCount} attempts would be affected.</span>}
          </div>
          {asList(d.reports).length > 0 && (
            <div className="sp-field"><span className="sp-label">What students said</span>
              <ul className="sp-list">{d.reports.map((x, i) => <li key={x.id || i} className="sp-list-item"><div className="sp-grow"><strong>{x.reason || 'Reported'}</strong><span className="sp-muted sp-small" style={{ whiteSpace: 'normal' }}>{x.explanation || x.comment || ''}{x.reportedAt ? ` · ${fmtDateTime(x.reportedAt)}` : ''}</span></div></li>)}</ul>
            </div>
          )}
          {resolved ? <p className="sp-success sp-small">Resolved: {statusLabel(d.status)}{d.resolutionComment ? ` · ${d.resolutionComment}` : ''}{d.resolvedByName ? ` · ${d.resolvedByName}` : ''}</p> : (
            <>
              <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
                <legend className="sp-label" style={{ marginBottom: 4 }}>Decision</legend>
                <label className="sp-option"><input type="radio" name="rq-act" checked={action === 'CORRECT'} onChange={() => setAction('CORRECT')} /><span><strong>Correct the question</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>The answer key was wrong. Rescore affected attempts.</span></span></label>
                <label className="sp-option"><input type="radio" name="rq-act" checked={action === 'INVALIDATE'} onChange={() => setAction('INVALIDATE')} /><span><strong>Invalidate the question</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>The question cannot be answered fairly.</span></span></label>
                <label className="sp-option"><input type="radio" name="rq-act" checked={action === 'DISMISS'} onChange={() => setAction('DISMISS')} /><span><strong>Dismiss</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>The question is correct as written.</span></span></label>
              </fieldset>
              {action !== 'DISMISS' && (
                <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
                  <div className="sp-field"><label htmlFor="rq-pol">How to rescore</label><select id="rq-pol" className="sp-select" value={policy} onChange={(e) => setPolicy(e.target.value)}><option value="AWARD_FULL_MARKS">Award full marks to everyone</option><option value="DROP_AND_RESCALE">Drop the question and rescale</option></select></div>
                  <label className="sp-check sp-small" style={{ alignSelf: 'end', paddingBottom: 10 }}><input type="checkbox" checked={notify} onChange={(e) => setNotify(e.target.checked)} />Notify affected students</label>
                </div>
              )}
              <div className="sp-field"><label htmlFor="rq-c">Comment</label><textarea id="rq-c" className="sp-textarea" style={{ minHeight: 70 }} value={comment} onChange={(e) => setComment(e.target.value)} /></div>
              {error && <p className="sp-error" role="alert">{error}</p>}
            </>
          )}
        </>
      )}
    </Modal>
  );
}

// ---------------------------------------------------------------------------
function Flagged({ courseId }) {
  const [status, setStatus] = useState('PENDING');
  const list = useAsync(() => insAPI.flaggedAttempts({ courseId: courseId || undefined, status: status || undefined }), [courseId, status]);
  const [open, setOpen] = useState(null);
  return (
    <Panel title="Exam attempts flagged by monitoring" description="Review the timeline before deciding. Clearing keeps the score; escalating sends it to an admin."
      actions={<><label className="sr-only" htmlFor="fa-status">Status</label><select id="fa-status" className="sp-select" style={{ width: 'auto' }} value={status} onChange={(e) => setStatus(e.target.value)}><option value="PENDING">Needs review</option><option value="ESCALATED">Escalated</option><option value="CLEARED">Cleared</option><option value="">All</option></select></>}>
      <AsyncBlock state={list} emptyTitle="No flagged attempts" rows={3}>
        {(items) => (
          <div className="sp-table-wrap">
            <table className="sp-table">
              <thead><tr><th scope="col">Student</th><th scope="col">Exam</th><th scope="col">Tab switches</th><th scope="col">Fullscreen exits</th><th scope="col">Review</th><th scope="col"><span className="sr-only">Action</span></th></tr></thead>
              <tbody>{items.map((a) => (
                <tr key={a.attemptId}>
                  <td><strong>{a.studentName}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>Attempt {a.attemptNumber ?? 1}</span></td>
                  <td>{a.examTitle}</td><td className="sp-num">{a.tabSwitchCount ?? 0}</td><td className="sp-num">{a.fullscreenExitCount ?? 0}</td>
                  <td><span className={`sp-pill ${REVIEW_TONE[a.reviewStatus] || ''}`}>{statusLabel(a.reviewStatus)}</span></td>
                  <td><button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setOpen(a)}>Open</button></td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        )}
      </AsyncBlock>
      {open && <AttemptDialog attempt={open} onClose={(changed) => { setOpen(null); if (changed) list.reload(); }} />}
    </Panel>
  );
}

const SEV_TONE = { HIGH: 'sp-pill-red', MEDIUM: 'sp-pill-yellow', LOW: '' };
function AttemptDialog({ attempt, onClose }) {
  const toast = useToast();
  const tl = useAsync(() => insAPI.attemptTimeline(attempt.attemptId), [attempt.attemptId]);
  const [notes, setNotes] = useState(attempt.reviewNotes || ''); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const events = asList(tl.data?.events);
  const act = async (action) => {
    if (action !== 'UPDATE_NOTES' && notes.trim().length < 5) return setError('Write a short note explaining your decision.');
    setBusy(true); setError('');
    try {
      await insAPI.reviewAttempt(attempt.attemptId, { action, notes: notes.trim(), reason: notes.trim(), recommendation: action === 'ESCALATE' ? notes.trim() : null });
      toast({ CLEAR: 'Attempt cleared. The score stands.', ESCALATE: 'Escalated to an admin for a decision.', UPDATE_NOTES: 'Notes saved.' }[action]);
      onClose(true);
    } catch (e) { setError(errorText(e, 'The review could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={`${attempt.studentName} · ${attempt.examTitle}`} onClose={() => onClose(false)} labelledBy="fa-dlg" wide
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => act('UPDATE_NOTES')} disabled={busy}>Save notes</button><button type="button" className="sp-btn sp-btn-danger" onClick={() => act('ESCALATE')} disabled={busy}><ShieldAlert size={15} aria-hidden="true" />Escalate</button><button type="button" className="sp-btn sp-btn-green" onClick={() => act('CLEAR')} disabled={busy}><CircleCheck size={15} aria-hidden="true" />Clear</button></>}>
      <div className="sp-grid sp-grid-3" style={{ gap: 10 }}>
        <div className="sp-stat"><span className="sp-label">Tab switches</span><strong className="sp-num">{attempt.tabSwitchCount ?? 0}</strong></div>
        <div className="sp-stat"><span className="sp-label">Fullscreen exits</span><strong className="sp-num">{attempt.fullscreenExitCount ?? 0}</strong></div>
        <div className="sp-stat"><span className="sp-label">Status</span><strong>{statusLabel(attempt.reviewStatus)}</strong></div>
      </div>
      <div className="sp-field"><span className="sp-label">Monitoring timeline</span>
        {tl.loading ? <Loading rows={3} /> : tl.error ? <ErrorNote error={tl.error} onRetry={tl.reload} /> : events.length === 0 ? <p className="sp-muted sp-small">No events were recorded.</p> : (
          <ol className="sp-list" style={{ maxHeight: 240, overflowY: 'auto', listStyle: 'none', padding: 0 }}>
            {events.map((ev, i) => (
              <li key={ev.id || i} className="sp-list-item">
                <span className="sp-chip-icon" aria-hidden="true"><TriangleAlert size={14} /></span>
                <div className="sp-grow"><strong>{statusLabel(ev.eventType)}</strong><span className="sp-muted sp-small">{fmtDateTime(ev.eventTimestamp)}{ev.durationSeconds ? ` · away ${ev.durationSeconds}s` : ''}</span></div>
                {ev.severity && <span className={`sp-pill ${SEV_TONE[ev.severity] || ''}`}>{String(ev.severity).toLowerCase()}</span>}
              </li>
            ))}
          </ol>
        )}
      </div>
      <p className="sp-hint">Tab switches and fullscreen exits can have innocent causes (notifications, accessibility tools, unstable connections). Use them as evidence alongside the answers.</p>
      <div className="sp-field"><label htmlFor="fa-notes">Review notes</label><textarea id="fa-notes" className="sp-textarea" style={{ minHeight: 80 }} value={notes} onChange={(e) => setNotes(e.target.value)} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

// ---------------------------------------------------------------------------
function Publish({ courseId }) {
  const quizzes = useAsync(() => (courseId ? insAPI.quizzes(courseId) : Promise.resolve([])), [courseId]);
  const exams = useAsync(() => (courseId ? insAPI.exams(courseId) : Promise.resolve([])), [courseId]);
  const items = [...asList(quizzes.data).filter((q) => !q.isExam).map((q) => ({ type: 'QUIZ', id: q.id, title: q.title })), ...asList(exams.data).map((e) => ({ type: 'EXAM', id: e.id, title: e.title }))];
  if (!courseId) return <Panel><Empty title="Choose a course">Results are published per quiz or exam.</Empty></Panel>;
  return (
    <Panel title="Publish or withhold results" description="Students only see scores once results are published.">
      {(quizzes.loading || exams.loading) && !items.length ? <Loading rows={3} /> : quizzes.error ? <ErrorNote error={quizzes.error} onRetry={quizzes.reload} /> : items.length === 0 ? <Empty title="No assessments in this course" /> : (
        <ul className="sp-list">{items.map((it) => <PublishRow key={`${it.type}-${it.id}`} item={it} />)}</ul>
      )}
    </Panel>
  );
}

function PublishRow({ item }) {
  const toast = useToast();
  const st = useAsync(() => insAPI.publishStatus(item.type, item.id), [item.type, item.id]);
  const [withhold, setWithhold] = useState(false); const [reason, setReason] = useState('');
  const s = st.data;
  const publish = async () => {
    try { await insAPI.publishResults(item.type, item.id, { confirmUngraded: (s?.ungradedCount ?? 0) > 0, notifyStudents: true }); toast('Results published and students notified.'); st.reload(); }
    catch (e) { toast(errorText(e, 'Results could not be published.'), 'error'); }
  };
  const doWithhold = async () => {
    if (reason.trim().length < 5) { toast('Give a reason for withholding results.', 'error'); return; }
    try { await insAPI.withholdResults(item.type, item.id, reason.trim()); toast('Results withheld.'); setWithhold(false); setReason(''); st.reload(); }
    catch (e) { toast(errorText(e), 'error'); }
  };
  return (
    <li className="sp-list-item" style={{ flexWrap: 'wrap' }}>
      <div className="sp-grow"><strong>{item.title}</strong>
        <span className="sp-muted sp-small">{item.type === 'EXAM' ? 'Exam' : 'Quiz'}{s ? ` · ${s.totalSubmissions ?? 0} submissions · ${s.gradedCount ?? 0} graded${s.ungradedCount ? ` · ${s.ungradedCount} still ungraded` : ''}` : ''}</span></div>
      {st.loading && !s ? <span className="sp-muted sp-small">Checking…</span> : st.error ? <span className="sp-muted sp-small">Status unavailable</span> : (
        <>
          <span className={`sp-pill ${s?.resultsPublished ? 'sp-pill-green' : s?.resultsWithheld ? 'sp-pill-red' : 'sp-pill-yellow'}`}>{s?.resultsPublished ? 'Published' : s?.resultsWithheld ? 'Withheld' : 'Not published'}</span>
          {!s?.resultsPublished && <button type="button" className="sp-btn sp-btn-green sp-btn-sm" onClick={publish} title={s?.ungradedCount ? 'Ungraded answers will show as pending to students' : undefined}>Publish</button>}
          {!s?.resultsWithheld && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setWithhold(!withhold)} aria-expanded={withhold}>Withhold</button>}
        </>
      )}
      {withhold && (
        <div className="sp-row" style={{ width: '100%' }}>
          <label className="sr-only" htmlFor={`wh-${item.type}-${item.id}`}>Reason for withholding</label>
          <input id={`wh-${item.type}-${item.id}`} className="sp-input" style={{ flex: 1, minWidth: 200 }} placeholder="Reason (shown to students)" value={reason} onChange={(e) => setReason(e.target.value)} />
          <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" onClick={doWithhold}>Withhold results</button>
        </div>
      )}
    </li>
  );
}
