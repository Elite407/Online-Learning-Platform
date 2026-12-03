// Instructor portal API wrappers (pages 12–17).
// All calls use the shared Axios instance in services/api.js (JWT + 401 handling).
// Paths mirror the Spring controllers under backend/src/main/java/com/olp/controller.
import api from '../../services/api';
import { apiPath } from '../student/studentApi';

const data = (p) => p.then((r) => r.data);
const C = (id) => `/instructor/courses/${id}`;
const form = (fields) => { const f = new FormData(); Object.entries(fields).forEach(([k, v]) => { if (v !== undefined && v !== null) f.append(k, v); }); return f; };
const multipart = { headers: { 'Content-Type': 'multipart/form-data' }, timeout: 120000 };

export const insAPI = {
  // Courses (FR-I05–I12)
  courses: () => data(api.get('/instructor/courses')),
  course: (id) => data(api.get(C(id))),
  createCourse: (body) => data(api.post('/instructor/courses', body)),
  saveDraft: (body) => data(api.post('/instructor/courses/draft', body)),
  updateCourse: (id, body) => data(api.put(C(id), body)),
  setStatus: (id, status) => data(api.patch(`${C(id)}/status`, { status })),
  submitForReview: (id) => data(api.post(`${C(id)}/submit`)),
  resubmit: (id) => data(api.post(`${C(id)}/resubmit`)),
  reviewStatus: (id) => data(api.get(`${C(id)}/review-status`)),
  pricing: (id) => data(api.get(`${C(id)}/pricing`)),
  updatePricing: (id, body) => data(api.put(`${C(id)}/pricing`, body)),
  courseInstructors: (id) => data(api.get(`${C(id)}/instructors`)),
  completionCriteria: (id) => data(api.get(`${C(id)}/completion-criteria`)),
  saveCompletionCriteria: (id, body) => data(api.put(`${C(id)}/completion-criteria`, body)),

  // Curriculum (FR-I06, I13–I18)
  structure: (id) => data(api.get(`${C(id)}/structure`)),
  addModule: (id, body) => data(api.post(`${C(id)}/modules`, body)),
  updateModule: (id, m, body) => data(api.put(`${C(id)}/modules/${m}`, body)),
  deleteModule: (id, m) => data(api.delete(`${C(id)}/modules/${m}`)),
  reorderModules: (id, orderedIds) => data(api.put(`${C(id)}/modules/reorder`, { orderedIds })),
  addSection: (id, m, body) => data(api.post(`${C(id)}/modules/${m}/sections`, body)),
  updateSection: (id, m, s, body) => data(api.put(`${C(id)}/modules/${m}/sections/${s}`, body)),
  deleteSection: (id, m, s) => data(api.delete(`${C(id)}/modules/${m}/sections/${s}`)),
  addLesson: (id, m, s, body) => data(api.post(`${C(id)}/modules/${m}/sections/${s}/lessons`, body)),
  updateLesson: (id, m, s, l, body) => data(api.put(`${C(id)}/modules/${m}/sections/${s}/lessons/${l}`, body)),
  deleteLesson: (id, m, s, l) => data(api.delete(`${C(id)}/modules/${m}/sections/${s}/lessons/${l}`)),
  reorderLessons: (id, m, s, orderedIds) => data(api.put(`${C(id)}/modules/${m}/sections/${s}/lessons/reorder`, { orderedIds })),
  scheduleLesson: (lessonId, releaseAt, timeZone) => data(api.put(`/instructor/lessons/${lessonId}/schedule-release`, { releaseAt, timeZone })),
  lectures: (id) => data(api.get(`${C(id)}/lectures`)),
  createLecture: (id, body) => data(api.post(`${C(id)}/lectures`, body)),
  updateLecture: (id, l, body) => data(api.put(`${C(id)}/lectures/${l}`, body)),
  deleteLecture: (id, l) => data(api.delete(`${C(id)}/lectures/${l}`)),
  reorderLectures: (id, lectureIds) => data(api.patch(`${C(id)}/lectures/reorder`, { lectureIds })),
  lessonMaterials: (lessonId) => data(api.get(`/instructor/materials/lesson/${lessonId}`)),
  uploadMaterial: (lessonId, file, title) => data(api.post('/instructor/materials/upload', form({ file, lessonId, title }), multipart)),
  setDownloadable: (materialId, isDownloadable) => data(api.put(`/instructor/materials/${materialId}/downloadable`, { isDownloadable })),
  deleteMaterial: (materialId) => data(api.delete(`/instructor/materials/${materialId}`)),

  // Communication (FR-I39–I42)
  announcements: (id) => data(api.get(`${C(id)}/announcements`)),
  createAnnouncement: (id, body) => data(api.post(`${C(id)}/announcements`, body)),
  updateAnnouncement: (id, a, body) => data(api.put(`${C(id)}/announcements/${a}`, body)),
  deleteAnnouncement: (id, a) => data(api.delete(`${C(id)}/announcements/${a}`)),
  discussions: (id) => data(api.get(`${C(id)}/discussions`)),
  replyDiscussion: (discussionId, content, officialAnswer = false) => data(api.post(`/instructor/discussions/${discussionId}/replies`, { content, officialAnswer })),
  markAnswered: (discussionId) => data(api.put(`/instructor/discussions/${discussionId}/answered`)),
  pinDiscussion: (discussionId) => data(api.put(`/instructor/discussions/${discussionId}/pin`)),
  moderateDiscussion: (discussionId, body) => data(api.put(`/instructor/discussions/${discussionId}/moderate`, body)),

  // Gamification (FR-I51, I52)
  gamificationRules: (id) => data(api.get(`${C(id)}/gamification/rules`)),
  saveGamificationRules: (id, body) => data(api.put(`${C(id)}/gamification/rules`, body)),
  gamificationToggles: (id) => data(api.get(`${C(id)}/gamification/toggles`)),
  saveGamificationToggles: (id, body) => data(api.patch(`${C(id)}/gamification/toggles`, body)),

  // Association (FR-I58–I60)
  availableCourses: (search) => data(api.get('/instructor/association-requests/courses', { params: search ? { search } : undefined })),
  associationRequests: () => data(api.get('/instructor/association-requests')),
  requestAssociation: (body) => data(api.post('/instructor/association-requests', body)),
  cancelAssociation: (requestId) => data(api.delete(`/instructor/association-requests/${requestId}`)),

  // Quizzes & question bank (FR-I19–I24)
  quizzes: (id) => data(api.get(`${C(id)}/quizzes`)),
  createQuiz: (id, body) => data(api.post(`${C(id)}/quizzes`, body)),
  updateQuiz: (quizId, body) => data(api.put(`/instructor/quizzes/${quizId}`, body)),
  deleteQuiz: (quizId) => data(api.delete(`/instructor/quizzes/${quizId}`)),
  quizSettings: (quizId) => data(api.get(`/instructor/quizzes/${quizId}/settings`)),
  saveQuizSettings: (quizId, body) => data(api.put(`/instructor/quizzes/${quizId}/settings`, body)),
  quizQuestions: (quizId) => data(api.get(`/instructor/quizzes/${quizId}/questions`)),
  addQuizQuestion: (quizId, body) => data(api.post(`/instructor/quizzes/${quizId}/questions`, body)),
  removeQuizQuestion: (quizId, qqId) => data(api.delete(`/instructor/quizzes/${quizId}/questions/${qqId}`)),
  questionBank: (params) => data(api.get('/instructor/questions/bank', { params })),
  createQuestion: (id, body) => data(api.post(`${C(id)}/questions`, body)),
  updateQuestion: (questionId, body) => data(api.put(`/instructor/questions/${questionId}`, body)),
  deleteQuestion: (questionId) => data(api.delete(`/instructor/questions/${questionId}`)),

  // Exams (FR-I25–I27)
  exams: (id) => data(api.get(`/courses/${id}/exams`)),
  createExam: (body) => data(api.post('/instructor/exams', body)),
  updateExam: (examId, body) => data(api.put(`/instructor/exams/${examId}`, body)),
  linkExamQuestions: (examId, ids) => data(api.post(`/instructor/exams/${examId}/questions`, ids)),
  monitoring: (examId) => data(api.get(`/exams/${examId}/monitoring`)),
  saveMonitoring: (examId, body) => data(api.put(`/instructor/exams/${examId}/monitoring`, body)),

  // Review & grading (FR-I28–I38)
  gradingQueue: (params) => data(api.get('/instructor/grading/queue/paged', { params })),
  submission: (answerId) => data(api.get(`/instructor/grading/${answerId}`)),
  gradeSubmission: (answerId, body) => data(api.post(`/instructor/grading/${answerId}`, body)),
  overrideGrade: (answerId, body) => data(api.post(`/instructor/grading/${answerId}/override`, body)),
  gradeVersions: (answerId) => data(api.get(`/instructor/grading/${answerId}/versions`)),
  pendingCount: () => data(api.get('/instructor/grading-alerts/pending-count')),
  gradingAlerts: () => data(api.get('/instructor/grading-alerts', { params: { unreadOnly: false } })),
  markAlertRead: (id) => data(api.patch(`/instructor/grading-alerts/${id}/read`)),
  reportedQuestions: (params) => data(api.get('/instructor/reported-questions', { params })),
  reportedQuestion: (id) => data(api.get(`/instructor/reported-questions/${id}`)),
  reviewReport: (id, action, comment) => data(api.post(`/instructor/reported-questions/${id}/review`, { action, comment })),
  applyCorrection: (id, body) => data(api.post(`/instructor/reported-questions/${id}/apply-correction`, body)),
  flaggedAttempts: (params) => data(api.get('/instructor/exams/attempts/flagged', { params })),
  attemptTimeline: (attemptId) => data(api.get(`/instructor/exam-attempts/${attemptId}/monitoring-timeline`)),
  reviewAttempt: (attemptId, body) => data(api.post(`/instructor/exams/attempts/${attemptId}/review`, body)),
  publishStatus: (type, id) => data(api.get(`/instructor/assessments/${type}/${id}/results/status`)),
  publishResults: (type, id, body) => data(api.post(`/instructor/assessments/${type}/${id}/results/publish`, body || {})),
  withholdResults: (type, id, reason) => data(api.post(`/instructor/assessments/${type}/${id}/results/withhold`, { reason })),

  // Analytics (FR-I43–I47, I57)
  enrollmentOverview: () => data(api.get('/instructor/analytics/enrollments', { params: { interval: 'WEEKLY', days: 90 }, timeout: 30000 })),
  rosterSummary: (id) => data(api.get(`${C(id)}/roster/summary`)),
  roster: (id, params) => data(api.get(`${C(id)}/roster`, { params })),
  assessmentsOverview: (id) => data(api.get(`${C(id)}/analytics/assessments`)),
  missedTopics: (id) => data(api.get(`${C(id)}/analytics/missed-topics`, { params: { topN: 8 } })),
  exportReport: (id, format = 'CSV') => api.get(`${C(id)}/analytics/exports/download`, { params: { format }, responseType: 'blob', timeout: 60000 }),
  issuedCertificates: (courseId) => data(api.get('/instructor/certificates/all', { params: courseId ? { courseId } : undefined })),

  // Earnings & payouts (FR-I48–I50)
  earningsSummary: (courseId) => data(api.get('/instructor/earnings/summary', { params: courseId ? { courseId } : undefined })),
  payouts: () => data(api.get('/instructor/payouts', { params: { page: 0, size: 20 } })),
  payoutAccount: () => data(api.get('/instructor/payout-account')),
  savePayoutAccount: (body) => data(api.put('/instructor/payout-account', body)),
  payoutQuote: () => data(api.get('/payments/instructor/payouts/quote')),
  withdrawSaved: () => data(api.post('/payments/instructor/payouts/withdraw-saved', {})),

  // Profile (FR-I03, I04)
  profile: () => data(api.get('/instructor/profile')),
  updateProfile: (body) => data(api.put('/instructor/profile', body)),
  uploadPicture: (file) => data(api.post('/instructor/profile/picture', form({ file }), multipart)),
  pictureBlob: () => api.get('/instructor/profile/picture', { responseType: 'blob' }),
  credentials: () => data(api.get('/instructor/credentials')),
  uploadCredential: (file, documentType) => data(api.post('/instructor/credentials', form({ file, documentType }), multipart)),
  deleteCredential: (id) => data(api.delete(`/instructor/credentials/${id}`)),
  credentialBlob: (id) => api.get(`/instructor/credentials/${id}/download`, { responseType: 'blob' }),

  // Notifications (shared drawer)
  notifications: () => data(api.get('/instructor/notifications')),
  unreadCount: () => data(api.get('/instructor/notifications/unread-count')),
  markRead: (id) => data(api.patch(`/instructor/notifications/${id}/read`)),
};

export { apiPath };
