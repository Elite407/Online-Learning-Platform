import api from '../../../services/api';
import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ArrowLeft, Bookmark, BookmarkCheck, ChevronLeft, ChevronRight, ClipboardList, Download, Eye, MessageSquarePlus, Search, Sparkles } from 'lucide-react';
import { usePortal } from '../StudentPortal';
import { portalAPI, errorText } from '../studentApi';
import { Guides } from './LearningToolsPage';
import {
  AsyncBlock, Empty, ErrorNote, Loading, Modal, Panel, Progress, Tabs, asList, fmtDate, fmtDateTime, fmtPct, go, saveBlob, useAsync, useToast,
} from '../ui';

export default function CourseWorkspacePage({ courseId, lectureId }) {
  const toast = useToast();
  const { courses } = usePortal();
  const enrolled = asList(courses.data).find((c) => Number(c.courseId) === courseId);
  const lectures = useAsync(() => portalAPI.lectures(courseId), [courseId]);
  const progress = useAsync(() => portalAPI.progress(courseId), [courseId]);
  const lectureMarks = useAsync(() => portalAPI.lectureBookmarks(), []);
  const [currentId, setCurrentId] = useState(lectureId);
  const [tab, setTab] = useState('resources');
  const [filter, setFilter] = useState('');
  const [searchHits, setSearchHits] = useState(null);

  const list = useMemo(() => asList(lectures.data).slice().sort((a, b) => (a.orderIndex ?? a.position ?? 0) - (b.orderIndex ?? b.position ?? 0)), [lectures.data]);
  const done = useMemo(() => new Set(asList(progress.data?.completedLectureIds).map(Number)), [progress.data]);
  const marked = useMemo(() => new Set(asList(lectureMarks.data).map((b) => Number(b.lectureId))), [lectureMarks.data]);

  // Default to the requested lecture, else the first one not yet completed.
  useEffect(() => {
    if (!list.length) return;
    if (lectureId && list.some((l) => l.id === lectureId)) { setCurrentId(lectureId); return; }
    setCurrentId((cur) => (cur && list.some((l) => l.id === cur) ? cur : (list.find((l) => !done.has(l.id)) || list[0]).id));
  }, [list, lectureId, done]);

  const index = list.findIndex((l) => l.id === currentId);
  const lecture = index >= 0 ? list[index] : null;
  const title = enrolled?.title || list[0]?.courseTitle || 'Course';

  const toggleDone = async () => {
    if (!lecture || lecture.locked) return;
    const isDone = done.has(lecture.id);
    try {
      if (isDone) await portalAPI.uncompleteLecture(courseId, lecture.id); else await portalAPI.completeLecture(courseId, lecture.id);
      await progress.reload();
      toast(isDone ? 'Marked as not complete.' : 'Lecture completed. Nice work.');
    } catch (e) { toast(errorText(e, 'Could not update completion.'), 'error'); }
  };
  const toggleMark = async () => {
    if (!lecture) return;
    try { const r = await portalAPI.toggleLectureBookmark(lecture.id); lectureMarks.reload(); toast(r?.isBookmarked ? 'Lecture bookmarked.' : 'Bookmark removed.'); }
    catch (e) { toast(errorText(e, 'Could not update the bookmark.'), 'error'); }
  };

  const runSearch = async (e) => {
    e.preventDefault();
    if (!filter.trim()) { setSearchHits(null); return; }
    try { setSearchHits(asList(await portalAPI.searchLectures(courseId, filter.trim())).map((h) => Number(h.lectureId))); }
    catch { setSearchHits(list.filter((l) => l.title?.toLowerCase().includes(filter.trim().toLowerCase())).map((l) => l.id)); }
  };
  const visible = searchHits ? list.filter((l) => searchHits.includes(l.id)) : list;
  const accessDenied = lectures.error && [401, 403].includes(lectures.error.response?.status);

  return (
    <>
      <div className="sp-page-head">
        <div style={{ minWidth: 0 }}>
          <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => go('')} style={{ marginBottom: 8 }}><ArrowLeft size={15} aria-hidden="true" />Dashboard</button>
          <div className="sp-eyebrow">Course workspace</div>
          <h1>{title}</h1>
          {enrolled?.instructorName && <p>{enrolled.instructorName} · enrolled {fmtDate(enrolled.enrolledAt)}</p>}
        </div>
        <div className="sp-row">
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => go(`assessments/${courseId}`)}><ClipboardList size={16} aria-hidden="true" />Quizzes &amp; exams</button>
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => go(`results?course=${courseId}`)}>Results</button>
        </div>
      </div>

      {accessDenied ? (
        <Panel><Empty title="This course is locked">Enrol in the course to open its lectures. Use the course search at the top to buy or enrol.</Empty></Panel>
      ) : (
        <div className="sp-workspace">
          <div className="sp-stack">
            <Player courseId={courseId} lecture={lecture} loading={lectures.loading} />
            {lecture && (
              <div className="sp-panel">
                <div className="sp-between" style={{ flexWrap: 'wrap' }}>
                  <div style={{ minWidth: 0 }}>
                    <span className="sp-muted sp-small">Lecture {index + 1} of {list.length}</span>
                    <h2>{lecture.title}</h2>
                  </div>
                  <div className="sp-row">
                    <label className="sp-check"><input type="checkbox" checked={done.has(lecture.id)} onChange={toggleDone} disabled={lecture.locked} />Completed</label>
                    <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={toggleMark} aria-pressed={marked.has(lecture.id)}>
                      {marked.has(lecture.id) ? <BookmarkCheck size={15} aria-hidden="true" /> : <Bookmark size={15} aria-hidden="true" />}{marked.has(lecture.id) ? 'Bookmarked' : 'Bookmark'}
                    </button>
                  </div>
                </div>
                <div className="sp-row" style={{ marginTop: 12 }}>
                  <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={index <= 0} onClick={() => setCurrentId(list[index - 1].id)}><ChevronLeft size={15} aria-hidden="true" />Previous</button>
                  <button type="button" className="sp-btn sp-btn-dark sp-btn-sm" disabled={index >= list.length - 1} onClick={() => setCurrentId(list[index + 1].id)}>Next<ChevronRight size={15} aria-hidden="true" /></button>
                </div>
              </div>
            )}
            <div className="sp-panel">
              <Tabs label="Lecture tools" value={tab} onChange={setTab} tabs={[
                { id: 'resources', label: 'Resources' }, { id: 'announcements', label: 'Announcements' },
                { id: 'discussions', label: 'Discussions' }, { id: 'ai', label: 'Ask AI' }, { id: 'guide', label: 'Study guide' },
              ]} />
              <div style={{ marginTop: 14 }}>
                {tab === 'resources' && <Resources lecture={lecture} />}
                {tab === 'announcements' && <Announcements courseId={courseId} />}
                {tab === 'discussions' && <Discussions courseId={courseId} lecture={lecture} />}
                {tab === 'ai' && <AskAI courseId={courseId} lecture={lecture} />}
                {tab === 'guide' && <Guides courseId={courseId} />}
              </div>
            </div>
          </div>

          <div className="sp-stack">
            <Panel title="Course progress">
              {progress.loading && !progress.data ? <Loading rows={2} /> : progress.error ? <ErrorNote error={progress.error} onRetry={progress.reload} /> : (
                <div style={{ display: 'grid', gap: 8 }}>
                  <div className="sp-between"><strong className="sp-num" style={{ fontSize: 24 }}>{fmtPct(progress.data?.percentage)}</strong><span className="sp-muted sp-small">{progress.data?.completedCount ?? 0} of {progress.data?.totalCount ?? 0} lectures</span></div>
                  <Progress value={progress.data?.percentage} label="Course completion" />
                </div>
              )}
            </Panel>
            <Panel title="Lectures">
              <form onSubmit={runSearch} className="sp-search" style={{ maxWidth: 'none', marginBottom: 10 }}>
                <Search size={16} aria-hidden="true" />
                <label htmlFor="lecture-search" className="sr-only">Search this course’s lectures</label>
                <input id="lecture-search" type="search" placeholder="Search lectures" value={filter} onChange={(e) => { setFilter(e.target.value); if (!e.target.value) setSearchHits(null); }} />
              </form>
              <AsyncBlock state={lectures} emptyTitle="No lectures published yet" empty="Your instructor has not released lectures for this course." rows={5}>
                {() => (
                  <div className="sp-lectures" role="list">
                    {visible.length === 0 && <p className="sp-muted sp-small">No lectures match “{filter}”.</p>}
                    {visible.map((l) => {
                      const n = list.indexOf(l) + 1;
                      return (
                        <button key={l.id} type="button" role="listitem" className="sp-lecture" data-done={done.has(l.id)} aria-current={l.id === currentId} onClick={() => setCurrentId(l.id)} disabled={l.locked}>
                          <span className="sp-lecture-num" aria-hidden="true">{done.has(l.id) ? '✓' : n}</span>
                          <span>{l.title}</span>
                          {l.locked ? <span className="sp-pill">Locked</span> : marked.has(l.id) ? <BookmarkCheck size={15} aria-label="Bookmarked" /> : null}
                        </button>
                      );
                    })}
                  </div>
                )}
              </AsyncBlock>
            </Panel>
            <CompletionCard courseId={courseId} percent={progress.data?.percentage} />
          </div>
        </div>
      )}
    </>
  );
}

// Video player with resume (FR-S12, FR-S13). Native video saves its position
// every 15 s and on pause; YouTube embeds start from the saved position.
function Player({ lecture, loading }) {
  const videoRef = useRef(null);
  const lastSaved = useRef(0);
  const [start, setStart] = useState(null);

  useEffect(() => {
    setStart(null); lastSaved.current = 0;
    if (!lecture) return;
    portalAPI.playback(lecture.id).then((p) => setStart(Number(p?.playbackPositionSeconds) || 0)).catch(() => setStart(0));
  }, [lecture?.id]); // eslint-disable-line react-hooks/exhaustive-deps

  const save = useCallback((force = false) => {
    const v = videoRef.current; if (!v || !lecture) return;
    const t = v.currentTime || 0;
    if (force || Math.abs(t - lastSaved.current) >= 15) { lastSaved.current = t; portalAPI.savePlayback(lecture.id, t).catch(() => {}); }
  }, [lecture]);
  useEffect(() => () => save(true), [save]);

  if (loading && !lecture) return <div className="sp-player"><div className="sp-player-empty">Loading lecture…</div></div>;
  if (!lecture) return <div className="sp-player"><div className="sp-player-empty">Choose a lecture to start.</div></div>;
  if (lecture.locked) return <div className="sp-player"><div className="sp-player-empty">This lecture unlocks on its scheduled release date.</div></div>;

  const embed = lecture.embedUrl || (lecture.videoId ? `https://www.youtube-nocookie.com/embed/${lecture.videoId}` : null);
  return (
    <div className="sp-player">
      {start === null ? <div className="sp-player-empty">Loading lecture…</div> : embed ? (
        <iframe key={lecture.id} src={`${embed}${embed.includes('?') ? '&' : '?'}start=${Math.floor(start)}&rel=0`} title={lecture.title}
          allow="accelerometer; encrypted-media; gyroscope; picture-in-picture; fullscreen" allowFullScreen />
      ) : lecture.videoUrl ? (
        <video key={lecture.id} ref={videoRef} controls preload="metadata" src={lecture.videoUrl} poster={lecture.thumbnailUrl || undefined}
          onLoadedMetadata={(e) => { if (start > 0 && start < e.currentTarget.duration - 5) e.currentTarget.currentTime = start; }}
          onTimeUpdate={() => save(false)} onPause={() => save(true)} onEnded={() => save(true)} />
      ) : (
        <div className="sp-player-empty">This lecture has no video yet. Check its resources below.</div>
      )}
    </div>
  );
}

function Resources({ lecture }) {
  const toast = useToast();
  const materials = useAsync(() => (lecture ? portalAPI.lectureMaterials(lecture.id) : Promise.resolve([])), [lecture?.id]);
  const open = async (m, download) => {
    try {
      const res = await portalAPI.fetchMaterialBlob(download ? m.downloadUrl : (m.viewUrl || m.fileUrl));
      saveBlob(res, m.title || 'material', !download);
    } catch (e) { toast(errorText(e, 'The file could not be opened.'), 'error'); }
  };
  if (!lecture) return <Empty title="Pick a lecture first" />;
  return (
    <AsyncBlock state={materials} emptyTitle="No resources for this lecture" empty="Notes, slides and PDFs appear here when your instructor adds them." rows={3}>
      {(list) => (
        <ul className="sp-list">
          {list.map((m) => (
            <li key={m.id} className="sp-list-item">
              <div className="sp-grow"><strong>{m.title}</strong><span className="sp-muted sp-small">{(m.fileType || 'File').toUpperCase()} · {m.isDownloadable && !m.viewOnly ? 'Downloadable' : 'View only'}</span></div>
              <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => open(m, false)}><Eye size={14} aria-hidden="true" />View</button>
              {m.isDownloadable && !m.viewOnly && m.downloadUrl && <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => open(m, true)}><Download size={14} aria-hidden="true" />Download</button>}
            </li>
          ))}
        </ul>
      )}
    </AsyncBlock>
  );
}

function Announcements({ courseId }) {
  const state = useAsync(() => portalAPI.announcements(courseId), [courseId]);
  return (
    <AsyncBlock state={state} emptyTitle="No announcements" empty="Course announcements from your instructor will show here." rows={3}>
      {(list) => (
        <div style={{ display: 'grid', gap: 10 }}>
          {list.slice().sort((a, b) => (b.isPinned - a.isPinned) || (new Date(b.createdAt) - new Date(a.createdAt))).map((a) => (
            <article key={a.id} className="sp-thread">
              <div className="sp-between"><h3>{a.title}</h3>{a.isPinned && <span className="sp-pill sp-pill-yellow">Pinned</span>}</div>
              <p style={{ whiteSpace: 'pre-wrap' }}>{a.content}</p>
              <span className="sp-muted sp-small">{a.instructorName} · {fmtDateTime(a.createdAt)}</span>
            </article>
          ))}
        </div>
      )}
    </AsyncBlock>
  );
}

function Discussions({ courseId, lecture }) {
  const toast = useToast();
  const state = useAsync(() => portalAPI.discussions(courseId), [courseId]);
  const [asking, setAsking] = useState(false);
  const [openId, setOpenId] = useState(null);
  return (
    <div style={{ display: 'grid', gap: 10 }}>
      <div className="sp-between"><span className="sp-muted sp-small">Ask a question about this course or reply to classmates.</span>
        <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setAsking(true)}><MessageSquarePlus size={15} aria-hidden="true" />Ask a question</button></div>
      <AsyncBlock state={state} emptyTitle="No discussions yet" empty="Start the first thread for this course." rows={3}>
        {(list) => list.map((d) => (
          <article key={d.id} className="sp-thread">
            <div className="sp-between"><h3>{d.title}</h3>{d.isAnswered ? <span className="sp-pill sp-pill-green">Answered</span> : <span className="sp-pill">Open</span>}</div>
            <p className="sp-small" style={{ whiteSpace: 'pre-wrap' }}>{d.content}</p>
            <div className="sp-between">
              <span className="sp-muted sp-small">{d.studentName} · {fmtDateTime(d.createdAt)}{d.lectureTitle ? ` · ${d.lectureTitle}` : ''}</span>
              <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setOpenId(openId === d.id ? null : d.id)} aria-expanded={openId === d.id}>{d.replyCount || 0} repl{d.replyCount === 1 ? 'y' : 'ies'}</button>
            </div>
            {openId === d.id && <Thread id={d.id} onReplied={state.reload} />}
          </article>
        ))}
      </AsyncBlock>
      {asking && <AskQuestionDialog courseId={courseId} lecture={lecture} onClose={(saved) => { setAsking(false); if (saved) { state.reload(); toast('Question posted.'); } }} />}
    </div>
  );
}

function Thread({ id, onReplied }) {
  const toast = useToast();
  const detail = useAsync(() => portalAPI.discussion(id), [id]);
  const [text, setText] = useState(''); const [saving, setSaving] = useState(false);
  const replies = asList(detail.data?.replies);
  const send = async (e) => {
    e.preventDefault(); if (!text.trim()) return;
    setSaving(true);
    try { await portalAPI.replyDiscussion(id, text.trim()); setText(''); detail.reload(); onReplied?.(); }
    catch (err) { toast(errorText(err, 'Your reply could not be posted.'), 'error'); } finally { setSaving(false); }
  };
  return (
    <div style={{ display: 'grid', gap: 8, borderTop: '1px dashed var(--sp-line)', paddingTop: 10 }}>
      {detail.loading ? <Loading rows={2} /> : detail.error ? <ErrorNote error={detail.error} onRetry={detail.reload} /> : replies.length === 0 ? <p className="sp-muted sp-small">No replies yet.</p> : replies.map((r) => (
        <div key={r.id} style={{ paddingLeft: 10, borderLeft: `3px solid ${r.isInstructorReply || r.instructorReply || r.officialAnswer ? 'var(--sp-blue)' : 'var(--sp-line)'}` }}>
          <p className="sp-small" style={{ whiteSpace: 'pre-wrap' }}>{r.content || r.body}</p>
          <span className="sp-muted sp-small">{r.authorName || 'Member'}{(r.isInstructorReply || r.instructorReply || r.authorRole === 'instructor') ? ' · Instructor' : ''}{r.officialAnswer ? ' · Official answer' : ''} · {fmtDateTime(r.createdAt)}</span>
        </div>
      ))}
      <button className="sp-btn sp-btn-ghost" disabled={saving} onClick={async () => { setSaving(true); try { await api.post(`/student/discussions/${id}/upvote`); detail.reload(); onReplied?.(); } catch(e) { toast(errorText(e), 'error'); } finally { setSaving(false); } }}>Upvote thread · {detail.data?.upvoteCount ?? 0}</button>
      <form onSubmit={send} className="sp-row">
        <label htmlFor={`reply-${id}`} className="sr-only">Reply</label>
        <input id={`reply-${id}`} className="sp-input" style={{ flex: 1, minWidth: 160 }} value={text} onChange={(e) => setText(e.target.value)} placeholder="Write a reply" />
        <button type="submit" className="sp-btn sp-btn-dark sp-btn-sm" disabled={saving || !text.trim()}>Reply</button>
      </form>
    </div>
  );
}

function AskQuestionDialog({ courseId, lecture, onClose }) {
  const [form, setForm] = useState({ title: '', content: '', linkLecture: !!lecture });
  const [error, setError] = useState(''); const [saving, setSaving] = useState(false);
  const submit = async (e) => {
    e.preventDefault();
    if (!form.title.trim() || !form.content.trim()) { setError('Add a title and describe your question.'); return; }
    setSaving(true); setError('');
    try { await portalAPI.createDiscussion(courseId, { title: form.title.trim(), content: form.content.trim(), category: 'QUESTION', lectureId: form.linkLecture && lecture ? lecture.id : null }); onClose(true); }
    catch (err) { setError(errorText(err, 'Your question could not be posted.')); } finally { setSaving(false); }
  };
  return (
    <Modal title="Ask a course question" onClose={() => onClose(false)} labelledBy="ask-q-title">
      <form onSubmit={submit} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-field"><label htmlFor="q-title">Title</label><input id="q-title" className="sp-input" maxLength={200} value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} /></div>
        <div className="sp-field"><label htmlFor="q-body">Question</label><textarea id="q-body" className="sp-textarea" value={form.content} onChange={(e) => setForm({ ...form, content: e.target.value })} /></div>
        {lecture && <label className="sp-check sp-small"><input type="checkbox" checked={form.linkLecture} onChange={(e) => setForm({ ...form, linkLecture: e.target.checked })} />Link to “{lecture.title}”</label>}
        {error && <p className="sp-error" role="alert">{error}</p>}
        <div className="sp-row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button>
          <button type="submit" className="sp-btn sp-btn-primary" disabled={saving}>{saving ? 'Posting…' : 'Post question'}</button>
        </div>
      </form>
    </Modal>
  );
}

// Ask AI (FR-S71–S73). Only shown answers that the service returns.
function AskAI({ courseId, lecture }) {
  const [prompt, setPrompt] = useState('');
  const [pdf, setPdf] = useState(null);
  const [state, setState] = useState({ loading: false, answer: null, error: null });
  const ask = async (e) => {
    e?.preventDefault(); if (!prompt.trim()) return;
    setState({ loading: true, answer: null, error: null });
    try {
      let r;
      if (pdf) { const form = new FormData(); form.append('courseId', courseId); form.append('question', prompt.trim()); form.append('file', pdf); if (lecture) form.append('lectureId', lecture.id); r = (await api.post('/student/ai/ask-with-pdf', form, { headers: { 'Content-Type': 'multipart/form-data' }, timeout: 120000 })).data; }
      else r = await portalAPI.askAI({ courseId, prompt: prompt.trim(), contextType: lecture ? 'LECTURE' : 'COURSE', contextId: lecture ? lecture.id : courseId });
      setState({ loading: false, answer: r, error: null });
    } catch (error) { setState({ loading: false, answer: null, error }); }
  };
  const summarize = async () => {
    if (!lecture) return;
    setState({ loading: true, answer: null, error: null });
    try { const r = await portalAPI.summarize({ courseId, lectureId: lecture.id }); setState({ loading: false, answer: { response: [r?.summary, ...asList(r?.keyTakeaways).map((k) => `• ${k}`)].filter(Boolean).join('\n'), contextTitle: r?.sourceTitle || lecture.title }, error: null }); }
    catch (error) { setState({ loading: false, answer: null, error }); }
  };
  const unavailable = state.error && [404, 501, 503].includes(state.error.response?.status);
  return (
    <div style={{ display: 'grid', gap: 10 }}>
      <form onSubmit={ask} style={{ display: 'grid', gap: 8 }}>
        <label htmlFor="ai-prompt" className="sp-label">Ask about {lecture ? `“${lecture.title}”` : 'this course'}</label>
        <label>Attach PDF (optional)<input type="file" accept="application/pdf,.pdf" onChange={e => setPdf(e.target.files?.[0] || null)} /></label>
        <textarea id="ai-prompt" className="sp-textarea" style={{ minHeight: 80 }} value={prompt} onChange={(e) => setPrompt(e.target.value)} placeholder="Explain the difference between an index and a primary key." />
        <div className="sp-row">
          <button type="submit" className="sp-btn sp-btn-primary" disabled={state.loading || !prompt.trim()}><Sparkles size={15} aria-hidden="true" />{state.loading ? 'Thinking…' : 'Ask'}</button>
          {lecture && <button type="button" className="sp-btn sp-btn-ghost" onClick={summarize} disabled={state.loading}>Summarise this lecture</button>}
        </div>
      </form>
      {unavailable ? <p className="sp-warning">The AI assistant is not available right now. Your platform admin may have turned it off.</p> : <ErrorNote error={state.error} onRetry={ask} fallback="The assistant could not answer." />}
      {state.answer && (
        <div className="sp-ai-answer" aria-live="polite">
          {state.answer.response || state.answer.answer || 'The assistant returned no text.'}
          {asList(state.answer.suggestedFollowUps).length > 0 && (
            <div className="sp-row" style={{ marginTop: 10 }}>
              {state.answer.suggestedFollowUps.slice(0, 3).map((f) => <button key={f} type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setPrompt(f)}>{f}</button>)}
            </div>
          )}
        </div>
      )}
      <p className="sp-hint">Answers are generated from permitted course content and may be wrong. Check important points with your instructor.</p>
    </div>
  );
}

// Completion criteria & certificate claim (FR-S77, FR-S78).
function CompletionCard({ courseId, percent }) {
  const toast = useToast();
  const status = useAsync(() => portalAPI.completionStatus(courseId), [courseId, Math.round(percent || 0)]);
  const [claiming, setClaiming] = useState(false);
  const claim = async () => {
    setClaiming(true);
    try { const c = await portalAPI.claimCertificate(courseId); toast(`Certificate issued · ID ${c?.certificateCode || ''}`); status.reload(); }
    catch (e) { toast(errorText(e, 'The certificate could not be issued yet.'), 'error'); } finally { setClaiming(false); }
  };
  const s = status.data;
  return (
    <Panel title="Certificate">
      {status.loading && !s ? <Loading rows={2} /> : status.error ? <ErrorNote error={status.error} onRetry={status.reload} fallback="Completion status could not be loaded." /> : s && (
        <div style={{ display: 'grid', gap: 8 }}>
          {s.certificateIssued ? (
            <><span className="sp-pill sp-pill-green">Certificate issued</span><span className="sp-muted sp-small">ID {s.certificateCode} · {fmtDate(s.certificateIssuedAt)}</span></>
          ) : s.eligible ? (
            <><span className="sp-pill sp-pill-green">All criteria met</span><button type="button" className="sp-btn sp-btn-green" onClick={claim} disabled={claiming}>{claiming ? 'Issuing…' : 'Claim certificate'}</button></>
          ) : (
            <>
              <span className="sp-pill sp-pill-yellow">Not yet eligible</span>
              <ul style={{ margin: 0, paddingLeft: 18 }} className="sp-small">
                {s.lessonCriteriaSatisfied === false && <li>Lessons: {fmtPct(s.lessonCompletionPercentage)} of {fmtPct(s.requiredLessonCompletionPercentage)} required</li>}
                {s.quizCriteriaSatisfied === false && <li>Quizzes passed: {s.passedQuizzes} of {s.totalQuizzes}</li>}
                {asList(s.unmetCriteriaReasons).map((r) => <li key={r}>{r}</li>)}
              </ul>
            </>
          )}
          <p className="sp-hint">A platform completion certificate. It is not an accredited degree or credit.</p>
        </div>
      )}
    </Panel>
  );
}
