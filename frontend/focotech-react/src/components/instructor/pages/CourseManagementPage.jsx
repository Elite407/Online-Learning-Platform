import React, { useEffect, useState } from 'react';
import { ArrowDown, ArrowLeft, ArrowUp, CalendarClock, FileUp, Megaphone, MessageSquare, Pin, Plus, Save, Send, Trash2 } from 'lucide-react';
import { useInstructor, STATUS_TONE, statusLabel } from '../InstructorPortal';
import { insAPI } from '../instructorApi';
import { errorText } from '../../student/studentApi';
import { Confirm, fromInput, localZone, num, toInput } from '../common';
import {
  AsyncBlock, Empty, ErrorNote, Loading, Modal, PageHead, Panel, Tabs, asList, fmtDate, fmtDateTime, fmtMoney, go, timeZoneLabel, useAsync, useToast,
} from '../../student/ui';

// Page 13 — Course management (FR-I05–I18, I39–I42, I51, I52, I56, I59).
const TABS = [
  { id: 'details', label: 'Details & review' }, { id: 'curriculum', label: 'Curriculum' }, { id: 'lectures', label: 'Video lectures' },
  { id: 'pricing', label: 'Pricing' }, { id: 'communications', label: 'Communications' }, { id: 'engagement', label: 'Engagement' },
  { id: 'certificate', label: 'Certificate' },
];

export default function CourseManagementPage({ courseId, tab }) {
  const { courseList, courses } = useInstructor();
  if (courseId === 'new') return <NewCourse onCreated={(c) => { courses.reload(); go(`courses/${c.id}`); }} />;
  if (!courseId) {
    return (
      <>
        <PageHead eyebrow="Courses" title="Course management" description="Choose a course to edit, or create a new one."
          actions={<button type="button" className="sp-btn sp-btn-primary" onClick={() => go('courses/new')}><Plus size={15} aria-hidden="true" />New course</button>} />
        <Panel>
          <AsyncBlock state={courses} empty={() => courseList.length === 0} emptyTitle="No courses yet" rows={4}>
            {() => (
              <div className="sp-table-wrap">
                <table className="sp-table">
                  <thead><tr><th scope="col">Course</th><th scope="col">Status</th><th scope="col">Students</th><th scope="col">Price</th><th scope="col"><span className="sr-only">Open</span></th></tr></thead>
                  <tbody>{courseList.map((c) => (
                    <tr key={c.id}><td><strong>{c.title}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>{c.category}</span></td>
                      <td><span className={`sp-pill ${STATUS_TONE[c.status] || ''}`}>{statusLabel(c.status)}</span></td>
                      <td className="sp-num">{c.enrollmentCount ?? 0}</td><td className="sp-num">{c.isFree ? 'Free' : fmtMoney(c.price)}</td>
                      <td><button type="button" className="sp-link" onClick={() => go(`courses/${c.id}`)}>Manage</button></td></tr>
                  ))}</tbody>
                </table>
              </div>
            )}
          </AsyncBlock>
        </Panel>
      </>
    );
  }
  const current = TABS.some((t) => t.id === tab) ? tab : 'details';
  return <CourseEditor key={courseId} courseId={courseId} tab={current} />;
}

function CourseEditor({ courseId, tab }) {
  const { courses } = useInstructor();
  const course = useAsync(() => insAPI.course(courseId), [courseId]);
  const c = course.data;
  const refreshCourse = () => { course.reload(); courses.reload(); };
  return (
    <>
      <div className="sp-page-head">
        <div style={{ minWidth: 0 }}>
          <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" style={{ marginBottom: 8 }} onClick={() => go('courses')}><ArrowLeft size={15} aria-hidden="true" />All courses</button>
          <div className="sp-eyebrow">Course management</div>
          <h1>{c?.title || (course.loading ? 'Loading…' : 'Course')}</h1>
          {c && <p><span className={`sp-pill ${STATUS_TONE[c.status] || ''}`}>{statusLabel(c.status)}</span> · {c.enrollmentCount ?? 0} students · created {fmtDate(c.createdAt)}</p>}
        </div>
        <div className="sp-row">
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => go(`assessments?course=${courseId}`)}>Assessments</button>
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => go(`analytics/overview?course=${courseId}`)}>Analytics</button>
        </div>
      </div>
      {course.error && <ErrorNote error={course.error} onRetry={course.reload} />}
      <Tabs label="Course sections" value={tab} onChange={(id) => go(`courses/${courseId}/${id}`)} tabs={TABS} />
      {tab === 'details' && c && <DetailsTab course={c} onSaved={refreshCourse} />}
      {tab === 'curriculum' && <CurriculumTab courseId={courseId} />}
      {tab === 'lectures' && <LecturesTab courseId={courseId} />}
      {tab === 'pricing' && <PricingTab courseId={courseId} onSaved={refreshCourse} />}
      {tab === 'communications' && <CommunicationsTab courseId={courseId} course={c} />}
      {tab === 'engagement' && <EngagementTab courseId={courseId} />}
      {tab === 'certificate' && <CertificateTab courseId={courseId} />}
    </>
  );
}

// ---------------------------------------------------------------------------
function NewCourse({ onCreated }) {
  const toast = useToast();
  const [f, setF] = useState({ title: '', description: '', category: '', outcomes: '', price: '', enrollmentLimit: '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF((x) => ({ ...x, [k]: e.target.value }));
  const submit = async (asDraft) => {
    if (!f.title.trim()) { setError('Give the course a title.'); return; }
    if (!asDraft && (!f.description.trim() || !f.category.trim())) { setError('A description and a category are needed. Save as draft to finish later.'); return; }
    setBusy(true); setError('');
    const body = { title: f.title.trim(), description: f.description.trim(), category: f.category.trim(), learningOutcomes: f.outcomes.split('\n').map((s) => s.trim()).filter(Boolean), price: num(f.price), enrollmentLimit: num(f.enrollmentLimit) };
    try { const c = await (asDraft ? insAPI.saveDraft(body) : insAPI.createCourse(body)); toast(asDraft ? 'Draft saved.' : 'Course created as a draft. Add its curriculum next.'); onCreated(c); }
    catch (e) { setError(errorText(e, 'The course could not be created.')); } finally { setBusy(false); }
  };
  return (
    <>
      <PageHead eyebrow="New course" title="Create a course" description="Courses start as drafts. Submit for admin review when the curriculum is ready." />
      <Panel>
        <div style={{ display: 'grid', gap: 14, maxWidth: 720 }}>
          <div className="sp-field"><label htmlFor="nc-title">Title</label><input id="nc-title" className="sp-input" maxLength={200} value={f.title} onChange={set('title')} /></div>
          <div className="sp-field"><label htmlFor="nc-desc">Description</label><textarea id="nc-desc" className="sp-textarea" value={f.description} onChange={set('description')} /></div>
          <div className="sp-grid sp-grid-3" style={{ gap: 12 }}>
            <div className="sp-field"><label htmlFor="nc-cat">Category</label><input id="nc-cat" className="sp-input" value={f.category} onChange={set('category')} placeholder="Web development" /></div>
            <div className="sp-field"><label htmlFor="nc-price">Price (₹)</label><input id="nc-price" className="sp-input sp-num" type="number" min="0" value={f.price} onChange={set('price')} placeholder="0 for free" /></div>
            <div className="sp-field"><label htmlFor="nc-limit">Enrolment limit</label><input id="nc-limit" className="sp-input sp-num" type="number" min="1" value={f.enrollmentLimit} onChange={set('enrollmentLimit')} placeholder="No limit" /></div>
          </div>
          <div className="sp-field"><label htmlFor="nc-out">Learning outcomes</label><textarea id="nc-out" className="sp-textarea" value={f.outcomes} onChange={set('outcomes')} placeholder="One outcome per line" /></div>
          <p className="sp-hint">Describe this as a platform completion course. Do not claim accreditation, a degree or credit unless an approved body offers it.</p>
          {error && <p className="sp-error" role="alert">{error}</p>}
          <div className="sp-row">
            <button type="button" className="sp-btn sp-btn-primary" onClick={() => submit(false)} disabled={busy}><Save size={15} aria-hidden="true" />Create course</button>
            <button type="button" className="sp-btn sp-btn-ghost" onClick={() => submit(true)} disabled={busy}>Save as draft</button>
            <button type="button" className="sp-btn sp-btn-ghost" onClick={() => go('courses')}>Cancel</button>
          </div>
        </div>
      </Panel>
    </>
  );
}

function DetailsTab({ course, onSaved }) {
  const toast = useToast();
  const review = useAsync(() => insAPI.reviewStatus(course.id), [course.id, course.status]);
  const team = useAsync(() => insAPI.courseInstructors(course.id), [course.id]);
  const [f, setF] = useState({ title: course.title || '', description: course.description || '' });
  const [busy, setBusy] = useState(false); const [confirm, setConfirm] = useState(null);
  useEffect(() => { setF({ title: course.title || '', description: course.description || '' }); }, [course.id]); // eslint-disable-line react-hooks/exhaustive-deps
  const save = async () => {
    setBusy(true);
    try { await insAPI.updateCourse(course.id, { id: course.id, title: f.title.trim(), description: f.description.trim() }); toast('Course details saved.'); onSaved(); }
    catch (e) { toast(errorText(e, 'Could not save the course.'), 'error'); } finally { setBusy(false); }
  };
  const act = async (fn, msg) => { try { await fn(); toast(msg); onSaved(); review.reload(); } catch (e) { toast(errorText(e), 'error'); } };
  const r = review.data;
  const canSubmit = ['DRAFT', 'UNPUBLISHED'].includes(course.status);
  const canResubmit = ['CHANGES_REQUESTED', 'REJECTED'].includes(course.status) && r?.canResubmit !== false;
  return (
    <div className="sp-grid sp-grid-main">
      <Panel title="Course details">
        <div style={{ display: 'grid', gap: 12 }}>
          <div className="sp-field"><label htmlFor="cd-title">Title</label><input id="cd-title" className="sp-input" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
          <div className="sp-field"><label htmlFor="cd-desc">Description</label><textarea id="cd-desc" className="sp-textarea" style={{ minHeight: 140 }} value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
          <div className="sp-row sp-small sp-muted"><span>Category: {course.category || '—'}</span>{asList(course.learningOutcomes).length > 0 && <span>· {course.learningOutcomes.length} learning outcomes</span>}</div>
          <div><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy || r?.canEdit === false}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save details'}</button>{r?.canEdit === false && <span className="sp-hint" style={{ marginLeft: 10 }}>Editing is locked while the course is under review.</span>}</div>
        </div>
      </Panel>
      <div className="sp-stack">
        <Panel title="Review & publishing" description="Admins review a course before it goes live.">
          {review.loading && !r ? <Loading rows={3} /> : review.error ? <ErrorNote error={review.error} onRetry={review.reload} /> : (
            <div style={{ display: 'grid', gap: 10 }}>
              <span className={`sp-pill ${STATUS_TONE[course.status] || ''}`} style={{ justifySelf: 'start' }}>{statusLabel(course.status)}</span>
              {r?.submittedAt && <span className="sp-small">Submitted {fmtDateTime(r.submittedAt)}{r.reviewedAt ? ` · reviewed ${fmtDateTime(r.reviewedAt)}` : ''}</span>}
              {(r?.changeRequestReason || r?.rejectionReason || r?.adminComments) && <p className="sp-warning sp-small">{r.changeRequestReason || r.rejectionReason || r.adminComments}</p>}
              <div className="sp-row">
                {canSubmit && <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => act(() => insAPI.submitForReview(course.id), 'Sent for admin review.')}><Send size={14} aria-hidden="true" />Submit for review</button>}
                {canResubmit && <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => act(() => insAPI.resubmit(course.id), 'Resubmitted for review.')}><Send size={14} aria-hidden="true" />Resubmit</button>}
                {course.status === 'PUBLISHED' && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setConfirm('UNPUBLISHED')}>Unpublish</button>}
                {course.status !== 'ARCHIVED' && <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" onClick={() => setConfirm('ARCHIVED')}>Archive</button>}
              </div>
              {asList(r?.submissionHistory).length > 0 && (
                <details><summary className="sp-small" style={{ cursor: 'pointer', fontWeight: 700 }}>Submission history ({r.submissionHistory.length})</summary>
                  <ul className="sp-list" style={{ marginTop: 6 }}>{r.submissionHistory.map((h) => <li key={h.id} className="sp-list-item"><div className="sp-grow"><strong>#{h.submissionNumber} · {statusLabel(h.status)}</strong><span className="sp-muted sp-small">{fmtDateTime(h.submittedAt)}{h.reviewComments ? ` · ${h.reviewComments}` : ''}</span></div></li>)}</ul>
                </details>
              )}
            </div>
          )}
        </Panel>
        <Panel title="Teaching team">
          <AsyncBlock state={team} emptyTitle="Only you" rows={2}>
            {(list) => <ul className="sp-list">{list.map((t) => <li key={t.instructorId || t.id} className="sp-list-item"><div className="sp-grow"><strong>{t.name || t.instructorName}</strong><span className="sp-muted sp-small">{(t.role || 'instructor').toString().toLowerCase()}</span></div></li>)}</ul>}
          </AsyncBlock>
        </Panel>
      </div>
      {confirm && (
        <Confirm title={confirm === 'ARCHIVED' ? 'Archive this course?' : 'Unpublish this course?'} confirmLabel={confirm === 'ARCHIVED' ? 'Archive' : 'Unpublish'}
          onClose={() => setConfirm(null)} onConfirm={() => act(() => insAPI.setStatus(course.id, confirm), confirm === 'ARCHIVED' ? 'Course archived.' : 'Course unpublished.')}>
          {confirm === 'ARCHIVED' ? 'Archived courses are hidden from the catalog. Enrolled students keep their records according to platform policy.' : 'New students will not be able to find or enrol in the course. Enrolled students keep access.'}
        </Confirm>
      )}
    </div>
  );
}

// ---------------------------------------------------------------------------
// Curriculum: modules → sections → lessons (FR-I06, I16, I18) + materials (FR-I14, I17).
function CurriculumTab({ courseId }) {
  const toast = useToast();
  const tree = useAsync(() => insAPI.structure(courseId), [courseId]);
  const [adding, setAdding] = useState(null); // { kind, moduleId?, sectionId? }
  const [confirm, setConfirm] = useState(null);
  const [materialsFor, setMaterialsFor] = useState(null);
  const [scheduleFor, setScheduleFor] = useState(null);
  const modules = asList(tree.data?.modules).slice().sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0));
  const run = async (fn, msg) => { try { await fn(); if (msg) toast(msg); tree.reload(); } catch (e) { toast(errorText(e), 'error'); } };
  const move = (list, i, dir) => { const ids = list.map((x) => x.id); const j = i + dir; [ids[i], ids[j]] = [ids[j], ids[i]]; return ids; };

  return (
    <Panel title="Curriculum" description={tree.data ? `${tree.data.totalModules} modules · ${tree.data.totalSections} sections · ${tree.data.totalLessons} lessons` : 'Modules, sections and lessons'}
      actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setAdding({ kind: 'module' })}><Plus size={14} aria-hidden="true" />Add module</button>}>
      <AsyncBlock state={tree} empty={() => modules.length === 0} emptyTitle="No modules yet" rows={4}>
        {() => (
          <div style={{ display: 'grid', gap: 12 }}>
            {modules.map((m, mi) => (
              <section key={m.id} className="sp-thread" style={{ gap: 10 }} aria-label={`Module ${m.title}`}>
                <div className="sp-between">
                  <h3>Module {mi + 1} · {m.title}</h3><button className="sp-btn sp-btn-ghost" onClick={() => setAdding({ kind: "module", node: m })}>Edit module</button>
                  <div className="sp-row" style={{ gap: 4 }}>
                    <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} disabled={mi === 0} aria-label="Move module up" onClick={() => run(() => insAPI.reorderModules(courseId, move(modules, mi, -1)))}><ArrowUp size={14} /></button>
                    <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} disabled={mi === modules.length - 1} aria-label="Move module down" onClick={() => run(() => insAPI.reorderModules(courseId, move(modules, mi, 1)))}><ArrowDown size={14} /></button>
                    <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setAdding({ kind: 'section', moduleId: m.id })}><Plus size={13} aria-hidden="true" />Section</button>
                    <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Delete module ${m.title}`} onClick={() => setConfirm({ title: `Delete module “${m.title}”?`, text: 'Its sections and lessons are removed too.', fn: () => insAPI.deleteModule(courseId, m.id) })}><Trash2 size={14} /></button>
                  </div>
                </div>
                {asList(m.sections).length === 0 && <p className="sp-muted sp-small">No sections yet.</p>}
                {asList(m.sections).slice().sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0)).map((s) => {
                  const lessons = asList(s.lessons).slice().sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0));
                  return (
                    <div key={s.id} style={{ borderLeft: '3px solid var(--sp-line)', paddingLeft: 12, display: 'grid', gap: 6 }}>
                      <div className="sp-between">
                        <strong>{s.title}</strong><button className="sp-btn sp-btn-ghost" onClick={() => setAdding({ kind: "section", moduleId: m.id, node: s })}>Edit section</button>
                        <div className="sp-row" style={{ gap: 4 }}>
                          <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setAdding({ kind: 'lesson', moduleId: m.id, sectionId: s.id })}><Plus size={13} aria-hidden="true" />Lesson</button>
                          <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Delete section ${s.title}`} onClick={() => setConfirm({ title: `Delete section “${s.title}”?`, text: 'Its lessons are removed too.', fn: () => insAPI.deleteSection(courseId, m.id, s.id) })}><Trash2 size={14} /></button>
                        </div>
                      </div>
                      <ul className="sp-list">
                        {lessons.map((l, li) => (
                          <li key={l.id} className="sp-list-item" style={{ background: '#fff', border: '1px solid #efe8db' }}>
                            <div className="sp-grow">
                              <strong>{l.title}</strong>
                              <span className="sp-muted sp-small">{(l.lessonType || 'VIDEO').toLowerCase()}{l.durationMinutes ? ` · ${l.durationMinutes} min` : ''}{l.releaseAt ? ` · ${l.isReleased ? 'released' : 'releases'} ${l.releaseAtDisplay || fmtDateTime(l.releaseAt, true)}` : ''}</span>
                            </div>
                            <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} disabled={li === 0} aria-label="Move lesson up" onClick={() => run(() => insAPI.reorderLessons(courseId, m.id, s.id, move(lessons, li, -1)))}><ArrowUp size={14} /></button>
                            <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} disabled={li === lessons.length - 1} aria-label="Move lesson down" onClick={() => run(() => insAPI.reorderLessons(courseId, m.id, s.id, move(lessons, li, 1)))}><ArrowDown size={14} /></button>
                            <button className="sp-btn sp-btn-ghost" onClick={() => setAdding({ kind: "lesson", moduleId: m.id, sectionId: s.id, node: l })}>Edit lesson</button><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setMaterialsFor(l)}><FileUp size={13} aria-hidden="true" />Materials</button>
                            <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Schedule release of ${l.title}`} onClick={() => setScheduleFor(l)}><CalendarClock size={14} /></button>
                            <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Delete lesson ${l.title}`} onClick={() => setConfirm({ title: `Delete lesson “${l.title}”?`, text: 'Student progress for this lesson is kept according to platform policy.', fn: () => insAPI.deleteLesson(courseId, m.id, s.id, l.id) })}><Trash2 size={14} /></button>
                          </li>
                        ))}
                        {lessons.length === 0 && <li className="sp-muted sp-small">No lessons yet.</li>}
                      </ul>
                    </div>
                  );
                })}
              </section>
            ))}
          </div>
        )}
      </AsyncBlock>
      {adding && <AddNodeDialog courseId={courseId} target={adding} onClose={(saved) => { setAdding(null); if (saved) tree.reload(); }} />}
      {confirm && <Confirm title={confirm.title} confirmLabel="Delete" onClose={() => setConfirm(null)} onConfirm={() => run(confirm.fn, 'Deleted.')}>{confirm.text}</Confirm>}
      {materialsFor && <MaterialsDialog lesson={materialsFor} onClose={() => setMaterialsFor(null)} />}
      {scheduleFor && <ScheduleDialog lesson={scheduleFor} onClose={(saved) => { setScheduleFor(null); if (saved) tree.reload(); }} />}
    </Panel>
  );
}

function AddNodeDialog({ courseId, target, onClose }) {
  const [f, setF] = useState({ title: '', description: '', lessonType: 'VIDEO', durationMinutes: '', contentUrl: '', ...target.node, description: target.node?.description || target.node?.content || '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const label = { module: 'module', section: 'section', lesson: 'lesson' }[target.kind];
  const save = async (e) => {
    e.preventDefault();
    if (!f.title.trim()) { setError('Enter a title.'); return; }
    setBusy(true); setError('');
    try {
      if (target.node) {
        const body = { ...target.node, ...f, durationMinutes: num(f.durationMinutes), content: f.description };
        if (target.kind === 'module') await insAPI.updateModule(courseId, target.node.id, body);
        if (target.kind === 'section') await insAPI.updateSection(courseId, target.moduleId, target.node.id, body);
        if (target.kind === 'lesson') await insAPI.updateLesson(courseId, target.moduleId, target.sectionId, target.node.id, body);
      } else {
      if (target.kind === 'module') await insAPI.addModule(courseId, { title: f.title.trim(), description: f.description.trim() || null });
      if (target.kind === 'section') await insAPI.addSection(courseId, target.moduleId, { title: f.title.trim(), description: f.description.trim() || null });
      if (target.kind === 'lesson') await insAPI.addLesson(courseId, target.moduleId, target.sectionId, { title: f.title.trim(), lessonType: f.lessonType, durationMinutes: num(f.durationMinutes), contentUrl: f.contentUrl.trim() || null, content: f.description.trim() || null });
      }
      onClose(true);
    } catch (err) { setError(errorText(err, `The ${label} could not be added.`)); } finally { setBusy(false); }
  };
  return (
    <Modal title={`${target.node ? "Edit" : "Add"} ${label}`} onClose={() => onClose(false)} labelledBy="add-node">
      <form onSubmit={save} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-field"><label htmlFor="an-title">Title</label><input id="an-title" className="sp-input" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
        {target.kind === 'lesson' && (
          <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
            <div className="sp-field"><label htmlFor="an-type">Type</label><select id="an-type" className="sp-select" value={f.lessonType} onChange={(e) => setF({ ...f, lessonType: e.target.value })}>{['VIDEO', 'MATERIAL', 'QUIZ', 'ASSIGNMENT'].map((t) => <option key={t} value={t}>{t.toLowerCase()}</option>)}</select></div>
            <div className="sp-field"><label htmlFor="an-dur">Duration (min)</label><input id="an-dur" className="sp-input sp-num" type="number" min="0" value={f.durationMinutes} onChange={(e) => setF({ ...f, durationMinutes: e.target.value })} /></div>
          </div>
        )}
        {target.kind === 'lesson' && <div className="sp-field"><label htmlFor="an-url">Content link (optional)</label><input id="an-url" className="sp-input" value={f.contentUrl} onChange={(e) => setF({ ...f, contentUrl: e.target.value })} placeholder="https://" /></div>}
        <div className="sp-field"><label htmlFor="an-desc">{target.kind === 'lesson' ? 'Notes' : 'Description'} (optional)</label><textarea id="an-desc" className="sp-textarea" style={{ minHeight: 70 }} value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
        {error && <p className="sp-error" role="alert">{error}</p>}
        <div className="sp-row" style={{ justifyContent: 'flex-end' }}><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="submit" className="sp-btn sp-btn-primary" disabled={busy}>{busy ? 'Saving…' : `Save ${label}`}</button></div>
      </form>
    </Modal>
  );
}

function ScheduleDialog({ lesson, onClose }) {
  const [at, setAt] = useState(toInput(lesson.releaseAt)); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async (clear) => {
    setBusy(true); setError('');
    try { await insAPI.scheduleLesson(lesson.id, clear ? null : fromInput(at), localZone); onClose(true); }
    catch (e) { setError(errorText(e, 'The release could not be scheduled.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={`Schedule “${lesson.title}”`} onClose={() => onClose(false)} labelledBy="sched-title"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => save(true)} disabled={busy}>Release now</button><button type="button" className="sp-btn sp-btn-primary" onClick={() => save(false)} disabled={busy || !at}>Save schedule</button></>}>
      <div className="sp-field"><label htmlFor="sched-at">Release at</label><input id="sched-at" type="datetime-local" className="sp-input" value={at} onChange={(e) => setAt(e.target.value)} /><span className="sp-hint">Time zone: {localZone} ({timeZoneLabel}). Students see it in their own time zone.</span></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function MaterialsDialog({ lesson, onClose }) {
  const toast = useToast();
  const list = useAsync(() => insAPI.lessonMaterials(lesson.id), [lesson.id]);
  const [file, setFile] = useState(null); const [title, setTitle] = useState(''); const [busy, setBusy] = useState(false);
  const upload = async (e) => {
    e.preventDefault(); if (!file) return;
    setBusy(true);
    try { await insAPI.uploadMaterial(lesson.id, file, title.trim() || file.name); setFile(null); setTitle(''); e.target.reset(); list.reload(); toast('Material uploaded.'); }
    catch (err) { toast(errorText(err, 'The upload failed. Check the file type and size (10 MB max).'), 'error'); } finally { setBusy(false); }
  };
  const toggle = async (m) => { try { await insAPI.setDownloadable(m.id, !m.isDownloadable); list.reload(); } catch (e) { toast(errorText(e), 'error'); } };
  const remove = async (m) => { try { await insAPI.deleteMaterial(m.id); list.reload(); toast('Material removed.'); } catch (e) { toast(errorText(e), 'error'); } };
  return (
    <Modal title={`Materials · ${lesson.title}`} onClose={onClose} labelledBy="mat-title">
      <AsyncBlock state={list} emptyTitle="No materials yet" rows={2}>
        {(items) => (
          <ul className="sp-list">
            {items.map((m) => (
              <li key={m.id} className="sp-list-item">
                <div className="sp-grow"><strong>{m.title || m.originalFilename}</strong><span className="sp-muted sp-small">{(m.fileType || '').toUpperCase()}{m.scanStatus ? ` · scan ${m.scanStatus.toLowerCase()}` : ''}</span></div>
                <label className="sp-check sp-small"><input type="checkbox" checked={!!m.isDownloadable} onChange={() => toggle(m)} />Downloadable</label>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Remove ${m.title}`} onClick={() => remove(m)}><Trash2 size={14} /></button>
              </li>
            ))}
          </ul>
        )}
      </AsyncBlock>
      <form onSubmit={upload} style={{ display: 'grid', gap: 8, borderTop: '1px dashed var(--sp-line)', paddingTop: 12 }}>
        <div className="sp-field"><label htmlFor="mat-file">Add a file (PDF, slides, notes)</label><input id="mat-file" type="file" className="sp-input" onChange={(e) => setFile(e.target.files?.[0] || null)} /></div>
        <div className="sp-field"><label htmlFor="mat-title">Title (optional)</label><input id="mat-title" className="sp-input" value={title} onChange={(e) => setTitle(e.target.value)} /></div>
        <p className="sp-hint">Uploads are view-only until you tick Downloadable. Only upload content you own or are licensed to share.</p>
        <div><button type="submit" className="sp-btn sp-btn-primary sp-btn-sm" disabled={!file || busy}>{busy ? 'Uploading…' : 'Upload'}</button></div>
      </form>
    </Modal>
  );
}

// ---------------------------------------------------------------------------
function LecturesTab({ courseId }) {
  const toast = useToast();
  const lectures = useAsync(() => insAPI.lectures(courseId), [courseId]);
  const [edit, setEdit] = useState(null); const [confirm, setConfirm] = useState(null);
  const list = asList(lectures.data).slice().sort((a, b) => (a.orderIndex ?? a.position ?? 0) - (b.orderIndex ?? b.position ?? 0));
  const reorder = async (i, dir) => {
    const ids = list.map((l) => l.id); const j = i + dir; [ids[i], ids[j]] = [ids[j], ids[i]];
    try { await insAPI.reorderLectures(courseId, ids); } catch (e) { toast(errorText(e), 'error'); } lectures.reload();
  };
  return (
    <Panel title="Video lectures" description="YouTube or hosted video links students stream in the course workspace."
      actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setEdit({})}><Plus size={14} aria-hidden="true" />Add lecture</button>}>
      <AsyncBlock state={lectures} emptyTitle="No lectures yet" rows={3}>
        {() => (
          <ul className="sp-list">
            {list.map((l, i) => (
              <li key={l.id} className="sp-list-item">
                <span className="sp-lecture-num" aria-hidden="true">{i + 1}</span>
                <div className="sp-grow"><strong>{l.title}</strong><span className="sp-muted sp-small">{l.youtubeUrl || l.videoUrl || 'No video link'}</span></div>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} disabled={i === 0} aria-label="Move up" onClick={() => reorder(i, -1)}><ArrowUp size={14} /></button>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} disabled={i === list.length - 1} aria-label="Move down" onClick={() => reorder(i, 1)}><ArrowDown size={14} /></button>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setEdit(l)}>Edit</button>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Delete ${l.title}`} onClick={() => setConfirm(l)}><Trash2 size={14} /></button>
              </li>
            ))}
          </ul>
        )}
      </AsyncBlock>
      {edit && <LectureDialog courseId={courseId} lecture={edit} onClose={(saved) => { setEdit(null); if (saved) lectures.reload(); }} />}
      {confirm && <Confirm title={`Delete “${confirm.title}”?`} confirmLabel="Delete" onClose={() => setConfirm(null)} onConfirm={async () => { try { await insAPI.deleteLecture(courseId, confirm.id); toast('Lecture deleted.'); lectures.reload(); } catch (e) { toast(errorText(e), 'error'); } }}>Students lose access to this video.</Confirm>}
    </Panel>
  );
}

function LectureDialog({ courseId, lecture, onClose }) {
  const [f, setF] = useState({ title: lecture.title || '', youtubeUrl: lecture.youtubeUrl || lecture.videoUrl || '', description: lecture.description || '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async (e) => {
    e.preventDefault();
    if (!f.title.trim() || !f.youtubeUrl.trim()) { setError('Add a title and a video link.'); return; }
    setBusy(true); setError('');
    const body = { title: f.title.trim(), youtubeUrl: f.youtubeUrl.trim(), description: f.description.trim() || null };
    try { await (lecture.id ? insAPI.updateLecture(courseId, lecture.id, body) : insAPI.createLecture(courseId, body)); onClose(true); }
    catch (err) { setError(errorText(err, 'The lecture could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={lecture.id ? 'Edit lecture' : 'Add lecture'} onClose={() => onClose(false)} labelledBy="lec-title">
      <form onSubmit={save} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-field"><label htmlFor="lec-t">Title</label><input id="lec-t" className="sp-input" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
        <div className="sp-field"><label htmlFor="lec-u">Video link</label><input id="lec-u" className="sp-input" value={f.youtubeUrl} onChange={(e) => setF({ ...f, youtubeUrl: e.target.value })} placeholder="https://www.youtube.com/watch?v=…" /><span className="sp-hint">Add captions on the video host so the lecture meets accessibility requirements.</span></div>
        <div className="sp-field"><label htmlFor="lec-d">Description</label><textarea id="lec-d" className="sp-textarea" style={{ minHeight: 70 }} value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} /></div>
        {error && <p className="sp-error" role="alert">{error}</p>}
        <div className="sp-row" style={{ justifyContent: 'flex-end' }}><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="submit" className="sp-btn sp-btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Save lecture'}</button></div>
      </form>
    </Modal>
  );
}

// ---------------------------------------------------------------------------
function PricingTab({ courseId, onSaved }) {
  const toast = useToast();
  const pricing = useAsync(() => insAPI.pricing(courseId), [courseId]);
  const [f, setF] = useState(null); const [busy, setBusy] = useState(false);
  useEffect(() => { const p = pricing.data; if (p) setF({ price: p.instructorPrice ?? p.basePrice ?? '', discountType: p.discountType || '', discountValue: p.discountValue ?? '', discountStartDate: toInput(p.discountStartDate), discountEndDate: toInput(p.discountEndDate), enrollmentLimit: p.enrollmentLimit ?? '' }); }, [pricing.data]);
  const save = async () => {
    if (f.discountType && !(Number(f.discountValue) > 0)) { toast('Enter a discount value, or clear the discount type.', 'error'); return; }
    if (f.discountType === 'PERCENTAGE' && Number(f.discountValue) > 100) { toast('A percentage discount cannot exceed 100%.', 'error'); return; }
    setBusy(true);
    try { await insAPI.updatePricing(courseId, { price: num(f.price), discountType: f.discountType || null, discountValue: f.discountType ? num(f.discountValue) : null, discountStartDate: fromInput(f.discountStartDate), discountEndDate: fromInput(f.discountEndDate), enrollmentLimit: num(f.enrollmentLimit) }); toast('Pricing saved to course.'); pricing.reload(); onSaved?.(); }
    catch (e) { toast(errorText(e, 'Pricing could not be saved.'), 'error'); } finally { setBusy(false); }
  };
  const p = pricing.data;
  return (
    <div className="sp-grid sp-grid-main">
      <Panel title="Price, discount and capacity">
        {pricing.loading && !f ? <Loading rows={4} /> : pricing.error ? <ErrorNote error={pricing.error} onRetry={pricing.reload} /> : f && (
          <div style={{ display: 'grid', gap: 12 }}>
            <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
              <div className="sp-field"><label htmlFor="pr-price">Price (₹)</label><input id="pr-price" className="sp-input sp-num" type="number" min="0" value={f.price} onChange={(e) => setF({ ...f, price: e.target.value })} /></div>
              <div className="sp-field"><label htmlFor="pr-limit">Enrolment limit</label><input id="pr-limit" className="sp-input sp-num" type="number" min="1" value={f.enrollmentLimit} onChange={(e) => setF({ ...f, enrollmentLimit: e.target.value })} placeholder="No limit" /></div>
              <div className="sp-field"><label htmlFor="pr-dtype">Discount</label><select id="pr-dtype" className="sp-select" value={f.discountType} onChange={(e) => setF({ ...f, discountType: e.target.value })}><option value="">No discount</option><option value="PERCENTAGE">Percentage</option><option value="FIXED">Fixed amount</option></select></div>
              <div className="sp-field"><label htmlFor="pr-dval">Discount value</label><input id="pr-dval" className="sp-input sp-num" type="number" min="0" value={f.discountValue} onChange={(e) => setF({ ...f, discountValue: e.target.value })} disabled={!f.discountType} /></div>
              <div className="sp-field"><label htmlFor="pr-ds">Discount starts</label><input id="pr-ds" type="datetime-local" className="sp-input" value={f.discountStartDate} onChange={(e) => setF({ ...f, discountStartDate: e.target.value })} disabled={!f.discountType} /></div>
              <div className="sp-field"><label htmlFor="pr-de">Discount ends</label><input id="pr-de" type="datetime-local" className="sp-input" value={f.discountEndDate} onChange={(e) => setF({ ...f, discountEndDate: e.target.value })} disabled={!f.discountType} /></div>
            </div>
            {p?.hasAdminOverride && <p className="sp-warning sp-small">An admin price override of {fmtMoney(p.adminOverridePrice)} applies to this course.</p>}
            <div><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save pricing'}</button></div>
          </div>
        )}
      </Panel>
      <Panel title="What students pay" className="sp-blue-panel">
        {p ? (
          <div style={{ display: 'grid', gap: 6 }}>
            <div className="sp-between sp-small"><span>Base price</span><span className="sp-num">{fmtMoney(p.basePrice)}</span></div>
            {p.isDiscountActive && <div className="sp-between sp-small"><span>Discount</span><span className="sp-num">−{fmtMoney(p.discountAmount)}</span></div>}
            <div className="sp-between sp-small"><span>Tax{p.taxRate != null ? ` (${Number(p.taxRate)}%)` : ''}</span><span className="sp-num">{fmtMoney(p.taxAmount)}</span></div>
            <hr className="sp-divider" style={{ margin: '4px 0' }} />
            <div className="sp-between"><strong>Total payable</strong><strong className="sp-num">{p.isFree ? 'Free' : fmtMoney(p.finalPayableAmount)}</strong></div>
            <p className="sp-hint">{p.currentEnrollmentCount} enrolled{p.enrollmentLimit ? ` of ${p.enrollmentLimit}` : ''}{p.isEnrollmentLimitReached ? ' · limit reached' : ''}. The full total is shown before checkout.</p>
          </div>
        ) : <Loading rows={3} />}
      </Panel>
    </div>
  );
}

// ---------------------------------------------------------------------------
function CommunicationsTab({ courseId, course }) {
  const toast = useToast();
  const ann = useAsync(() => insAPI.announcements(courseId), [courseId]);
  const disc = useAsync(() => insAPI.discussions(courseId), [courseId]);
  const [f, setF] = useState({ id: null, title: '', content: '' }); const [busy, setBusy] = useState(false);
  const [replyTo, setReplyTo] = useState(null);
  const enrolledCount = course?.enrollmentCount ?? 0;
  const post = async (e) => {
    e.preventDefault(); if (!f.title.trim() || !f.content.trim()) return;
    setBusy(true);
    try {
      if (f.id) {
        await insAPI.updateAnnouncement(courseId, f.id, { title: f.title.trim(), content: f.content.trim() });
        toast('Announcement updated.');
      } else {
        const r = await insAPI.createAnnouncement(courseId, { title: f.title.trim(), content: f.content.trim() });
        const count = r?.notifiedStudentCount;
        toast(count === 0 ? 'Announcement saved (0 enrolled students notified yet).' : `Announcement sent${count != null ? ` to ${count} student${count === 1 ? '' : 's'}` : ''}.`);
      }
      setF({ id: null, title: '', content: '' }); ann.reload();
    }
    catch (err) { toast(errorText(err, 'The announcement could not be posted.'), 'error'); } finally { setBusy(false); }
  };
  const act = async (fn, msg) => { try { await fn(); if (msg) toast(msg); disc.reload(); } catch (e) { toast(errorText(e), 'error'); } };
  return (
    <div className="sp-grid sp-grid-2">
      <Panel title="Announcements" description="Enrolled students get a notification.">
        {enrolledCount === 0 && <p className="sp-hint" style={{ marginBottom: 10 }}>This course currently has 0 enrolled students{course?.status === 'DRAFT' ? ' (Draft)' : ''}. Announcements will be saved here and visible once students enrol.</p>}
        <form onSubmit={post} style={{ display: 'grid', gap: 8, marginBottom: 12 }}>
          <div className="sp-field"><label htmlFor="an-t">Title</label><input id="an-t" className="sp-input" value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></div>
          <div className="sp-field"><label htmlFor="an-c">Message</label><textarea id="an-c" className="sp-textarea" style={{ minHeight: 80 }} value={f.content} onChange={(e) => setF({ ...f, content: e.target.value })} /></div>
          <div className="sp-row"><button type="submit" className="sp-btn sp-btn-primary sp-btn-sm" disabled={busy || !f.title.trim() || !f.content.trim()}><Megaphone size={14} aria-hidden="true" />{f.id ? 'Save changes' : 'Post announcement'}</button>{f.id && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setF({ id: null, title: '', content: '' })}>Cancel edit</button>}</div>
        </form>
        <AsyncBlock state={ann} emptyTitle="No announcements yet" rows={2}>
          {(list) => list.map((a) => (
            <article key={a.id} className="sp-thread" style={{ marginBottom: 8 }}>
              <div className="sp-between"><h3>{a.title}</h3><span className="sp-muted sp-small">{fmtDateTime(a.createdAt)}</span></div>
              <p className="sp-small" style={{ whiteSpace: 'pre-wrap' }}>{a.content}</p>
              <div className="sp-row"><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setF({ id: a.id, title: a.title, content: a.content })}>Edit</button>
                <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" onClick={async () => { try { await insAPI.deleteAnnouncement(courseId, a.id); ann.reload(); toast('Announcement deleted.'); } catch (e) { toast(errorText(e), 'error'); } }}>Delete</button></div>
            </article>
          ))}
        </AsyncBlock>
      </Panel>
      <Panel title="Discussions & questions" description="Reply to students and keep threads constructive.">
        <AsyncBlock state={disc} emptyTitle="No discussions yet" rows={3}>
          {(list) => list.map((d) => (
            <article key={d.id} className="sp-thread" style={{ marginBottom: 8, opacity: d.hidden ? 0.6 : 1 }}>
              <div className="sp-between"><h3>{d.title}</h3><div className="sp-row" style={{ gap: 4 }}>{d.pinned && <span className="sp-pill sp-pill-yellow">Pinned</span>}{d.answered ? <span className="sp-pill sp-pill-green">Answered</span> : <span className="sp-pill">Open</span>}{d.hidden && <span className="sp-pill sp-pill-red">Hidden</span>}</div></div>
              <p className="sp-small" style={{ whiteSpace: 'pre-wrap' }}>{d.body}</p>
              <span className="sp-muted sp-small">{d.authorName} · {fmtDateTime(d.createdAt)} · {d.replyCount ?? asList(d.replies).length} replies</span>
              <div className="sp-row">
                <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setReplyTo(d)}><MessageSquare size={14} aria-hidden="true" />Reply</button>
                {!d.answered && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => act(() => insAPI.markAnswered(d.id), 'Marked as answered.')}>Mark answered</button>}
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => act(() => insAPI.pinDiscussion(d.id))}><Pin size={13} aria-hidden="true" />{d.pinned ? 'Unpin' : 'Pin'}</button>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => act(() => insAPI.moderateDiscussion(d.id, { action: d.hidden ? 'UNHIDE' : 'HIDE', reason: d.hidden ? 'Restored by instructor' : 'Hidden by instructor', escalateToAdmin: false }), d.hidden ? 'Thread restored.' : 'Thread hidden from students.')}>{d.hidden ? 'Unhide' : 'Hide'}</button>
              </div>
            </article>
          ))}
        </AsyncBlock>
      </Panel>
      {replyTo && <ReplyDialog thread={replyTo} onClose={(sent) => { setReplyTo(null); if (sent) { disc.reload(); toast('Reply posted.'); } }} />}
    </div>
  );
}

function ReplyDialog({ thread, onClose }) {
  const [text, setText] = useState(''); const [official, setOfficial] = useState(true); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const send = async () => { if (!text.trim()) return; setBusy(true); try { await insAPI.replyDiscussion(thread.id, text.trim(), official); onClose(true); } catch (e) { setError(errorText(e)); } finally { setBusy(false); } };
  return (
    <Modal title={`Reply · ${thread.title}`} onClose={() => onClose(false)} labelledBy="reply-t"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={send} disabled={busy || !text.trim()}>{busy ? 'Posting…' : 'Post reply'}</button></>}>
      <p className="sp-small sp-muted" style={{ whiteSpace: 'pre-wrap' }}>{thread.body}</p>
      <div className="sp-field"><label htmlFor="reply-text">Your reply</label><textarea id="reply-text" className="sp-textarea" value={text} onChange={(e) => setText(e.target.value)} /></div>
      <label className="sp-check sp-small"><input type="checkbox" checked={official} onChange={(e) => setOfficial(e.target.checked)} />Mark as the official answer</label>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

// ---------------------------------------------------------------------------
const POINT_FIELDS = [
  ['pointsLectureCompleted', 'Lecture completed'], ['pointsQuizPassed', 'Quiz passed'], ['pointsExamPassed', 'Exam passed'],
  ['pointsAssignmentSubmitted', 'Assignment submitted'], ['pointsDiscussionPost', 'Discussion post'], ['pointsCourseCompleted', 'Course completed'],
];
function EngagementTab({ courseId }) {
  const toast = useToast();
  const rules = useAsync(() => insAPI.gamificationRules(courseId), [courseId]);
  const toggles = useAsync(() => insAPI.gamificationToggles(courseId), [courseId]);
  const [f, setF] = useState(null); const [busy, setBusy] = useState(false);
  useEffect(() => { if (rules.data) setF({ ...rules.data }); }, [rules.data]);
  const save = async () => {
    setBusy(true);
    const body = { gamificationEnabled: f.gamificationEnabled, streakEnabled: f.streakEnabled, streakMilestoneDays: num(f.streakMilestoneDays), streakBonusPoints: num(f.streakBonusPoints), badgesEnabled: f.badgesEnabled };
    POINT_FIELDS.forEach(([k]) => { body[k] = num(f[k]); });
    try { await insAPI.saveGamificationRules(courseId, body); toast('Engagement rules saved.'); rules.reload(); }
    catch (e) { toast(errorText(e, 'Rules could not be saved. Values may be outside the admin limits.'), 'error'); } finally { setBusy(false); }
  };
  const flip = async (key) => { try { await insAPI.saveGamificationToggles(courseId, { [key]: !toggles.data?.[key] }); toggles.reload(); } catch (e) { toast(errorText(e), 'error'); } };
  return (
    <div className="sp-grid sp-grid-main">
      <Panel title="Points, streaks and badges" description="Pre-populated with platform default values. Edit any field and click Save rules to customize for this course.">
        {rules.loading && !f ? <Loading rows={4} /> : rules.error ? <ErrorNote error={rules.error} onRetry={rules.reload} /> : f && (
          <div style={{ display: 'grid', gap: 12 }}>
            <label className="sp-check"><input type="checkbox" checked={!!f.gamificationEnabled} onChange={(e) => setF({ ...f, gamificationEnabled: e.target.checked })} />Gamification on for this course</label>
            <div className="sp-grid sp-grid-3" style={{ gap: 10 }}>
              {POINT_FIELDS.map(([k, label]) => <div key={k} className="sp-field"><label htmlFor={`gm-${k}`}>{label}</label><input id={`gm-${k}`} className="sp-input sp-num" type="number" min="0" value={f[k] ?? ''} onChange={(e) => setF({ ...f, [k]: e.target.value })} disabled={!f.gamificationEnabled} /></div>)}
            </div>
            <label className="sp-check"><input type="checkbox" checked={!!f.streakEnabled} onChange={(e) => setF({ ...f, streakEnabled: e.target.checked })} disabled={!f.gamificationEnabled} />Track learning streaks</label>
            <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
              <div className="sp-field"><label htmlFor="gm-sd">Streak milestone (days)</label><input id="gm-sd" className="sp-input sp-num" type="number" min="1" value={f.streakMilestoneDays ?? ''} onChange={(e) => setF({ ...f, streakMilestoneDays: e.target.value })} disabled={!f.streakEnabled} /></div>
              <div className="sp-field"><label htmlFor="gm-sb">Milestone bonus points</label><input id="gm-sb" className="sp-input sp-num" type="number" min="0" value={f.streakBonusPoints ?? ''} onChange={(e) => setF({ ...f, streakBonusPoints: e.target.value })} disabled={!f.streakEnabled} /></div>
            </div>
            <label className="sp-check"><input type="checkbox" checked={!!f.badgesEnabled} onChange={(e) => setF({ ...f, badgesEnabled: e.target.checked })} disabled={!f.gamificationEnabled} />Award badges</label>
            <div><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save rules'}</button></div>
          </div>
        )}
      </Panel>
      <Panel title="Leaderboard & challenges" description="Students only see these when they are on.">
        <AsyncBlock state={toggles} empty={() => false} rows={2}>
          {(t) => (
            <div style={{ display: 'grid', gap: 10 }}>
              <label className="sp-check"><input type="checkbox" checked={!!t.leaderboardEnabled} onChange={() => flip('leaderboardEnabled')} />Leaderboard</label>
              <label className="sp-check"><input type="checkbox" checked={!!t.challengesEnabled} onChange={() => flip('challengesEnabled')} />Learning challenges</label>
              <label className="sp-check"><input type="checkbox" checked={!!t.leaderboardAliasAllowed} onChange={() => flip('leaderboardAliasAllowed')} />Let students use an alias on the leaderboard</label>
            </div>
          )}
        </AsyncBlock>
      </Panel>
    </div>
  );
}

function CertificateTab({ courseId }) {
  const toast = useToast();
  const crit = useAsync(() => insAPI.completionCriteria(courseId), [courseId]);
  const [f, setF] = useState(null); const [busy, setBusy] = useState(false);
  useEffect(() => { const c = crit.data; setF({ minLessonCompletionPercentage: c?.minLessonCompletionPercentage ?? 80, minQuizPassingPercentage: c?.minQuizPassingPercentage ?? 50, requireAllQuizzesPassed: !!c?.requireAllQuizzesPassed }); }, [crit.data]);
  const c = crit.data;
  const save = async () => {
    const pct = Number(f.minLessonCompletionPercentage);
    if (!(pct >= 0 && pct <= 100)) { toast('Lesson completion must be between 0 and 100%.', 'error'); return; }
    setBusy(true);
    try { await insAPI.saveCompletionCriteria(courseId, { minLessonCompletionPercentage: pct, minQuizPassingPercentage: num(f.minQuizPassingPercentage), requireAllQuizzesPassed: f.requireAllQuizzesPassed, mandatoryLessonIds: c?.mandatoryLessonIds || [], mandatoryQuizIds: c?.mandatoryQuizIds || [] }); toast('Certificate criteria saved.'); crit.reload(); }
    catch (e) { toast(errorText(e, 'Criteria could not be saved.'), 'error'); } finally { setBusy(false); }
  };
  return (
    <Panel title="Certificate completion criteria" description="Students can claim a certificate only when every rule here is met.">
      {crit.loading && !c && !f ? <Loading rows={3} /> : f && (
        <div style={{ display: 'grid', gap: 12, maxWidth: 620 }}>
          {crit.error && crit.error.response?.status !== 404 && <ErrorNote error={crit.error} onRetry={crit.reload} />}
          {!c && !crit.loading && <p className="sp-hint">Showing platform default values (not yet saved for this course). Adjust if needed and click Save criteria.</p>}
          {c?.isLocked && <p className="sp-warning sp-small">Criteria are locked because {c.certificatesIssuedCount} certificate{c.certificatesIssuedCount === 1 ? ' has' : 's have'} been issued.</p>}
          <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
            <div className="sp-field"><label htmlFor="cc-l">Minimum lessons completed (%)</label><input id="cc-l" className="sp-input sp-num" type="number" min="0" max="100" value={f.minLessonCompletionPercentage} onChange={(e) => setF({ ...f, minLessonCompletionPercentage: e.target.value })} disabled={c?.isLocked} /></div>
            <div className="sp-field"><label htmlFor="cc-q">Minimum quiz score (%)</label><input id="cc-q" className="sp-input sp-num" type="number" min="0" max="100" value={f.minQuizPassingPercentage ?? ''} onChange={(e) => setF({ ...f, minQuizPassingPercentage: e.target.value })} disabled={c?.isLocked} /></div>
          </div>
          <label className="sp-check"><input type="checkbox" checked={f.requireAllQuizzesPassed} onChange={(e) => setF({ ...f, requireAllQuizzesPassed: e.target.checked })} disabled={c?.isLocked} />Every quiz must be passed</label>
          <p className="sp-hint">Certificates say “platform completion certificate”, carry a unique ID and can be verified publicly.</p>
          <div><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy || c?.isLocked}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save criteria'}</button></div>
        </div>
      )}
    </Panel>
  );
}
