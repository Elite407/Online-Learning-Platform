import React, { lazy, Suspense } from 'react';
import { BadgeCheck, BookOpen, CreditCard, House, LogOut, Settings, ShieldAlert, Tag, Users } from 'lucide-react';
import '../student/student.css';
import '../instructor/instructor.css';
import './admin.css';
import { useAuth } from '../../context/AuthContext';
import { Loading, ToastProvider, go, initials, usePortalRoute } from '../student/ui';

// Admin portal (pages 18–25 of the 25-page plan). Same shell, components and routing as the
// student and instructor portals: #dashboard/<page>/<tab>.
const OverviewPage = lazy(() => import('./pages/AdminOverviewPage'));
const PeoplePage = lazy(() => import('./pages/PeoplePage'));
const ApprovalsPage = lazy(() => import('./pages/ApprovalsPage'));
const CoursesPage = lazy(() => import('./pages/CourseGovernancePage'));
const SafetyPage = lazy(() => import('./pages/SafetyPage'));
const PaymentsPage = lazy(() => import('./pages/PaymentsPage'));
const PricingPage = lazy(() => import('./pages/PricingPage'));
const PlatformPage = lazy(() => import('./pages/PlatformPage'));

export const ADMIN_NAV = [
  ['Run the platform', [
    { id: 'overview', path: '', label: 'Overview', icon: House },
    { id: 'people', path: 'people', label: 'People & roles', icon: Users },
    { id: 'approvals', path: 'approvals', label: 'Approvals', icon: BadgeCheck },
    { id: 'courses', path: 'courses', label: 'Courses', icon: BookOpen },
    { id: 'safety', path: 'safety', label: 'Exams & safety', icon: ShieldAlert },
  ]],
  ['Money', [
    { id: 'payments', path: 'payments', label: 'Payments & payouts', icon: CreditCard },
    { id: 'pricing', path: 'pricing', label: 'Pricing & promotions', icon: Tag },
  ]],
  ['System', [
    { id: 'platform', path: 'platform', label: 'Platform & audit', icon: Settings },
  ]],
];
const ALL = ADMIN_NAV.flatMap(([, items]) => items);

export default function AdminPortal(props) {
  return <ToastProvider><Portal {...props} /></ToastProvider>;
}

function Portal({ onNavigateHome }) {
  const { user, logout } = useAuth();
  const route = usePortalRoute();
  const name = user?.name || 'Administrator';
  const roleName = user?.role === 'sub_admin' ? 'Sub-admin' : 'Admin';
  const current = ALL.some((n) => n.id === route.page) ? route.page : 'overview';
  const preview = window.__OLP_ADMIN_PREVIEW__ === true;
  const signOut = () => { logout(); onNavigateHome?.(); };

  return (
    <div className="sp sp-admin">
      <div className="sp-shell">
        <aside className="sp-side" aria-label="Admin navigation">
          <button type="button" className="sp-brand" onClick={onNavigateHome} aria-label="Go to the home page">
            <span className="sp-brand-mark" aria-hidden="true">F</span><span>Focotech</span>
          </button>
          <nav className="sp-nav" aria-label="Admin portal">
            {ADMIN_NAV.map(([group, items]) => (
              <React.Fragment key={group}>
                <div className="sp-nav-label">{group}</div>
                {items.map(({ id, path, label, icon: Icon }) => (
                  <button key={id} type="button" aria-current={current === id ? 'page' : undefined} onClick={() => go(path)}>
                    <Icon size={18} aria-hidden="true" />{label}
                  </button>
                ))}
              </React.Fragment>
            ))}
          </nav>
          <div className="sp-side-foot">
            <div className="sp-side-user"><span className="sp-avatar" aria-hidden="true">{initials(name)}</span><div style={{ minWidth: 0 }}><strong>{name}</strong><span>{roleName}</span></div></div>
            <button type="button" className="sp-btn sp-btn-ghost" style={{ color: '#f3eee4', borderColor: 'rgba(255,255,255,.18)' }} onClick={signOut}><LogOut size={16} aria-hidden="true" /> Sign out</button>
          </div>
        </aside>
        <div className="sp-main">
          {preview && <div className="sp-preview-banner" role="note">UI preview: showing sample responses, not real data. Use the normal app entry for the live API.</div>}
          <main className="sp-content">
            <Suspense fallback={<div className="sp-panel"><Loading rows={4} label="Loading page" /></div>}>
              <Pages route={route} page={current} />
            </Suspense>
          </main>
        </div>
      </div>
    </div>
  );
}

function Pages({ route, page }) {
  const tab = route.params.a || '';
  switch (page) {
    case 'people': return <PeoplePage tab={tab} />;
    case 'approvals': return <ApprovalsPage tab={tab} />;
    case 'courses': return <CoursesPage tab={tab} />;
    case 'safety': return <SafetyPage tab={tab} />;
    case 'payments': return <PaymentsPage tab={tab} />;
    case 'pricing': return <PricingPage tab={tab} />;
    case 'platform': return <PlatformPage tab={tab} />;
    default: return <OverviewPage />;
  }
}
