import React, { useState } from 'react';
import { BookOpen, ClipboardCheck, Flag, ListChecks, Plus, ShieldAlert, Users } from 'lucide-react';
import { useInstructor, STATUS_TONE, statusLabel } from '../InstructorPortal';
import { insAPI } from '../instructorApi';
import { errorText } from '../../student/studentApi';
import { HONORIFIC, AsyncBlock, Empty, ErrorNote, Loading, Modal, PageHead, Panel, asList, fmtDate, fmtMoney, go, toneFor, useAsync, useToast } from '../../student/ui';

// Page 12 — Instructor dashboard: courses, pending tasks, association requests
// (FR-I15, I33, I35, I58–I60).
const firstName = (n) => (n || 'there').replace(HONORIFIC, '').trim().split(/\s+/)[0] || 'there';
const greeting = () => { const h = new Date().getHours(); return h < 12 ? 'Good morning' : h < 17 ? 'Good afternoon' : 'Good evening'; };

export default function InstructorDashboardPage() {
  const { user, courses, courseList } = useInstructor();
  const overview = useAsync(() => insAPI.enrollmentOverview(), []);
  const pending = useAsync(() => insAPI.pendingCount(), []);
  const earnings = useAsync(() => insAPI.earningsSummary(), []);
  const ov = overview.data;

  return (
    <>
      <PageHead eyebrow="Instructor dashboard" title={`${greeting()}, ${firstName(user?.name)}`}
        description="Your courses, what needs your attention and how learners are doing."
        actions={<button type="button" className="sp-btn sp-btn-primary" onClick={() => go('courses/new')}><Plus size={15} aria-hidden="true" />New course</button>} />

      <div className="sp-stats">
        <div className="sp-stat sp-stat-blue"><span>Courses</span><strong className="sp-num">{courses.data ? courseList.length : '—'}</strong><small>{courseList.filter((c) => c.status === 'PUBLISHED').length} published</small></div>
        <div className="sp-stat sp-stat-green"><span>Students</span><strong className="sp-num">{ov ? ov.totalEnrollments : '—'}</strong><small>{ov ? `${ov.totalActiveStudents} active · ${Math.round(ov.overallCompletionRate || 0)}% completion` : 'Across your courses'}</small></div>
        <div className="sp-stat sp-stat-yellow"><span>To grade</span><strong className="sp-num">{pending.data ? pending.data.totalPendingCount : '—'}</strong><small>Descriptive answers and assignments</small></div>
        <div className="sp-stat"><span>Net earnings</span><strong className="sp-num">{earnings.data ? fmtMoney(earnings.data.netEarnings, earnings.data.currency || 'INR') : '—'}</strong><small>{earnings.data ? `${fmtMoney(earnings.data.unpaidBalanceAmount)} not yet paid out` : 'After commission and taxes'}</small></div>
      </div>

      <div className="sp-grid sp-grid-main">
        <div className="sp-stack">
          <Panel title="Your courses" description="Open a course to edit its curriculum, pricing and communications." id="ins-courses">
            <AsyncBlock state={courses} empty={() => courseList.length === 0} emptyTitle="No courses yet"
              emptyAction={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => go('courses/new')}><Plus size={14} aria-hidden="true" />Create your first course</button>} rows={4}>
              {() => (
                <div className="sp-folders">
                  {courseList.map((c) => (
                    <article key={c.id} className="sp-folder" data-tone={toneFor(c.id)}>
                      <div className="sp-between" style={{ alignItems: 'flex-start' }}>
                        <h3>{c.title}</h3>
                        <span className={`sp-pill ${STATUS_TONE[c.status] || ''}`}>{statusLabel(c.status)}</span>
                      </div>
                      <span className="sp-muted sp-small">{c.category || 'Uncategorised'}</span>
                      <div className="sp-folder-meta"><span><Users size={13} aria-hidden="true" /> {c.enrollmentCount ?? 0} students</span><strong className="sp-num">{c.isFree ? 'Free' : fmtMoney(c.price)}</strong></div>
                      {c.rejectionReason && <p className="sp-small" style={{ color: 'var(--sp-red)' }}>Admin: {c.rejectionReason}</p>}
                      <div className="sp-folder-foot">
                        <button type="button" className="sp-btn sp-btn-dark sp-btn-sm" onClick={() => go(`courses/${c.id}`)}><BookOpen size={14} aria-hidden="true" />Manage</button>
                        <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => go(`assessments?course=${c.id}`)}><ListChecks size={14} aria-hidden="true" />Tests</button>
                      </div>
                    </article>
                  ))}
                </div>
              )}
            </AsyncBlock>
          </Panel>
        </div>
        <div className="sp-stack">
          <AttentionPanel pending={pending} />
          <AssociationPanel />
        </div>
      </div>
    </>
  );
}

function AttentionPanel({ pending }) {
  const reports = useAsync(() => insAPI.reportedQuestions({ status: 'PENDING' }), []);
  const flagged = useAsync(() => insAPI.flaggedAttempts({ status: 'PENDING' }), []);
  const alerts = useAsync(() => insAPI.gradingAlerts(), []);
  const rows = [
    { icon: ClipboardCheck, tone: 'yellow', label: 'Answers to grade', count: pending.data?.totalPendingCount, loading: pending.loading, go: 'review/grading' },
    { icon: Flag, tone: 'red', label: 'Reported questions', count: asList(reports.data).length, loading: reports.loading, go: 'review/reports' },
    { icon: ShieldAlert, tone: 'blue', label: 'Flagged exam attempts', count: asList(flagged.data).length, loading: flagged.loading, go: 'review/flagged' },
  ];
  return (
    <Panel title="Needs your attention" description="Pending work across all your courses." id="ins-attention">
      <ul className="sp-list">
        {rows.map((r) => (
          <li key={r.label} className="sp-list-item">
            <span className="sp-chip-icon" style={{ background: `var(--sp-${r.tone}-soft)`, color: r.tone === 'red' ? 'var(--sp-red)' : r.tone === 'yellow' ? '#6d5200' : 'var(--sp-blue-ink)' }} aria-hidden="true"><r.icon size={17} /></span>
            <div className="sp-grow"><strong>{r.label}</strong><span className="sp-muted sp-small">{r.loading ? 'Loading…' : r.count ? `${r.count} waiting` : 'Nothing waiting'}</span></div>
            <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => go(r.go)}>Open</button>
          </li>
        ))}
      </ul>
      <hr className="sp-divider" />
      <h3 className="sp-label" style={{ marginBottom: 6 }}>Recent grading alerts</h3>
      {alerts.loading ? <Loading rows={2} /> : alerts.error ? <ErrorNote error={alerts.error} onRetry={alerts.reload} /> : asList(alerts.data).length === 0 ? <p className="sp-muted sp-small">No alerts.</p> : (
        <ul className="sp-list">
          {asList(alerts.data).slice(0, 4).map((a) => (
            <li key={a.id} className="sp-list-item"><div className="sp-grow"><strong>{a.title}</strong><span className="sp-muted sp-small">{a.courseTitle} · {fmtDate(a.sentAt)}</span></div>{a.pendingCount != null && <span className="sp-pill sp-pill-yellow">{a.pendingCount}</span>}</li>
          ))}
        </ul>
      )}
    </Panel>
  );
}

// FR-I58–I60: request to teach an existing course; approval may be required.
function AssociationPanel() {
  const toast = useToast();
  const requests = useAsync(() => insAPI.associationRequests(), []);
  const [open, setOpen] = useState(false);
  const tone = (s) => (s === 'APPROVED' ? 'sp-pill-green' : s === 'REJECTED' ? 'sp-pill-red' : s === 'CANCELLED' ? '' : 'sp-pill-yellow');
  const cancel = async (r) => { try { await insAPI.cancelAssociation(r.id); requests.reload(); toast('Request withdrawn.'); } catch (e) { toast(errorText(e), 'error'); } };
  return (
    <Panel title="Co-teaching requests" description="Ask to join a course another instructor runs. An admin approves where needed." id="ins-assoc"
      actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setOpen(true)}><Plus size={14} aria-hidden="true" />Request a course</button>}>
      <AsyncBlock state={requests} emptyTitle="No requests" empty="Requests you send appear here with their status." rows={2}>
        {(list) => (
          <ul className="sp-list">
            {list.map((r) => (
              <li key={r.id} className="sp-list-item">
                <div className="sp-grow"><strong>{r.courseTitle}</strong><span className="sp-muted sp-small">{r.courseOwnerName ? `Owner ${r.courseOwnerName} · ` : ''}sent {fmtDate(r.createdAt)}{r.adminNotes ? ` · ${r.adminNotes}` : ''}</span></div>
                <span className={`sp-pill ${tone(r.status)}`}>{statusLabel(r.status)}</span>
                {r.status === 'PENDING' && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => cancel(r)}>Withdraw</button>}
              </li>
            ))}
          </ul>
        )}
      </AsyncBlock>
      {open && <RequestCourseDialog onClose={(sent) => { setOpen(false); if (sent) { requests.reload(); toast('Request sent.'); } }} />}
    </Panel>
  );
}

function RequestCourseDialog({ onClose }) {
  const [search, setSearch] = useState('');
  const available = useAsync(() => insAPI.availableCourses(search.trim() || undefined), [search]);
  const [pick, setPick] = useState(null); const [message, setMessage] = useState('');
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const send = async () => {
    if (!pick) { setError('Choose a course.'); return; }
    setBusy(true); setError('');
    try { await insAPI.requestAssociation({ courseId: pick, requestedRole: 'co-instructor', message: message.trim() || null }); onClose(true); }
    catch (e) { setError(errorText(e, 'The request could not be sent.')); } finally { setBusy(false); }
  };
  const list = asList(available.data).filter((c) => !c.alreadyAssociated);
  return (
    <Modal title="Request to co-teach a course" onClose={() => onClose(false)} labelledBy="assoc-title"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={send} disabled={busy}>{busy ? 'Sending…' : 'Send request'}</button></>}>
      <div className="sp-field"><label htmlFor="assoc-search">Find a course</label><input id="assoc-search" className="sp-input" type="search" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Course title or category" /></div>
      {available.loading ? <Loading rows={2} /> : available.error ? <ErrorNote error={available.error} onRetry={available.reload} /> : list.length === 0 ? <Empty title="No courses available" /> : (
        <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6, maxHeight: 240, overflowY: 'auto' }}>
          <legend className="sr-only">Course</legend>
          {list.map((c) => (
            <label key={c.courseId} className="sp-option"><input type="radio" name="assoc" checked={pick === c.courseId} onChange={() => setPick(c.courseId)} disabled={!!c.activeRequestId} />
              <span style={{ display: 'grid' }}><strong>{c.title}</strong><span className="sp-muted sp-small">{c.category} · {c.ownerInstructorName}{c.activeRequestId ? ' · request pending' : ''}</span></span></label>
          ))}
        </fieldset>
      )}
      <div className="sp-field"><label htmlFor="assoc-msg">Message (optional)</label><textarea id="assoc-msg" className="sp-textarea" style={{ minHeight: 70 }} value={message} onChange={(e) => setMessage(e.target.value)} placeholder="Why you would like to teach this course" /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}
