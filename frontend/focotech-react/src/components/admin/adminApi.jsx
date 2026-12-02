// Every endpoint the admin portal uses. Paths match the previous AdminDashboard / AdminWorkspace
// screens one-for-one; nothing here is new backend surface.
import api from '../../services/api';

const data = (p) => p.then((r) => r.data);
const page = (d) => (Array.isArray(d) ? d : d?.content ?? []);
export const rows = page;

export const admAPI = {
  // Overview & analytics
  stats: () => data(api.get('/admin/dashboard/stats')),
  instructorStats: () => data(api.get('/admin/dashboard/instructors')),
  exportReport: () => api.get('/admin/reports/export', { params: { format: 'CSV' }, responseType: 'blob' }),
  count: (path, params) => data(api.get(path, { params })).then((d) => d?.totalElements ?? (Array.isArray(d) ? d.length : null)),

  // People
  users: (params) => data(api.get('/admin/users', { params })),
  createUser: (body) => data(api.post('/admin/users', body)),
  updateUser: (id, body) => data(api.put(`/admin/users/${id}`, body)),
  suspendUser: (id) => data(api.put(`/admin/users/${id}/suspend`)),
  activateUser: (id) => data(api.put(`/admin/users/${id}/activate`)),
  resetPassword: (id) => data(api.post(`/admin/users/${id}/password-reset`)),
  deleteUser: (id) => data(api.delete(`/admin/users/${id}`)),
  roleAssignments: () => data(api.get('/admin/roles')),
  permissions: () => data(api.get('/admin/roles/permissions')),
  assignRole: (body) => data(api.post('/admin/roles/assign', body)),
  revokeRole: (userId) => data(api.delete(`/admin/roles/${userId}`)),

  // Approvals
  pendingInstructors: () => data(api.get('/admin/instructors/pending', { params: { size: 50 } })),
  credentials: (id) => data(api.get(`/admin/instructors/${id}/credentials`)),
  approveInstructor: (id) => data(api.put(`/admin/instructors/${id}/approve`)),
  rejectInstructor: (id) => data(api.put(`/admin/instructors/${id}/reject`)),
  pendingPayoutAccounts: () => data(api.get('/admin/payout-accounts/pending')),
  verifyPayoutAccount: (instructorId, body) => data(api.post(`/admin/payout-accounts/${instructorId}/verify`, body)),
  pendingBankAccounts: () => data(api.get('/payments/bank-accounts/pending')),
  decideBankAccount: (body) => data(api.post('/payments/bank-accounts/decide', body)),

  // Courses
  courses: (params) => data(api.get('/admin/courses', { params })),
  approveCourse: (id) => data(api.put(`/admin/courses/${id}/approve`)),
  reviewCourse: (id, decision, reason) => data(api.put(`/admin/courses/${id}/${decision}`, { reason })), // decision: request-changes | reject
  unpublishCourse: (id) => data(api.put(`/admin/courses/${id}/unpublish`)),
  archiveCourse: (id) => data(api.put(`/admin/courses/${id}/archive`)),
  deleteCourse: (id) => data(api.delete(`/admin/courses/${id}`)),
  courseInstructors: (id) => data(api.get(`/admin/courses/${id}/instructors`)),
  assignCourseInstructor: (id, body) => data(api.post(`/admin/courses/${id}/instructors`, body)),
  removeCourseInstructor: (id, instructorId) => data(api.delete(`/admin/courses/${id}/instructors/${instructorId}`)),
  associationRequests: () => data(api.get('/admin/association-requests')),
  decideAssociation: (id, decision) => data(api.put(`/admin/association-requests/${id}/${decision}`)), // approve | reject

  // Safety
  moderationQueue: (params) => data(api.get('/admin/moderation/queue', { params })),
  moderate: (id, body) => data(api.post(`/admin/moderation/reports/${id}/action`, body)),
  escalatedQuestions: () => data(api.get('/admin/reported-questions/escalated')),
  overrideQuestion: (id, body) => data(api.post(`/admin/reported-questions/${id}/override`, body)),
  examSchedules: () => data(api.get('/admin/exams/schedules')),
  examLogs: (examId) => data(api.get(`/admin/exams/${examId}/monitoring-logs`)),
  flaggedAttempts: () => data(api.get('/admin/exams/incidents')),
  attemptTimeline: (attemptId) => data(api.get(`/admin/exams/attempts/${attemptId}/monitoring-timeline`)),
  invalidateAttempt: (attemptId, reason) => data(api.post(`/admin/exams/attempts/${attemptId}/invalidate`, { reason })),

  // Payments
  reconciliation: () => data(api.get('/payments/reconciliation/report')),
  transactions: (pg) => data(api.get('/payments/admin/transactions', { params: { page: pg, size: 50 } })),
  refundRecords: (pg) => data(api.get('/payments/refunds/page', { params: { page: pg, size: 50 } })),
  financialAudit: () => data(api.get('/payments/governance/audit')),
  disputeEvidence: (orderId) => data(api.get(`/payments/disputes/${encodeURIComponent(orderId)}/evidence`)),
  exceptionalRefund: (paymentId, reason) => data(api.post('/payments/refunds/exceptions', { paymentId, reason })),
  refundQueue: (params) => data(api.get('/payments/refunds/exceptions/queue', { params })),
  decideRefund: (id, decision, reason, approvedAmount = null) => data(api.post(`/payments/refunds/exceptions/${id}/decision`, { decision, reason, approvedAmount })),
  earnings: (pg) => data(api.get('/payments/instructor/earnings/page', { params: { page: pg, size: 50 } })),
  settlePayout: (id) => data(api.post(`/payments/instructor/payouts/${id}/settle`)),
  haltPayout: (id, reason) => data(api.post(`/payments/instructor/payouts/${id}/halt`, { reason })),
  releasePayout: (id, reason) => data(api.post(`/payments/instructor/payouts/${id}/unhalt`, { reason })),

  // Pricing & promotions
  policy: () => data(api.get('/payments/policy')),
  savePolicy: (body) => data(api.put('/payments/policy', body)),
  saveCoursePolicy: (courseId, body) => data(api.put(`/payments/policy/courses/${courseId}`, body)),
  saveFxRate: (body) => data(api.patch('/payments/currencies/rates', body)),
  coupons: () => data(api.get('/payments/coupons/admin/all')),
  createCoupon: (body) => data(api.post('/payments/coupons/create', body)),
  toggleCoupon: (id) => data(api.patch(`/payments/coupons/${id}/toggle`)),
  governancePolicy: () => data(api.get('/payments/governance/policy')),
  saveGovernancePolicy: (body) => data(api.put('/payments/governance/policy', body)),

  // Platform
  settings: () => data(api.get('/admin/settings')),
  saveSettings: (body) => data(api.put('/admin/settings', body)),
  announcements: () => data(api.get('/admin/announcements')),
  publishAnnouncement: (body) => data(api.post('/admin/announcements', body)),
  templates: () => data(api.get('/admin/notification-templates')),
  saveTemplate: (key, body) => data(api.put(`/admin/notification-templates/${encodeURIComponent(key)}`, body)),
  previewTemplate: (key) => data(api.post(`/admin/notification-templates/${encodeURIComponent(key)}/preview`, {})),
  integrations: () => data(api.get('/admin/integrations')),
  saveIntegration: (type, body) => data(api.put(`/admin/integrations/${encodeURIComponent(type)}`, body)),
  checkIntegration: (type) => data(api.post(`/admin/integrations/${encodeURIComponent(type)}/health-check`)),
  retention: () => data(api.get('/admin/compliance/retention')),
  saveRetention: (body) => data(api.put('/admin/compliance/retention', body)),
  exportUserData: (userId) => data(api.get(`/admin/compliance/users/${userId}/export`)),
  anonymizeUser: (userId) => data(api.post(`/admin/compliance/users/${userId}/anonymize`)),
  auditLogs: (params) => data(api.get('/admin/audit-logs', { params })),
};

export const label = (v) => (v == null || v === '' ? '—' : String(v).replace(/_/g, ' ').toLowerCase().replace(/^./, (c) => c.toUpperCase()));
export const money = (v) => (v == null || Number.isNaN(Number(v)) ? '—' : new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: 2 }).format(Number(v)));
export const STATUS_TONE = {
  ACTIVE: 'sp-pill-green', APPROVED: 'sp-pill-green', PUBLISHED: 'sp-pill-green', PAID: 'sp-pill-green', SUCCESS: 'sp-pill-green', HEALTHY: 'sp-pill-green', SENT: 'sp-pill-green', BALANCED: 'sp-pill-green', VERIFIED: 'sp-pill-green', CLEARED: 'sp-pill-green', COMPLETED: 'sp-pill-green',
  PENDING: 'sp-pill-yellow', PENDING_REVIEW: 'sp-pill-yellow', UNPAID: 'sp-pill-yellow', PROCESSING: 'sp-pill-yellow', SCHEDULED: 'sp-pill-blue', ESCALATED: 'sp-pill-red', OPEN: 'sp-pill-yellow', DELAYED: 'sp-pill-yellow', CHANGES_REQUESTED: 'sp-pill-yellow',
  SUSPENDED: 'sp-pill-red', REJECTED: 'sp-pill-red', HALTED: 'sp-pill-red', FAILED: 'sp-pill-red', INVALIDATED: 'sp-pill-red', MISMATCH: 'sp-pill-red', UNHEALTHY: 'sp-pill-red', DISPUTED: 'sp-pill-red',
};
export const tone = (s) => STATUS_TONE[String(s || '').toUpperCase()] || '';
export function Status({ value, children }) {
  return <span className={`sp-pill ${tone(value)}`}>{children || label(value)}</span>;
}
