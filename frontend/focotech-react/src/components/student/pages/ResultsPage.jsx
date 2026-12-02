import React, { useMemo, useState } from 'react';
import { Flag, Lightbulb, Search, Sparkles } from 'lucide-react';
import { usePortal } from '../StudentPortal';
import { portalAPI, errorText } from '../studentApi';
import TopicBubbles from '../TopicBubbles';
import ReportQuestionDialog from '../ReportQuestionDialog';
import {
  AsyncBlock, Empty, ErrorNote, Loading, Modal, PageHead, Panel, Tabs, asList, fmtDate, fmtDateTime, fmtMarks, fmtPct, go, useAsync,
} from '../ui';

const TYPE_LABEL = { QUIZ: 'Quiz', EXAM: 'Exam', ASSIGNMENT: 'Assignment' };
const scoreTone = (p) => (p == null ? '' : p >= 75 ? 'sp-pill-green' : p >= 50 ? 'sp-pill-yellow' : 'sp-pill-red');

export default function ResultsPage({ initialCourseId, initialTab }) {
  const { courses } = usePortal();
  const [courseId, setCourseId] = useState(initialCourseId || '');
  const [tab, setTab] = useState(['history', 'topics', 'trend', 'practice', 'reports'].includes(initialTab) ? initialTab : 'history');
  const cid = courseId ? Number(courseId) : null;

  const overview = useAsync(() => portalAPI.performanceOverview(), []);
  const results = useAsync(() => portalAPI.performanceResults(cid), [cid]);
  const topics = useAsync(() => portalAPI.performanceTopics(cid), [cid]);

  const courseList = asList(courses.data);
  const summary = cid ? asList(overview.data?.courses).find((c) => Number(c.courseId) === cid) : null;
  const stats = cid
    ? { completion: summary?.lectureCompletionPercentage, average: summary?.averageAssessmentPercentage, count: summary?.publishedResultCount }
    : { completion: overview.data?.averageCourseCompletionPercentage, average: overview.data?.averageAssessmentPercentage, count: overview.data?.publishedResultCount };
  const weakCount = asList(topics.data).filter((t) => t.needsPractice).length;

  const changeCourse = (value) => {
    setCourseId(value);
    const next = `#dashboard/results${value ? `?course=${value}` : ''}`;
    if (window.location.hash !== next) window.history.replaceState(null, '', next);
  };

  return (
    <>
      <PageHead eyebrow="Results & performance" title="How you are doing"
        description="Released marks only. Results your instructor has not published yet stay hidden."
        actions={(
          <div className="sp-field" style={{ minWidth: 220 }}>
            <label htmlFor="results-course">Course</label>
            <select id="results-course" className="sp-select" value={courseId} onChange={(e) => changeCourse(e.target.value)}>
              <option value="">All courses</option>
              {courseList.map((c) => <option key={c.courseId} value={c.courseId}>{c.title}</option>)}
            </select>
          </div>
        )} />

      {overview.error && <ErrorNote error={overview.error} onRetry={overview.reload} fallback="Your summary could not be loaded." />}
      <div className="sp-stats">
        <div className="sp-stat sp-stat-blue"><span>Average score</span><strong className="sp-num">{overview.loading ? '…' : fmtPct(stats.average)}</strong><small>Across released assessments</small></div>
        <div className="sp-stat sp-stat-green"><span>Course completion</span><strong className="sp-num">{overview.loading ? '…' : fmtPct(stats.completion)}</strong><small>{cid ? `${summary?.completedLectures ?? 0}/${summary?.totalLectures ?? 0} lectures` : 'Average of your courses'}</small></div>
        <div className="sp-stat"><span>Released results</span><strong className="sp-num">{overview.loading ? '…' : (stats.count ?? '—')}</strong><small>Quizzes, exams, assignments</small></div>
        <div className="sp-stat sp-stat-yellow"><span>Topics to practise</span><strong className="sp-num">{topics.loading ? '…' : weakCount}</strong><small>Flagged from your answers</small></div>
      </div>

      <div className="sp-panel" style={{ display: 'grid', gap: 14 }}>
        <Tabs label="Results views" value={tab} onChange={setTab} tabs={[
          { id: 'history', label: 'History', count: results.data ? asList(results.data).length : null },
          { id: 'topics', label: 'Topics' }, { id: 'trend', label: 'Over time' },
          { id: 'practice', label: 'Practice' }, { id: 'reports', label: 'Question reports' },
        ]} />
        {tab === 'history' && <History state={results} />}
        {tab === 'topics' && (
          <AsyncBlock state={topics} emptyTitle="No topic data yet" empty="Topic insights appear when released questions are tagged with topics." rows={3}>
            {(list) => <TopicBubbles topics={list} limit={24} onAction={() => setTab('practice')} actionLabel="See practice suggestions" />}
          </AsyncBlock>
        )}
        {tab === 'trend' && <Trend courseId={cid} />}
        {tab === 'practice' && <Practice courseId={cid} courseTitle={courseList.find((c) => Number(c.courseId) === cid)?.title} />}
        {tab === 'reports' && <Reports />}
      </div>
    </>
  );
}

// ---------------------------------------------------------------------------
function History({ state }) {
  const [q, setQ] = useState('');
  const [type, setType] = useState('ALL');
  const [sort, setSort] = useState('newest');
  const [open, setOpen] = useState(null);

  const rows = useMemo(() => {
    const needle = q.trim().toLowerCase();
    const list = asList(state.data).filter((r) => (type === 'ALL' || r.type === type) && (!needle || `${r.title} ${r.courseTitle}`.toLowerCase().includes(needle)));
    const by = {
      newest: (a, b) => new Date(b.assessedAt) - new Date(a.assessedAt),
      oldest: (a, b) => new Date(a.assessedAt) - new Date(b.assessedAt),
      high: (a, b) => (b.percentage ?? -1) - (a.percentage ?? -1),
      low: (a, b) => (a.percentage ?? 101) - (b.percentage ?? 101),
    }[sort];
    return list.sort(by);
  }, [state.data, q, type, sort]);
  const types = [...new Set(asList(state.data).map((r) => r.type))];

  return (
    <div style={{ display: 'grid', gap: 12 }}>
      <div className="sp-row">
        <div className="sp-search" style={{ minWidth: 200 }}>
          <Search size={16} aria-hidden="true" />
          <label htmlFor="history-search" className="sr-only">Search results</label>
          <input id="history-search" type="search" placeholder="Search by assessment or course" value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
        <label className="sr-only" htmlFor="history-type">Assessment type</label>
        <select id="history-type" className="sp-select" style={{ width: 'auto' }} value={type} onChange={(e) => setType(e.target.value)}>
          <option value="ALL">All types</option>
          {types.map((t) => <option key={t} value={t}>{TYPE_LABEL[t] || t}</option>)}
        </select>
        <label className="sr-only" htmlFor="history-sort">Sort</label>
        <select id="history-sort" className="sp-select" style={{ width: 'auto' }} value={sort} onChange={(e) => setSort(e.target.value)}>
          <option value="newest">Newest first</option><option value="oldest">Oldest first</option>
          <option value="high">Highest score</option><option value="low">Lowest score</option>
        </select>
      </div>
      <AsyncBlock state={state} emptyTitle="No released results yet" empty="Your marks appear here once your instructor publishes them." rows={5}>
        {() => rows.length === 0 ? <Empty title="No results match these filters">Clear the search or choose another type.</Empty> : (
          <>
            <div className="sp-table-wrap sp-table-desktop">
              <table className="sp-table">
                <thead><tr><th scope="col">Assessment</th><th scope="col">Course</th><th scope="col">Type</th><th scope="col">Marks</th><th scope="col">Score</th><th scope="col">Date</th><th scope="col"><span className="sr-only">Details</span></th></tr></thead>
                <tbody>
                  {rows.map((r) => (
                    <tr key={`${r.type}-${r.attemptId}`}>
                      <td><strong>{r.title}</strong></td>
                      <td>{r.courseTitle}</td>
                      <td>{TYPE_LABEL[r.type] || r.type}</td>
                      <td className="sp-num">{fmtMarks(r.awardedMarks, r.maximumMarks)}</td>
                      <td><span className={`sp-pill ${scoreTone(r.percentage)}`}>{fmtPct(r.percentage)}</span></td>
                      <td>{fmtDate(r.assessedAt)}</td>
                      <td>{r.type !== 'ASSIGNMENT' && <button type="button" className="sp-link" onClick={() => setOpen(r)}>Review</button>}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="sp-cards-mobile">
              {rows.map((r) => (
                <div key={`${r.type}-${r.attemptId}`} className="sp-thread">
                  <div className="sp-between"><strong>{r.title}</strong><span className={`sp-pill ${scoreTone(r.percentage)}`}>{fmtPct(r.percentage)}</span></div>
                  <span className="sp-muted sp-small">{TYPE_LABEL[r.type] || r.type} · {r.courseTitle} · {fmtDate(r.assessedAt)}</span>
                  <div className="sp-between"><span className="sp-num sp-small">{fmtMarks(r.awardedMarks, r.maximumMarks)} marks</span>{r.type !== 'ASSIGNMENT' && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setOpen(r)}>Review</button>}</div>
                </div>
              ))}
            </div>
          </>
        )}
      </AsyncBlock>
      {open && <ResultDetail row={open} onClose={() => setOpen(null)} />}
    </div>
  );
}

// Question-level review (FR-S26, FR-S40, FR-S74). Visibility rules come from the server.
function ResultDetail({ row, onClose }) {
  const detail = useAsync(() => (row.type === 'QUIZ' ? portalAPI.quizEvaluation(row.assessmentId, row.attemptId) : portalAPI.examResult(row.attemptId)), [row.attemptId]);
  const [report, setReport] = useState(null);
  const d = detail.data;
  const questions = row.type === 'QUIZ' ? asList(d?.results) : asList(d?.questions);
  const visible = row.type === 'QUIZ' ? (d?.feedbackReleased !== false) : !!d?.questionFeedbackAvailable;

  return (
    <Modal title={row.title} onClose={onClose} labelledBy="result-detail-title">
      <p className="sp-muted sp-small">{row.courseTitle} · {TYPE_LABEL[row.type]} · {fmtDateTime(row.assessedAt)}</p>
      {detail.loading ? <Loading rows={4} /> : detail.error ? <ErrorNote error={detail.error} onRetry={detail.reload} fallback="This result’s details are not available." /> : d && (
        <div style={{ display: 'grid', gap: 12 }}>
          <div className="sp-facts" style={{ gridTemplateColumns: 'repeat(2, minmax(0,1fr))' }}>
            <div className="sp-fact"><span>Marks</span><strong>{fmtMarks(d.totalAwardedMarks ?? d.obtainedMarks, d.totalMaxMarks ?? d.totalMarks)}</strong></div>
            <div className="sp-fact"><span>Score</span><strong>{fmtPct(row.percentage)}</strong></div>
          </div>
          {row.type === 'QUIZ' && d.passed != null && <span className={`sp-pill ${d.passed ? 'sp-pill-green' : 'sp-pill-red'}`} style={{ justifySelf: 'start' }}>{d.passed ? 'Passed' : 'Below pass mark'}</span>}
          {d.overallFeedback && <div className="sp-ai-answer" style={{ background: 'var(--sp-yellow-soft)' }}><strong>Instructor feedback</strong><br />{d.overallFeedback}</div>}
          {!visible ? <p className="sp-warning">Question-by-question review is turned off for this assessment.</p> : questions.length === 0 ? <p className="sp-muted sp-small">No question breakdown was returned.</p> : (
            <ol style={{ margin: 0, paddingLeft: 18, display: 'grid', gap: 10 }}>
              {questions.map((x) => (
                <li key={x.questionId}><QuestionReview q={x} quiz={row.type === 'QUIZ'} onReport={() => setReport(x.questionId)} /></li>
              ))}
            </ol>
          )}
        </div>
      )}
      {report && <ReportQuestionDialog assessmentType={row.type} assessmentId={row.assessmentId} questionId={report} attemptId={row.attemptId} onClose={() => setReport(null)} />}
    </Modal>
  );
}

function QuestionReview({ q, quiz, onReport }) {
  const [exp, setExp] = useState({ loading: false, text: null, error: null });
  const explain = async () => {
    setExp({ loading: true, text: null, error: null });
    try { const r = await portalAPI.explainQuestion(q.questionId); setExp({ loading: false, text: r?.explanation || r?.response || r?.content || 'No explanation was returned.', error: null }); }
    catch (error) { setExp({ loading: false, text: null, error }); }
  };
  const status = q.status ? q.status.replace(/_/g, ' ').toLowerCase() : null;
  const tone = { CORRECT: 'sp-pill-green', INCORRECT: 'sp-pill-red', PARTIALLY_CORRECT: 'sp-pill-yellow' }[q.status] || '';
  return (
    <div className="sp-thread">
      <div className="sp-between">
        <span className="sp-num"><strong>{fmtMarks(q.awardedMarks ?? q.obtainedMarks, q.maxMarks ?? q.maximumMarks)}</strong> marks</span>
        {status && <span className={`sp-pill ${tone}`}>{status}</span>}
      </div>
      {quiz && q.submittedAnswer != null && <p className="sp-small"><span className="sp-muted">Your answer:</span> {q.submittedAnswer || '—'}</p>}
      {quiz && q.correctAnswer && <p className="sp-small"><span className="sp-muted">Correct answer:</span> {q.correctAnswer}</p>}
      {q.feedback && <p className="sp-small"><span className="sp-muted">Feedback:</span> {q.feedback}</p>}
      <div className="sp-row">
        <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={explain} disabled={exp.loading}><Lightbulb size={14} aria-hidden="true" />{exp.loading ? 'Loading…' : 'Explain'}</button>
        <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={onReport}><Flag size={14} aria-hidden="true" />Report</button>
      </div>
      {exp.text && <p className="sp-ai-answer sp-small">{exp.text}</p>}
      {exp.error && <p className="sp-small" style={{ color: 'var(--sp-red)' }}>{exp.error.response?.status === 403 || exp.error.response?.status === 404 ? 'No explanation is available for this question.' : errorText(exp.error)}</p>}
    </div>
  );
}

// ---------------------------------------------------------------------------
// Performance over time (FR-S51): score per assessment + running average.
function Trend({ courseId }) {
  const state = useAsync(() => portalAPI.performanceTrend(courseId), [courseId]);
  return (
    <AsyncBlock state={state} emptyTitle="Not enough results yet" empty="Your trend appears after your first released result." rows={3}>
      {(points) => {
        const pts = points.slice().sort((a, b) => new Date(a.assessedAt) - new Date(b.assessedAt));
        const W = 640; const H = 150; const P = { l: 30, r: 10, t: 10, b: 22 };
        const x = (i) => P.l + (pts.length === 1 ? (W - P.l - P.r) / 2 : (i * (W - P.l - P.r)) / (pts.length - 1));
        const y = (v) => P.t + (1 - Math.max(0, Math.min(100, v)) / 100) * (H - P.t - P.b);
        const line = (key) => pts.map((p, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)},${y(p[key]).toFixed(1)}`).join(' ');
        const last = pts[pts.length - 1];
        return (
          <div style={{ display: 'grid', gap: 8 }}>
            <p className="sp-small">Latest score <strong>{fmtPct(last.percentage)}</strong> · running average <strong>{fmtPct(last.runningAveragePercentage)}</strong> over {pts.length} result{pts.length === 1 ? '' : 's'}.</p>
            <svg className="sp-trend" viewBox={`0 0 ${W} ${H}`} role="img" aria-label={`Score trend over ${pts.length} results. Latest ${Math.round(last.percentage)} percent.`} preserveAspectRatio="none">
              {[0, 50, 100].map((g) => <g key={g}><line x1={P.l} x2={W - P.r} y1={y(g)} y2={y(g)} stroke="#e2d8c6" strokeDasharray={g === 50 ? '3 4' : undefined} /><text x={4} y={y(g) + 3}>{g}%</text></g>)}
              <path d={line('runningAveragePercentage')} fill="none" stroke="#2453e0" strokeWidth="2" strokeDasharray="5 4" vectorEffect="non-scaling-stroke" />
              <path d={line('percentage')} fill="none" stroke="#1e9a55" strokeWidth="2.5" vectorEffect="non-scaling-stroke" />
              {pts.map((p, i) => <circle key={p.attemptId || i} cx={x(i)} cy={y(p.percentage)} r="3.5" fill="#1e9a55"><title>{`${fmtDate(p.assessedAt)} · ${fmtPct(p.percentage)}`}</title></circle>)}
              <text x={P.l} y={H - 6}>{fmtDate(pts[0].assessedAt, { day: 'numeric', month: 'short' })}</text>
              <text x={W - P.r} y={H - 6} textAnchor="end">{fmtDate(last.assessedAt, { day: 'numeric', month: 'short' })}</text>
            </svg>
            <div className="sp-row sp-small"><span className="sp-pill sp-pill-green">— Score</span><span className="sp-pill sp-pill-blue">- - Running average</span></div>
          </div>
        );
      }}
    </AsyncBlock>
  );
}

// Practice topics (FR-S50) + AI weak topics and recommendations (FR-S75, FR-S76).
function Practice({ courseId, courseTitle }) {
  const practice = useAsync(() => portalAPI.practiceTopics(courseId), [courseId]);
  const [ai, setAi] = useState({ loading: false, data: null, error: null });
  const loadAI = async () => {
    setAi({ loading: true, data: null, error: null });
    try { setAi({ loading: false, data: await portalAPI.recommendations(courseId), error: null }); }
    catch (error) { setAi({ loading: false, data: null, error }); }
  };
  const items = ai.data ? [...asList(ai.data.recommendedLectures), ...asList(ai.data.recommendedMaterials), ...asList(ai.data.recommendedPracticeQuestions)] : [];
  return (
    <div className="sp-grid sp-grid-2">
      <div>
        <h3 style={{ marginBottom: 8 }}>Topics that need practice</h3>
        <AsyncBlock state={practice} emptyTitle="Nothing flagged" empty="No topic is below the practice threshold right now." rows={3}>
          {(list) => (
            <ul className="sp-list">
              {list.map((t) => (
                <li key={t.topic} className="sp-list-item">
                  <div className="sp-grow"><strong>{t.topic}</strong><span className="sp-muted sp-small">{fmtMarks(t.awardedMarks, t.maximumMarks)} marks · {t.evaluatedAnswers} answers</span></div>
                  <span className={`sp-pill ${scoreTone(t.percentage)}`}>{fmtPct(t.percentage)}</span>
                </li>
              ))}
            </ul>
          )}
        </AsyncBlock>
      </div>
      <div>
        <h3 style={{ marginBottom: 8 }}>Suggested resources</h3>
        {!courseId ? <Empty title="Choose a course">Pick a course in the filter above to get resource suggestions for it.</Empty> : (
          <div style={{ display: 'grid', gap: 10 }}>
            <button type="button" className="sp-btn sp-btn-primary" style={{ justifySelf: 'start' }} onClick={loadAI} disabled={ai.loading}><Sparkles size={15} aria-hidden="true" />{ai.loading ? 'Finding resources…' : `Suggest for ${courseTitle || 'this course'}`}</button>
            {ai.error && (ai.error.response?.status === 404 || ai.error.response?.status === 503 ? <p className="sp-warning">Suggestions are not available for this course yet.</p> : <ErrorNote error={ai.error} onRetry={loadAI} />)}
            {ai.data && (
              <>
                {ai.data.rationale && <p className="sp-small">{ai.data.rationale}</p>}
                {items.length === 0 ? <p className="sp-muted sp-small">No specific resources were suggested.</p> : (
                  <ul className="sp-list">
                    {items.map((r) => (
                      <li key={`${r.type}-${r.id}`} className="sp-list-item">
                        <div className="sp-grow"><strong>{r.title}</strong><span className="sp-muted sp-small">{(r.type || '').toLowerCase()}{r.topic ? ` · ${r.topic}` : ''}{r.difficulty ? ` · ${r.difficulty.toLowerCase()}` : ''}</span></div>
                        {r.type?.toUpperCase().includes('LECTURE') && courseId ? <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => go(`course/${courseId}?lecture=${r.id}`)}>Open</button> : null}
                      </li>
                    ))}
                  </ul>
                )}
              </>
            )}
          </div>
        )}
      </div>
    </div>
  );
}

// Question report status (FR-S43, FR-S44).
function Reports() {
  const state = useAsync(() => portalAPI.myReports(), []);
  const tone = (s) => (s?.startsWith('RESOLVED') ? 'sp-pill-green' : s === 'DISMISSED' ? '' : s === 'ESCALATED' ? 'sp-pill-red' : 'sp-pill-yellow');
  return (
    <AsyncBlock state={state} emptyTitle="No reports yet" empty="If a question looks wrong, use Report in a quiz, exam or result review." rows={3}>
      {(list) => (
        <ul className="sp-list">
          {list.slice().sort((a, b) => new Date(b.reportedAt) - new Date(a.reportedAt)).map((r) => (
            <li key={r.reportId} className="sp-list-item" style={{ alignItems: 'flex-start' }}>
              <div className="sp-grow">
                <strong>{TYPE_LABEL[r.assessmentType] || r.assessmentType} #{r.assessmentId} · question {r.questionId}</strong>
                <span className="sp-muted sp-small" style={{ display: 'block' }}>{(r.reason || '').replace(/_/g, ' ').toLowerCase()} · reported {fmtDate(r.reportedAt)}</span>
                {r.resolutionComment && <span className="sp-small" style={{ display: 'block', marginTop: 4 }}>Instructor: {r.resolutionComment}</span>}
                {r.correctionApplied && <span className="sp-small" style={{ display: 'block', color: 'var(--sp-green-ink)' }}>Correction applied to results {fmtDate(r.correctionAppliedAt)}</span>}
              </div>
              <span className={`sp-pill ${tone(r.status)}`}>{(r.status || '').replace(/_/g, ' ').toLowerCase()}</span>
            </li>
          ))}
        </ul>
      )}
    </AsyncBlock>
  );
}
