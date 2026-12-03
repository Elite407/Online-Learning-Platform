// Student portal API wrappers.
// Every call goes through the shared Axios instance in services/api.js, so the
// JWT interceptor, the 401 handling and VITE_API_BASE_URL all keep working.
// Paths mirror the Spring controllers under backend/src/main/java/com/olp/controller.
import api, { studentAPI, courseAPI, paymentAPI } from '../../services/api';

const data = (promise) => promise.then((res) => res.data);

// Backend returns some URLs with the /api prefix already applied
// (e.g. "/api/student/learning/materials/4/download"). Strip it for the Axios instance.
export const apiPath = (url = '') => url.replace(/^\/api(?=\/)/, '');

export const portalAPI = {
  // Courses & enrolment
  myCourses: () => data(studentAPI.getMyCourses()),
  catalog: (search) => data(courseAPI.getAll(search ? { search } : undefined)),
  course: (courseId) => data(courseAPI.getById(courseId)),
  coursePrice: (courseId) => data(api.get(`/payments/policy/courses/${courseId}`)),
  lectures: (courseId) => data(courseAPI.getLectures(courseId)),
  progress: (courseId) => data(api.get(`/courses/${courseId}/progress`)),
  completeLecture: (courseId, lectureId) => data(api.post(`/courses/${courseId}/lectures/${lectureId}/complete`)),
  uncompleteLecture: (courseId, lectureId) => data(api.delete(`/courses/${courseId}/lectures/${lectureId}/complete`)),
  searchLectures: (courseId, q) => data(api.get(`/student/learning/courses/${courseId}/lectures/search`, { params: { q } })),

  // Learning
  playback: (lectureId) => data(api.get(`/student/learning/lectures/${lectureId}/playback-position`)),
  savePlayback: (lectureId, seconds) =>
    data(api.post(`/student/learning/lectures/${lectureId}/playback-position`, { playbackPositionSeconds: Math.floor(seconds) })),
  lectureMaterials: (lectureId) => data(api.get(`/student/learning/lectures/${lectureId}/materials`)),
  fetchMaterialBlob: (url) => api.get(apiPath(url), { responseType: 'blob' }),
  toggleLectureBookmark: (lectureId) => data(api.post(`/student/learning/lectures/${lectureId}/bookmark`)),
  lectureBookmarks: () => data(api.get('/student/learning/bookmarks/lectures')),
  courseBookmarks: () => data(studentAPI.getBookmarks()),
  removeCourseBookmark: (courseId) => data(courseAPI.removeBookmark(courseId)),

  // Communication
  announcements: (courseId) => data(api.get(`/student/courses/${courseId}/announcements`)),
  discussions: (courseId) => data(api.get(`/student/courses/${courseId}/discussions`)),
  discussion: (discussionId) => data(api.get(`/student/discussions/${discussionId}`)),
  createDiscussion: (courseId, body) => data(api.post(`/student/courses/${courseId}/discussions`, body)),
  replyDiscussion: (discussionId, content) => data(api.post(`/student/discussions/${discussionId}/replies`, { content })),
  notifications: () => data(api.get('/student/notifications')),
  unreadCount: () => data(api.get('/student/notifications/unread-count')),
  markRead: (id) => data(api.patch(`/student/notifications/${id}/read`)),
  markAllRead: () => data(api.post('/student/notifications/read-all')),

  // AI assistant (FR-S71–S76)
  askAI: (body) => data(api.post('/student/ai/ask', body, { timeout: 120000 })),
  summarize: (body) => data(api.post('/student/ai/summarize', body, { timeout: 120000 })),
  explainQuestion: (questionId) => data(api.get(`/student/ai/questions/${questionId}/explanation`, { timeout: 30000 })),
  weakTopics: (courseId) => data(api.get(`/student/ai/courses/${courseId}/weak-topics`, { timeout: 30000 })),
  recommendations: (courseId) => data(api.get(`/student/ai/courses/${courseId}/recommendations`, { timeout: 30000 })),

  // Quizzes
  courseQuizzes: (courseId) => data(api.get(`/student/quizzes/course/${courseId}`)),
  quizSettings: (quizId) => data(api.get(`/student/quizzes/${quizId}/settings`)),
  quizAttempts: (quizId) => data(api.get(`/student/quizzes/${quizId}/attempts`)),
  startQuiz: (quizId) => data(api.post(`/student/quizzes/${quizId}/attempts`)),
  quizAttempt: (quizId, attemptId) => data(api.get(`/student/quizzes/${quizId}/attempts/${attemptId}`)),
  quizQuestions: (quizId, attemptId) => data(api.get(`/student/quizzes/${quizId}/attempts/${attemptId}/questions`)),
  saveQuizAnswer: (quizId, attemptId, questionId, selectedAnswer) =>
    data(api.post(`/student/quizzes/${quizId}/attempts/${attemptId}/answers`, { questionId, selectedAnswer })),
  submitQuiz: (quizId, attemptId) => data(api.post(`/student/quizzes/${quizId}/attempts/${attemptId}/submit`)),
  quizEvaluation: (quizId, attemptId) => data(api.get(`/student/quizzes/${quizId}/attempts/${attemptId}/evaluation`)),

  // Exams
  exams: (state) => data(api.get('/student/exams', { params: state ? { state } : undefined })),
  examEligibility: (examId) => data(api.get(`/student/exams/${examId}/eligibility`)),
  startExam: (examId) => data(api.post(`/student/exams/${examId}/start`)),
  examAttempt: (attemptId) => data(api.get(`/student/exams/attempts/${attemptId}`)),
  examQuestions: (attemptId) => data(api.get(`/student/exams/attempts/${attemptId}/questions`)),
  saveExamAnswer: (attemptId, questionId, answerText) =>
    data(api.put(`/student/exams/attempts/${attemptId}/answers`, { questionId, answerText })),
  submitExam: (attemptId) => data(api.post(`/student/exams/attempts/${attemptId}/submit`)),
  examResult: (attemptId) => data(api.get(`/student/exams/attempts/${attemptId}/result`)),
  examEvent: (attemptId, event) => data(api.post(`/student/exams/attempts/${attemptId}/events`, event)),
  screenShareConsent: (attemptId, consentGiven) =>
    data(api.post(`/student/exams/attempts/${attemptId}/screen-share-consent`, { consentGiven })),

  // Question reports (FR-S41–S44)
  reportReasons: () => data(api.get('/student/question-reports/reasons')),
  reportQuestion: (body) => data(api.post('/student/question-reports', body)),
  myReports: () => data(api.get('/student/question-reports')),

  // Performance (FR-S46–S51)
  performanceOverview: () => data(api.get('/student/performance/overview')),
  performanceResults: (courseId) => data(api.get('/student/performance/results', { params: courseId ? { courseId } : undefined })),
  performanceTopics: (courseId) => data(api.get('/student/performance/topics', { params: courseId ? { courseId } : undefined })),
  practiceTopics: (courseId) => data(api.get('/student/performance/practice-topics', { params: courseId ? { courseId } : undefined })),
  performanceTrend: (courseId) => data(api.get('/student/performance/trend', { params: courseId ? { courseId } : undefined })),

  // Planner (FR-S52)
  studySessions: (from, to) => data(api.get('/student/study-schedule/sessions', { params: { from, to } })),
  createStudySession: (body) => data(api.post('/student/study-schedule/sessions', body)),
  completeStudySession: (id, completed) => data(api.patch(`/student/study-schedule/sessions/${id}/completion`, null, { params: { completed } })),
  deleteStudySession: (id) => api.delete(`/student/study-schedule/sessions/${id}`),

  // Gamification (FR-S66–S70)
  gamification: () => data(api.get('/student/gamification/profile')),
  badges: () => data(api.get('/student/gamification/badges')),

  // Certificates (FR-S77–S79)
  certificates: () => data(api.get('/student/certificates')),
  completionStatus: (courseId) => data(api.get(`/student/courses/${courseId}/completion-status`)),
  claimCertificate: (courseId) => data(api.post(`/student/courses/${courseId}/certificate/claim`)),
  certificatePdfBlob: (certificateId) => api.get(`/student/certificates/${encodeURIComponent(certificateId)}/pdf`, { responseType: 'blob' }),

  // Profile
  profile: () => data(studentAPI.getProfile()),
  updateProfile: (body) => data(studentAPI.updateProfile(body)),

  // Billing (reuses the existing payment endpoints)
  transactions: () => data(paymentAPI.getMyTransactions()),
  refundReviews: () => data(api.get('/payments/refunds/exceptions')),
  requestRefund: (paymentId, reason) => data(paymentAPI.requestRefund(paymentId, reason)),
  receiptBlob: (orderId) => api.get(`/payments/invoices/${encodeURIComponent(orderId)}/download`, { responseType: 'blob' }),
  verifyStripeSession: (sessionId) => data(paymentAPI.verifyStripeSession(sessionId)),

  // Wallet (simulated credit) — same calls as the previous StudentWallet component
  wallet: () => data(api.get('/payments/wallet')),
  walletTopUp: (body) => data(api.post('/payments/wallet/top-up', body)),

  // Saved demo payment methods + subscriptions — same calls as StudentSubscriptions
  savedMethods: () => data(api.get('/payments/methods')),
  saveMethod: (method, consent, details = {}) => data(api.post('/payments/methods', { method, consent, ...details })),
  revokeMethod: (token) => data(api.delete(`/payments/methods/${token}`)),
  subscriptions: () => data(api.get('/payments/subscriptions')),
  createSubscription: (body) => data(api.post('/payments/subscriptions', body)),
  cancelSubscription: (id) => data(api.delete(`/payments/subscriptions/${id}`)),
  renewalQuote: (id) => data(api.get(`/payments/subscriptions/${id}/quote`)),
  approveRenewal: (id, body) => data(api.post(`/payments/subscriptions/${id}/approve`, body)),
  catalogPrices: () => data(api.get('/payments/policy/catalog')),
};

// Idempotency key for payment retries; falls back where crypto.randomUUID is missing.
export const requestId = () => (window.crypto?.randomUUID ? window.crypto.randomUUID() : `req-${Date.now()}-${Math.random().toString(16).slice(2)}`);

// Plain-language error text with a next step (NFR-23).
export function errorText(error, fallback = 'Something went wrong. Please try again.') {
  const status = error?.response?.status;
  const serverMessage = error?.response?.data?.message || error?.response?.data?.error;
  if (!error?.response) return 'We could not reach the server. Check your connection and try again.';
  if (status === 403) return serverMessage || 'This account is not allowed to do that. Sign in with a student account and try again.';
  if (status === 404) return serverMessage || 'This item is not available yet.';
  if (status >= 500) return 'The server had a problem. Please try again in a moment.';
  return serverMessage || fallback;
}
