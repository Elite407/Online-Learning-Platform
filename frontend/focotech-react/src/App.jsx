import React, { useState, useEffect, lazy } from 'react';
const PaymentSimulation = lazy(() => import('./components/PaymentSimulation'));
import CourseModal from './components/CourseModal';
import SignInPage from './components/SignInPage';
import LandingPage from './components/landing/LandingPage';
const StudentPortal = lazy(() => import('./components/student/StudentPortal'));
const InstructorPortal = lazy(() => import('./components/instructor/InstructorPortal'));
const AdminPortal = lazy(() => import('./components/admin/AdminPortal'));
// Previous admin screen, kept for reference: const AdminDashboard = lazy(() => import('./components/AdminDashboard'));
import { useAuth } from './context/AuthContext';

export default function App() {
  const { isAuthenticated, user, logout } = useAuth();
  const [currentPage, setCurrentPage] = useState(() => {
    if (window.location.search.includes('stripe_session_id') || window.location.hash.includes('stripe_session_id')) {
      return 'dashboard';
    }
    if (window.location.hash === '#payments') return 'payments';
    if (window.location.hash === '#signin') return 'signin';
    if (['#signup', '#signup-teach'].includes(window.location.hash)) return 'signup';
    if (/^#dashboard(?:[/?]|$)/.test(window.location.hash)) return 'dashboard';
    return 'home';
  });
  const [modalCourseId, setModalCourseId] = useState(null);
  const [isModalOpen, setIsModalOpen] = useState(false);

  useEffect(() => {
    const handleHashChange = () => {
      if (window.location.hash === '#payments') { setCurrentPage('payments');
      } else if (window.location.hash === '#signin') {
        setCurrentPage('signin');
      } else if (['#signup', '#signup-teach'].includes(window.location.hash)) {
        setCurrentPage('signup');
      } else if (/^#dashboard(?:[/?]|$)/.test(window.location.hash)) {
        setCurrentPage('dashboard');
      } else {
        setCurrentPage('home');
      }
    };

    window.addEventListener('hashchange', handleHashChange);
    return () => window.removeEventListener('hashchange', handleHashChange);
  }, []);

  const navigateTo = (page) => {
    setCurrentPage(page);
    if (page === 'signin' || page === 'signup') {
      window.location.hash = page;
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } else if (page === 'dashboard') {
      if (!/^#dashboard(?:[/?]|$)/.test(window.location.hash)) window.location.hash = 'dashboard';
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } else {
      window.location.hash = '';
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }
  };

  const handleOpenCourse = (courseId) => {
    setModalCourseId(courseId);
    setIsModalOpen(true);
  };

  const handleCloseCourse = () => {
    setIsModalOpen(false);
  };


  if (currentPage === 'payments') {
    return isAuthenticated ? <PaymentSimulation user={user} /> : <SignInPage onNavigateHome={() => navigateTo('home')} onNavigateDashboard={() => { window.location.hash = 'payments'; }} initialNotice="Sign in to use the payment simulation." />;
  }
  // View 1: Sign In Page
  if (currentPage === 'signin' || currentPage === 'signup') {
    return (
      <SignInPage
        key={currentPage}
        initialMode={currentPage}
        initialRole={window.location.hash === "#signup-teach" ? "instructor" : "student"}
        onNavigateHome={() => navigateTo('home')}
        onNavigateDashboard={() => navigateTo('dashboard')}
      />
    );
  }

  // View 2: Role-Aware Dashboard (Student, Instructor, Admin)
  if (currentPage === 'dashboard') {
    if (!isAuthenticated) {
      return (
        <SignInPage
          onNavigateHome={() => navigateTo('home')}
          onNavigateDashboard={() => navigateTo('dashboard')}
          initialNotice="Please sign in to access your portal."
        />
      );
    }
    if (user?.role === 'instructor') {
      return <InstructorPortal onNavigateHome={() => navigateTo('home')} />;
    }
    if (['admin', 'sub_admin'].includes(user?.role)) {
      return <AdminPortal onNavigateHome={() => navigateTo('home')} />;
    }
    return <StudentPortal onNavigateHome={() => navigateTo('home')} />;
  }

  // View 3: Landing Page (public, real catalog + certificate check)
  return (
    <>
      <LandingPage
        user={user}
        isAuthenticated={isAuthenticated}
        onLogout={logout}
        onSignIn={() => navigateTo('signin')}
        onSignUp={() => navigateTo('signup')}
        onTeach={() => { window.location.hash = 'signup-teach'; }}
        onDashboard={() => navigateTo('dashboard')}
        onOpenCourse={handleOpenCourse}
      />
      {isAuthenticated && <a href="#payments" className="fixed bottom-4 right-4 z-50 rounded-xl bg-orange-600 px-4 py-3 text-white">Payment simulation</a>}

      {/* Interactive Course Details Modal Dialog */}
      <CourseModal
        courseId={modalCourseId}
        isOpen={isModalOpen}
        onClose={handleCloseCourse}
        onSignIn={() => { handleCloseCourse(); navigateTo('signin'); }}
      />
    </>
  );
}
