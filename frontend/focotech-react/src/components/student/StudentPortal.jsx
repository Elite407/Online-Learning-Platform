import React, { createContext, lazy, Suspense, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { Award, Bell, ChartColumn, CreditCard, House, LogOut, Search, UserRound, BookOpen } from 'lucide-react';
import './student.css';
import { useAuth } from '../../context/AuthContext';
import RazorpayPaymentModal from '../RazorpayPaymentModal';
import { portalAPI, errorText } from './studentApi';
import { ToastProvider, useToast, useAsync, asList, go, usePortalRoute, initials, fmtDateTime, Loading } from './ui';

const LearningToolsPage = lazy(() => import('./pages/LearningToolsPage'));
const DashboardPage = lazy(() => import('./pages/DashboardPage'));
const CourseWorkspacePage = lazy(() => import('./pages/CourseWorkspacePage'));
const AssessmentPage = lazy(() => import('./pages/AssessmentPage'));
const ResultsPage = lazy(() => import('./pages/ResultsPage'));
const BillingPage = lazy(() => import('./pages/BillingPage'));
const ProfilePage = lazy(() => import('./pages/ProfilePage'));
const CertificatesPage = lazy(() => import('./pages/CertificatesPage'));

const PortalContext = createContext(null);
export const usePortal = () => useContext(PortalContext);

const NAV = [
  { id: 'tools', path: 'tools', label: 'Learning tools', icon: BookOpen },
  { id: 'overview', path: '', label: 'Dashboard', icon: House },
  { id: 'results', path: 'results', label: 'Results', icon: ChartColumn },
  { id: 'certificates', path: 'certificates', label: 'Certificates', icon: Award },
  { id: 'billing', path: 'billing', label: 'Billing', icon: CreditCard },
  { id: 'profile', path: 'profile', label: 'Profile', icon: UserRound },
];

export default function StudentPortal(props) {
  return <ToastProvider><Portal {...props} /></ToastProvider>;
}

function Portal({ onNavigateHome }) {
  const { user, logout } = useAuth();
  const toast = useToast();
  const route = usePortalRoute();
  const courses = useAsync(() => portalAPI.myCourses(), []);
  const [paymentCourse, setPaymentCourse] = useState(null);
  const [billingRevision, setBillingRevision] = useState(0);
  const enrolledIds = useMemo(() => new Set(asList(courses.data).map((c) => Number(c.courseId))), [courses.data]);

  // Paid enrolment: confirmed only after the gateway succeeds (FR-S08, FR-PG04).
  const startEnrollment = useCallback(async (course) => {
    const id = course.courseId || course.id;
    try {
      const price = await portalAPI.coursePrice(id);
      setPaymentCourse({ id, title: course.title, price: Number(price.amount) });
    } catch (error) {
      const status = error.response?.status;
      toast(status === 401 || status === 403
        ? 'Your session may have expired or this account cannot purchase. Sign in with a student account and try again.'
        : errorText(error, 'Could not load the current price. Try again.'), 'error');
    }
  }, [toast]);

  // Stripe Checkout returns with ?stripe_session_id=… (kept from the old dashboard).
  useEffect(() => {
    let sessionId = null;
    const sp = new URLSearchParams(window.location.search);
    sessionId = sp.get('stripe_session_id') || sp.get('session_id');
    if (!sessionId && window.location.hash.includes('?')) {
      const hp = new URLSearchParams(window.location.hash.split('?')[1]);
      sessionId = hp.get('stripe_session_id') || hp.get('session_id');
    }
    if (!sessionId) return;
    toast('Confirming your Stripe payment…');
    portalAPI.verifyStripeSession(sessionId)
      .then((res) => toast(`Payment confirmed. Invoice ${res?.invoiceNumber || 'issued'}. The course is now in your dashboard.`))
      .catch((e) => toast(errorText(e, 'We could not confirm the Stripe payment yet. Check Billing → Purchases.'), 'error'))
      .finally(() => {
        window.history.replaceState({}, document.title, `${window.location.origin}${window.location.pathname}#dashboard`);
        courses.reload(); setBillingRevision((r) => r + 1);
      });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const ctx = { user, courses, enrolledIds, startEnrollment, billingRevision, bumpBilling: () => setBillingRevision((r) => r + 1) };
  const active = ['course', 'assessments', 'attempt'].includes(route.page) ? 'overview' : route.page;
  const displayName = user?.name || 'Student';
  const preview = import.meta.env.VITE_STUDENT_UI_PREVIEW === 'true' || window.__OLP_STUDENT_PREVIEW__ === true;

  return (
    <PortalContext.Provider value={ctx}>
      <div className="sp" data-page={active}>
        <div className="sp-shell">
          <aside className="sp-side" aria-label="Student navigation">
            <button type="button" className="sp-brand" onClick={onNavigateHome} aria-label="Go to the home page">
              <span className="sp-brand-mark" aria-hidden="true">F</span><span>Focotech</span>
            </button>
            <nav className="sp-nav" aria-label="Student portal">
              <div className="sp-nav-label">Learn</div>
              {NAV.map(({ id, path, label, icon: Icon }) => (
                <button key={id} type="button" aria-current={active === id ? 'page' : undefined} onClick={() => go(path)}>
                  <Icon size={18} aria-hidden="true" />{label}
                </button>
              ))}
              {asList(courses.data).length > 0 && <div className="sp-nav-label">My courses</div>}
              {asList(courses.data).slice(0, 6).map((c) => (
                <button key={c.courseId} type="button" className="sp-hide-mobile"
                  aria-current={route.page === 'course' && Number(route.params.a) === Number(c.courseId) ? 'page' : undefined}
                  onClick={() => go(`course/${c.courseId}`)}>
                  <BookOpen size={16} aria-hidden="true" />
                  <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{c.title}</span>
                </button>
              ))}
            </nav>
            <div className="sp-side-foot">
              <div className="sp-side-user">
                <span className="sp-avatar" aria-hidden="true">{initials(displayName)}</span>
                <div style={{ minWidth: 0 }}><strong>{displayName}</strong><span>Student</span></div>
              </div>
              <button type="button" className="sp-btn sp-btn-ghost" style={{ color: '#f3eee4', borderColor: 'rgba(255,255,255,.18)' }} onClick={logout}>
                <LogOut size={16} aria-hidden="true" /> Sign out
              </button>
            </div>
          </aside>

          <div className="sp-main">
            {preview && <div className="sp-preview-banner" role="note">UI preview: showing sample responses, not real student data. Turn off the preview entry to use the live API.</div>}
            <div className="sp-top">
              <CourseSearch enrolledIds={enrolledIds} onEnroll={startEnrollment} />
              <NotificationsBell />
              <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" onClick={logout} aria-label="Sign out" title="Sign out"><LogOut size={18} /></button>
            </div>
            <main className="sp-content" id="student-main">
              <Suspense fallback={<div className="sp-panel"><Loading rows={4} label="Loading page" /></div>}>
                <PageSwitch route={route} />
              </Suspense>
            </main>
          </div>
        </div>

        {paymentCourse && (
          <RazorpayPaymentModal
            isOpen={!!paymentCourse}
            course={paymentCourse}
            onClose={() => setPaymentCourse(null)}
            onSuccess={(tx) => {
              const title = paymentCourse?.title;
              setPaymentCourse(null);
              toast(`Payment confirmed. You are enrolled in “${title}”. Invoice ${tx?.invoiceNumber || 'issued'}.`);
              courses.reload(); setBillingRevision((r) => r + 1);
            }}
          />
        )}
      </div>
    </PortalContext.Provider>
  );
}

function PageSwitch({ route }) {
  const { page, params, query } = route;
  switch (page) {
    case 'tools': return <LearningToolsPage />;
    case 'course': return <CourseWorkspacePage courseId={Number(params.a)} lectureId={query.get('lecture') ? Number(query.get('lecture')) : null} />;
    case 'assessments': return <AssessmentPage courseId={Number(params.a)} />;
    case 'attempt': return <AssessmentPage kind={params.a} assessmentId={Number(params.b)} courseId={query.get('course') ? Number(query.get('course')) : null} />;
    case 'results': return <ResultsPage initialCourseId={query.get('course') ? Number(query.get('course')) : null} initialTab={query.get('tab') || 'history'} />;
    case 'billing': return <BillingPage tab={params.a || 'purchases'} />;
    case 'certificates': return <CertificatesPage />;
    case 'profile': return <ProfilePage />;
    default: return <DashboardPage />;
  }
}

// ---------------------------------------------------------------------------
// Navbar course search (FR-S05). Enrolled courses open the workspace; others
// go through the existing priced checkout.
// ---------------------------------------------------------------------------
function CourseSearch({ enrolledIds, onEnroll }) {
  const [q, setQ] = useState('');
  const [open, setOpen] = useState(false);
  const [state, setState] = useState({ loading: false, items: [], error: null });
  const box = useRef(null);

  useEffect(() => {
    if (!q.trim()) { setState({ loading: false, items: [], error: null }); return undefined; }
    setState((s) => ({ ...s, loading: true }));
    const t = setTimeout(() => {
      portalAPI.catalog(q.trim())
        .then((list) => {
          const needle = q.trim().toLowerCase();
          const items = asList(list).filter((c) => `${c.title} ${c.category || ''} ${c.description || ''}`.toLowerCase().includes(needle));
          setState({ loading: false, items: items.slice(0, 8), error: null });
        })
        .catch((error) => setState({ loading: false, items: [], error }));
    }, 250);
    return () => clearTimeout(t);
  }, [q]);

  useEffect(() => {
    const close = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false); };
    const reset = () => { setOpen(false); setQ(''); };
    document.addEventListener('mousedown', close);
    window.addEventListener('hashchange', reset);
    return () => { document.removeEventListener('mousedown', close); window.removeEventListener('hashchange', reset); };
  }, []);

  return (
    <div className="sp-search" ref={box} role="search">
      <Search size={17} aria-hidden="true" />
      <label htmlFor="sp-course-search" className="sr-only">Search courses</label>
      <input id="sp-course-search" type="search" placeholder="Search courses" value={q} autoComplete="off"
        onChange={(e) => { setQ(e.target.value); setOpen(true); }} onFocus={() => setOpen(true)}
        onKeyDown={(e) => { if (e.key === 'Escape') setOpen(false); }}
        aria-expanded={open && !!q} aria-controls="sp-search-results" />
      {open && q.trim() && (
        <div className="sp-search-results" id="sp-search-results">
          {state.loading && <p className="sp-muted sp-small" style={{ padding: 10 }}>Searching…</p>}
          {state.error && <p className="sp-small" style={{ padding: 10, color: 'var(--sp-red)' }}>{errorText(state.error)}</p>}
          {!state.loading && !state.error && state.items.length === 0 && <p className="sp-muted sp-small" style={{ padding: 10 }}>No published courses match “{q}”.</p>}
          {state.items.map((c) => {
            const enrolled = enrolledIds.has(Number(c.id));
            return (
              <div key={c.id} className="sp-search-row">
                <div>
                  <strong>{c.title}</strong>
                  <span className="sp-muted sp-small">{c.category || 'Course'}{c.instructors?.[0]?.name ? ` · ${c.instructors[0].name}` : ''}</span>
                </div>
                {enrolled
                  ? <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => { setOpen(false); go(`course/${c.id}`); }}>Open</button>
                  : <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => { setOpen(false); onEnroll(c); }}>{c.isFree ? 'Enroll' : 'Buy'}</button>}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

// ---------------------------------------------------------------------------
// Notifications drawer (FR-S44, FR-S55, FR-S65) — shared, not a page.
// ---------------------------------------------------------------------------
function NotificationsBell() {
  const [open, setOpen] = useState(false);
  const count = useAsync(() => portalAPI.unreadCount(), []);
  const list = useAsync(() => portalAPI.notifications(), [open], { enabled: open });
  const box = useRef(null);
  const unread = Number(count.data?.unreadCount ?? count.data?.count ?? 0);

  useEffect(() => {
    const close = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false); };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  const markAll = async () => { try { await portalAPI.markAllRead(); count.reload(); list.reload(); } catch { /* shown by list state */ } };
  const openItem = async (n) => {
    if (!n.isRead) { try { await portalAPI.markRead(n.id); count.reload(); list.reload(); } catch { /* ignore */ } }
    if (n.courseId) go(`course/${n.courseId}`);
    setOpen(false);
  };

  return (
    <div style={{ position: 'relative' }} ref={box}>
      <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" aria-label={`Notifications${unread ? `, ${unread} unread` : ''}`} aria-expanded={open} onClick={() => setOpen(!open)}>
        <Bell size={18} />
        {unread > 0 && <span className="sp-badge-dot">{unread > 9 ? '9+' : unread}</span>}
      </button>
      {open && (
        <div className="sp-drawer" role="dialog" aria-label="Notifications">
          <div className="sp-between" style={{ padding: '4px 6px 8px' }}>
            <h3>Notifications</h3>
            {unread > 0 && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={markAll}>Mark all read</button>}
          </div>
          {list.loading && <Loading rows={3} />}
          {list.error && <p className="sp-small" style={{ padding: 8, color: 'var(--sp-red)' }}>{errorText(list.error, 'Notifications could not be loaded.')}</p>}
          {!list.loading && !list.error && asList(list.data).length === 0 && <p className="sp-muted sp-small" style={{ padding: 8 }}>You are all caught up.</p>}
          {asList(list.data).slice(0, 20).map((n) => (
            <button key={n.id} type="button" className="sp-notif" data-unread={!n.isRead} onClick={() => openItem(n)} style={{ width: '100%', border: 0, textAlign: 'left', cursor: 'pointer' }}>
              <strong style={{ fontSize: 13 }}>{n.title}</strong>
              <span className="sp-small">{n.message}</span>
              <span className="sp-muted sp-small">{n.courseTitle ? `${n.courseTitle} · ` : ''}{fmtDateTime(n.createdAt)}</span>
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
