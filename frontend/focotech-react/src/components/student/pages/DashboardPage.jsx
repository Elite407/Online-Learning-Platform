import React, { useMemo, useState } from 'react';
import { Award, BookmarkMinus, CalendarPlus, Check, ClipboardList, ExternalLink, Flame, CirclePlay, Trash2, Trophy } from 'lucide-react';
import { usePortal } from '../StudentPortal';
import { portalAPI, errorText } from '../studentApi';
import TopicBubbles from '../TopicBubbles';
import {
  AsyncBlock, Empty, ErrorNote, Loading, Modal, PageHead, Panel, Progress, asList, fmtDate, fmtDateTime, fmtPct,
  go, timeZoneLabel, toneFor, useAsync, useToast,
} from '../ui';

const greeting = () => { const h = new Date().getHours(); return h < 12 ? 'Good morning' : h < 17 ? 'Good afternoon' : 'Good evening'; };

export default function DashboardPage() {
  const { user, courses } = usePortal();
  const overview = useAsync(() => portalAPI.performanceOverview(), []);
  const topics = useAsync(() => portalAPI.performanceTopics(), []);
  const gamification = useAsync(() => portalAPI.gamification(), []);

  const summaries = useMemo(() => new Map(asList(overview.data?.courses).map((c) => [Number(c.courseId), c])), [overview.data]);
  const firstName = (user?.name || 'there').split(' ')[0];
  const ov = overview.data;
  const streak = gamification.data?.currentStreakDays;

  return (
    <>
      <PageHead
        eyebrow="Student dashboard"
        title={`${greeting()}, ${firstName}`}
        description="Pick up where you left off, see what is due next, and check how each topic is going."
      />

      <div className="sp-stats" aria-label="Your learning at a glance">
        <div className="sp-stat sp-stat-blue"><span>Enrolled courses</span><strong className="sp-num">{courses.data ? asList(courses.data).length : '—'}</strong><small>Active enrolments</small></div>
        <div className="sp-stat sp-stat-green"><span>Average completion</span><strong className="sp-num">{ov ? fmtPct(ov.averageCourseCompletionPercentage) : '—'}</strong><small>Lectures completed</small></div>
        <div className="sp-stat sp-stat-yellow"><span>Average score</span><strong className="sp-num">{ov ? fmtPct(ov.averageAssessmentPercentage) : '—'}</strong><small>{ov ? `${ov.publishedResultCount} released result${ov.publishedResultCount === 1 ? '' : 's'}` : 'Released results'}</small></div>
        <div className="sp-stat"><span>Study streak</span><strong className="sp-num">{streak != null ? `${streak} day${streak === 1 ? '' : 's'}` : '—'}</strong><small>{gamification.data ? `Longest ${gamification.data.longestStreakDays ?? 0} days` : 'Keep it going'}</small></div>
      </div>

      <div className="sp-grid sp-grid-main">
        <div className="sp-stack">
          <Panel title="Your courses" description="Open a course to continue its lectures and mark them complete." id="dash-courses">
            <AsyncBlock state={courses} emptyTitle="You are not enrolled in a course yet" empty="Use the course search at the top to find one and enrol." rows={4}>
              {(list) => (
                <div className="sp-folders">
                  {list.map((c) => <CourseFolder key={c.courseId} course={c} summary={summaries.get(Number(c.courseId))} loadingSummary={overview.loading} />)}
                </div>
              )}
            </AsyncBlock>
            {overview.error && <div style={{ marginTop: 12 }}><ErrorNote error={overview.error} onRetry={overview.reload} fallback="Course progress could not be loaded." /></div>}
          </Panel>

          <Panel title="Topic progress" description="Your six most-assessed topics. Green fill shows your share of marks from released results." id="dash-topics"
            actions={<button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => go('results?tab=topics')}>All topics</button>}>
            <AsyncBlock state={topics} emptyTitle="No topic data yet" empty="Topic progress appears once an instructor releases results for tagged questions." rows={2}>
              {(list) => <TopicBubbles topics={list} limit={6} onAction={() => go('results?tab=topics')} actionLabel="Open in results" />}
            </AsyncBlock>
          </Panel>

          <BookmarksPanel />
        </div>

        <div className="sp-stack">
          <UpNext />
          <AchievementsPanel state={gamification} />
        </div>
      </div>
    </>
  );
}

function CourseFolder({ course, summary, loadingSummary }) {
  const pct = summary ? Number(summary.lectureCompletionPercentage) || 0 : null;
  const started = summary && summary.completedLectures > 0;
  return (
    <article className="sp-folder" data-tone={toneFor(course.courseId)}>
      <h3>{course.title}</h3>
      <span className="sp-muted sp-small">{course.instructorName || 'Instructor'}</span>
      <div className="sp-folder-meta">
        <span>{summary ? `${summary.completedLectures}/${summary.totalLectures} lectures` : loadingSummary ? 'Loading progress…' : 'Progress unavailable'}</span>
        <strong className="sp-num">{pct != null ? fmtPct(pct) : ''}</strong>
      </div>
      <Progress value={pct || 0} label={`${course.title} completion`} />
      <div className="sp-folder-foot">
        <button type="button" className="sp-btn sp-btn-dark sp-btn-sm" onClick={() => go(`course/${course.courseId}`)}>
          <CirclePlay size={15} aria-hidden="true" />{started ? 'Resume' : 'Start'}
        </button>
        <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => go(`assessments/${course.courseId}`)} aria-label={`Quizzes and exams for ${course.title}`}>
          <ClipboardList size={15} aria-hidden="true" />Tests
        </button>
      </div>
    </article>
  );
}

// ---------------------------------------------------------------------------
// Up next: live/upcoming exams (FR-S33) + this week's planner (FR-S52)
// ---------------------------------------------------------------------------
function weekRange() {
  const from = new Date(); from.setHours(0, 0, 0, 0);
  const to = new Date(from); to.setDate(to.getDate() + 7);
  return { from: from.toISOString(), to: to.toISOString() };
}

function UpNext() {
  const toast = useToast();
  const { courses } = usePortal();
  const exams = useAsync(() => portalAPI.exams(), []);
  const range = useMemo(weekRange, []);
  const sessions = useAsync(() => portalAPI.studySessions(range.from, range.to), [range.from]);
  const [adding, setAdding] = useState(false);

  const liveExams = asList(exams.data).filter((e) => e.state === 'ONGOING' || e.state === 'UPCOMING')
    .sort((a, b) => new Date(a.startsAt) - new Date(b.startsAt)).slice(0, 4);
  const sessionList = asList(sessions.data).sort((a, b) => new Date(a.startsAt) - new Date(b.startsAt));

  const toggle = async (s) => {
    try { await portalAPI.completeStudySession(s.id, !s.completed); sessions.reload(); }
    catch (e) { toast(errorText(e, 'Could not update the session.'), 'error'); }
  };
  const remove = async (s) => {
    try { await portalAPI.deleteStudySession(s.id); sessions.reload(); toast('Study session removed.'); }
    catch (e) { toast(errorText(e, 'Could not remove the session.'), 'error'); }
  };

  return (
    <Panel title="Up next" description={`Exams and study sessions for the next 7 days · times in ${timeZoneLabel}`} id="dash-next"
      actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setAdding(true)} disabled={!asList(courses.data).length}><CalendarPlus size={15} aria-hidden="true" />Plan session</button>}>
      <h3 className="sp-label" style={{ marginBottom: 6 }}>Exams</h3>
      {exams.loading ? <Loading rows={2} /> : exams.error ? <ErrorNote error={exams.error} onRetry={exams.reload} fallback="Exams could not be loaded." /> : liveExams.length === 0 ? (
        <p className="sp-muted sp-small" style={{ marginBottom: 10 }}>No upcoming or ongoing exams.</p>
      ) : (
        <ul className="sp-list" style={{ marginBottom: 10 }}>
          {liveExams.map((e) => {
            const d = new Date(e.startsAt);
            return (
              <li key={e.examId} className="sp-list-item">
                <span className="sp-date-chip" aria-hidden="true"><b>{d.getDate()}</b><span>{d.toLocaleString(undefined, { month: 'short' })}</span></span>
                <div className="sp-grow">
                  <strong>{e.title}</strong>
                  <span className="sp-muted sp-small">{fmtDateTime(e.startsAt, true)} · {e.durationMinutes} min</span>
                </div>
                {e.state === 'ONGOING'
                  ? <button type="button" className="sp-btn sp-btn-green sp-btn-sm" onClick={() => go(`attempt/exam/${e.examId}?course=${e.courseId}`)}>Open</button>
                  : <span className="sp-pill sp-pill-yellow">Upcoming</span>}
              </li>
            );
          })}
        </ul>
      )}

      <h3 className="sp-label" style={{ marginBottom: 6 }}>Planner</h3>
      {sessions.loading ? <Loading rows={2} /> : sessions.error ? <ErrorNote error={sessions.error} onRetry={sessions.reload} fallback="Your planner could not be loaded." /> : sessionList.length === 0 ? (
        <Empty title="Nothing planned this week">Plan a study session for one of your courses.</Empty>
      ) : (
        <ul className="sp-list">
          {sessionList.map((s) => (
            <li key={s.id} className="sp-list-item">
              <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-pressed={s.completed} aria-label={s.completed ? `Mark ${s.title} as not done` : `Mark ${s.title} as done`} onClick={() => toggle(s)}>
                {s.completed ? <Check size={16} color="var(--sp-green)" /> : <span style={{ width: 12, height: 12, borderRadius: 4, border: '2px solid var(--sp-muted)' }} />}
              </button>
              <div className="sp-grow">
                <strong style={{ textDecoration: s.completed ? 'line-through' : 'none' }}>{s.title}</strong>
                <span className="sp-muted sp-small">{fmtDateTime(s.startsAt)}{s.courseTitle ? ` · ${s.courseTitle}` : ''}</span>
              </div>
              <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Delete ${s.title}`} onClick={() => remove(s)}><Trash2 size={15} /></button>
            </li>
          ))}
        </ul>
      )}
      {adding && <PlanSessionDialog courses={asList(courses.data)} onClose={(saved) => { setAdding(false); if (saved) sessions.reload(); }} />}
    </Panel>
  );
}

function toLocalInput(d) { const p = (n) => String(n).padStart(2, '0'); return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`; }

function PlanSessionDialog({ courses, onClose }) {
  const toast = useToast();
  const start = new Date(); start.setMinutes(0, 0, 0); start.setHours(start.getHours() + 1);
  const end = new Date(start); end.setHours(end.getHours() + 1);
  const [form, setForm] = useState({ courseId: courses[0]?.courseId || '', title: '', notes: '', startsAt: toLocalInput(start), endsAt: toLocalInput(end) });
  const [error, setError] = useState(''); const [saving, setSaving] = useState(false);
  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.value }));
  const submit = async (e) => {
    e.preventDefault();
    if (!form.title.trim()) { setError('Give the session a title.'); return; }
    if (new Date(form.endsAt) <= new Date(form.startsAt)) { setError('The end time must be after the start time.'); return; }
    setSaving(true); setError('');
    try {
      await portalAPI.createStudySession({ courseId: Number(form.courseId), title: form.title.trim(), notes: form.notes.trim() || null, startsAt: new Date(form.startsAt).toISOString(), endsAt: new Date(form.endsAt).toISOString() });
      toast('Study session added to your planner.'); onClose(true);
    } catch (err) { setError(errorText(err, 'The session could not be saved.')); } finally { setSaving(false); }
  };
  return (
    <Modal title="Plan a study session" onClose={() => onClose(false)} labelledBy="plan-title">
      <form onSubmit={submit} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-field"><label htmlFor="plan-course">Course</label>
          <select id="plan-course" className="sp-select" value={form.courseId} onChange={set('courseId')}>{courses.map((c) => <option key={c.courseId} value={c.courseId}>{c.title}</option>)}</select></div>
        <div className="sp-field"><label htmlFor="plan-title-in">Title</label><input id="plan-title-in" className="sp-input" value={form.title} onChange={set('title')} placeholder="Revise module 2" maxLength={160} /></div>
        <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
          <div className="sp-field"><label htmlFor="plan-start">Starts</label><input id="plan-start" type="datetime-local" className="sp-input" value={form.startsAt} onChange={set('startsAt')} /></div>
          <div className="sp-field"><label htmlFor="plan-end">Ends</label><input id="plan-end" type="datetime-local" className="sp-input" value={form.endsAt} onChange={set('endsAt')} /></div>
        </div>
        <p className="sp-hint">Times are in {timeZoneLabel}.</p>
        <div className="sp-field"><label htmlFor="plan-notes">Notes (optional)</label><textarea id="plan-notes" className="sp-textarea" style={{ minHeight: 70 }} value={form.notes} onChange={set('notes')} /></div>
        {error && <p className="sp-error" role="alert">{error}</p>}
        <div className="sp-row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button>
          <button type="submit" className="sp-btn sp-btn-primary" disabled={saving}>{saving ? 'Saving…' : 'Add to planner'}</button>
        </div>
      </form>
    </Modal>
  );
}

// ---------------------------------------------------------------------------
function AchievementsPanel({ state }) {
  return (
    <Panel title="Achievements" description="Points, streaks and badges from your learning activity." id="dash-achievements">
      <AsyncBlock state={state} empty={() => false} rows={3}>
        {(g) => {
          const earned = asList(g.badges).filter((b) => b.isEarned);
          return (
            <div style={{ display: 'grid', gap: 12 }}>
              <div className="sp-row" style={{ gap: 8 }}>
                <span className="sp-pill sp-pill-blue"><Trophy size={13} aria-hidden="true" />{g.totalPoints ?? 0} points</span>
                <span className="sp-pill sp-pill-yellow"><Flame size={13} aria-hidden="true" />{g.currentStreakDays ?? 0}-day streak</span>
                {g.level != null && <span className="sp-pill">Level {g.level}</span>}
                {g.rank != null && <span className="sp-pill">Rank #{g.rank}</span>}
              </div>
              {earned.length === 0 ? <p className="sp-muted sp-small">No badges yet. Complete lectures and quizzes to earn your first one.</p> : (
                <ul className="sp-list">
                  {earned.slice(0, 4).map((b) => (
                    <li key={b.id || b.code} className="sp-list-item">
                      <span className="sp-chip-icon" style={{ background: 'var(--sp-yellow-soft)', color: '#6d5200' }} aria-hidden="true"><Award size={17} /></span>
                      <div className="sp-grow"><strong>{b.name}</strong><span className="sp-muted sp-small">{b.description || b.category}</span></div>
                      <span className="sp-muted sp-small">{fmtDate(b.awardedAt)}</span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          );
        }}
      </AsyncBlock>
    </Panel>
  );
}

function BookmarksPanel() {
  const toast = useToast();
  const courseMarks = useAsync(() => portalAPI.courseBookmarks(), []);
  const lectureMarks = useAsync(() => portalAPI.lectureBookmarks(), []);
  const removeCourse = async (id) => {
    try { await portalAPI.removeCourseBookmark(id); courseMarks.reload(); toast('Bookmark removed.'); }
    catch (e) { toast(errorText(e, 'Could not remove the bookmark.'), 'error'); }
  };
  const removeLecture = async (id) => {
    try { await portalAPI.toggleLectureBookmark(id); lectureMarks.reload(); toast('Lecture bookmark removed.'); }
    catch (e) { toast(errorText(e, 'Could not remove the bookmark.'), 'error'); }
  };
  const loading = courseMarks.loading || lectureMarks.loading;
  const items = [
    ...asList(lectureMarks.data).map((b) => ({ key: `l${b.lectureId}`, title: b.lectureTitle, sub: `Lecture · ${b.courseTitle}`, open: () => go(`course/${b.courseId}?lecture=${b.lectureId}`), remove: () => removeLecture(b.lectureId) })),
    ...asList(courseMarks.data).map((b) => ({ key: `c${b.courseId}`, title: b.title, sub: `Course · ${b.instructorName || 'Instructor'}`, open: () => go(`course/${b.courseId}`), remove: () => removeCourse(b.courseId) })),
  ];
  return (
    <Panel title="Bookmarks" description="Saved courses and lectures." id="dash-bookmarks">
      {loading ? <Loading rows={3} /> : (courseMarks.error && lectureMarks.error) ? <ErrorNote error={courseMarks.error} onRetry={() => { courseMarks.reload(); lectureMarks.reload(); }} /> : items.length === 0 ? (
        <Empty title="No bookmarks yet">Use the bookmark button on a lecture to save it here.</Empty>
      ) : (
        <ul className="sp-list">
          {items.slice(0, 6).map((b) => (
            <li key={b.key} className="sp-list-item">
              <div className="sp-grow"><strong>{b.title}</strong><span className="sp-muted sp-small">{b.sub}</span></div>
              <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={b.open}>Open</button>
              <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} onClick={b.remove} aria-label={`Remove bookmark ${b.title}`}><BookmarkMinus size={15} /></button>
            </li>
          ))}
        </ul>
      )}
    </Panel>
  );
}
