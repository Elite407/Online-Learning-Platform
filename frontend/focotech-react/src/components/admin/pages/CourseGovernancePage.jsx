import React, { useState } from 'react';
import { BadgeCheck, MessageSquareWarning, Ellipsis, Search, Users } from 'lucide-react';
import { admAPI, label, rows, Status } from '../adminApi';
import { Pager, TabbedPage } from '../common';
import { Confirm } from '../../instructor/common';
import { errorText } from '../../student/studentApi';
import { AsyncBlock, Empty, Loading, Modal, Panel, toneFor, useAsync, usePortalRoute, useToast } from './_ui';

// Page 21 — Course governance (FR-A10–A15).
const TABS = [{ id: 'catalog', label: 'Catalog & review' }, { id: 'associations', label: 'Co-instructor requests' }];
const isPub = (s) => String(s).toUpperCase() === 'PUBLISHED';
const isPending = (s) => ['PENDING', 'PENDING_REVIEW'].includes(String(s).toUpperCase());

export default function CourseGovernancePage({ tab }) {
  return (
    <TabbedPage eyebrow="Courses" title="Course governance" description="Review submissions before they reach students, and step in on published courses when you need to." tabs={TABS} tab={tab} base="courses">
      {(t) => (t === 'associations' ? <Associations /> : <Catalog />)}
    </TabbedPage>
  );
}

function Catalog() {
  const toast = useToast();
  const route = usePortalRoute();
  const [q, setQ] = useState('');
  const [f, setF] = useState({ search: '', status: route.query.get('status') || '', page: 0 });
  const list = useAsync(() => admAPI.courses({ search: f.search || undefined, status: f.status || undefined, page: f.page, size: 9 }), [f.search, f.status, f.page]);
  const [act, setAct] = useState(null);
  const courses = rows(list.data);
  const set = (c) => setF((x) => ({ ...x, page: 0, ...c }));
  const run = async (fn, msg) => { try { await fn(); toast(msg); list.reload(); } catch (e) { toast(errorText(e), 'error'); } };

  return (
    <>
      <form className="adm-filters adm-filters-bare" onSubmit={(e) => { e.preventDefault(); set({ search: q.trim() }); }}>
        <div className="sp-field adm-grow"><label htmlFor="c-q">Find a course</label><div className="adm-inline"><input id="c-q" type="search" className="sp-input" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Title, description or instructor" /><button type="submit" className="sp-btn sp-btn-ghost sp-icon-btn" aria-label="Search"><Search size={16} /></button></div></div>
        <div className="adm-seg" role="radiogroup" aria-label="Status">
          {[['', 'All'], ['pending_review', 'Awaiting review'], ['published', 'Published'], ['draft', 'Draft'], ['archived', 'Archived']].map(([v, l]) => (
            <button key={v} type="button" role="radio" aria-checked={f.status === v} className={f.status === v ? 'is-on' : ''} onClick={() => set({ status: v })}>{l}</button>
          ))}
        </div>
      </form>
      <AsyncBlock state={{ ...list, data: list.data && courses }} emptyTitle={f.status === 'pending_review' ? 'Nothing waiting for review' : 'No courses match'} rows={4}>
        {() => (
          <>
            <p className="sp-muted sp-small" role="status" style={{ margin: '0 0 10px' }}>{list.data?.totalElements ?? courses.length} courses</p>
            <div className="sp-folders adm-course-grid">
              {courses.map((c) => (
                <article key={c.id} className="sp-folder adm-course" data-tone={isPending(c.status) ? 'yellow' : isPub(c.status) ? 'green' : 'sand'}>
                  <div className="sp-between"><Status value={isPending(c.status) ? 'PENDING_REVIEW' : c.status} /><span className="sp-muted sp-small">#{c.id}</span></div>
                  <h3>{c.title}</h3>
                  {c.description && <p className="sp-small adm-clamp">{c.description}</p>}
                  <div className="sp-folder-foot">
                    <span className="sp-small">{c.instructorName || 'Instructor not listed'}</span>
                    <div className="adm-actions">
                      {isPending(c.status) && <><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setAct({ kind: 'review', c })}><MessageSquareWarning size={14} aria-hidden="true" />Send back</button><button type="button" className="sp-btn sp-btn-green sp-btn-sm" onClick={() => run(() => admAPI.approveCourse(c.id), `“${c.title}” is now live.`)}><BadgeCheck size={14} aria-hidden="true" />Approve</button></>}
                      {isPub(c.status) && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setAct({ kind: 'unpublish', c })}>Unpublish</button>}
                      <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 32, height: 32 }} aria-label={`More actions for ${c.title}`} onClick={() => setAct({ kind: 'more', c })}><Ellipsis size={16} /></button>
                    </div>
                  </div>
                </article>
              ))}
            </div>
            <Pager page={f.page} pages={list.data?.totalPages} onPage={(p) => setF((x) => ({ ...x, page: p }))} label="Course" />
          </>
        )}
      </AsyncBlock>
      {act?.kind === 'review' && <ReviewDialog course={act.c} onClose={(ok) => { setAct(null); if (ok) list.reload(); }} />}
      {act?.kind === 'more' && <CourseActions course={act.c} onClose={(next) => setAct(next || null)} />}
      {act?.kind === 'unpublish' && <Confirm title={`Unpublish “${act.c.title}”?`} confirmLabel="Unpublish" onClose={() => setAct(null)} onConfirm={() => run(() => admAPI.unpublishCourse(act.c.id), 'Course unpublished. It is back in draft.')}>It disappears from the catalog. Enrolled students keep access to what they bought.</Confirm>}
      {act?.kind === 'archive' && <Confirm title={`Archive “${act.c.title}”?`} confirmLabel="Archive" onClose={() => setAct(null)} onConfirm={() => run(() => admAPI.archiveCourse(act.c.id), 'Course archived.')}>Archived courses are hidden everywhere and cannot take new enrolments.</Confirm>}
      {act?.kind === 'delete' && <Confirm title={`Delete “${act.c.title}”?`} confirmLabel="Delete course" onClose={() => setAct(null)} onConfirm={() => run(() => admAPI.deleteCourse(act.c.id), 'Course deleted.')}>This cannot be undone here. Payment and audit records are kept.</Confirm>}
    </>
  );
}

function ReviewDialog({ course, onClose }) {
  const toast = useToast();
  const [decision, setDecision] = useState('request-changes'); const [reason, setReason] = useState('');
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const send = async () => {
    if (reason.trim().length < 10) return setError('Tell the instructor what to change (at least 10 characters).');
    setBusy(true); setError('');
    try { await admAPI.reviewCourse(course.id, decision, reason.trim()); toast(decision === 'reject' ? 'Submission rejected.' : 'Changes requested. The instructor has been told.'); onClose(true); }
    catch (e) { setError(errorText(e, 'The review could not be sent.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={`Send back “${course.title}”`} onClose={() => onClose(false)} labelledBy="rv-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className={`sp-btn ${decision === 'reject' ? 'sp-btn-danger' : 'sp-btn-primary'}`} onClick={send} disabled={busy}>{busy ? 'Sending…' : decision === 'reject' ? 'Reject submission' : 'Request changes'}</button></>}>
      <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
        <legend className="sp-label" style={{ marginBottom: 4 }}>Decision</legend>
        <label className="sp-option"><input type="radio" name="rv" checked={decision === 'request-changes'} onChange={() => setDecision('request-changes')} /><span><strong>Request changes</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>The instructor fixes it and resubmits.</span></span></label>
        <label className="sp-option"><input type="radio" name="rv" checked={decision === 'reject'} onChange={() => setDecision('reject')} /><span><strong>Reject</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>The course is not suitable for the platform.</span></span></label>
      </fieldset>
      <div className="sp-field"><label htmlFor="rv-reason">Feedback for the instructor</label><textarea id="rv-reason" className="sp-textarea" value={reason} onChange={(e) => setReason(e.target.value)} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function CourseActions({ course, onClose }) {
  const toast = useToast();
  const team = useAsync(() => admAPI.courseInstructors(course.id), [course.id]);
  const [f, setF] = useState({ instructorId: '', role: 'CO_INSTRUCTOR' }); const [busy, setBusy] = useState(false);
  const assign = async (e) => {
    e.preventDefault(); const id = Number(f.instructorId);
    if (!Number.isSafeInteger(id) || id < 1) { toast('Enter the instructor’s account number.', 'error'); return; }
    setBusy(true);
    try { await admAPI.assignCourseInstructor(course.id, { instructorId: id, role: f.role }); toast('Instructor assigned.'); setF({ ...f, instructorId: '' }); team.reload(); }
    catch (err) { toast(errorText(err, 'The instructor could not be assigned.'), 'error'); } finally { setBusy(false); }
  };
  const remove = async (t) => { try { await admAPI.removeCourseInstructor(course.id, t.instructorId); toast('Co-instructor removed.'); team.reload(); } catch (e) { toast(errorText(e), 'error'); } };
  return (
    <Modal title={course.title} onClose={() => onClose()} labelledBy="ca-dlg" wide>
      <section style={{ display: 'grid', gap: 10 }}>
        <h3 className="adm-h3"><Users size={16} aria-hidden="true" />Teaching team</h3>
        {team.loading ? <Loading rows={2} /> : team.error ? <p className="sp-error">{errorText(team.error)}</p> : rows(team.data).length === 0 ? <Empty title="No instructors listed" /> : (
          <ul className="sp-list">{rows(team.data).map((t) => (
            <li key={t.instructorId} className="sp-list-item"><div className="sp-grow"><strong>{t.name || t.instructorName || `Instructor #${t.instructorId}`}</strong><span className="sp-muted sp-small">#{t.instructorId}</span></div><span className="sp-pill">{label(t.role)}</span>{t.role === 'CO_INSTRUCTOR' && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => remove(t)}>Remove</button>}</li>
          ))}</ul>
        )}
        <form className="adm-filters adm-filters-bare" onSubmit={assign}>
          <div className="sp-field"><label htmlFor="ca-id">Instructor ID</label><input id="ca-id" className="sp-input sp-num" type="number" min="1" value={f.instructorId} onChange={(e) => setF({ ...f, instructorId: e.target.value })} /></div>
          <div className="sp-field"><label htmlFor="ca-role">As</label><select id="ca-role" className="sp-select" value={f.role} onChange={(e) => setF({ ...f, role: e.target.value })}><option value="CO_INSTRUCTOR">Co-instructor</option><option value="OWNER">Owner</option></select></div>
          <button type="submit" className="sp-btn sp-btn-primary sp-btn-sm adm-clear" disabled={busy}>Assign</button>
        </form>
      </section>
      <section className="adm-danger-zone">
        <h3 className="adm-h3">Remove from the catalog</h3>
        <div className="sp-row">
          <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => onClose({ kind: 'archive', c: course })}>Archive course</button>
          <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" onClick={() => onClose({ kind: 'delete', c: course })}>Delete course</button>
        </div>
      </section>
    </Modal>
  );
}

function Associations() {
  const toast = useToast();
  const list = useAsync(() => admAPI.associationRequests(), []);
  const [confirm, setConfirm] = useState(null);
  return (
    <Panel title="Co-instructor requests" description="Instructors asking to join someone else’s course.">
      <AsyncBlock state={{ ...list, data: list.data && rows(list.data) }} emptyTitle="No requests" rows={3}>
        {(items) => (
          <ul className="sp-list">{items.map((r) => {
            const pending = String(r.status).toUpperCase() === 'PENDING';
            return (
              <li key={r.id} className="sp-list-item">
                <span className={`sp-dot sp-dot-${toneFor(r.id)}`} aria-hidden="true" />
                <div className="sp-grow"><strong>{r.instructorName}</strong><span className="sp-muted sp-small">wants to join <b>{r.courseTitle}</b> as {label(r.requestedRole)}</span></div>
                <Status value={r.status} />
                {pending && <><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setConfirm({ r, d: 'reject' })}>Decline</button><button type="button" className="sp-btn sp-btn-green sp-btn-sm" onClick={() => setConfirm({ r, d: 'approve' })}>Approve</button></>}
              </li>
            );
          })}</ul>
        )}
      </AsyncBlock>
      {confirm && <Confirm title={confirm.d === 'approve' ? `Add ${confirm.r.instructorName} to “${confirm.r.courseTitle}”?` : 'Decline this request?'} danger={confirm.d !== 'approve'} confirmLabel={confirm.d === 'approve' ? 'Approve request' : 'Decline request'} onClose={() => setConfirm(null)}
        onConfirm={async () => { try { await admAPI.decideAssociation(confirm.r.id, confirm.d); toast(confirm.d === 'approve' ? 'Request approved.' : 'Request declined.'); list.reload(); } catch (e) { toast(errorText(e), 'error'); } }}>
        {confirm.d === 'approve' ? 'They can edit course content and see its students straight away.' : 'The instructor is told their request was declined.'}
      </Confirm>}
    </Panel>
  );
}
