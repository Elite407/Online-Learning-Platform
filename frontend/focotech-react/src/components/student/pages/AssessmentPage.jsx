import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ArrowLeft, Clock, Flag, Maximize, MonitorUp, Send, ShieldCheck } from 'lucide-react';
import { usePortal } from '../StudentPortal';
import { portalAPI, errorText } from '../studentApi';
import ReportQuestionDialog from '../ReportQuestionDialog';
import {
  AsyncBlock, Empty, ErrorNote, Loading, Modal, Panel, asList, fmtDateTime, fmtDuration, fmtMarks, go, timeZoneLabel, useAsync, useToast,
} from '../ui';

// ===========================================================================
// Entry: list of a course's quizzes/exams, or a single quiz/exam flow.
// ===========================================================================
export default function AssessmentPage({ courseId, kind, assessmentId }) {
  if (kind === 'quiz') return <QuizFlow quizId={assessmentId} courseId={courseId} />;
  if (kind === 'exam') return <ExamFlow examId={assessmentId} courseId={courseId} />;
  return <AssessmentList courseId={courseId} />;
}

function BackTo({ courseId, label = 'Course' }) {
  return (
    <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" style={{ marginBottom: 8 }} onClick={() => go(courseId ? `assessments/${courseId}` : '')}>
      <ArrowLeft size={15} aria-hidden="true" />{label}
    </button>
  );
}

function AssessmentList({ courseId }) {
  const { courses } = usePortal();
  const course = asList(courses.data).find((c) => Number(c.courseId) === courseId);
  const quizzes = useAsync(() => portalAPI.courseQuizzes(courseId), [courseId]);
  const exams = useAsync(() => portalAPI.exams(), []);
  const courseExams = asList(exams.data).filter((e) => Number(e.courseId) === courseId);
  const stateTone = { ONGOING: 'sp-pill-green', UPCOMING: 'sp-pill-yellow', COMPLETED: '' };

  return (
    <>
      <div className="sp-page-head">
        <div>
          <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" style={{ marginBottom: 8 }} onClick={() => go(`course/${courseId}`)}><ArrowLeft size={15} aria-hidden="true" />Course workspace</button>
          <div className="sp-eyebrow">Assessments</div>
          <h1>{course?.title || 'Course'} · quizzes &amp; exams</h1>
          <p>Times are shown in {timeZoneLabel}. Start windows and time limits are enforced by the server.</p>
        </div>
      </div>
      <div className="sp-grid sp-grid-2">
        <Panel title="Quizzes" id="list-quizzes">
          <AsyncBlock state={quizzes} emptyTitle="No quizzes yet" empty="Quizzes for this course will appear here when they are published." rows={4}>
            {(list) => (
              <ul className="sp-list">
                {list.map((q) => (
                  <li key={q.quizId} className="sp-list-item">
                    <div className="sp-grow">
                      <strong>{q.title}</strong>
                      <span className="sp-muted sp-small">
                        {q.numberOfQuestions ?? q.linkedQuestionCount} questions · {q.timeLimitMinutes ? `${q.timeLimitMinutes} min` : 'untimed'} · {fmtMarks(q.totalMarks)} marks
                        {q.remainingAttempts != null ? ` · ${q.remainingAttempts} attempt${q.remainingAttempts === 1 ? '' : 's'} left` : ''}
                      </span>
                      {!q.currentlyAvailable && q.availabilityMessage && <span className="sp-small" style={{ display: 'block', color: '#6d5200' }}>{q.availabilityMessage}</span>}
                    </div>
                    <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => go(`attempt/quiz/${q.quizId}?course=${courseId}`)}>Open</button>
                  </li>
                ))}
              </ul>
            )}
          </AsyncBlock>
        </Panel>
        <Panel title="Exams" id="list-exams">
          {exams.loading ? <Loading rows={3} /> : exams.error ? <ErrorNote error={exams.error} onRetry={exams.reload} /> : courseExams.length === 0 ? (
            <Empty title="No exams scheduled">Exams for this course will appear with their schedule here.</Empty>
          ) : (
            <ul className="sp-list">
              {courseExams.map((e) => (
                <li key={e.examId} className="sp-list-item">
                  <div className="sp-grow">
                    <strong>{e.title}</strong>
                    <span className="sp-muted sp-small">{fmtDateTime(e.startsAt, true)} – {fmtDateTime(e.endsAt)} · {e.durationMinutes} min · {fmtMarks(e.maxMarks)} marks</span>
                  </div>
                  <span className={`sp-pill ${stateTone[e.state] || ''}`}>{(e.state || '').toLowerCase()}</span>
                  <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => go(`attempt/exam/${e.examId}?course=${courseId}`)}>Details</button>
                </li>
              ))}
            </ul>
          )}
        </Panel>
      </div>
    </>
  );
}

// ===========================================================================
// Quiz flow (FR-S18b–S26)
// ===========================================================================
function QuizFlow({ quizId, courseId }) {
  const toast = useToast();
  const settings = useAsync(() => portalAPI.quizSettings(quizId), [quizId]);
  const attempts = useAsync(() => portalAPI.quizAttempts(quizId), [quizId]);
  const [run, setRun] = useState(null); // { attempt, questions }
  const [finished, setFinished] = useState(null);
  const [starting, setStarting] = useState(false);
  const [startError, setStartError] = useState(null);

  const open = asList(attempts.data).find((a) => a.status === 'IN_PROGRESS');
  const s = settings.data;

  const begin = async (resume) => {
    setStarting(true); setStartError(null);
    try {
      const attempt = resume || await portalAPI.startQuiz(quizId);
      const questions = await portalAPI.quizQuestions(quizId, attempt.id);
      setRun({ attempt, questions: asList(questions) });
    } catch (e) { setStartError(e); } finally { setStarting(false); }
  };

  if (finished) return <AttemptDone kind="quiz" courseId={courseId} result={finished} quizId={quizId} />;
  if (run) {
    const qs = run.questions.map((q) => ({ questionId: q.questionId, text: q.questionText, type: q.questionType, options: parseOptions(q.optionsJson), marks: q.marks, saved: q.savedAnswer }));
    return (
      <AttemptRunner
        title={run.attempt.quizTitle || s?.title || 'Quiz'}
        courseId={courseId}
        questions={qs}
        remainingSeconds={run.attempt.remainingSeconds}
        hasTimer={!!(s?.timeLimitMinutes || run.attempt.expiresAt)}
        saveMode="next"
        assessmentType="QUIZ" assessmentId={quizId} attemptId={run.attempt.id}
        onSave={(qid, ans) => portalAPI.saveQuizAnswer(quizId, run.attempt.id, qid, ans)}
        onSubmit={async (auto) => {
          const r = await portalAPI.submitQuiz(quizId, run.attempt.id);
          toast(auto ? 'Time is up. Your quiz was submitted automatically.' : 'Quiz submitted.');
          setFinished({ ...r, auto }); attempts.reload();
        }}
      />
    );
  }

  return (
    <>
      <div className="sp-page-head"><div><BackTo courseId={courseId} label="All assessments" /><div className="sp-eyebrow">Quiz</div><h1>{s?.title || 'Quiz'}</h1></div></div>
      <Panel title="Before you start">
        {settings.loading && !s ? <Loading rows={4} /> : settings.error ? <ErrorNote error={settings.error} onRetry={settings.reload} /> : s && (
          <div style={{ display: 'grid', gap: 14 }}>
            <div className="sp-facts">
              <div className="sp-fact"><span>Questions</span><strong>{s.numberOfQuestions ?? s.linkedQuestionCount ?? '—'}</strong></div>
              <div className="sp-fact"><span>Time limit</span><strong>{s.timeLimitMinutes ? `${s.timeLimitMinutes} min` : 'None'}</strong></div>
              <div className="sp-fact"><span>Maximum marks</span><strong>{fmtMarks(s.totalMarks)}</strong></div>
              <div className="sp-fact"><span>Attempts left</span><strong>{s.remainingAttempts ?? '—'}{s.maxAttempts ? ` / ${s.maxAttempts}` : ''}</strong></div>
            </div>
            <div>
              <h3>Marking rules</h3>
              <p className="sp-small" style={{ marginTop: 4 }}>{s.markingRulesSummary || [s.negativeMarking ? 'Negative marking applies.' : 'No negative marking.', s.partialMarking ? 'Partial marks for multi-select.' : null, s.numericTolerance ? `Numerical answers accept ±${s.numericTolerance}.` : null].filter(Boolean).join(' ')}</p>
              {s.passingMarks != null && <p className="sp-small sp-muted">Pass mark: {fmtMarks(s.passingMarks)}</p>}
            </div>
            <ul className="sp-small" style={{ margin: 0, paddingLeft: 18 }}>
              <li>Press <strong>Save &amp; next</strong> to store each answer. Unsaved answers are lost.</li>
              {s.timeLimitMinutes && <li>The quiz submits automatically when the timer reaches zero.</li>}
              <li>You can report a question that looks wrong from inside the attempt.</li>
            </ul>
            {!s.currentlyAvailable && <p className="sp-warning">{s.availabilityMessage || 'This quiz is not open right now.'}</p>}
            <ErrorNote error={startError} fallback="The attempt could not be started." />
            <div className="sp-row">
              {open ? (
                <button type="button" className="sp-btn sp-btn-primary" onClick={() => begin(open)} disabled={starting}>{starting ? 'Opening…' : 'Resume attempt'}</button>
              ) : (
                <button type="button" className="sp-btn sp-btn-primary" onClick={() => begin(null)} disabled={starting || !s.currentlyAvailable || s.remainingAttempts === 0}>{starting ? 'Starting…' : 'Start quiz'}</button>
              )}
              {asList(attempts.data).some((a) => a.status !== 'IN_PROGRESS') && <button type="button" className="sp-btn sp-btn-ghost" onClick={() => go(`results?course=${courseId || ''}`)}>Past results</button>}
            </div>
          </div>
        )}
      </Panel>
    </>
  );
}

// ===========================================================================
// Exam flow (FR-S33–S40, monitoring FR-S52b–S61)
// ===========================================================================
function ExamFlow({ examId, courseId }) {
  const toast = useToast();
  const list = useAsync(() => portalAPI.exams(), []);
  const eligibility = useAsync(() => portalAPI.examEligibility(examId), [examId]);
  const exam = asList(list.data).find((e) => Number(e.examId) === examId);
  const [agree, setAgree] = useState(false);
  const [shareConsent, setShareConsent] = useState(null); // true | false | null
  const [run, setRun] = useState(null);
  const [finished, setFinished] = useState(null);
  const [starting, setStarting] = useState(false);
  const [startError, setStartError] = useState(null);
  const el = eligibility.data;

  const begin = async () => {
    setStarting(true); setStartError(null);
    try {
      const started = await portalAPI.startExam(examId);
      if (shareConsent !== null) portalAPI.screenShareConsent(started.attemptId, shareConsent).catch(() => {});
      const state = await portalAPI.examAttempt(started.attemptId).catch(() => null);
      setRun({ started, saved: asList(state?.savedAnswers) });
    } catch (e) { setStartError(e); } finally { setStarting(false); }
  };

  if (finished) return <AttemptDone kind="exam" courseId={courseId || exam?.courseId} result={finished} />;
  if (run) {
    const saved = new Map(run.saved.map((a) => [a.questionId, a.answerText]));
    const qs = asList(run.started.questions).sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0))
      .map((q) => ({ questionId: q.questionId, text: q.questionText, type: q.questionType, options: parseOptions(q.optionsJson), marks: q.marks, saved: saved.get(q.questionId) }));
    const attemptId = run.started.attemptId;
    return (
      <AttemptRunner
        title={run.started.title || exam?.title || 'Exam'}
        courseId={courseId || exam?.courseId}
        questions={qs}
        remainingSeconds={run.started.remainingSeconds}
        hasTimer
        saveMode="auto"
        monitored attemptId={attemptId} assessmentType="EXAM" assessmentId={examId}
        screenShareAllowed={shareConsent === true}
        onSave={(qid, ans) => portalAPI.saveExamAnswer(attemptId, qid, ans)}
        onSubmit={async (auto) => {
          await portalAPI.submitExam(attemptId);
          const result = await portalAPI.examResult(attemptId).catch(() => null);
          toast(auto ? 'Time is up. Your exam was submitted automatically.' : 'Exam submitted.');
          setFinished({ attemptId, auto, result });
        }}
      />
    );
  }

  const deny = el && el.isEligible === false;
  return (
    <>
      <div className="sp-page-head"><div><BackTo courseId={courseId || exam?.courseId} label="All assessments" /><div className="sp-eyebrow">Exam</div><h1>{exam?.title || 'Exam'}</h1></div></div>
      <Panel title="Exam details">
        {(list.loading && !exam) || (eligibility.loading && !el) ? <Loading rows={5} /> : (
          <div style={{ display: 'grid', gap: 14 }}>
            {list.error && <ErrorNote error={list.error} onRetry={list.reload} />}
            {exam && (
              <div className="sp-facts">
                <div className="sp-fact"><span>Opens</span><strong style={{ fontSize: 15 }}>{fmtDateTime(exam.startsAt, true)}</strong></div>
                <div className="sp-fact"><span>Closes</span><strong style={{ fontSize: 15 }}>{fmtDateTime(exam.endsAt, true)}</strong></div>
                <div className="sp-fact"><span>Duration</span><strong>{exam.durationMinutes} min</strong></div>
                <div className="sp-fact"><span>Maximum marks</span><strong>{fmtMarks(exam.maxMarks)}</strong></div>
              </div>
            )}
            {exam?.instructions && <div><h3>Instructions</h3><p className="sp-small" style={{ whiteSpace: 'pre-wrap', marginTop: 4 }}>{exam.instructions}</p></div>}
            <div>
              <h3>Eligibility</h3>
              {eligibility.error ? <ErrorNote error={eligibility.error} onRetry={eligibility.reload} /> : el && (
                <p className="sp-small" style={{ marginTop: 4 }}>
                  {el.isEligible ? <span className="sp-pill sp-pill-green">Eligible</span> : <span className="sp-pill sp-pill-red">Not eligible</span>}{' '}
                  {deny ? (el.denialMessage || el.denialReason) : `Course progress ${Number(el.studentProgressPercentage ?? 0).toFixed(0)}%${el.requiredProgressPercentage ? ` (needs ${Number(el.requiredProgressPercentage).toFixed(0)}%)` : ''} · attempts used ${el.attemptsUsed ?? 0}${el.maxAttempts ? ` of ${el.maxAttempts}` : ''}`}
                </p>
              )}
            </div>
            <div className="sp-thread" style={{ background: 'var(--sp-blue-soft)', borderColor: '#cdd9ff' }}>
              <div className="sp-row"><ShieldCheck size={18} aria-hidden="true" /><h3>Monitoring and consent</h3></div>
              <p className="sp-small">This exam may record when you leave the exam tab, exit fullscreen or stop screen sharing. Records are linked to your attempt and only your instructor and admins can see them. A flag is reviewed by a person before any action.</p>
              <fieldset style={{ border: 0, padding: 0, margin: 0, display: 'grid', gap: 6 }}>
                <legend className="sp-label">Screen sharing</legend>
                <label className="sp-check sp-small"><input type="radio" name="share" checked={shareConsent === true} onChange={() => setShareConsent(true)} />I allow screen sharing if this exam requires it</label>
                <label className="sp-check sp-small"><input type="radio" name="share" checked={shareConsent === false} onChange={() => setShareConsent(false)} />I do not allow screen sharing</label>
              </fieldset>
              <label className="sp-check sp-small"><input type="checkbox" checked={agree} onChange={(e) => setAgree(e.target.checked)} />I have read the instructions and the monitoring notice</label>
            </div>
            <ErrorNote error={startError} fallback="The exam could not be started." />
            <div className="sp-row">
              <button type="button" className="sp-btn sp-btn-primary" onClick={begin} disabled={starting || !agree || shareConsent === null || deny || exam?.state !== 'ONGOING'}>{starting ? 'Starting…' : 'Start exam'}</button>
              {exam && exam.state !== 'ONGOING' && <span className="sp-muted sp-small">{exam.state === 'UPCOMING' ? `Opens ${fmtDateTime(exam.startsAt, true)}` : 'This exam window has closed.'}</span>}
            </div>
          </div>
        )}
      </Panel>
    </>
  );
}

// ===========================================================================
// Shared attempt runner
// ===========================================================================
export function parseOptions(json) {
  if (!json) return [];
  try {
    const v = typeof json === 'string' ? JSON.parse(json) : json;
    return asList(v).map((o) => (typeof o === 'string' ? o : (o?.text ?? o?.label ?? o?.value ?? String(o))));
  } catch { return []; }
}

function AttemptRunner({ title, courseId, questions, remainingSeconds, hasTimer, saveMode, onSave, onSubmit, monitored, attemptId, assessmentType, assessmentId, screenShareAllowed }) {
  const toast = useToast();
  const [i, setI] = useState(0);
  const [answers, setAnswers] = useState(() => Object.fromEntries(questions.map((q) => [q.questionId, q.saved ?? ''])));
  const [savedMap, setSavedMap] = useState(() => Object.fromEntries(questions.map((q) => [q.questionId, q.saved != null && q.saved !== ''])));
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);
  const [confirm, setConfirm] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [report, setReport] = useState(false);
  const [left, setLeft] = useState(remainingSeconds ?? null);
  const deadline = useRef(remainingSeconds != null ? Date.now() + remainingSeconds * 1000 : null);
  const submitted = useRef(false);
  const q = questions[i];

  const doSubmit = useCallback(async (auto = false) => {
    if (submitted.current) return;
    submitted.current = true; setSubmitting(true);
    try { await onSubmit(auto); }
    catch (e) { submitted.current = false; setSubmitting(false); toast(errorText(e, 'Submission failed. Your saved answers are kept — try again.'), 'error'); }
  }, [onSubmit, toast]);

  // Countdown from the server's remainingSeconds; the server is authoritative (DR-ED06).
  useEffect(() => {
    if (!hasTimer || deadline.current == null) return undefined;
    const t = setInterval(() => {
      const s = Math.max(0, Math.round((deadline.current - Date.now()) / 1000));
      setLeft(s);
      if (s <= 0) { clearInterval(t); doSubmit(true); }
    }, 1000);
    return () => clearInterval(t);
  }, [hasTimer, doSubmit]);

  const save = async (qid, value) => {
    setSaving(true); setSaveError(null);
    try { await onSave(qid, value); setSavedMap((m) => ({ ...m, [qid]: value !== '' })); return true; }
    catch (e) { setSaveError(e); return false; } finally { setSaving(false); }
  };

  // Exams autosave shortly after each change (FR-S36).
  const pending = useRef(null);
  const setAnswer = (value) => {
    setAnswers((a) => ({ ...a, [q.questionId]: value }));
    setSavedMap((m) => ({ ...m, [q.questionId]: false }));
    if (saveMode === 'auto') {
      clearTimeout(pending.current);
      const qid = q.questionId;
      pending.current = setTimeout(() => save(qid, value), 700);
    }
  };
  const saveAndNext = async () => { const ok = await save(q.questionId, answers[q.questionId] ?? ''); if (ok && i < questions.length - 1) setI(i + 1); };

  const { warning, fullscreenSupported, requestFullscreen, shareActive, startShare } = useMonitoring({ enabled: monitored, attemptId, screenShareAllowed });

  if (!questions.length) {
    return <Panel title={title}><Empty title="No questions are available for this attempt">Ask your instructor to check the assessment setup.</Empty></Panel>;
  }
  const answeredCount = Object.values(savedMap).filter(Boolean).length;
  const low = left != null && left <= 60;

  return (
    <>
      <div className="sp-page-head">
        <div style={{ minWidth: 0 }}>
          <div className="sp-eyebrow">{assessmentType === 'EXAM' ? 'Exam in progress' : 'Quiz in progress'}</div>
          <h1>{title}</h1>
          <p>{answeredCount} of {questions.length} answers saved</p>
        </div>
        {hasTimer && left != null && <div className="sp-timer" data-low={low} role="timer" aria-live={low ? 'assertive' : 'off'} aria-label={`Time remaining ${fmtDuration(left)}`}><Clock size={16} aria-hidden="true" />{fmtDuration(left)}</div>}
      </div>

      {warning && <div className="sp-warning" role="alert">{warning}</div>}
      {monitored && !fullscreenSupported && <div className="sp-warning">Your browser does not support fullscreen mode. You can still take the exam; leaving this tab is still recorded.</div>}

      <div className="sp-attempt">
        <section className="sp-panel" aria-labelledby="q-heading" style={{ display: 'grid', gap: 14 }}>
          <div className="sp-between">
            <h2 id="q-heading">Question {i + 1} <span className="sp-muted sp-small">of {questions.length}</span></h2>
            <span className="sp-pill">{fmtMarks(q.marks)} mark{Number(q.marks) === 1 ? '' : 's'}</span>
          </div>
          <p className="sp-question-text">{q.text}</p>
          <AnswerInput question={q} value={answers[q.questionId] ?? ''} onChange={setAnswer} />
          <ErrorNote error={saveError} fallback="Your answer was not saved. Check your connection and try again." />
          <div className="sp-between" style={{ flexWrap: 'wrap' }}>
            <div className="sp-row">
              <button type="button" className="sp-btn sp-btn-ghost" disabled={i === 0} onClick={() => setI(i - 1)}>Previous</button>
              {saveMode === 'next' ? (
                <button type="button" className="sp-btn sp-btn-primary" onClick={saveAndNext} disabled={saving}>{saving ? 'Saving…' : i < questions.length - 1 ? 'Save & next' : 'Save answer'}</button>
              ) : (
                <button type="button" className="sp-btn sp-btn-primary" disabled={i >= questions.length - 1} onClick={() => setI(i + 1)}>Next</button>
              )}
            </div>
            <span className="sp-small sp-muted" aria-live="polite">{saving ? 'Saving…' : savedMap[q.questionId] ? 'Saved' : saveMode === 'auto' ? 'Changes save automatically' : 'Not saved yet'}</span>
          </div>
        </section>

        <aside className="sp-stack">
          <div className="sp-panel">
            <h3 style={{ marginBottom: 10 }}>Questions</h3>
            <div className="sp-palette">
              {questions.map((x, n) => (
                <button key={x.questionId} type="button" aria-current={n === i} data-state={savedMap[x.questionId] ? 'saved' : 'open'} onClick={() => setI(n)} aria-label={`Question ${n + 1}${savedMap[x.questionId] ? ', saved' : ''}`}>{n + 1}</button>
              ))}
            </div>
            <hr className="sp-divider" />
            <div style={{ display: 'grid', gap: 8 }}>
              <button type="button" className="sp-btn sp-btn-dark" onClick={() => setConfirm(true)} disabled={submitting}><Send size={15} aria-hidden="true" />{submitting ? 'Submitting…' : 'Submit'}</button>
              <button type="button" className="sp-btn sp-btn-ghost" onClick={() => setReport(true)}><Flag size={15} aria-hidden="true" />Report this question</button>
              {monitored && fullscreenSupported && <button type="button" className="sp-btn sp-btn-ghost" onClick={requestFullscreen}><Maximize size={15} aria-hidden="true" />Enter fullscreen</button>}
              {monitored && screenShareAllowed && !shareActive && <button type="button" className="sp-btn sp-btn-ghost" onClick={startShare}><MonitorUp size={15} aria-hidden="true" />Share screen</button>}
              {monitored && shareActive && <span className="sp-pill sp-pill-green">Screen sharing on</span>}
            </div>
          </div>
        </aside>
      </div>

      {confirm && (
        <Modal title="Submit your answers?" onClose={() => setConfirm(false)} labelledBy="submit-title"
          footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => setConfirm(false)}>Keep working</button><button type="button" className="sp-btn sp-btn-dark" onClick={() => { setConfirm(false); doSubmit(false); }}>Submit now</button></>}>
          <p>{answeredCount} of {questions.length} answers are saved. {questions.length - answeredCount > 0 ? `${questions.length - answeredCount} question${questions.length - answeredCount === 1 ? ' is' : 's are'} unanswered or unsaved.` : ''} You cannot change answers after submitting.</p>
        </Modal>
      )}
      {report && <ReportQuestionDialog assessmentType={assessmentType} assessmentId={assessmentId} questionId={q.questionId} attemptId={attemptId} onClose={() => setReport(false)} />}
    </>
  );
}

export function AnswerInput({ question, value, onChange }) {
  const id = `ans-${question.questionId}`;
  const type = (question.type || '').toUpperCase();
  if (type === 'MULTIPLE_CHOICE' || type === 'TRUE_FALSE') {
    const options = type === 'TRUE_FALSE' && question.options.length === 0 ? ['True', 'False'] : question.options;
    return (
      <fieldset style={{ border: 0, padding: 0, margin: 0, display: 'grid', gap: 8 }}>
        <legend className="sr-only">Choose one answer</legend>
        {options.map((o) => {
          const val = type === 'TRUE_FALSE' ? String(o).toLowerCase() : o;
          return <label key={o} className="sp-option"><input type="radio" name={id} checked={String(value).toLowerCase() === String(val).toLowerCase()} onChange={() => onChange(val)} /><span>{o}</span></label>;
        })}
      </fieldset>
    );
  }
  if (type === 'MULTIPLE_SELECT') {
    const picked = new Set(String(value || '').split(',').map((x) => x.trim()).filter(Boolean));
    return (
      <fieldset style={{ border: 0, padding: 0, margin: 0, display: 'grid', gap: 8 }}>
        <legend className="sp-hint">Select all that apply</legend>
        {question.options.map((o) => (
          <label key={o} className="sp-option"><input type="checkbox" checked={picked.has(o)} onChange={(e) => { const next = new Set(picked); if (e.target.checked) next.add(o); else next.delete(o); onChange(question.options.filter((x) => next.has(x)).join(',')); }} /><span>{o}</span></label>
        ))}
      </fieldset>
    );
  }
  if (type === 'NUMERICAL') {
    return <div className="sp-field"><label htmlFor={id}>Your answer</label><input id={id} className="sp-input" inputMode="decimal" style={{ maxWidth: 240 }} value={value} onChange={(e) => onChange(e.target.value.replace(/[^0-9.\-eE]/g, ''))} /></div>;
  }
  if (type === 'SHORT_ANSWER') {
    return <div className="sp-field"><label htmlFor={id}>Your answer</label><input id={id} className="sp-input" maxLength={500} value={value} onChange={(e) => onChange(e.target.value)} /></div>;
  }
  return <div className="sp-field"><label htmlFor={id}>Your answer</label><textarea id={id} className="sp-textarea" style={{ minHeight: 160 }} maxLength={20000} value={value} onChange={(e) => onChange(e.target.value)} /></div>;
}

// Records focus loss, fullscreen exits and screen-share events (FR-S53–S60).
function useMonitoring({ enabled, attemptId, screenShareAllowed }) {
  const [warning, setWarning] = useState('');
  const [shareActive, setShareActive] = useState(false);
  const hiddenAt = useRef(null);
  const fullscreenSupported = typeof document !== 'undefined' && !!(document.fullscreenEnabled || document.webkitFullscreenEnabled);

  const send = useCallback((eventType, extra = {}) => {
    if (!enabled || !attemptId) return;
    const ts = new Date(); const local = new Date(ts.getTime() - ts.getTimezoneOffset() * 60000).toISOString().slice(0, 19);
    portalAPI.examEvent(attemptId, { eventType, clientTimestamp: local, ...extra })
      .then((r) => { if (r?.warningMessage) setWarning(r.warningMessage); else if (r?.ruleTriggered) setWarning(`Monitoring rule triggered: ${r.ruleTriggered.replace(/_/g, ' ').toLowerCase()}.`); })
      .catch(() => {});
  }, [enabled, attemptId]);

  useEffect(() => {
    if (!enabled) return undefined;
    const onVis = () => {
      if (document.hidden) hiddenAt.current = Date.now();
      else if (hiddenAt.current) {
        const secs = Math.round((Date.now() - hiddenAt.current) / 1000); hiddenAt.current = null;
        send('TAB_SWITCH', { durationSeconds: secs, details: 'Exam tab hidden' });
        setWarning(`You left the exam tab for ${secs} s. This was recorded for your instructor.`);
      }
    };
    const onFs = () => { if (!document.fullscreenElement) send('FULLSCREEN_EXIT', { details: 'Left fullscreen' }); };
    document.addEventListener('visibilitychange', onVis);
    document.addEventListener('fullscreenchange', onFs);
    return () => { document.removeEventListener('visibilitychange', onVis); document.removeEventListener('fullscreenchange', onFs); };
  }, [enabled, send]);

  const requestFullscreen = () => {
    const el = document.documentElement;
    (el.requestFullscreen || el.webkitRequestFullscreen)?.call(el)?.catch?.(() => setWarning('Fullscreen was blocked by the browser. You can continue without it.'));
  };
  const startShare = async () => {
    if (!screenShareAllowed || !navigator.mediaDevices?.getDisplayMedia) { setWarning('Screen sharing is not supported in this browser.'); return; }
    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({ video: true });
      setShareActive(true); send('SCREEN_SHARE_START');
      stream.getVideoTracks()[0]?.addEventListener('ended', () => { setShareActive(false); send('SCREEN_SHARE_TERMINATED', { details: 'Sharing ended before submission' }); });
    } catch { setWarning('Screen sharing did not start. If this exam needs it, try again.'); }
  };
  return { warning, fullscreenSupported, requestFullscreen, shareActive, startShare };
}

function AttemptDone({ kind, courseId, result, quizId }) {
  const marks = kind === 'quiz' ? fmtMarks(result?.obtainedMarks, result?.totalMarks) : result?.result?.status === 'PUBLISHED' || result?.result?.publishedAt ? fmtMarks(result.result.obtainedMarks, result.result.totalMarks) : null;
  const showMarks = kind === 'quiz' ? result?.obtainedMarks != null && result?.evaluationSummary?.resultsPublished !== false : !!marks;
  return (
    <Panel title={result?.auto ? 'Submitted automatically' : 'Submitted'}>
      <div style={{ display: 'grid', gap: 12 }}>
        <p>{result?.auto ? 'Time ran out, so your saved answers were submitted for you.' : 'Your answers are in.'} {showMarks ? `Score: ${marks}.` : 'Marks appear in Results once your instructor releases them.'}</p>
        <div className="sp-row">
          <button type="button" className="sp-btn sp-btn-primary" onClick={() => go(`results${courseId ? `?course=${courseId}` : ''}`)}>Go to results</button>
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => go(courseId ? `assessments/${courseId}` : '')}>Back to assessments</button>
          {kind === 'quiz' && quizId && <span className="sp-muted sp-small">Attempt #{result?.attemptNumber ?? ''}</span>}
        </div>
      </div>
    </Panel>
  );
}
