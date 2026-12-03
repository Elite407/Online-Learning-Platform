import React, { useState } from 'react';
import api from '../../../services/api';
import { usePortal } from '../StudentPortal';
import { Panel, PageHead, AsyncBlock, asList, useAsync } from '../ui';
import { errorText } from '../studentApi';
import { AnswerInput, parseOptions } from './AssessmentPage';
import StudentStudyGuideView from '../../StudentStudyGuideView';

export default function LearningToolsPage() {
  const { courses } = usePortal();
  const list = asList(courses.data);
  const [chosen, setChosen] = useState('');
  const courseId = Number(chosen || list[0]?.courseId) || null;
  return <div className="sp-stack"><PageHead title="Learning tools" description="Practice, explore course challenges and manage your leaderboard identity." />
    <label className="sp-field">Course<select className="sp-select" value={courseId || ''} onChange={e => setChosen(e.target.value)}><option value="">Choose a course</option>{list.map(c => <option key={c.courseId} value={c.courseId}>{c.title}</option>)}</select></label>
    {courseId && <React.Fragment key={courseId}><AdaptivePractice courseId={courseId} /><Community courseId={courseId} /><Guides courseId={courseId} /></React.Fragment>}
  </div>;
}
export function Guides({courseId}) {
  const guides = useAsync(() => api.get('/student/lessons/study-guides', { params: { courseId } }).then(r => r.data), [courseId]);
  const [lesson, setLesson] = useState('');
  const list = asList(guides.data);
  return <Panel title="Published lesson study guide"><AsyncBlock state={guides} emptyTitle="No published guides for released lessons">{() => <label className="sp-field">Select lesson<select className="sp-select" value={lesson} onChange={e=>setLesson(e.target.value)}><option value="">Choose a lesson</option>{list.map(l=><option key={l.lessonId} value={l.lessonId}>{l.title}</option>)}</select></label>}</AsyncBlock>{lesson && <StudentStudyGuideView key={lesson} lessonId={Number(lesson)} />}</Panel>;
}
function Community({ courseId }) {
  const settings = useAsync(() => api.get(`/student/gamification/courses/${courseId}/settings`).then(r => r.data), [courseId]);
  const board = useAsync(() => api.get('/student/gamification/courses/' + courseId + '/leaderboard').then(r => r.data), [courseId]);
  const challenges = useAsync(() => api.get('/student/gamification/challenges', { params: { courseId } }).then(r => r.data), [courseId]);
  const alias = useAsync(() => api.get('/student/gamification/leaderboard/alias', { params: { courseId } }).then(r => r.data), [courseId]);
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async e => { e.preventDefault(); const f = new FormData(e.currentTarget); setBusy(true); setError(''); try { await api.put('/student/gamification/leaderboard/alias', { courseId, aliasName: f.get('aliasName'), useAlias: f.has('useAlias') }); alias.reload(); board.reload(); } catch (e) { setError(errorText(e)); } finally { setBusy(false); } };
  if (settings.loading) return <Panel title="Course engagement"><p>Loading course settings…</p></Panel>;
  if (settings.error) return <Panel title="Course engagement"><p role="alert">{errorText(settings.error)}</p></Panel>;
  if (!settings.data?.gamificationEnabled) return <Panel title="Course engagement"><p>Learning tools are disabled for this course.</p></Panel>;
  const meta = board.data || {};
  return <>
    {settings.data.leaderboardEnabled && <Panel title="Leaderboard"><AsyncBlock state={board} emptyTitle="No leaderboard entries">{() => <ol>{asList(board.data?.entries).map(x => <li key={x.studentId}>{x.displayAlias || x.studentName} · {x.totalPoints} points · Level {x.level}</li>)}</ol>}</AsyncBlock></Panel>}
    {settings.data.leaderboardEnabled && settings.data.leaderboardAliasAllowed && <Panel title="Leaderboard privacy"><AsyncBlock state={alias}>{() => <form key={JSON.stringify(alias.data)} onSubmit={save} className="sp-stack"><label>Leaderboard alias<input className="sp-input" name="aliasName" defaultValue={alias.data?.aliasName || ''} /></label><label><input type="checkbox" name="useAlias" defaultChecked={alias.data?.useAlias} disabled={meta.leaderboardForceAlias} /> Use my alias</label><button disabled={busy} className="sp-btn sp-btn-primary">Save privacy preference</button>{error && <p role="alert">{error}</p>}</form>}</AsyncBlock></Panel>}
    {settings.data.challengesEnabled && <Panel title="Learning challenges"><AsyncBlock state={challenges} emptyTitle="No active challenges">{() => <ul className="sp-list">{asList(challenges.data).map(c => <li className="sp-list-item" key={c.id}><div><strong>{c.title}</strong><p>{c.description}</p><span>{c.currentProgress} / {c.targetCount} · {c.pointsReward} points · {c.isCompleted ? 'Completed' : 'In progress'}</span></div></li>)}</ul>}</AsyncBlock></Panel>}
  </>;
}
function AdaptivePractice({ courseId }) {
  const [session, setSession] = useState(null); const [question, setQuestion] = useState(null); const [answer, setAnswer] = useState('');
  const [feedback, setFeedback] = useState(null); const [report, setReport] = useState(null); const [busy, setBusy] = useState(false); const [error, setError] = useState('');
  const base = '/student/quizzes/adaptive/sessions';
  const run = async fn => { setBusy(true); setError(''); try { await fn(); } catch(e) { setError(errorText(e)); } finally { setBusy(false); } };
  const next = async id => { const {data} = await api.get(`${base}/${id}/next`); setQuestion(data); setAnswer(''); };
  const finish = async () => { const {data} = await api.post(`${base}/${session.sessionId}/complete`); setReport(data); setQuestion(null); setSession(null); };
  return <Panel title="Adaptive practice" description="Questions adapt to your answers. Your progress is saved by the server.">
    {!session && <button disabled={busy} className="sp-btn sp-btn-primary" onClick={() => run(async () => { const {data} = await api.post(base, {courseId, targetLength: 10}); setSession(data); setReport(null); setFeedback(null); await next(data.sessionId); })}>Start practice</button>}
    {question && <form onSubmit={e => {e.preventDefault(); run(async () => { const {data} = await api.post(`${base}/${session.sessionId}/answers`, {questionId: question.questionId, submittedAnswer: answer}); setFeedback(data); setQuestion(null); if(data.sessionCompleted) await finish(); });}} className="sp-stack"><h3>{question.questionText}</h3><AnswerInput question={{questionId: question.questionId, type: question.questionType, options: parseOptions(question.optionsJson)}} value={answer} onChange={setAnswer} /><button disabled={busy} className="sp-btn sp-btn-primary">Submit answer</button></form>}
    {feedback && <p role="status">{feedback.feedback || feedback.evaluationStatus} · {feedback.awardedMarks} / {feedback.maxMarks}</p>}
    {session && !question && <button disabled={busy} className="sp-btn sp-btn-primary" onClick={() => run(() => next(session.sessionId))}>Next question</button>}
    {session && <button disabled={busy} className="sp-btn sp-btn-ghost" onClick={() => run(finish)}>Finish practice</button>}
    {report && <div role="status"><h3>Practice complete</h3><p>{report.questionsServed} questions served · {report.status}</p></div>}{error && <p role="alert">{error}</p>}
  </Panel>;
}
