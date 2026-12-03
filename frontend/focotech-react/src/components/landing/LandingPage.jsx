import React, { useEffect, useMemo, useRef, useState } from 'react';
import { BadgeCheck, BookOpen, Search, Star, X } from 'lucide-react';
import api from '../../services/api';
import './landing.css';

// Page 1 — public landing (FR-P01–P05). Content comes from public endpoints only:
//   GET /courses?search=   published catalog (PublicCourseResponse[])
//   GET /certificates/verify/{code}   public certificate check
// No platform-wide stats or reviews endpoint exists, so the page shows none.

const TONES = ['blue', 'yellow', 'green', 'ink'];
const money = (v) => (v == null ? null : new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(Number(v)));
const priceOf = (c) => (c.isFree || Number(c.finalPayableAmount ?? c.price) === 0 ? 'Free' : money(c.finalPayableAmount ?? c.price));
const teacherOf = (c) => c.instructorName || c.instructors?.[0]?.name || null;
const reduceMotion = () => typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;

function useCatalog(search) {
  const [state, setState] = useState({ loading: true, error: null, data: [] });
  const [tick, setTick] = useState(0);
  useEffect(() => {
    let alive = true;
    setState((s) => ({ ...s, loading: true, error: null }));
    const t = setTimeout(() => {
      api.get('/courses', { params: search ? { search } : undefined })
        .then((r) => alive && setState({ loading: false, error: null, data: Array.isArray(r.data) ? r.data : r.data?.content || [] }))
        .catch((e) => alive && setState({ loading: false, error: e, data: [] }));
    }, search ? 250 : 0);
    return () => { alive = false; clearTimeout(t); };
  }, [search, tick]);
  return { ...state, reload: () => setTick((x) => x + 1) };
}

export default function LandingPage({ isAuthenticated, user, onSignIn, onSignUp, onTeach, onDashboard, onLogout, onOpenCourse }) {
  const [query, setQuery] = useState('');
  const [search, setSearch] = useState('');
  const all = useCatalog('');
  const found = useCatalog(search);
  const catalogRef = useRef(null);
  const [menu, setMenu] = useState(false);

  useEffect(() => { const t = setTimeout(() => setSearch(query.trim()), 200); return () => clearTimeout(t); }, [query]);
  const submit = (e) => { e.preventDefault(); setSearch(query.trim()); catalogRef.current?.scrollIntoView({ behavior: reduceMotion() ? 'auto' : 'smooth', block: 'start' }); };
  const jump = (id) => { setMenu(false); document.getElementById(id)?.scrollIntoView({ behavior: reduceMotion() ? 'auto' : 'smooth', block: 'start' }); };

  return (
    <div className="lp">
      <a className="lp-skip" href="#lp-main">Skip to content</a>
      <header className="lp-nav">
        <a className="lp-brand" href="#" aria-label="Focotech home"><span className="lp-mark" aria-hidden="true">F</span>Focotech</a>
        <nav aria-label="Main" className={`lp-links ${menu ? 'is-open' : ''}`}>
          <button type="button" onClick={() => jump('lp-catalog')}>Courses</button>
          <button type="button" onClick={() => jump('lp-how')}>How it works</button>
          <button type="button" onClick={() => jump('lp-teach')}>Teach</button>
          <button type="button" onClick={() => jump('lp-verify')}>Verify a certificate</button>
          {menu && !isAuthenticated && <button type="button" onClick={onSignIn}>Sign in</button>}
        </nav>
        <div className="lp-actions">
          {isAuthenticated ? (
            <>
              <button type="button" className="lp-btn lp-btn-quiet" onClick={onLogout}>Sign out</button>
              <button type="button" className="lp-btn lp-btn-ink" onClick={onDashboard}>Open {user?.role === 'instructor' ? 'teaching' : user?.role === 'admin' ? 'admin' : 'my learning'}</button>
            </>
          ) : (
            <>
              <button type="button" className="lp-btn lp-btn-quiet" onClick={onSignIn}>Sign in</button>
              <button type="button" className="lp-btn lp-btn-ink" onClick={onSignUp}>Create account</button>
            </>
          )}
          <button type="button" className="lp-menu" aria-expanded={menu} aria-label={menu ? 'Close menu' : 'Open menu'} onClick={() => setMenu(!menu)}>{menu ? <X size={20} /> : <span aria-hidden="true" className="lp-burger" />}</button>
        </div>
      </header>

      <main id="lp-main">
        <section className="lp-hero" aria-labelledby="lp-title">
          <div className="lp-hero-copy">
            <h1 id="lp-title">Courses you finish. Certificates anyone can check.</h1>
            <p className="lp-lede">Structured tech courses with lessons, quizzes and exams, and progress you can see topic by topic. Finish one and you get a certificate with a public verification code.</p>
            <form className="lp-search" role="search" onSubmit={submit}>
              <Search size={20} aria-hidden="true" />
              <label htmlFor="lp-q" className="lp-sr">Search courses</label>
              <input id="lp-q" type="search" placeholder="What do you want to learn?" value={query} onChange={(e) => setQuery(e.target.value)} autoComplete="off" />
              <button type="submit" className="lp-btn lp-btn-blue">Find courses</button>
            </form>
          </div>
          <FolderStack state={all} onOpenCourse={onOpenCourse} />
        </section>

        <section id="lp-catalog" ref={catalogRef} className="lp-drawer" aria-labelledby="lp-cat-title">
          <div className="lp-drawer-head">
            <h2 id="lp-cat-title">{search ? <>Folders matching<br />“{search}”</> : <>Pull out<br />a folder.</>}</h2>
            <div className="lp-drawer-meta">
              {!found.loading && !found.error && <p><b>{found.data.length}</b>{found.data.length === 1 ? ' published course' : ' published courses'}</p>}
              {search && <button type="button" className="lp-link lp-link-light" onClick={() => { setQuery(''); setSearch(''); }}>Show every course</button>}
            </div>
          </div>
          <Catalog state={found} search={search} onOpenCourse={onOpenCourse} onClear={() => { setQuery(''); setSearch(''); }} />
        </section>

        <Journey />

        <section id="lp-teach" className="lp-teach" aria-labelledby="lp-teach-title">
          <h2 id="lp-teach-title" className="lp-teach-title">Teach<br />what you<br />know.</h2>
          <div className="lp-teach-side">
            <p>Build a course, send it for review, then watch who is learning, where they get stuck and what you have earned.</p>
            <button type="button" className="lp-btn lp-btn-yellow lp-btn-lg" onClick={isAuthenticated ? onDashboard : onTeach}>{isAuthenticated && user?.role === 'instructor' ? 'Open teaching' : 'Apply to teach'}</button>
          </div>
          <ul className="lp-bento" aria-label="What instructors get">
            <li className="lp-tile lp-tile-build"><b>Curriculum builder</b><span>Modules, sections and lessons. Schedule releases, attach materials, reorder anything.</span><TreeArt /></li>
            <li className="lp-tile lp-tile-test"><b>Quizzes and exams</b><span>Six question types, a versioned bank and randomised exam sets.</span><span className="lp-qtypes" aria-hidden="true">{['MCQ', 'Multi', 'T/F', '123', 'Short', 'Essay'].map((t) => <i key={t}>{t}</i>)}</span></li>
            <li className="lp-tile lp-tile-grade"><b>Grading with a record</b><span>Change a mark and the old one stays, with your reason.</span><span className="lp-marks" aria-hidden="true"><s>3/5</s><em>4/5</em></span></li>
            <li className="lp-tile lp-tile-pay"><b>Analytics and payouts</b><span>Enrolment trends, most-missed topics, earnings per course and withdrawals to bank or UPI.</span><BarsArt /></li>
          </ul>
        </section>

        <Verify />
      </main>

      <footer className="lp-foot">
        <div className="lp-foot-row">
          <p>Focotech certificates confirm completion of a course on this platform. They are not degrees or accredited qualifications.</p>
          <nav aria-label="Footer" className="lp-foot-links">
            <button type="button" onClick={() => jump('lp-catalog')}>Courses</button>
            <button type="button" onClick={() => jump('lp-teach')}>Teach</button>
            <button type="button" onClick={() => jump('lp-verify')}>Verify a certificate</button>
            <button type="button" onClick={isAuthenticated ? onDashboard : onSignIn}>{isAuthenticated ? 'Open my account' : 'Sign in'}</button>
          </nav>
        </div>
        <div className="lp-wordmark" aria-hidden="true">Focotech</div>
        <span className="lp-copy">© {new Date().getFullYear()} Focotech</span>
      </footer>
    </div>
  );
}

// The hero's one memorable thing: real courses as fanned folders.
function FolderStack({ state, onOpenCourse }) {
  const picks = state.data.slice(0, 4);
  return (
    <div className={`lp-stack ${state.loading ? 'is-loading' : 'is-ready'}`} aria-label="Featured courses">
      {state.loading && TONES.map((t, i) => <div key={t} className={`lp-folder lp-${t} lp-f${i}`} aria-hidden="true"><span className="lp-tab" /><div className="lp-folder-body"><span className="lp-ghost" /><span className="lp-ghost lp-ghost-s" /></div></div>)}
      {!state.loading && picks.length === 0 && (
        <div className="lp-folder lp-ink lp-f0 lp-folder-empty"><span className="lp-tab" /><div className="lp-folder-body"><strong>{state.error ? 'Courses could not be loaded' : 'New courses are on the way'}</strong><span>{state.error ? 'Check your connection and reload the page.' : 'Published courses will appear here.'}</span></div></div>
      )}
      {!state.loading && picks.map((c, i) => (
        <button key={c.id} type="button" className={`lp-folder lp-${TONES[i % 4]} lp-f${i}`} style={{ zIndex: 10 - i }} onClick={() => onOpenCourse?.(c.id)} aria-label={`${c.title}, ${priceOf(c)}. View course`}>
          <span className="lp-tab" aria-hidden="true" />
          <span className="lp-folder-body">
            <strong>{c.title}</strong>
            {teacherOf(c) && <span>with {teacherOf(c)}</span>}
            <span className="lp-folder-foot"><span>{c.totalLectures ? `${c.totalLectures} lessons` : 'New'}</span><b>{priceOf(c)}</b></span>
          </span>
        </button>
      ))}
    </div>
  );
}

const TABS3 = ['l', 'c', 'r'];
function Catalog({ state, search, onOpenCourse, onClear }) {
  if (state.loading && !state.data.length) return <div className="lp-files" aria-busy="true">{[0, 1, 2].map((i) => <div key={i} className={`lp-file lp-file-ghost lp-tab-${TABS3[i]}`}><span className="lp-file-tab" /></div>)}</div>;
  if (state.error) return <div className="lp-note" role="alert"><p>The course list could not be loaded. Check your connection, then try again.</p><button type="button" className="lp-btn lp-btn-yellow" onClick={state.reload}>Try again</button></div>;
  if (!state.data.length) return <div className="lp-note"><p>{search ? `No published course matches “${search}”. Try a shorter word, like “java” or “design”.` : 'No courses are published yet.'}</p>{search && <button type="button" className="lp-btn lp-btn-yellow" onClick={onClear}>Show all courses</button>}</div>;
  return (
    <ul className="lp-files">
      {state.data.map((c, i) => (
        <li key={c.id} className={`lp-tab-${TABS3[i % 3]}`}>
          <button type="button" className={`lp-file lp-${TONES[i % 4] === 'ink' ? 'paper' : TONES[i % 4]}`} onClick={() => onOpenCourse?.(c.id)}>
            <span className="lp-file-tab" aria-hidden="true"><span>{priceOf(c)}</span></span>
            <span className="lp-file-title">{c.title}</span>
            {teacherOf(c) && <span className="lp-file-by">with {teacherOf(c)}</span>}
            {c.description && <span className="lp-file-desc">{c.description}</span>}
            <span className="lp-file-foot">
              <span className="lp-file-facts">
                {c.totalLectures > 0 && <span><BookOpen size={15} aria-hidden="true" />{c.totalLectures} lessons</span>}
                {c.totalReviews > 0 && c.averageRating != null && <span><Star size={15} aria-hidden="true" />{Number(c.averageRating).toFixed(1)} from {c.totalReviews}</span>}
              </span>
              {c.enrolled ? <span className="lp-pill">Enrolled</span> : <span className="lp-file-open">Open folder</span>}
            </span>
          </button>
        </li>
      ))}
    </ul>
  );
}

// The course journey as the student's own progress bar; fills once when scrolled into view.
const STEPS = [
  ['Enrol', 'Free courses open at once. Paid ones show the full price, tax included, before you pay by card, UPI, wallet or subscription.'],
  ['Learn', 'Modules and lessons at your own pace. Your dashboard shows what is done, what is next and which topics need practice.'],
  ['Get tested fairly', 'Quizzes and timed exams are marked by the server. Report a question that looks wrong and fixes reach every attempt.'],
  ['Earn the certificate', 'Meet the instructor’s completion rules and claim a certificate with its own public verification code.'],
];
function Journey() {
  const ref = useRef(null); const [on, setOn] = useState(false);
  useEffect(() => {
    if (reduceMotion() || typeof IntersectionObserver === 'undefined') { setOn(true); return undefined; }
    const io = new IntersectionObserver(([e]) => { if (e.isIntersecting) { setOn(true); io.disconnect(); } }, { threshold: 0.35 });
    if (ref.current) io.observe(ref.current);
    return () => io.disconnect();
  }, []);
  return (
    <section id="lp-how" ref={ref} className={`lp-journey ${on ? 'is-on' : ''}`} aria-labelledby="lp-how-title">
      <h2 id="lp-how-title">From zero<br />to verified.</h2>
      <div className="lp-meter" aria-hidden="true">
        {STEPS.map((s, i) => <span key={s[0]} className={`lp-seg lp-seg-${i}`}><i /></span>)}
        <span className="lp-seal"><BadgeCheck size={34} /></span>
      </div>
      <ol className="lp-journey-steps">
        {STEPS.map(([t, d], i) => (
          <li key={t}><span className="lp-pct">{(i + 1) * 25}%</span><strong>{t}</strong><span>{d}</span></li>
        ))}
      </ol>
    </section>
  );
}

const TreeArt = () => (
  <span className="lp-tree" aria-hidden="true">
    <i className="lp-t0" /><i className="lp-t1" /><i className="lp-t2" /><i className="lp-t2" /><i className="lp-t1" /><i className="lp-t2" />
  </span>
);
const BarsArt = () => <span className="lp-barsart" aria-hidden="true">{[38, 52, 46, 70, 64, 88, 100].map((h, i) => <i key={i} style={{ height: `${h}%` }} />)}</span>;

function Verify() {
  const [code, setCode] = useState(() => new URLSearchParams(window.location.search).get('code') || ''); const [state, setState] = useState({ status: 'idle' });
  const runCheck = async (rawCode) => {
    const c = (rawCode ?? '').trim().toUpperCase();
    if (!/^[A-Z0-9-]{6,40}$/.test(c)) { setState({ status: 'invalid' }); return; }
    setState({ status: 'loading' });
    try { const r = await api.get(`/certificates/verify/${encodeURIComponent(c)}`); setState({ status: r.data?.valid === false ? 'revoked' : 'valid', cert: r.data, code: c }); }
    catch (err) { setState({ status: err.response?.status === 404 ? 'notfound' : 'error' }); }
  };
  const check = async (e) => {
    e.preventDefault();
    await runCheck(code);
  };
  useEffect(() => {
    const initialCode = new URLSearchParams(window.location.search).get('code') || '';
    if (window.location.pathname === '/certificates/verify' || initialCode) {
      document.getElementById('lp-verify')?.scrollIntoView({ behavior: 'smooth' });
      if (initialCode.trim()) {
        runCheck(initialCode);
      }
    }
  }, []);
  const cert = state.cert; const ok = state.status === 'valid';
  const apiBase = (api.defaults.baseURL || '/api').replace(/\/+$/, '');
  const pdfDownloadUrl = ok && state.code ? `${apiBase}/certificates/${encodeURIComponent(state.code)}/download` : null;
  const when = useMemo(() => (cert?.issuedAt || cert?.issueDate ? new Date(cert.issuedAt || cert.issueDate).toLocaleDateString('en-IN', { day: 'numeric', month: 'long', year: 'numeric' }) : null), [cert]);
  const msg = {
    revoked: ['This certificate is no longer valid.', 'It was issued but has since been revoked.'],
    notfound: ['No certificate has this code.', 'Check it for typos, including the dashes.'],
    invalid: ['That doesn’t look like a certificate code.', 'Codes use letters, numbers and dashes, like OLP-7F3K-92QD.'],
    error: ['The check didn’t go through.', 'Try again in a moment.'],
  }[state.status];
  return (
    <section id="lp-verify" className="lp-verify" aria-labelledby="lp-verify-title">
      <div className="lp-verify-copy">
        <h2 id="lp-verify-title">Is it real?<br />Check in one line.</h2>
        <p>Employers and schools can confirm any Focotech certificate. Type the code printed on it.</p>
      </div>
      <div className={`lp-cert ${ok ? 'is-valid' : ''} ${msg ? 'is-bad' : ''}`}>
        <div className="lp-cert-inner">
          <span className="lp-cert-kicker">Certificate of completion</span>
          <strong className="lp-cert-name">{ok ? (cert.studentName || cert.learnerName) : 'Learner name'}</strong>
          <span className="lp-cert-line">{ok ? <>completed <b>{cert.courseTitle || cert.courseName}</b>{when ? <> on {when}</> : null}</> : 'appears here once the code checks out'}</span>
          <form className="lp-cert-form" onSubmit={check}>
            <label htmlFor="lp-code">Certificate code</label>
            <div className="lp-verify-row">
              <input id="lp-code" value={code} onChange={(e) => { setCode(e.target.value); if (state.status !== 'idle') setState({ status: 'idle' }); }} placeholder="OLP-XXXX-XXXX" autoComplete="off" spellCheck="false" />
              <button type="submit" className="lp-btn lp-btn-ink" disabled={state.status === 'loading'}>{state.status === 'loading' ? 'Checking…' : 'Check'}</button>
            </div>
          </form>
          <div aria-live="polite" className="lp-cert-status">
            {ok && <p className="lp-sr">Valid certificate. {cert.studentName || cert.learnerName} completed {cert.courseTitle || cert.courseName}{when ? ` on ${when}` : ''}.</p>}
            {pdfDownloadUrl && <p style={{ marginTop: 10 }}><a className="lp-btn lp-btn-ink" href={pdfDownloadUrl} target="_blank" rel="noreferrer" download={`certificate-${state.code}.pdf`}>Download PDF</a></p>}
            {msg && <p className="lp-cert-msg"><strong>{msg[0]}</strong> {msg[1]}</p>}
          </div>
        </div>
        <span className="lp-stamp" aria-hidden="true"><BadgeCheck size={28} />Verified</span>
      </div>
    </section>
  );
}
