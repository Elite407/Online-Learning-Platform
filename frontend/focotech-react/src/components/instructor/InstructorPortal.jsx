import React, { createContext, lazy, Suspense, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { Bell, BookOpen, ChartColumn, ClipboardCheck, House, ListChecks, LogOut, Search, UserRound } from 'lucide-react';
import '../student/student.css';
import './instructor.css';
import { useAuth } from '../../context/AuthContext';
import { insAPI } from './instructorApi';
import { errorText } from '../student/studentApi';
import { ToastProvider, Loading, asList, fmtDateTime, go, initials, useAsync, usePortalRoute } from '../student/ui';

const InstructorToolsPage = lazy(() => import('./pages/InstructorToolsPage'));
const DashboardPage = lazy(() => import('./pages/InstructorDashboardPage'));
const CoursesPage = lazy(() => import('./pages/CourseManagementPage'));
const BuilderPage = lazy(() => import('./pages/AssessmentBuilderPage'));
const ReviewPage = lazy(() => import('./pages/AssessmentReviewPage'));
const AnalyticsPage = lazy(() => import('./pages/AnalyticsEarningsPage'));
const ProfilePage = lazy(() => import('./pages/InstructorProfilePage'));

const Ctx = createContext(null);
export const useInstructor = () => useContext(Ctx);

const NAV = [
  { id: 'tools', path: 'tools', label: 'Content & payouts', icon: BookOpen },
  { id: 'overview', path: '', label: 'Dashboard', icon: House },
  { id: 'courses', path: 'courses', label: 'Courses', icon: BookOpen },
  { id: 'assessments', path: 'assessments', label: 'Assessments', icon: ListChecks },
  { id: 'review', path: 'review', label: 'Review & grading', icon: ClipboardCheck },
  { id: 'analytics', path: 'analytics', label: 'Analytics & earnings', icon: ChartColumn },
  { id: 'profile', path: 'profile', label: 'Profile', icon: UserRound },
];

export const STATUS_TONE = {
  PUBLISHED: 'sp-pill-green', DRAFT: '', PENDING_REVIEW: 'sp-pill-yellow', CHANGES_REQUESTED: 'sp-pill-yellow',
  REJECTED: 'sp-pill-red', ARCHIVED: '', UNPUBLISHED: '',
};
export const statusLabel = (s) => (s || 'DRAFT').replace(/_/g, ' ').toLowerCase().replace(/^./, (c) => c.toUpperCase());

export default function InstructorPortal(props) {
  return <ToastProvider><Portal {...props} /></ToastProvider>;
}

function Portal({ onNavigateHome }) {
  const { user, logout } = useAuth();
  const route = usePortalRoute();
  const courses = useAsync(() => insAPI.courses(), []);
  const list = asList(courses.data?.content ?? courses.data);
  const ctx = { user, courses, courseList: list };
  const preview = import.meta.env.VITE_STUDENT_UI_PREVIEW === 'true' || window.__OLP_STUDENT_PREVIEW__ === true || window.__OLP_INSTRUCTOR_PREVIEW__ === true;
  const name = user?.name || 'Instructor';

  return (
    <Ctx.Provider value={ctx}>
      <div className="sp">
        <div className="sp-shell">
          <aside className="sp-side" aria-label="Instructor navigation">
            <button type="button" className="sp-brand" onClick={onNavigateHome} aria-label="Go to the home page">
              <span className="sp-brand-mark" aria-hidden="true">F</span><span>Focotech</span>
            </button>
            <nav className="sp-nav" aria-label="Instructor portal">
              <div className="sp-nav-label">Teach</div>
              {NAV.map(({ id, path, label, icon: Icon }) => (
                <button key={id} type="button" aria-current={route.page === id || (id === 'overview' && !NAV.some((n) => n.id === route.page)) ? 'page' : undefined} onClick={() => go(path)}>
                  <Icon size={18} aria-hidden="true" />{label}
                </button>
              ))}
              {list.length > 0 && <div className="sp-nav-label">My courses</div>}
              {list.slice(0, 6).map((c) => (
                <button key={c.id} type="button" className="sp-hide-mobile" aria-current={route.page === 'courses' && Number(route.params.a) === c.id ? 'page' : undefined} onClick={() => go(`courses/${c.id}`)}>
                  <BookOpen size={16} aria-hidden="true" /><span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{c.title}</span>
                </button>
              ))}
            </nav>
            <div className="sp-side-foot">
              <div className="sp-side-user"><span className="sp-avatar" aria-hidden="true">{initials(name)}</span><div style={{ minWidth: 0 }}><strong>{name}</strong><span>Instructor</span></div></div>
              <button type="button" className="sp-btn sp-btn-ghost" style={{ color: '#f3eee4', borderColor: 'rgba(255,255,255,.18)' }} onClick={logout}><LogOut size={16} aria-hidden="true" /> Sign out</button>
            </div>
          </aside>
          <div className="sp-main">
            {preview && <div className="sp-preview-banner" role="note">UI preview: showing sample responses, not real data. Use the normal app entry for the live API.</div>}
            <div className="sp-top">
              <CourseFinder list={list} />
              <Notifications />
              <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" onClick={logout} aria-label="Sign out" title="Sign out"><LogOut size={18} /></button>
            </div>
            <main className="sp-content">
              <Suspense fallback={<div className="sp-panel"><Loading rows={4} label="Loading page" /></div>}>
                <Pages route={route} />
              </Suspense>
            </main>
          </div>
        </div>
      </div>
    </Ctx.Provider>
  );
}

function Pages({ route }) {
  const { page, params, query } = route;
  const course = query.get('course') ? Number(query.get('course')) : null;
  switch (page) {
    case 'tools': return <InstructorToolsPage />;
    case 'courses': return <CoursesPage courseId={params.a === 'new' ? 'new' : params.a ? Number(params.a) : null} tab={params.b || 'details'} />;
    case 'assessments': return <BuilderPage courseId={course} tab={params.a || 'quizzes'} />;
    case 'review': return <ReviewPage tab={params.a || 'grading'} courseId={course} />;
    case 'analytics': return <AnalyticsPage tab={params.a || 'overview'} courseId={course} />;
    case 'profile': return <ProfilePage />;
    default: return <DashboardPage />;
  }
}

function CourseFinder({ list }) {
  const [q, setQ] = useState(''); const [open, setOpen] = useState(false); const box = useRef(null);
  const hits = useMemo(() => { const n = q.trim().toLowerCase(); return n ? list.filter((c) => `${c.title} ${c.category || ''}`.toLowerCase().includes(n)).slice(0, 8) : []; }, [q, list]);
  useEffect(() => {
    const close = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false); };
    const reset = () => { setOpen(false); setQ(''); };
    document.addEventListener('mousedown', close); window.addEventListener('hashchange', reset);
    return () => { document.removeEventListener('mousedown', close); window.removeEventListener('hashchange', reset); };
  }, []);
  return (
    <div className="sp-search" ref={box} role="search">
      <Search size={17} aria-hidden="true" />
      <label htmlFor="ins-search" className="sr-only">Search your courses</label>
      <input id="ins-search" type="search" placeholder="Search your courses" value={q} autoComplete="off" onChange={(e) => { setQ(e.target.value); setOpen(true); }} onFocus={() => setOpen(true)} onKeyDown={(e) => { if (e.key === 'Escape') setOpen(false); }} />
      {open && q.trim() && (
        <div className="sp-search-results">
          {hits.length === 0 ? <p className="sp-muted sp-small" style={{ padding: 10 }}>None of your courses match “{q}”.</p> : hits.map((c) => (
            <div key={c.id} className="sp-search-row">
              <div><strong>{c.title}</strong><span className="sp-muted sp-small">{statusLabel(c.status)} · {c.enrollmentCount ?? 0} students</span></div>
              <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => go(`courses/${c.id}`)}>Manage</button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

function Notifications() {
  const [open, setOpen] = useState(false); const box = useRef(null);
  const count = useAsync(() => insAPI.unreadCount(), []);
  const list = useAsync(() => insAPI.notifications(), [open], { enabled: open });
  const unread = Number(count.data?.unreadCount ?? count.data?.count ?? 0);
  useEffect(() => { const close = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false); }; document.addEventListener('mousedown', close); return () => document.removeEventListener('mousedown', close); }, []);
  const read = async (n) => { if (!n.read) { try { await insAPI.markRead(n.id); count.reload(); list.reload(); } catch { /* ignore */ } } };
  return (
    <div style={{ position: 'relative' }} ref={box}>
      <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" aria-label={`Notifications${unread ? `, ${unread} unread` : ''}`} aria-expanded={open} onClick={() => setOpen(!open)}>
        <Bell size={18} />{unread > 0 && <span className="sp-badge-dot">{unread > 9 ? '9+' : unread}</span>}
      </button>
      {open && (
        <div className="sp-drawer" role="dialog" aria-label="Notifications">
          <h3 style={{ padding: '4px 6px 8px' }}>Notifications</h3>
          {list.loading && <Loading rows={3} />}
          {list.error && <p className="sp-small" style={{ padding: 8, color: 'var(--sp-red)' }}>{errorText(list.error, 'Notifications could not be loaded.')}</p>}
          {!list.loading && !list.error && asList(list.data).length === 0 && <p className="sp-muted sp-small" style={{ padding: 8 }}>You are all caught up.</p>}
          {asList(list.data).slice(0, 20).map((n) => (
            <button key={n.id} type="button" className="sp-notif" data-unread={!n.read} onClick={() => read(n)} style={{ width: '100%', border: 0, textAlign: 'left', cursor: 'pointer' }}>
              <strong style={{ fontSize: 13 }}>{n.title}</strong><span className="sp-small">{n.message}</span><span className="sp-muted sp-small">{fmtDateTime(n.createdAt)}</span>
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
