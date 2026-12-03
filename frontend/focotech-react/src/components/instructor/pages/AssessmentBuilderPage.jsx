import React, { useMemo, useState } from 'react';
import { CalendarClock, Eye, ListPlus, Plus, Save, Shield, Trash2 } from 'lucide-react';
import { useInstructor, statusLabel } from '../InstructorPortal';
import { insAPI } from '../instructorApi';
import { errorText } from '../../student/studentApi';
import { Confirm, CoursePicker, fromInput, localZone, num, setQueryCourse, toInput } from '../common';
import { AsyncBlock, Empty, ErrorNote, Loading, Modal, PageHead, Panel, Tabs, asList, fmtDateTime, fmtMarks, timeZoneLabel, useAsync, useToast } from '../../student/ui';

// Page 14 — Assessment builder (FR-I19–I27, DR-ED03, DR-ED06, DR-ED08).
const TYPES = [['MULTIPLE_CHOICE', 'Multiple choice'], ['MULTIPLE_SELECT', 'Multiple select'], ['TRUE_FALSE', 'True / false'], ['NUMERICAL', 'Numerical'], ['SHORT_ANSWER', 'Short answer'], ['DESCRIPTIVE', 'Descriptive']];
const typeLabel = (t) => (TYPES.find(([k]) => k === t) || [t, t])[1];
const sum = (list, key) => list.reduce((s, x) => s + Number(x[key] ?? 0), 0);

export default function AssessmentBuilderPage({ courseId, tab }) {
  const { courseList } = useInstructor();
  const [cid, setCid] = useState(courseId || courseList[0]?.id || null);
  const current = ['quizzes', 'bank', 'exams'].includes(tab) ? tab : 'quizzes';
  const active = cid || courseList[0]?.id || null;
  const change = (id) => { setCid(id); setQueryCourse('assessments', current, id); };
  const switchTab = (t) => setQueryCourse('assessments', t, active);
  return (
    <>
      <PageHead eyebrow="Assessment builder" title="Quizzes, question bank and exams" description={`Marks, attempts and time limits are enforced by the server. Times use your time zone (${timeZoneLabel}).`}
        actions={<CoursePicker value={active} onChange={change} />} />
      <Tabs label="Builder sections" value={current} onChange={switchTab} tabs={[{ id: 'quizzes', label: 'Quizzes' }, { id: 'bank', label: 'Question bank' }, { id: 'exams', label: 'Exams' }]} />
      {!active ? <Panel><Empty title="Create a course first">Assessments belong to a course.</Empty></Panel> : (
        <>
          {current === 'quizzes' && <Quizzes courseId={active} />}
          {current === 'bank' && <Bank courseId={active} />}
          {current === 'exams' && <Exams courseId={active} />}
        </>
      )}
    </>
  );
}

// ---------------------------------------------------------------------------
function Quizzes({ courseId }) {
  const toast = useToast();
  const quizzes = useAsync(() => insAPI.quizzes(courseId), [courseId]);
  const [creating, setCreating] = useState(false); const [openId, setOpenId] = useState(null); const [createdQuiz, setCreatedQuiz] = useState(null); const [confirm, setConfirm] = useState(null);
  const list = asList(quizzes.data).filter((q) => !q.isExam);
  const openQuiz = openId ? (list.find((q) => q.id === openId) || (createdQuiz?.id === openId ? createdQuiz : null)) : null;
  return (
    <div className="sp-stack">
      <Panel title="Quizzes" description="Draft quizzes are hidden from students until you publish them."
        actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setCreating(true)}><Plus size={14} aria-hidden="true" />New quiz</button>}>
        <AsyncBlock state={quizzes} empty={() => list.length === 0} emptyTitle="No quizzes yet" rows={3}>
          {() => (
            <ul className="sp-list">
              {list.map((q) => (
                <li key={q.id} className="sp-list-item">
                  <div className="sp-grow"><strong>{q.title}</strong><span className="sp-muted sp-small">{q.questionCount ?? 0} questions · {fmtMarks(q.totalMarks)} marks · {q.timeLimitMinutes ? `${q.timeLimitMinutes} min` : 'untimed'} · {q.maxAttempts ?? '∞'} attempts{q.moduleTitle ? ` · ${q.moduleTitle}` : ''}</span></div>
                  <span className={`sp-pill ${q.status === 'PUBLISHED' ? 'sp-pill-green' : ''}`}>{statusLabel(q.status)}</span>
                  <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setOpenId(openId === q.id ? null : q.id)} aria-expanded={openId === q.id}>{openId === q.id ? 'Close' : 'Edit'}</button>
                  <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Delete ${q.title}`} onClick={() => setConfirm(q)}><Trash2 size={14} /></button>
                </li>
              ))}
            </ul>
          )}
        </AsyncBlock>
      </Panel>
      {openQuiz && <QuizEditor key={openQuiz.id} courseId={courseId} quiz={openQuiz} onChanged={quizzes.reload} />}
      {creating && <QuizDialog courseId={courseId} onClose={(q) => { setCreating(false); if (q) { setCreatedQuiz(q); quizzes.reload(); setOpenId(q.id); toast('Quiz created as a draft. Add questions next.'); } }} />}
      {confirm && <Confirm title={`Delete “${confirm.title}”?`} confirmLabel="Delete quiz" onClose={() => setConfirm(null)} onConfirm={async () => { try { await insAPI.deleteQuiz(confirm.id); if (openId === confirm.id) setOpenId(null); quizzes.reload(); toast('Quiz deleted.'); } catch (e) { toast(errorText(e, 'Quizzes with attempts cannot be deleted.'), 'error'); } }}>Questions stay in your bank. Quizzes that already have attempts cannot be deleted.</Confirm>}
    </div>
  );
}

const SETTINGS_DEFAULT = { title: '', instructions: '', timeLimitMinutes: '20', totalMarks: '10', passingMarks: '5', maxAttempts: '2', availableFrom: '', availableUntil: '', negativeMarking: false, partialMarking: true, numericTolerance: '', showCorrectAnswers: true, showFeedback: true, answerReleaseTiming: 'IMMEDIATELY' };
function settingsBody(f) {
  return { timeLimitMinutes: num(f.timeLimitMinutes), totalMarks: num(f.totalMarks), passingMarks: num(f.passingMarks), maxAttempts: num(f.maxAttempts), availableFrom: fromInput(f.availableFrom), availableUntil: fromInput(f.availableUntil), negativeMarking: f.negativeMarking, partialMarking: f.partialMarking, numericTolerance: num(f.numericTolerance), showCorrectAnswers: f.showCorrectAnswers, showFeedback: f.showFeedback, answerReleaseTiming: f.answerReleaseTiming };
}
function validSettings(f) {
  if (num(f.passingMarks) > num(f.totalMarks)) return 'The pass mark cannot be higher than the total marks.';
  if (f.availableFrom && f.availableUntil && new Date(f.availableUntil) <= new Date(f.availableFrom)) return 'The closing time must be after the opening time.';
  if (num(f.maxAttempts) !== null && num(f.maxAttempts) < 1) return 'Allow at least one attempt.';
  return '';
}

function SettingsFields({ f, setF, withTitle }) {
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  return (
    <div style={{ display: 'grid', gap: 12 }}>
      {withTitle && <div className="sp-field"><label htmlFor="qz-title">Title</label><input id="qz-title" className="sp-input" value={f.title} onChange={set('title')} /></div>}
      {withTitle && <div className="sp-field"><label htmlFor="qz-ins">Instructions</label><textarea id="qz-ins" className="sp-textarea" style={{ minHeight: 70 }} value={f.instructions} onChange={set('instructions')} /></div>}
      <div className="sp-grid sp-grid-3" style={{ gap: 10 }}>
        <div className="sp-field"><label htmlFor="qz-time">Time limit (min)</label><input id="qz-time" className="sp-input sp-num" type="number" min="0" value={f.timeLimitMinutes ?? ''} onChange={set('timeLimitMinutes')} placeholder="Untimed" /></div>
        <div className="sp-field"><label htmlFor="qz-total">Total marks</label><input id="qz-total" className="sp-input sp-num" type="number" min="0" value={f.totalMarks ?? ''} onChange={set('totalMarks')} /></div>
        <div className="sp-field"><label htmlFor="qz-pass">Pass mark</label><input id="qz-pass" className="sp-input sp-num" type="number" min="0" value={f.passingMarks ?? ''} onChange={set('passingMarks')} /></div>
        <div className="sp-field"><label htmlFor="qz-att">Attempts allowed</label><input id="qz-att" className="sp-input sp-num" type="number" min="1" value={f.maxAttempts ?? ''} onChange={set('maxAttempts')} /></div>
        <div className="sp-field"><label htmlFor="qz-from">Opens</label><input id="qz-from" type="datetime-local" className="sp-input" value={f.availableFrom} onChange={set('availableFrom')} /></div>
        <div className="sp-field"><label htmlFor="qz-until">Closes</label><input id="qz-until" type="datetime-local" className="sp-input" value={f.availableUntil} onChange={set('availableUntil')} /></div>
      </div>
      <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
        <legend className="sp-label" style={{ marginBottom: 4 }}>Marking</legend>
        <label className="sp-check sp-small"><input type="checkbox" checked={!!f.negativeMarking} onChange={set('negativeMarking')} />Negative marking for wrong objective answers</label>
        <label className="sp-check sp-small"><input type="checkbox" checked={!!f.partialMarking} onChange={set('partialMarking')} />Partial marks for multiple-select questions</label>
        <div className="sp-field" style={{ maxWidth: 220 }}><label htmlFor="qz-tol">Numerical tolerance (±)</label><input id="qz-tol" className="sp-input sp-num" type="number" min="0" step="any" value={f.numericTolerance ?? ''} onChange={set('numericTolerance')} placeholder="Exact match" /></div>
      </fieldset>
      <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
        <legend className="sp-label" style={{ marginBottom: 4 }}>After submission, students see</legend>
        <label className="sp-check sp-small"><input type="checkbox" checked={!!f.showFeedback} onChange={set('showFeedback')} />Their answers and feedback</label>
        <label className="sp-check sp-small"><input type="checkbox" checked={!!f.showCorrectAnswers} onChange={set('showCorrectAnswers')} />The correct answers</label>
        <div className="sp-field" style={{ maxWidth: 260 }}><label htmlFor="qz-rel">Release results</label><select id="qz-rel" className="sp-select" value={f.answerReleaseTiming || 'IMMEDIATELY'} onChange={set('answerReleaseTiming')}><option value="IMMEDIATELY">Immediately after submission</option><option value="AFTER_DEADLINE">After the quiz closes</option><option value="NEVER">Only when I publish them</option></select></div>
      </fieldset>
    </div>
  );
}

function QuizDialog({ courseId, onClose }) {
  const [f, setF] = useState(SETTINGS_DEFAULT); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async () => {
    if (!f.title.trim()) { setError('Give the quiz a title.'); return; }
    const v = validSettings(f); if (v) { setError(v); return; }
    setBusy(true); setError('');
    try { onClose(await insAPI.createQuiz(courseId, { courseId, title: f.title.trim(), instructions: f.instructions.trim() || null, status: 'DRAFT', isExam: false, ...settingsBody(f) })); }
    catch (e) { setError(errorText(e, 'The quiz could not be created.')); } finally { setBusy(false); }
  };
  return (
    <Modal title="New quiz" onClose={() => onClose(null)} labelledBy="new-quiz"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(null)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Creating…' : 'Create draft'}</button></>}>
      <SettingsFields f={f} setF={setF} withTitle />
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function QuizEditor({ courseId, quiz, onChanged }) {
  const toast = useToast();
  const questions = useAsync(() => insAPI.quizQuestions(quiz.id), [quiz.id]);
  const [f, setF] = useState({ ...SETTINGS_DEFAULT, ...Object.fromEntries(Object.entries(quiz).filter(([, v]) => v !== null && v !== undefined)), availableFrom: toInput(quiz.availableFrom), availableUntil: toInput(quiz.availableUntil) });
  const [busy, setBusy] = useState(false); const [adding, setAdding] = useState(false);
  const list = asList(questions.data).slice().sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0));
  const marksSum = sum(list, 'effectiveMarks') || sum(list, 'marks');
  const consistent = list.length === 0 || Math.abs(marksSum - Number(f.totalMarks || 0)) < 0.001;
  const saveSettings = async () => {
    const v = validSettings(f); if (v) { toast(v, 'error'); return; }
    setBusy(true);
    try { await insAPI.saveQuizSettings(quiz.id, settingsBody(f)); toast('Quiz settings saved.'); onChanged(); }
    catch (e) { toast(errorText(e, 'Settings could not be saved.'), 'error'); } finally { setBusy(false); }
  };
  const publish = async (status) => {
    if (status === 'PUBLISHED' && (!list.length || !consistent)) { toast(!list.length ? 'Add at least one question before publishing.' : 'Question marks must add up to the total marks before publishing.', 'error'); return; }
    try { await insAPI.updateQuiz(quiz.id, { courseId, title: quiz.title, status }); toast(status === 'PUBLISHED' ? 'Quiz published to students.' : 'Quiz moved back to draft.'); onChanged(); }
    catch (e) { toast(errorText(e), 'error'); }
  };
  const remove = async (qq) => { try { await insAPI.removeQuizQuestion(quiz.id, qq.id); questions.reload(); onChanged(); } catch (e) { toast(errorText(e), 'error'); } };
  return (
    <div className="sp-grid sp-grid-main">
      <Panel title={`Questions · ${quiz.title}`} description={`${list.length} questions · ${fmtMarks(marksSum)} of ${fmtMarks(f.totalMarks)} marks`}
        actions={<><button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setAdding(true)}><ListPlus size={14} aria-hidden="true" />Add question</button>
          {quiz.status === 'PUBLISHED' ? <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => publish('DRAFT')}>Unpublish</button> : <button type="button" className="sp-btn sp-btn-green sp-btn-sm" onClick={() => publish('PUBLISHED')}><Eye size={14} aria-hidden="true" />Publish</button>}</>}>
        {!consistent && <p className="sp-warning sp-small" style={{ marginBottom: 10 }}>Question marks add up to {fmtMarks(marksSum)}, but the quiz total is {fmtMarks(f.totalMarks)}. Adjust one before publishing.</p>}
        <AsyncBlock state={questions} emptyTitle="No questions yet" empty="Add questions from your bank or write new ones." rows={3}>
          {() => (
            <ol style={{ margin: 0, paddingLeft: 18, display: 'grid', gap: 8 }}>
              {list.map((q) => (
                <li key={q.id}>
                  <div className="sp-thread" style={{ gap: 4 }}>
                    <div className="sp-between" style={{ alignItems: 'flex-start' }}><strong style={{ minWidth: 0 }}>{q.questionText}</strong><button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30, flex: 'none' }} aria-label="Remove question from quiz" onClick={() => remove(q)}><Trash2 size={14} /></button></div>
                    <span className="sp-muted sp-small">{typeLabel(q.questionType)} · {fmtMarks(q.effectiveMarks ?? q.marks)} marks{Number(q.effectiveNegativeMarks ?? q.negativeMarks) ? ` · −${q.effectiveNegativeMarks ?? q.negativeMarks} if wrong` : ''}{q.topic ? ` · ${q.topic}` : ''}{q.requiresManualGrading ? ' · graded by you' : ''}</span>
                  </div>
                </li>
              ))}
            </ol>
          )}
        </AsyncBlock>
      </Panel>
      <Panel title="Settings">
        <SettingsFields f={f} setF={setF} />
        <div style={{ marginTop: 12 }}><button type="button" className="sp-btn sp-btn-primary" onClick={saveSettings} disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save settings'}</button></div>
      </Panel>
      {adding && <AddToQuizDialog courseId={courseId} quizId={quiz.id} existing={list.map((q) => q.questionId)} onClose={(added) => { setAdding(false); if (added) { questions.reload(); onChanged(); } }} />}
    </div>
  );
}

function AddToQuizDialog({ courseId, quizId, existing, onClose }) {
  const toast = useToast();
  const bank = useAsync(() => insAPI.questionBank({ courseId, isLatest: true }), [courseId]);
  const [mode, setMode] = useState('bank'); const [picked, setPicked] = useState([]); const [busy, setBusy] = useState(false);
  const available = asList(bank.data).filter((q) => !existing.includes(q.id));
  const addPicked = async () => {
    setBusy(true);
    try { for (const id of picked) { const q = available.find((x) => x.id === id); await insAPI.addQuizQuestion(quizId, { questionId: id, marks: q?.defaultMarks ?? null, reuseMode: 'LINK' }); } toast(`${picked.length} question${picked.length === 1 ? '' : 's'} added.`); onClose(true); }
    catch (e) { toast(errorText(e, 'Questions could not be added.'), 'error'); } finally { setBusy(false); }
  };
  return (
    <Modal title="Add questions" onClose={() => onClose(false)} labelledBy="add-q">
      <Tabs label="Question source" value={mode} onChange={setMode} tabs={[{ id: 'bank', label: 'From bank' }, { id: 'new', label: 'Write new' }]} />
      {mode === 'bank' ? (
        <>
          {bank.loading ? <Loading rows={3} /> : bank.error ? <ErrorNote error={bank.error} onRetry={bank.reload} /> : available.length === 0 ? <Empty title="No unused bank questions">Write a new question instead.</Empty> : (
            <div style={{ display: 'grid', gap: 6, maxHeight: 320, overflowY: 'auto' }}>
              {available.map((q) => (
                <label key={q.id} className="sp-option"><input type="checkbox" checked={picked.includes(q.id)} onChange={(e) => setPicked(e.target.checked ? [...picked, q.id] : picked.filter((x) => x !== q.id))} />
                  <span style={{ display: 'grid' }}><strong>{q.questionText}</strong><span className="sp-muted sp-small">{typeLabel(q.questionType)} · {fmtMarks(q.defaultMarks)} marks{q.topic ? ` · ${q.topic}` : ''}{q.difficulty ? ` · ${q.difficulty.toLowerCase()}` : ''}</span></span></label>
              ))}
            </div>
          )}
          <div className="sp-row" style={{ justifyContent: 'flex-end' }}><button type="button" className="sp-btn sp-btn-primary" disabled={!picked.length || busy} onClick={addPicked}>{busy ? 'Adding…' : `Add ${picked.length || ''} selected`}</button></div>
        </>
      ) : (
        <QuestionForm courseId={courseId} onSaved={async (q) => { try { await insAPI.addQuizQuestion(quizId, { questionId: q.id, marks: q.defaultMarks, reuseMode: 'LINK' }); toast('Question written and added.'); onClose(true); } catch (e) { toast(errorText(e), 'error'); } }} />
      )}
    </Modal>
  );
}

// ---------------------------------------------------------------------------
// Question bank (FR-I21, I22, I24).
function Bank({ courseId }) {
  const toast = useToast();
  const [filters, setFilters] = useState({ type: '', search: '', topic: '' });
  const bank = useAsync(() => insAPI.questionBank({ courseId, isLatest: true, type: filters.type || undefined }), [courseId, filters.type]);
  const [edit, setEdit] = useState(null); const [confirm, setConfirm] = useState(null);
  const list = useMemo(() => {
    const n = filters.search.trim().toLowerCase(); const t = filters.topic.trim().toLowerCase();
    return asList(bank.data).filter((q) => (!n || q.questionText?.toLowerCase().includes(n)) && (!t || (q.topic || '').toLowerCase().includes(t)));
  }, [bank.data, filters]);
  return (
    <Panel title="Question bank" description="Reusable, versioned questions for quizzes and exams. Editing creates a new version; old attempts keep the version they used."
      actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setEdit({})}><Plus size={14} aria-hidden="true" />New question</button>}>
      <div className="sp-row" style={{ marginBottom: 12 }}>
        <label className="sr-only" htmlFor="bank-search">Search questions</label>
        <input id="bank-search" className="sp-input" style={{ flex: 1, minWidth: 180 }} type="search" placeholder="Search question text" value={filters.search} onChange={(e) => setFilters({ ...filters, search: e.target.value })} />
        <label className="sr-only" htmlFor="bank-topic">Topic</label>
        <input id="bank-topic" className="sp-input" style={{ width: 160 }} placeholder="Topic" value={filters.topic} onChange={(e) => setFilters({ ...filters, topic: e.target.value })} />
        <label className="sr-only" htmlFor="bank-type">Type</label>
        <select id="bank-type" className="sp-select" style={{ width: 'auto' }} value={filters.type} onChange={(e) => setFilters({ ...filters, type: e.target.value })}><option value="">All types</option>{TYPES.map(([k, l]) => <option key={k} value={k}>{l}</option>)}</select>
      </div>
      <AsyncBlock state={bank} empty={() => list.length === 0} emptyTitle="No questions match" rows={4}>
        {() => (
          <ul className="sp-list">
            {list.map((q) => (
              <li key={q.id} className="sp-list-item" style={{ alignItems: 'flex-start' }}>
                <div className="sp-grow"><strong style={{ whiteSpace: 'normal' }}>{q.questionText}</strong><span className="sp-muted sp-small">{typeLabel(q.questionType)} · {fmtMarks(q.defaultMarks)} marks{q.topic ? ` · ${q.topic}` : ''}{q.difficulty ? ` · ${q.difficulty.toLowerCase()}` : ''} · v{q.version ?? 1}</span></div>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setEdit(q)}>Edit</button>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label="Delete question" onClick={() => setConfirm(q)}><Trash2 size={14} /></button>
              </li>
            ))}
          </ul>
        )}
      </AsyncBlock>
      {edit && <Modal title={edit.id ? 'Edit question' : 'New question'} onClose={() => setEdit(null)} labelledBy="q-edit"><QuestionForm courseId={courseId} question={edit.id ? edit : null} onSaved={() => { setEdit(null); bank.reload(); toast('Question saved.'); }} /></Modal>}
      {confirm && <Confirm title="Delete this question?" confirmLabel="Delete" onClose={() => setConfirm(null)} onConfirm={async () => { try { await insAPI.deleteQuestion(confirm.id); bank.reload(); toast('Question deleted.'); } catch (e) { toast(errorText(e, 'Questions used in quizzes cannot be deleted.'), 'error'); } }}>Questions already used in a quiz or exam cannot be deleted.</Confirm>}
    </Panel>
  );
}

function QuestionForm({ courseId, question, onSaved }) {
  const q = question || {};
  const [f, setF] = useState({
    questionType: q.questionType || 'MULTIPLE_CHOICE', questionText: q.questionText || '', options: asList(q.options).length ? q.options : ['', '', '', ''],
    correct: asList(q.correctAnswers).length ? q.correctAnswers : q.correctAnswer ? String(q.correctAnswer).split(',') : [],
    numeric: q.questionType === 'NUMERICAL' ? q.correctAnswer || '' : '', tolerance: q.numericalTolerance ?? '', marks: q.defaultMarks ?? 2, negative: q.negativeMarks ?? 0,
    rubric: q.gradingRubric || '', topic: q.topic || '', difficulty: q.difficulty || 'MEDIUM', explanation: q.explanation || '',
  });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const t = f.questionType; const choice = ['MULTIPLE_CHOICE', 'MULTIPLE_SELECT'].includes(t); const manual = ['DESCRIPTIVE'].includes(t);
  const setOpt = (i, v) => { const o = [...f.options]; const old = o[i]; o[i] = v; setF({ ...f, options: o, correct: f.correct.map((c) => (c === old ? v : c)) }); };
  const toggleCorrect = (o) => setF({ ...f, correct: t === 'MULTIPLE_SELECT' ? (f.correct.includes(o) ? f.correct.filter((x) => x !== o) : [...f.correct, o]) : [o] });
  const save = async () => {
    const opts = f.options.map((o) => o.trim()).filter(Boolean);
    if (!f.questionText.trim()) return setError('Write the question.');
    if (choice && opts.length < 2) return setError('Add at least two options.');
    if (choice && !f.correct.filter((c) => opts.includes(c)).length) return setError('Mark the correct option.');
    if (t === 'TRUE_FALSE' && !f.correct.length) return setError('Choose True or False as the answer.');
    if (t === 'NUMERICAL' && f.numeric === '') return setError('Enter the correct numerical answer.');
    if (!(Number(f.marks) > 0)) return setError('Marks must be greater than zero.');
    const correctAnswers = choice ? f.correct.filter((c) => opts.includes(c)) : t === 'TRUE_FALSE' ? f.correct : [];
    const body = { courseId, questionType: t, questionText: f.questionText.trim(), options: choice ? opts : t === 'TRUE_FALSE' ? ['True', 'False'] : [], correctAnswers,
      correctAnswer: t === 'NUMERICAL' ? String(f.numeric) : correctAnswers.join(',') || null, numericalTolerance: t === 'NUMERICAL' ? num(f.tolerance) : null,
      defaultMarks: num(f.marks), negativeMarks: num(f.negative), gradingRubric: manual || t === 'SHORT_ANSWER' ? f.rubric.trim() || null : null, requiresManualGrading: manual,
      topic: f.topic.trim() || null, difficulty: f.difficulty, explanation: f.explanation.trim() || null, isBankQuestion: true, origin: 'MANUAL' };
    setBusy(true); setError('');
    try { onSaved(await (question ? insAPI.updateQuestion(question.id, body) : insAPI.createQuestion(courseId, body))); }
    catch (e) { setError(errorText(e, 'The question could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <div style={{ display: 'grid', gap: 12 }}>
      <div className="sp-field"><label htmlFor="qf-type">Type</label><select id="qf-type" className="sp-select" value={t} onChange={(e) => setF({ ...f, questionType: e.target.value, correct: [] })}>{TYPES.map(([k, l]) => <option key={k} value={k}>{l}</option>)}</select></div>
      <div className="sp-field"><label htmlFor="qf-text">Question</label><textarea id="qf-text" className="sp-textarea" value={f.questionText} onChange={(e) => setF({ ...f, questionText: e.target.value })} /></div>
      {choice && (
        <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
          <legend className="sp-label" style={{ marginBottom: 4 }}>Options · tick the correct {t === 'MULTIPLE_SELECT' ? 'ones' : 'one'}</legend>
          {f.options.map((o, i) => (
            <div key={i} className="sp-row" style={{ flexWrap: 'nowrap' }}>
              <input type={t === 'MULTIPLE_SELECT' ? 'checkbox' : 'radio'} name="qf-correct" aria-label={`Option ${i + 1} is correct`} checked={!!o && f.correct.includes(o)} onChange={() => o && toggleCorrect(o)} style={{ width: 18, height: 18, accentColor: 'var(--sp-green)' }} />
              <input className="sp-input" aria-label={`Option ${i + 1}`} value={o} onChange={(e) => setOpt(i, e.target.value)} />
              <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 32, height: 32, flex: 'none' }} aria-label={`Remove option ${i + 1}`} disabled={f.options.length <= 2} onClick={() => setF({ ...f, options: f.options.filter((_, j) => j !== i), correct: f.correct.filter((c) => c !== o) })}><Trash2 size={14} /></button>
            </div>
          ))}
          <div><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setF({ ...f, options: [...f.options, ''] })}><Plus size={13} aria-hidden="true" />Add option</button></div>
        </fieldset>
      )}
      {t === 'TRUE_FALSE' && <div className="sp-row">{['True', 'False'].map((v) => <label key={v} className="sp-check"><input type="radio" name="qf-tf" checked={f.correct[0] === v} onChange={() => setF({ ...f, correct: [v] })} />{v}</label>)}</div>}
      {t === 'NUMERICAL' && <div className="sp-grid sp-grid-2" style={{ gap: 10 }}><div className="sp-field"><label htmlFor="qf-num">Correct answer</label><input id="qf-num" className="sp-input sp-num" inputMode="decimal" value={f.numeric} onChange={(e) => setF({ ...f, numeric: e.target.value })} /></div><div className="sp-field"><label htmlFor="qf-tol">Tolerance (±)</label><input id="qf-tol" className="sp-input sp-num" type="number" min="0" step="any" value={f.tolerance} onChange={(e) => setF({ ...f, tolerance: e.target.value })} /></div></div>}
      {(manual || t === 'SHORT_ANSWER') && <div className="sp-field"><label htmlFor="qf-rub">Marking rubric</label><textarea id="qf-rub" className="sp-textarea" style={{ minHeight: 70 }} value={f.rubric} onChange={(e) => setF({ ...f, rubric: e.target.value })} placeholder="What a full-marks answer includes" /></div>}
      <div className="sp-grid sp-grid-3" style={{ gap: 10 }}>
        <div className="sp-field"><label htmlFor="qf-m">Marks</label><input id="qf-m" className="sp-input sp-num" type="number" min="0" step="0.5" value={f.marks} onChange={(e) => setF({ ...f, marks: e.target.value })} /></div>
        <div className="sp-field"><label htmlFor="qf-neg">Negative marks</label><input id="qf-neg" className="sp-input sp-num" type="number" min="0" step="0.25" value={f.negative} onChange={(e) => setF({ ...f, negative: e.target.value })} disabled={manual} /></div>
        <div className="sp-field"><label htmlFor="qf-d">Difficulty</label><select id="qf-d" className="sp-select" value={f.difficulty} onChange={(e) => setF({ ...f, difficulty: e.target.value })}>{['EASY', 'MEDIUM', 'HARD'].map((d) => <option key={d} value={d}>{d.toLowerCase()}</option>)}</select></div>
      </div>
      <div className="sp-field"><label htmlFor="qf-topic">Topic</label><input id="qf-topic" className="sp-input" value={f.topic} onChange={(e) => setF({ ...f, topic: e.target.value })} placeholder="Used for topic analytics" /></div>
      <div className="sp-field"><label htmlFor="qf-exp">Explanation shown after review (optional)</label><textarea id="qf-exp" className="sp-textarea" style={{ minHeight: 60 }} value={f.explanation} onChange={(e) => setF({ ...f, explanation: e.target.value })} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
      <div className="sp-row" style={{ justifyContent: 'flex-end' }}><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save question'}</button></div>
    </div>
  );
}

// ---------------------------------------------------------------------------
// Exams (FR-I25–I27): schedule, eligibility, randomised sets, monitoring rules.
function Exams({ courseId }) {
  const toast = useToast();
  const exams = useAsync(() => insAPI.exams(courseId), [courseId]);
  const [edit, setEdit] = useState(null); const [monitor, setMonitor] = useState(null); const [link, setLink] = useState(null);
  return (
    <Panel title="Exams" description={`Scheduled exams open and close automatically. Times in ${localZone}.`}
      actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setEdit({})}><Plus size={14} aria-hidden="true" />New exam</button>}>
      <AsyncBlock state={exams} emptyTitle="No exams yet" rows={3}>
        {(list) => (
          <ul className="sp-list">
            {list.map((e) => (
              <li key={e.id} className="sp-list-item">
                <span className="sp-chip-icon" aria-hidden="true"><CalendarClock size={16} /></span>
                <div className="sp-grow"><strong>{e.title}</strong><span className="sp-muted sp-small">{fmtDateTime(e.startWindow, true)} – {fmtDateTime(e.endWindow)} · {e.durationMinutes} min · {fmtMarks(e.maxMarks)} marks · {e.questionCount ?? 0} questions{e.isRandomized ? ` · ${e.totalSets || 1} sets` : ''}</span></div>
                <span className="sp-pill">{statusLabel(e.status)}</span>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setLink(e)}>Questions</button>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setMonitor(e)}><Shield size={13} aria-hidden="true" />Monitoring</button>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setEdit(e)}>Edit</button>
              </li>
            ))}
          </ul>
        )}
      </AsyncBlock>
      {edit && <ExamDialog courseId={courseId} exam={edit} onClose={(saved) => { setEdit(null); if (saved) { exams.reload(); toast('Exam saved.'); } }} />}
      {monitor && <MonitoringDialog exam={monitor} onClose={() => setMonitor(null)} />}
      {link && <LinkQuestionsDialog courseId={courseId} exam={link} onClose={(saved) => { setLink(null); if (saved) { exams.reload(); toast('Exam questions updated.'); } }} />}
    </Panel>
  );
}

function ExamDialog({ courseId, exam, onClose }) {
  const [f, setF] = useState({ title: exam.title || '', instructions: exam.instructions || '', startWindow: toInput(exam.startWindow), endWindow: toInput(exam.endWindow), durationMinutes: exam.durationMinutes ?? 60, maxMarks: exam.maxMarks ?? 50, passingMarks: exam.passingMarks ?? 20, maxAttempts: exam.maxAttempts ?? 1, minProgressPercentage: exam.minProgressPercentage ?? 0, requireEnrollment: exam.requireEnrollment ?? true, requirePrerequisites: !!exam.requirePrerequisites, isRandomized: exam.isRandomized ?? true, totalSets: exam.totalSets ?? 2, questionCorrectionPolicy: exam.questionCorrectionPolicy || 'AWARD_FULL_MARKS' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  const save = async () => {
    if (!f.title.trim() || !f.startWindow || !f.endWindow) return setError('Add a title, an opening time and a closing time.');
    if (new Date(f.endWindow) <= new Date(f.startWindow)) return setError('The exam must close after it opens.');
    const windowMin = (new Date(f.endWindow) - new Date(f.startWindow)) / 60000;
    if (Number(f.durationMinutes) > windowMin) return setError('The duration is longer than the exam window.');
    if (Number(f.passingMarks) > Number(f.maxMarks)) return setError('The pass mark cannot exceed the maximum marks.');
    setBusy(true); setError('');
    const body = { courseId, title: f.title.trim(), instructions: f.instructions.trim() || null, startWindow: fromInput(f.startWindow), endWindow: fromInput(f.endWindow), timeZone: localZone, durationMinutes: num(f.durationMinutes), maxMarks: num(f.maxMarks), passingMarks: num(f.passingMarks), maxAttempts: num(f.maxAttempts), minProgressPercentage: num(f.minProgressPercentage), requireEnrollment: f.requireEnrollment, requirePrerequisites: f.requirePrerequisites, isRandomized: f.isRandomized, totalSets: f.isRandomized ? num(f.totalSets) : 1, questionCorrectionPolicy: f.questionCorrectionPolicy, status: exam.status || 'SCHEDULED' };
    try { await (exam.id ? insAPI.updateExam(exam.id, body) : insAPI.createExam(body)); onClose(true); }
    catch (e) { setError(errorText(e, 'The exam could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={exam.id ? 'Edit exam' : 'New exam'} onClose={() => onClose(false)} labelledBy="exam-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Saving…' : 'Save exam'}</button></>}>
      <div className="sp-field"><label htmlFor="ex-t">Title</label><input id="ex-t" className="sp-input" value={f.title} onChange={set('title')} /></div>
      <div className="sp-field"><label htmlFor="ex-i">Instructions</label><textarea id="ex-i" className="sp-textarea" style={{ minHeight: 70 }} value={f.instructions} onChange={set('instructions')} /></div>
      <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
        <div className="sp-field"><label htmlFor="ex-s">Opens</label><input id="ex-s" type="datetime-local" className="sp-input" value={f.startWindow} onChange={set('startWindow')} /></div>
        <div className="sp-field"><label htmlFor="ex-e">Closes</label><input id="ex-e" type="datetime-local" className="sp-input" value={f.endWindow} onChange={set('endWindow')} /></div>
        <div className="sp-field"><label htmlFor="ex-d">Duration (min)</label><input id="ex-d" className="sp-input sp-num" type="number" min="1" value={f.durationMinutes} onChange={set('durationMinutes')} /></div>
        <div className="sp-field"><label htmlFor="ex-a">Attempts</label><input id="ex-a" className="sp-input sp-num" type="number" min="1" value={f.maxAttempts} onChange={set('maxAttempts')} /></div>
        <div className="sp-field"><label htmlFor="ex-m">Maximum marks</label><input id="ex-m" className="sp-input sp-num" type="number" min="1" value={f.maxMarks} onChange={set('maxMarks')} /></div>
        <div className="sp-field"><label htmlFor="ex-p">Pass mark</label><input id="ex-p" className="sp-input sp-num" type="number" min="0" value={f.passingMarks} onChange={set('passingMarks')} /></div>
      </div>
      <span className="sp-hint">Time zone: {localZone}. Students see times converted to theirs.</span>
      <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
        <legend className="sp-label" style={{ marginBottom: 4 }}>Eligibility</legend>
        <label className="sp-check sp-small"><input type="checkbox" checked={f.requireEnrollment} onChange={set('requireEnrollment')} />Only enrolled students</label>
        <label className="sp-check sp-small"><input type="checkbox" checked={f.requirePrerequisites} onChange={set('requirePrerequisites')} />Prerequisites must be met</label>
        <div className="sp-field" style={{ maxWidth: 240 }}><label htmlFor="ex-prog">Minimum course progress (%)</label><input id="ex-prog" className="sp-input sp-num" type="number" min="0" max="100" value={f.minProgressPercentage} onChange={set('minProgressPercentage')} /></div>
      </fieldset>
      <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
        <legend className="sp-label" style={{ marginBottom: 4 }}>Fairness</legend>
        <label className="sp-check sp-small"><input type="checkbox" checked={f.isRandomized} onChange={set('isRandomized')} />Randomise question and option order</label>
        {f.isRandomized && <div className="sp-field" style={{ maxWidth: 200 }}><label htmlFor="ex-sets">Number of sets</label><input id="ex-sets" className="sp-input sp-num" type="number" min="1" max="10" value={f.totalSets} onChange={set('totalSets')} /></div>}
        <div className="sp-field" style={{ maxWidth: 360 }}><label htmlFor="ex-pol">If a question is later corrected or invalidated</label><select id="ex-pol" className="sp-select" value={f.questionCorrectionPolicy} onChange={set('questionCorrectionPolicy')}><option value="AWARD_FULL_MARKS">Award full marks to every attempt</option><option value="DROP_AND_RESCALE">Drop the question and rescale</option></select></div>
      </fieldset>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function MonitoringDialog({ exam, onClose }) {
  const toast = useToast();
  const cfg = useAsync(() => insAPI.monitoring(exam.id), [exam.id]);
  const [f, setF] = useState(null); const [busy, setBusy] = useState(false);
  const c = cfg.data;
  if (c && !f) setF({ tabSwitchDetection: c.tabSwitchDetection ?? true, tabSwitchLimit: c.tabSwitchLimit ?? 3, requireFullscreen: !!c.requireFullscreen, fullscreenExitLimit: c.fullscreenExitLimit ?? 2, requireScreenShare: !!c.requireScreenShare, requireStudentConsent: c.requireStudentConsent ?? true, unsupportedBrowserPolicy: c.unsupportedBrowserPolicy || 'WARN', consentText: c.consentText || '' });
  if (cfg.error && !f) setF({ tabSwitchDetection: true, tabSwitchLimit: 3, requireFullscreen: false, fullscreenExitLimit: 2, requireScreenShare: false, requireStudentConsent: true, unsupportedBrowserPolicy: 'WARN', consentText: '' });
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  const save = async () => {
    if (f.requireScreenShare && !f.requireStudentConsent) { toast('Screen sharing needs student consent.', 'error'); return; }
    setBusy(true);
    try { await insAPI.saveMonitoring(exam.id, { ...f, tabSwitchLimit: num(f.tabSwitchLimit), fullscreenExitLimit: num(f.fullscreenExitLimit), requireWebcam: false, requireMicrophone: false }); toast('Monitoring rules saved.'); onClose(); }
    catch (e) { toast(errorText(e, 'Monitoring rules could not be saved.'), 'error'); } finally { setBusy(false); }
  };
  return (
    <Modal title={`Monitoring · ${exam.title}`} onClose={onClose} labelledBy="mon-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={onClose}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy || !f}>{busy ? 'Saving…' : 'Save rules'}</button></>}>
      {!f ? <Loading rows={4} /> : (
        <div style={{ display: 'grid', gap: 10 }}>
          <label className="sp-check sp-small"><input type="checkbox" checked={f.tabSwitchDetection} onChange={set('tabSwitchDetection')} />Record when students leave the exam tab</label>
          {f.tabSwitchDetection && <div className="sp-field" style={{ maxWidth: 220 }}><label htmlFor="mon-tab">Flag after this many tab switches</label><input id="mon-tab" className="sp-input sp-num" type="number" min="1" value={f.tabSwitchLimit} onChange={set('tabSwitchLimit')} /></div>}
          <label className="sp-check sp-small"><input type="checkbox" checked={f.requireFullscreen} onChange={set('requireFullscreen')} />Ask for fullscreen mode</label>
          {f.requireFullscreen && <div className="sp-field" style={{ maxWidth: 220 }}><label htmlFor="mon-fs">Flag after this many fullscreen exits</label><input id="mon-fs" className="sp-input sp-num" type="number" min="1" value={f.fullscreenExitLimit} onChange={set('fullscreenExitLimit')} /></div>}
          <div className="sp-field" style={{ maxWidth: 320 }}><label htmlFor="mon-ub">Browsers without fullscreen</label><select id="mon-ub" className="sp-select" value={f.unsupportedBrowserPolicy} onChange={set('unsupportedBrowserPolicy')}><option value="WARN">Show a warning and continue</option><option value="BLOCK">Block the exam</option></select></div>
          <label className="sp-check sp-small"><input type="checkbox" checked={f.requireScreenShare} onChange={set('requireScreenShare')} />Ask for screen sharing</label>
          <label className="sp-check sp-small"><input type="checkbox" checked={f.requireStudentConsent} onChange={set('requireStudentConsent')} />Ask for explicit consent before monitoring</label>
          <div className="sp-field"><label htmlFor="mon-ct">Consent text shown to students</label><textarea id="mon-ct" className="sp-textarea" style={{ minHeight: 70 }} value={f.consentText} onChange={set('consentText')} placeholder="Explain what is recorded and who can see it." /></div>
          <p className="sp-hint">Flags are evidence for review only. No attempt is penalised until you or an admin review it.</p>
        </div>
      )}
    </Modal>
  );
}

function LinkQuestionsDialog({ courseId, exam, onClose }) {
  const bank = useAsync(() => insAPI.questionBank({ courseId, isLatest: true }), [courseId]);
  const [picked, setPicked] = useState([]); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const list = asList(bank.data);
  const marks = list.filter((q) => picked.includes(q.id)).reduce((s, q) => s + Number(q.defaultMarks || 0), 0);
  const save = async () => { setBusy(true); setError(''); try { await insAPI.linkExamQuestions(exam.id, picked); onClose(true); } catch (e) { setError(errorText(e)); } finally { setBusy(false); } };
  return (
    <Modal title={`Questions · ${exam.title}`} onClose={() => onClose(false)} labelledBy="link-q"
      footer={<><span className="sp-small sp-muted" style={{ marginRight: 'auto' }}>{picked.length} selected · {fmtMarks(marks)} of {fmtMarks(exam.maxMarks)} marks</span><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy || !picked.length}>{busy ? 'Saving…' : 'Link questions'}</button></>}>
      {bank.loading ? <Loading rows={4} /> : bank.error ? <ErrorNote error={bank.error} onRetry={bank.reload} /> : list.length === 0 ? <Empty title="Your question bank is empty" /> : (
        <div style={{ display: 'grid', gap: 6, maxHeight: 360, overflowY: 'auto' }}>
          {list.map((q) => (
            <label key={q.id} className="sp-option"><input type="checkbox" checked={picked.includes(q.id)} onChange={(e) => setPicked(e.target.checked ? [...picked, q.id] : picked.filter((x) => x !== q.id))} />
              <span style={{ display: 'grid' }}><strong>{q.questionText}</strong><span className="sp-muted sp-small">{typeLabel(q.questionType)} · {fmtMarks(q.defaultMarks)} marks{q.topic ? ` · ${q.topic}` : ''}</span></span></label>
          ))}
        </div>
      )}
      {marks > 0 && Math.abs(marks - Number(exam.maxMarks || 0)) > 0.001 && <p className="sp-warning sp-small">Selected marks ({fmtMarks(marks)}) do not match the exam total ({fmtMarks(exam.maxMarks)}).</p>}
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}
