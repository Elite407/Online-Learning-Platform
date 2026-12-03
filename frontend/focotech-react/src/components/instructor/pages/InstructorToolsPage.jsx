import React, { useState } from 'react';
import api from '../../../services/api';
import { useInstructor } from '../InstructorPortal';
import { Panel, PageHead, AsyncBlock, asList, useAsync } from '../../student/ui';
import { errorText } from '../../student/studentApi';

const get = url => api.get(url).then(r => r.data);
function useAction() { const [busy,setBusy] = useState(false); const [message,setMessage] = useState(''); return {busy,message, run: async fn => {setBusy(true);setMessage('');try {await fn();setMessage('Saved successfully.');}catch(e){setMessage(errorText(e));}finally{setBusy(false);}}}; }
function Status({action}) {return <p role="status">{action.busy ? 'Working…' : action.message}</p>;}
const Button = props => <button className="sp-btn sp-btn-primary" {...props} />;
const Field = ({label,...props}) => <label className="sp-field">{label}<input className="sp-input" {...props} /></label>;
export default function InstructorToolsPage() {
 const {courseList} = useInstructor(); const [selected,setSelected] = useState(''); const [declVersion, setDeclVersion] = useState(0); const courseId = Number(selected || courseList[0]?.id) || null;
 return <div className="sp-stack"><PageHead title="Content and payout tools" description="Manage ownership, video uploads, learning challenges and payout statements." /><label className="sp-field">Course<select className="sp-select" value={courseId || ''} onChange={e=>setSelected(e.target.value)}><option value="">Choose a course</option>{courseList.map(c=><option key={c.id} value={c.id}>{c.title}</option>)}</select></label>
 {courseId && <React.Fragment key={courseId}><AiCopilotSection courseId={courseId}/><VideoUpload courseId={courseId} declVersion={declVersion}/><Declarations courseId={courseId} onSaved={()=>setDeclVersion(v=>v+1)}/><Challenges courseId={courseId}/></React.Fragment>}<Statements/></div>;
}

const AI_TYPES = ['MULTIPLE_CHOICE', 'MULTIPLE_SELECT', 'TRUE_FALSE', 'NUMERICAL', 'DESCRIPTIVE'];

function AiCopilotSection({ courseId }) {
  const tree = useAsync(() => get(`/instructor/courses/${courseId}/structure`), [courseId]);
  const quizzes = useAsync(() => get(`/instructor/courses/${courseId}/quizzes`), [courseId]);
  const lessons = asList(tree.data?.modules).flatMap((m) => asList(m.sections).flatMap((s) => asList(s.lessons)));
  const quizList = asList(quizzes.data?.content ?? quizzes.data);

  // FR-I53 & FR-I55: AI Quiz Question Suggestions + Review Gate
  const [lessonId, setLessonId] = useState('');
  const [notesText, setNotesText] = useState('');
  const [count, setCount] = useState(3);
  const [difficulty, setDifficulty] = useState('MEDIUM');
  const [types, setTypes] = useState(['MULTIPLE_CHOICE', 'TRUE_FALSE']);
  const [targetQuizId, setTargetQuizId] = useState('');
  const [drafts, setDrafts] = useState([]);
  const [qNotice, setQNotice] = useState('');
  const [qBusy, setQBusy] = useState(false);

  // FR-I54 & FR-I55: Anonymized AI Performance Trend Summary
  const [summary, setSummary] = useState(null);
  const [sBusy, setSBusy] = useState(false);
  const [sMessage, setSMessage] = useState('');
  const [sUpdatedAt, setSUpdatedAt] = useState('');

  const toggleType = (t) => setTypes((prev) => (prev.includes(t) ? (prev.length > 1 ? prev.filter((x) => x !== t) : prev) : [...prev, t]));

  const generateDrafts = async (e) => {
    e.preventDefault();
    setQBusy(true); setQNotice('');
    try {
      const { data } = await api.post(`/instructor/ai/courses/${courseId}/question-suggestions`, {
        lessonId: lessonId ? Number(lessonId) : null,
        notesText: notesText.trim() || null,
        count: Number(count) || 3,
        questionTypes: types,
        difficulty,
      });
      setDrafts(asList(data?.drafts));
      setQNotice(data?.notice || `Generated ${asList(data?.drafts).length} unsaved AI-generated draft(s) for review.`);
    } catch (err) {
      setQNotice(errorText(err, 'Could not generate AI question suggestions.'));
    } finally { setQBusy(false); }
  };

  const reviewDraft = async (draft, decision, targetType = 'QUESTION_BANK') => {
    setQBusy(true); setQNotice('');
    try {
      const { data } = await api.post(`/instructor/ai/question-drafts/${draft.draftId}/review`, {
        decision,
        targetType,
        quizId: targetType === 'QUIZ' && targetQuizId ? Number(targetQuizId) : null,
        questionText: draft.questionText,
        correctAnswer: draft.correctAnswer,
        explanation: draft.explanation,
      });
      setDrafts((prev) => prev.map((d) => (d.draftId === draft.draftId ? { ...d, reviewStatus: data?.reviewStatus || decision, savedQuestionId: data?.questionId } : d)));
      setQNotice(data?.message || `Draft ${decision.toLowerCase()}.`);
    } catch (err) {
      setQNotice(errorText(err, 'Could not submit draft review decision.'));
    } finally { setQBusy(false); }
  };

  const loadSummary = async (refresh = false) => {
    setSBusy(true); setSMessage('');
    try {
      const { data } = await api.get(`/instructor/ai/courses/${courseId}/performance-summary`, { params: { refresh } });
      setSummary(data);
      const stamp = new Date().toLocaleTimeString();
      setSUpdatedAt(stamp);
      setSMessage(refresh
        ? `Refreshed at ${stamp} from latest anonymized course metrics.${data?.notice ? ` ${data.notice}` : ''}`
        : (data?.notice || `Loaded at ${stamp}.`));
    } catch (err) {
      setSMessage(errorText(err, 'Could not generate AI performance trend summary.'));
    } finally { setSBusy(false); }
  };

  const reviewSummary = async (decision) => {
    if (!summary?.summaryId) return;
    setSBusy(true); setSMessage('');
    try {
      const { data } = await api.post(`/instructor/ai/performance-summaries/${summary.summaryId}/review`, { decision });
      setSummary(data);
      setSMessage(`Summary marked ${data?.reviewStatus || decision}.`);
    } catch (err) {
      setSMessage(errorText(err, 'Could not review summary.'));
    } finally { setSBusy(false); }
  };

  return (
    <div className="sp-grid sp-grid-2">
      <Panel title="AI quiz question suggestions (FR-I53 / FR-I55)" description="Drafts stay unsaved until you review and explicitly accept them into the Question Bank or a Quiz.">
        <form className="sp-stack" style={{ gap: 10 }} onSubmit={generateDrafts}>
          <div className="sp-grid sp-grid-2" style={{ gap: 8 }}>
            <label className="sp-field">Lesson (optional)
              <select className="sp-select" value={lessonId} onChange={(e) => setLessonId(e.target.value)}>
                <option value="">Course-wide / custom notes</option>
                {lessons.map((l) => <option key={l.id} value={l.id}>{l.title}</option>)}
              </select>
            </label>
            <label className="sp-field">Difficulty
              <select className="sp-select" value={difficulty} onChange={(e) => setDifficulty(e.target.value)}>
                <option value="EASY">Easy</option><option value="MEDIUM">Medium</option><option value="HARD">Hard</option>
              </select>
            </label>
          </div>
          <div className="sp-grid sp-grid-2" style={{ gap: 8 }}>
            <Field label="Question count (1–10)" type="number" min="1" max="10" value={count} onChange={(e) => setCount(e.target.value)} />
            <label className="sp-field">Target quiz (for Accept to Quiz)
              <select className="sp-select" value={targetQuizId} onChange={(e) => setTargetQuizId(e.target.value)}>
                <option value="">Question Bank only</option>
                {quizList.map((q) => <option key={q.id} value={q.id}>{q.title}</option>)}
              </select>
            </label>
          </div>
          <div className="sp-row" style={{ gap: 6 }}>
            {AI_TYPES.map((t) => (
              <label key={t} className="sp-small sp-row" style={{ gap: 4 }}>
                <input type="checkbox" checked={types.includes(t)} onChange={() => toggleType(t)} /> {t.replace('_', ' ')}
              </label>
            ))}
          </div>
          <label className="sp-field">Transcript / notes context (optional)
            <textarea className="sp-textarea" style={{ minHeight: 64 }} value={notesText} onChange={(e) => setNotesText(e.target.value)} placeholder="Paste lecture notes or transcript excerpt…" />
          </label>
          <div><Button type="submit" disabled={qBusy}>{qBusy ? 'Generating…' : 'Generate AI drafts'}</Button></div>
        </form>
        {qNotice && <p className="sp-small" style={{ marginTop: 8 }} role="status">{qNotice}</p>}
        {drafts.length > 0 && (
          <div className="sp-stack" style={{ gap: 10, marginTop: 12 }}>
            {drafts.map((d) => (
              <div key={d.draftId} className="sp-thread" style={{ gap: 8 }}>
                <div className="sp-between">
                  <span className="sp-pill sp-pill-yellow">AI-generated · {d.questionType}</span>
                  <span className={`sp-pill ${d.reviewStatus === 'ACCEPTED' ? 'sp-pill-green' : d.reviewStatus === 'REJECTED' ? 'sp-pill-red' : ''}`}>{d.reviewStatus}</span>
                </div>
                <textarea className="sp-textarea" style={{ minHeight: 54 }} value={d.questionText} disabled={d.reviewStatus !== 'DRAFT'}
                  onChange={(e) => setDrafts((prev) => prev.map((x) => (x.draftId === d.draftId ? { ...x, questionText: e.target.value } : x)))} />
                {d.options?.length > 0 && <p className="sp-muted sp-small">Options: {d.options.join(' | ')}</p>}
                <p className="sp-small"><strong>Answer:</strong> {d.correctAnswer || 'Manual rubric'}</p>
                {d.reviewStatus === 'DRAFT' && (
                  <div className="sp-row" style={{ gap: 6 }}>
                    <button type="button" className="sp-btn sp-btn-green sp-btn-sm" disabled={qBusy} onClick={() => reviewDraft(d, 'ACCEPT', 'QUESTION_BANK')}>Accept to Bank</button>
                    {targetQuizId && <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" disabled={qBusy} onClick={() => reviewDraft(d, 'ACCEPT', 'QUIZ')}>Accept to Quiz</button>}
                    <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" disabled={qBusy} onClick={() => reviewDraft(d, 'REJECT')}>Reject</button>
                  </div>
                )}
              </div>
            ))}
          </div>
        )}
      </Panel>

      <Panel title="AI performance trend summary (FR-I54 / FR-I55)" description="Uses strictly anonymized cohort metrics (zero student PII). Review before accepting or discarding.">
        <div className="sp-row" style={{ gap: 8, marginBottom: 12 }}>
          <Button type="button" disabled={sBusy} onClick={() => loadSummary(false)}>{sBusy ? 'Analyzing…' : 'Load AI summary'}</Button>
          <button type="button" className="sp-btn sp-btn-ghost" disabled={sBusy} onClick={() => loadSummary(true)}>Refresh</button>
        </div>
        {sMessage && <p className="sp-small" role="status" style={{ marginBottom: 8 }}>{sMessage}</p>}
        {summary && (
          <div className="sp-stack" style={{ gap: 10 }}>
            <div className="sp-row" style={{ gap: 6 }}>
              <span className="sp-pill sp-pill-yellow">{summary.label || 'AI-generated'}</span>
              <span className={`sp-pill ${summary.reviewStatus === 'ACCEPTED' ? 'sp-pill-green' : summary.reviewStatus === 'DISCARDED' ? 'sp-pill-red' : ''}`}>{summary.reviewStatus}</span>
              {sUpdatedAt && <span className="sp-muted sp-small">Updated {sUpdatedAt}</span>}
            </div>
            <div><strong className="sp-small">Strengths</strong><ul className="sp-small">{asList(summary.strengths).map((s, i) => <li key={i}>{s}</li>)}</ul></div>
            <div><strong className="sp-small">Weak topics</strong><ul className="sp-small">{asList(summary.weakTopics).map((s, i) => <li key={i}>{s}</li>)}</ul></div>
            <div><strong className="sp-small">At-risk cohort indicators</strong><p className="sp-small sp-muted">{summary.atRiskSummary}</p></div>
            <div><strong className="sp-small">Recommended actions</strong><ul className="sp-small">{asList(summary.recommendedActions).map((s, i) => <li key={i}>{s}</li>)}</ul></div>
            {summary.reviewStatus === 'DRAFT' && (
              <div className="sp-row" style={{ gap: 6 }}>
                <button type="button" className="sp-btn sp-btn-green sp-btn-sm" disabled={sBusy} onClick={() => reviewSummary('ACCEPT')}>Accept summary</button>
                <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" disabled={sBusy} onClick={() => reviewSummary('DISCARD')}>Discard</button>
              </div>
            )}
          </div>
        )}
      </Panel>
    </div>
  );
}
function VideoUpload({courseId, declVersion}) {
 const tree=useAsync(()=>get(`/instructor/courses/${courseId}/structure`),[courseId]);
 const lessons=asList(tree.data?.modules).flatMap(m=>asList(m.sections).flatMap(s=>asList(s.lessons)));
 const declarations=useAsync(()=>get(`/instructor/declarations/course/${courseId}`),[courseId, declVersion]);
 const declaredIds=new Set(asList(declarations.data).filter(d=>d.takedownStatus!=='REMOVED').map(d=>d.lessonId));
 const courseDeclared=asList(declarations.data).some(d=>d.lessonId==null && d.takedownStatus!=='REMOVED');
 const [lesson,setLesson]=useState(''); const [file,setFile]=useState(null); const [upload,setUpload]=useState(null); const [progress,setProgress]=useState(0); const action=useAction();
 const transmit=async u=>{const resume=await get(`/instructor/videos/${u.uploadId}/resume`); const size=Number(u.chunkSize); if(!size) throw new Error('Missing chunk size'); for(let i=resume.nextExpectedChunkIndex ?? 0;i<u.totalChunks;i++){const f=new FormData(); f.append('chunkIndex',i);f.append('file',file.slice(i*size,Math.min(file.size,(i+1)*size)),file.name);const {data}=await api.post(`/instructor/videos/${u.uploadId}/chunks`,f,{headers:{'Content-Type':'multipart/form-data'},timeout:120000});setProgress(data.progressPercent ?? 0);}setUpload(await get(`/instructor/videos/${u.uploadId}/status`));};
 return <Panel title="Upload lesson video" description="Only lessons with an active ownership declaration are selectable. Submit a declaration below first. Interrupted uploads can resume while this page remains open."><AsyncBlock state={tree}>{()=> <label>Lesson<select className="sp-select" value={lesson} disabled={!!upload} onChange={e=>setLesson(e.target.value)}><option value="">Select lesson</option>{lessons.filter(l=>l.lessonType==='VIDEO' && (courseDeclared || declaredIds.has(l.id))).map(l=><option key={l.id} value={l.id}>{l.title}</option>)}</select></label>}</AsyncBlock>
 {asList(declarations.data).length===0 && (
   <div className="sp-row" style={{ gap: 10, alignItems: 'center', margin: '8px 0' }}>
     <p className="sp-warning" style={{ margin: 0 }}>No ownership declaration exists yet for this course, so video uploads are locked until you declare content ownership below.</p>
     <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => document.getElementById('ownership-declarations')?.scrollIntoView({ behavior: 'smooth' })}>Go to ownership declaration ↓</button>
   </div>
 )}
 <Field label="Video file" type="file" accept="video/*" disabled={!!upload} onChange={e=>setFile(e.target.files?.[0]||null)} />
 <Button disabled={action.busy || !file?.size || !lesson || !!upload} onClick={()=>action.run(async()=>{const {data}=await api.post('/instructor/videos/initiate',{lessonId:Number(lesson),filename:file.name,fileType:file.type || "video/mp4",totalBytes:file.size,chunkSize:5242880});setUpload(data);await transmit(data);})}>Start upload</Button>
 {upload && <><p>{upload.filename} · {upload.status} · {Math.round(progress)}% transferred</p><p>{upload.failureReason}</p><Button disabled={action.busy || !file} onClick={()=>action.run(()=>transmit(upload))}>Resume upload</Button><Button disabled={action.busy} onClick={()=>action.run(async()=>setUpload(await get(`/instructor/videos/${upload.uploadId}/status`)))}>Refresh processing status</Button><Button disabled={action.busy || !file} onClick={()=>action.run(async()=>{const {data}=await api.post(`/instructor/videos/${upload.uploadId}/retry`);setUpload(data);await transmit(data);})}>Retry failed upload</Button><button className="sp-btn sp-btn-ghost" disabled={action.busy} onClick={()=>{setUpload(null);setProgress(0);}}>Choose another upload</button></>}
 <Status action={action}/></Panel>;
}
function Declarations({courseId, onSaved}) {
 const list=useAsync(()=>get(`/instructor/declarations/course/${courseId}`),[courseId]); const tree=useAsync(()=>get(`/instructor/courses/${courseId}/structure`),[courseId]); const action=useAction();const [selected,setSelected]=useState(null); const lessons=asList(tree.data?.modules).flatMap(m=>asList(m.sections).flatMap(section=>asList(section.lessons)));
 return <div id="ownership-declarations"><Panel title="Content ownership"><form className="sp-stack" onSubmit={e=>{e.preventDefault();const formEl=e.currentTarget;const f=new FormData(formEl);action.run(async()=>{await api.post('/instructor/declarations',{courseId,lessonId:f.get('lessonId')?Number(f.get('lessonId')):null,declarationText:f.get('declarationText'),licenseType:f.get('licenseType'),sourceAttribution:f.get('sourceAttribution')});formEl.reset();list.reload();onSaved?.();});}}>
 <label>Coverage<select className="sp-select" name="lessonId" defaultValue=""><option value="">Entire course</option>{lessons.map(l=><option key={l.id} value={l.id}>Lesson: {l.title}</option>)}</select></label><Field label="Ownership declaration" name="declarationText" placeholder="I confirm I own or hold full rights to publish this course content." required/><label>License<select className="sp-select" name="licenseType">{['ORIGINAL_CREATOR','CREATIVE_COMMONS','COMMERCIAL_LICENSE','PUBLIC_DOMAIN','EDUCATIONAL_FAIR_USE'].map(v=><option key={v}>{v}</option>)}</select></label><Field label="Source attribution" name="sourceAttribution"/><Button disabled={action.busy}>Submit declaration</Button></form>
 <AsyncBlock state={list} emptyTitle="No declarations">{() => null}</AsyncBlock>
 {asList(list.data).map(d=><div className="sp-thread" key={d.id}><strong>{d.licenseType} · {d.takedownStatus || 'Active'}</strong><p>{d.lessonTitle ? `Lesson: ${d.lessonTitle} · ` : 'Course-wide · '}{d.declarationText}</p>{d.takedownReason && <p>Notice: {d.takedownReason}</p>}{d.takedownStatus && d.takedownStatus!=='NONE' && <button className="sp-btn sp-btn-ghost" onClick={()=>setSelected(d)}>Respond to notice</button>}</div>)}
 {selected && <form className="sp-stack" onSubmit={e=>{e.preventDefault();const f=new FormData(e.currentTarget);const mode=f.get('mode');if(mode==='remove'&&!window.confirm('Remove this flagged content?'))return;action.run(async()=>{await api.post(`/instructor/declarations/${selected.id}/${mode}`,mode==='respond'?{response:f.get('response')}:{notes:f.get('response'),sourceAttribution:f.get('sourceAttribution')});setSelected(null);list.reload();onSaved?.();});}}><label>Action<select className="sp-select" name="mode"><option value="respond">Respond</option><option value="replace">Replace declaration</option><option value="remove">Remove flagged content</option></select></label><Field label="Response / notes" name="response" required/><Field label="Replacement source attribution" name="sourceAttribution"/><Button disabled={action.busy}>Submit response</Button></form>}<Status action={action}/></Panel></div>;
}
function Challenges({courseId}) {
 const base=`/instructor/courses/${courseId}/gamification/challenges`; const list=useAsync(()=>get(base),[courseId]);const [edit,setEdit]=useState({});const action=useAction();
 return <Panel title="Learning challenges"><AsyncBlock state={list} emptyTitle="No challenges">{()=> <ul className="sp-list">{asList(list.data).map(c=><li className="sp-list-item" key={c.id}><strong>{c.title} · {c.isActive?'Active':'Inactive'}</strong><button className="sp-btn sp-btn-ghost" onClick={()=>setEdit(c)}>Edit</button><button className="sp-btn sp-btn-ghost" disabled={action.busy} onClick={()=>action.run(async()=>{await api.patch(`${base}/${c.id}/toggle`);list.reload();})}>Toggle active</button><button className="sp-btn sp-btn-ghost" disabled={action.busy} onClick={()=>{if(window.confirm('Delete this challenge?'))action.run(async()=>{await api.delete(`${base}/${c.id}`);list.reload();});}}>Delete</button></li>)}</ul>}</AsyncBlock>
 <form className="sp-stack" key={edit.id||'new'} onSubmit={e=>{e.preventDefault();const f=new FormData(e.currentTarget);const body=Object.fromEntries(f);for(const k of ['targetCount','pointsReward'])body[k]=Number(body[k]);body.isActive=f.has('isActive');action.run(async()=>{await api.request({method:edit.id?'put':'post',url:edit.id?`${base}/${edit.id}`:base,data:body});setEdit({});list.reload();});}}>
 <h3>{edit.id?'Edit challenge':'New challenge'}</h3><Field label="Title" name="title" required defaultValue={edit.title}/><Field label="Description" name="description" defaultValue={edit.description}/><label>Target<select className="sp-select" name="targetType" defaultValue={edit.targetType}>{['COMPLETE_LESSONS','PASS_QUIZZES','PASS_EXAMS','SUBMIT_ASSIGNMENTS','DISCUSSION_POSTS','EARN_POINTS','STREAK_DAYS'].map(t=><option key={t}>{t}</option>)}</select></label><Field label="Target count" name="targetCount" type="number" min="1" required defaultValue={edit.targetCount||1}/><Field label="Reward points" name="pointsReward" type="number" min="0" required defaultValue={edit.pointsReward||0}/><Field label="Start date" name="startDate" type="date" required defaultValue={edit.startDate?.slice(0,10)}/><Field label="End date" name="endDate" type="date" required defaultValue={edit.endDate?.slice(0,10)}/><label><input type="checkbox" name="isActive" defaultChecked={edit.isActive??true}/> Active</label><Button disabled={action.busy}>Save challenge</Button>{edit.id&&<button type="button" className="sp-btn sp-btn-ghost" onClick={()=>setEdit({})}>Cancel edit</button>}</form><Status action={action}/></Panel>;
}
const MONTHS = [
 ['01','January'],['02','February'],['03','March'],['04','April'],
 ['05','May'],['06','June'],['07','July'],['08','August'],
 ['09','September'],['10','October'],['11','November'],['12','December'],
];
function Statements() {
 const now = new Date();
 const currentYear = now.getFullYear();
 const years = Array.from({ length: 7 }, (_, i) => String(currentYear - 4 + i));
 const [stmtMonth, setStmtMonth] = useState(String(now.getMonth() + 1).padStart(2, '0'));
 const [stmtYear, setStmtYear] = useState(String(currentYear));
 const [page,setPage]=useState(0);const base='/instructor/payout-statements';const list=useAsync(()=>get(`${base}?page=${page}&size=20`),[page]);const action=useAction();const [versions,setVersions]=useState(null);const [correction,setCorrection]=useState(null);
 return <Panel title="Payout statements"><form className="sp-row" style={{ gap: 10, alignItems: 'flex-end' }} onSubmit={e=>{e.preventDefault();const month=`${stmtYear}-${stmtMonth}`;action.run(async()=>{await api.post(`${base}/generate`,{periodType:'MONTHLY',month});list.reload();});}}>
 <label className="sp-field">Month<select className="sp-select" value={stmtMonth} onChange={e=>setStmtMonth(e.target.value)}>{MONTHS.map(([val,label])=><option key={val} value={val}>{label}</option>)}</select></label>
 <label className="sp-field">Year<select className="sp-select" value={stmtYear} onChange={e=>setStmtYear(e.target.value)}>{years.map(y=><option key={y} value={y}>{y}</option>)}</select></label>
 <Button disabled={action.busy}>Generate statement</Button></form>
 <AsyncBlock state={list} emptyTitle="No statements">{()=> <ul className="sp-list">{asList(list.data?.statements??[]).map(s=><li className="sp-list-item" key={s.id}><strong>{s.statementNumber||`Statement ${s.id}`} · {s.periodType} · v{s.versionNumber}</strong><button className="sp-btn sp-btn-ghost" disabled={action.busy} onClick={()=>action.run(async()=>{const {data}=await api.get(`${base}/${s.id}/pdf`,{responseType:'blob'});const url=URL.createObjectURL(data);const a=document.createElement('a');a.href=url;a.download=`statement-${s.id}.pdf`;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);})}>Download PDF</button><button className="sp-btn sp-btn-ghost" disabled={action.busy} onClick={()=>action.run(async()=>setVersions(await get(`${base}/${s.id}/versions`)))}>Versions</button><button className="sp-btn sp-btn-ghost" onClick={()=>setCorrection(s)}>Correct statement</button></li>)}</ul>}</AsyncBlock>
 <button className="sp-btn sp-btn-ghost" disabled={page===0||list.loading} onClick={()=>setPage(page-1)}>Previous</button><span>Page {page+1}</span><button className="sp-btn sp-btn-ghost" disabled={list.loading||page+1 >= (list.data?.totalPages??1)} onClick={()=>setPage(page+1)}>Next</button>
 {versions&&<ul>{asList(versions).map(v=><li key={v.id}>Version {v.versionNumber} · {v.correctionReason||'Original statement'}</li>)}</ul>}
 {correction&&<form onSubmit={e=>{e.preventDefault();const f=new FormData(e.currentTarget);action.run(async()=>{await api.post(`${base}/${correction.id}/correct`,{correctionReason:f.get('reason')});setCorrection(null);list.reload();});}}><Field label="Correction reason" name="reason" required/><Button disabled={action.busy}>Issue correction version</Button></form>}<Status action={action}/></Panel>;
}
