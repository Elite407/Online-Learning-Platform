// UI-preview-only sample data for the admin portal. Never imported by the production app.
// Records reuse the names from dev/adminPreview.jsx so the same people and courses appear everywhere.
import api from '../services/api';

const now = Date.now();
const iso = (h) => new Date(now + h * 3600e3).toISOString().slice(0, 19);
const D = 24;
let seq = 5000; const nextId = () => ++seq;
const body = (c) => { try { return typeof c.data === 'string' ? JSON.parse(c.data) : c.data || {}; } catch { return {}; } };
const paged = (list, p = {}) => { const size = Number(p.size || 10); const page = Number(p.page || 0); return { content: list.slice(page * size, page * size + size), totalElements: list.length, totalPages: Math.max(1, Math.ceil(list.length / size)), number: page }; };

export const adminUser = { id: 1, name: 'Tara Shah', email: 'tara.shah@focotech.example', role: 'admin' };

const users = [
  [12, 'Aarav Mehta', 'student', 'active'], [18, 'Maya Shah', 'instructor', 'active'], [24, 'Neha Rao', 'student', 'suspended'],
  [26, 'Ishan Rao', 'instructor', 'active'], [27, 'Leah Kim', 'instructor', 'active'], [28, 'Ananya Sen', 'instructor', 'active'],
  [29, 'Omar Khan', 'instructor', 'active'], [32, 'Nisha Bose', 'student', 'active'], [33, 'Kabir Singh', 'student', 'pending'],
  [34, 'Zoya Ali', 'student', 'active'], [7, 'Tara Shah', 'admin', 'active'], [9, 'Dev Patel', 'sub_admin', 'active'],
  [40, 'Riya Desai', 'instructor', 'pending'], [41, 'Arjun Pillai', 'student', 'active'], [42, 'Sara Thomas', 'student', 'active'],
].map(([id, name, role, accountStatus]) => ({ id, name, role, accountStatus, email: `${name.toLowerCase().replace(' ', '.')}@example.com` }));

let pendingInstructors = [
  { id: 35, name: 'Riya Desai', email: 'riya@example.com', qualifications: 'MSc Computer Science', expertiseAreas: 'Data visualisation', createdAt: iso(-2 * D) },
  { id: 36, name: 'Sana Joseph', email: 'sana@example.com', qualifications: 'MSc Statistics', expertiseAreas: 'Experiment design', createdAt: iso(-3 * D) },
  { id: 37, name: 'Vikram Jain', email: 'vikram@example.com', qualifications: 'BTech Information Technology', expertiseAreas: 'Cloud infrastructure', createdAt: iso(-5 * D) },
];
const creds = { 35: [{ id: 1, originalFileName: 'msc-degree.pdf', documentType: 'DEGREE', status: 'PENDING', uploadedAt: iso(-2 * D) }, { id: 2, originalFileName: 'tableau-certificate.pdf', documentType: 'CERTIFICATION', status: 'PENDING', uploadedAt: iso(-2 * D) }], 36: [{ id: 3, originalFileName: 'msc-statistics.pdf', documentType: 'DEGREE', status: 'PENDING', uploadedAt: iso(-3 * D) }] };
let payoutAccounts = [{ instructorId: 26, instructorName: 'Ishan Rao', accountHolderName: 'Ishan Rao', maskedAccount: '•••• 4821', maskedPan: '•••••1234F', verificationStatus: 'PENDING', verificationVersion: 1 }, { instructorId: 28, instructorName: 'Ananya Sen', accountHolderName: 'A. Sen', maskedAccount: '•••• 0093', maskedPan: '•••••7781K', verificationStatus: 'PENDING', verificationVersion: 3 }];
let bankAccounts = [{ id: 81, instructorId: 27, holderName: 'Leah Kim', bankName: 'Demo Bank', account: '•••• 5520', ifscCode: 'DEMO0001234' }];

let courses = [
  { id: 101, title: 'Web Development Foundations', instructorName: 'Maya Shah', status: 'PUBLISHED', description: 'Build responsive interfaces with HTML, CSS and JavaScript.' },
  { id: 102, title: 'Data Visualization Essentials', instructorName: 'Riya Desai', status: 'PENDING', description: 'Choose and build clear charts for real datasets.' },
  { id: 103, title: 'SQL for Analysts', instructorName: 'Ishan Rao', status: 'PUBLISHED', description: 'Write joins, window functions and reliable reporting queries.' },
  { id: 104, title: 'Applied Statistics', instructorName: 'Leah Kim', status: 'PENDING', description: 'Interpret experiments, confidence intervals and regression results.' },
  { id: 105, title: 'Accessible Interface Design', instructorName: 'Ananya Sen', status: 'PUBLISHED', description: 'Design inclusive interfaces and audit them with assistive technology.' },
  { id: 106, title: 'Cloud Deployment Basics', instructorName: 'Omar Khan', status: 'DRAFT', description: 'Deploy a web service and add health checks and logs.' },
];
const team = { 101: [{ instructorId: 18, name: 'Maya Shah', role: 'OWNER' }, { instructorId: 26, name: 'Ishan Rao', role: 'CO_INSTRUCTOR' }] };
let associations = [{ id: 22, courseTitle: 'Data Visualization Essentials', instructorName: 'Sana Joseph', requestedRole: 'CO_INSTRUCTOR', status: 'PENDING' }, { id: 23, courseTitle: 'Applied Statistics', instructorName: 'Meera Nair', requestedRole: 'CO_INSTRUCTOR', status: 'PENDING' }, { id: 24, courseTitle: 'Accessible Interface Design', instructorName: 'Meera Nair', requestedRole: 'CO_INSTRUCTOR', status: 'APPROVED' }];
let roles = [{ userId: 7, name: 'Tara Shah', email: 'tara.shah@example.com', adminRole: 'ADMIN', userRole: 'admin', active: true }, { userId: 9, name: 'Dev Patel', email: 'dev.patel@example.com', adminRole: 'SUB_ADMIN', userRole: 'sub_admin', active: true }, { userId: 8, name: 'Aditya Bose', adminRole: 'SUB_ADMIN', active: false }];
const permissions = ['MANAGE_TEMPLATES', 'OVERSEE_EXAMS', 'MANAGE_SETTINGS', 'MANAGE_ANNOUNCEMENTS', 'MODERATE_CONTENT', 'MANAGE_INTEGRATIONS', 'MANAGE_COMPLIANCE'];

let reports = [
  { id: 41, targetType: 'DISCUSSION', contentPreview: 'Check out my channel for the full answers, link in bio!', reason: 'Off-topic advertising', severity: 'MEDIUM', status: 'PENDING' },
  { id: 42, targetType: 'REVIEW', contentPreview: 'Great course. Call me on 98765 43210 for notes.', reason: 'Personal information', severity: 'HIGH', status: 'PENDING' },
  { id: 43, targetType: 'DISCUSSION_REPLY', contentPreview: 'Repeated promotional replies.', reason: 'Spam', severity: 'LOW', status: 'DISMISSED' },
];
let questions = [{ id: 54, questionText: 'Which chart best shows a time series?', assessmentTitle: 'Chart design quiz', courseTitle: 'Data Visualization Essentials', reportCount: 3, status: 'ESCALATED' }, { id: 55, questionText: 'Which join preserves unmatched rows from both tables?', assessmentTitle: 'SQL joins', courseTitle: 'SQL for Analysts', reportCount: 4, status: 'ESCALATED' }];
const exams = [{ examId: 9, title: 'Frontend foundations', courseTitle: 'Web Development Foundations', startWindow: iso(4 * D), endWindow: iso(4 * D + 7), timeZone: 'Asia/Kolkata', status: 'SCHEDULED', attemptCount: 0 }, { examId: 10, title: 'SQL for Analysts assessment', courseTitle: 'SQL for Analysts', startWindow: iso(-3 * D), endWindow: iso(-3 * D + 7), timeZone: 'Asia/Kolkata', status: 'COMPLETED', attemptCount: 32 }];
let attempts = [{ attemptId: 12, examTitle: 'SQL for Analysts assessment', studentName: 'Zoya Ali', tabSwitchCount: 3, fullscreenExitCount: 1, reviewStatus: 'PENDING' }, { attemptId: 13, examTitle: 'SQL for Analysts assessment', studentName: 'Kabir Singh', tabSwitchCount: 6, fullscreenExitCount: 2, reviewStatus: 'ESCALATED' }];
const timeline = (id) => ({ events: [
  { id: 1, eventType: 'EXAM_STARTED', eventTimestamp: iso(-3 * D), severity: 'LOW' },
  { id: 2, eventType: 'TAB_SWITCH', eventTimestamp: iso(-3 * D + 0.2), durationSeconds: 14, severity: 'MEDIUM' },
  { id: 3, eventType: 'FULLSCREEN_EXIT', eventTimestamp: iso(-3 * D + 0.4), durationSeconds: 48, severity: 'HIGH' },
  ...(id === 13 ? [{ id: 4, eventType: 'TAB_SWITCH', eventTimestamp: iso(-3 * D + 0.6), durationSeconds: 120, severity: 'HIGH' }] : []),
  { id: 5, eventType: 'EXAM_SUBMITTED', eventTimestamp: iso(-3 * D + 0.9), severity: 'LOW' },
] });

const order = (id, name, course, amount, method, refundStatus = 'NONE') => ({ id, orderId: `OLP-DEMO-${id}`, invoiceNumber: `DEMO-INV-${id}`, studentName: name, studentEmail: `${name.toLowerCase().replace(' ', '.')}@example.com`, courseTitle: course, amount, paymentMethod: method, status: 'success', refundStatus });
let orders = [order(501, 'Aarav Mehta', 'Web Development Foundations', 1499, 'UPI'), order(502, 'Neha Rao', 'Data Visualization Essentials', 699, 'CARD', 'refunded'), order(503, 'Nisha Bose', 'SQL for Analysts', 899, 'UPI'), order(504, 'Kabir Singh', 'Applied Statistics', 1299, 'CARD'), order(505, 'Zoya Ali', 'Accessible Interface Design', 749, 'UPI')];
let refundQueue = [
  { eventId: 31, paymentId: 503, orderId: 'OLP-DEMO-503', requesterId: 32, studentName: 'Nisha Bose', courseTitle: 'SQL for Analysts', amount: 899, reason: 'I bought the wrong course. I meant to buy SQL for Beginners and have not started any lessons.', status: 'pending', createdAt: iso(-30) },
  { eventId: 32, paymentId: 505, orderId: 'OLP-DEMO-505', requesterId: 34, studentName: 'Zoya Ali', courseTitle: 'Accessible Interface Design', amount: 749, reason: 'Charged twice on my card for the same course.', status: 'pending', createdAt: iso(-8) },
  { eventId: 30, paymentId: 502, orderId: 'OLP-DEMO-502', requesterId: 24, studentName: 'Neha Rao', courseTitle: 'Data Visualization Essentials', amount: 699, reason: 'Duplicate enrolment payment.', status: 'approved', decisionRecord: { reason: 'Duplicate charge confirmed with the gateway.', approvedAmount: 699 } },
];
let earnings = [
  { id: 71, orderId: 'OLP-DEMO-501', courseTitle: 'Web Development Foundations', grossAmount: 1499, platformFee: 299.8, netEarning: 1199.2, payoutStatus: 'processing' },
  { id: 72, orderId: 'OLP-DEMO-503', courseTitle: 'SQL for Analysts', grossAmount: 899, platformFee: 179.8, netEarning: 719.2, payoutStatus: 'unpaid' },
  { id: 73, orderId: 'OLP-DEMO-504', courseTitle: 'Applied Statistics', grossAmount: 1299, platformFee: 259.8, netEarning: 1039.2, payoutStatus: 'paid' },
  { id: 74, orderId: 'OLP-DEMO-505', courseTitle: 'Accessible Interface Design', grossAmount: 749, platformFee: 149.8, netEarning: 599.2, payoutStatus: 'halted' },
];
let finAudit = [{ eventId: 301, recordedAt: iso(-30), type: 'REFUND_REQUESTED', orderId: 'OLP-DEMO-503', status: 'pending', requesterId: 32 }, { eventId: 302, recordedAt: iso(-2 * D), type: 'PAYOUT_HALTED', earningId: 74, reason: 'Chargeback opened by the card network', actorId: 7 }];
let policy = { commissionRate: 0.2, taxRate: 0.18, defaultPrice: 499 };
let governance = { financialRetentionDays: 2557, adminAuditRetentionDays: 1095, withholdingRate: 0.1, commissionTaxRate: 0.18 };
let coupons = [
  { id: 1, code: 'WELCOME15', discountPercentage: 15, maxDiscountAmount: 300, timesUsed: 17, usageLimit: 100, isActive: true, validUntil: iso(30 * D) },
  { id: 2, code: 'STUDY25', discountPercentage: 25, maxDiscountAmount: 450, timesUsed: 50, usageLimit: 50, isActive: false, validUntil: iso(-2 * D) },
  { id: 3, code: 'DECEMBER20', discountPercentage: 20, maxDiscountAmount: 400, timesUsed: 8, usageLimit: 75, isActive: true, validUntil: iso(28 * D) },
  { id: 4, code: 'SQLSTART', fixedDiscountAmount: 150, timesUsed: 4, usageLimit: 25, isActive: true, minOrderAmount: 500, validUntil: iso(14 * D) },
];
let settings = { certificateIssuerName: 'Focotech', aiAssistantEnabled: false, gamificationEnabled: true };
let announcements = [{ id: 12, title: 'December instructor office hours', targetSegment: 'INSTRUCTORS', status: 'SENT', recipientCount: 12, sentAt: iso(-D) }, { id: 13, title: 'Certificates are ready for November completions', targetSegment: 'STUDENTS', status: 'SENT', recipientCount: 108, sentAt: iso(-10) }];
let templates = [
  { id: 2, templateKey: 'enrollment', name: 'Enrolment confirmation', channel: 'EMAIL', subject: 'Welcome to {{courseTitle}}', bodyTemplate: 'Hi {{name}},\n\nYou are enrolled in {{courseTitle}}. Open your dashboard to start the first lesson.', active: true, placeholders: ['{{name}}', '{{courseTitle}}'] },
  { id: 3, templateKey: 'certificate-ready', name: 'Certificate ready', channel: 'EMAIL', subject: 'Your certificate is ready', bodyTemplate: 'Hi {{name}},\n\nYour certificate for {{courseTitle}} is ready. Its code is {{certificateCode}}.', active: true, placeholders: ['{{name}}', '{{courseTitle}}', '{{certificateCode}}'] },
  { id: 4, templateKey: 'payment-confirmed', name: 'Payment confirmation', channel: 'EMAIL', subject: 'Payment received', bodyTemplate: 'Your receipt is available in Billing.', active: false },
];
let integrations = [{ integrationType: 'EMAIL', providerName: 'Demo mail provider', enabled: true, status: 'HEALTHY', lastCheckedAt: iso(-3) }, { integrationType: 'PAYMENT', providerName: 'Sandbox gateway', enabled: true, status: 'HEALTHY', lastCheckedAt: iso(-1) }, { integrationType: 'STORAGE', providerName: 'Demo object storage', enabled: false, status: 'UNKNOWN' }];
let retention = { userAccountRetentionDays: 365, deletedUserPurgeDays: 30, examMonitoringLogRetentionDays: 90, auditLogRetentionDays: 365, requireExplicitConsent: true, autoAnonymizeOnDelete: false };
let audit = [
  { id: 1, createdAt: iso(-2), actorName: 'Tara Shah', actorEmail: 'tara.shah@example.com', action: 'COURSE_APPROVED', targetType: 'COURSE', targetId: 105, targetName: 'Accessible Interface Design', previousState: 'pending', newState: 'published', details: 'Content and captions reviewed.' },
  { id: 2, createdAt: iso(-5), actorName: 'Dev Patel', actorEmail: 'dev.patel@example.com', action: 'USER_SUSPENDED', targetType: 'USER', targetId: 24, targetName: 'Neha Rao', previousState: 'active', newState: 'suspended', details: 'Repeated spam in course discussions.' },
  { id: 3, createdAt: iso(-26), actorName: 'Tara Shah', actorEmail: 'tara.shah@example.com', action: 'INSTRUCTOR_APPROVED', targetType: 'USER', targetId: 27, targetName: 'Leah Kim', previousState: 'pending', newState: 'active', details: 'Credentials reviewed.' },
  { id: 4, createdAt: iso(-28), actorName: 'Tara Shah', actorEmail: 'tara.shah@example.com', action: 'ANNOUNCEMENT_PUBLISHED', targetType: 'ANNOUNCEMENT', targetId: 13, targetName: 'November certificates', previousState: 'draft', newState: 'sent' },
];
const log = (action, targetType, targetId, targetName, previousState, newState, details) => { audit = [{ id: nextId(), createdAt: iso(0), actorName: adminUser.name, actorEmail: adminUser.email, action, targetType, targetId, targetName, previousState, newState, details }, ...audit]; };

const blob = (t, type) => new Blob([t], { type });
const raw = (d, type) => ({ __raw: true, data: d, type });
const statusOf = (c) => String(c.status).toLowerCase().replace(/^pending$/, 'pending_review');
const user = (id) => users.find((u) => u.id === Number(id));

const routes = [
  ['get', /^\/auth\/me$/, () => adminUser],
  ['get', /^\/admin\/dashboard\/stats$/, () => ({ totalUsers: 128, totalCourses: courses.length, activeCourses: courses.filter((c) => c.status === 'PUBLISHED').length, totalEnrollments: 413, totalRevenue: 89250 })],
  ['get', /^\/admin\/dashboard\/instructors$/, () => [['Maya Shah', 3, 2, 141, 4.7], ['Ishan Rao', 2, 1, 86, 4.6], ['Leah Kim', 2, 1, 51, 4.8], ['Ananya Sen', 1, 1, 64, 4.9], ['Omar Khan', 1, 0, 0, null]].map(([instructorName, totalCourses, publishedCourses, totalEnrollments, averageRating], i) => ({ instructorId: 18 + i, instructorName, totalCourses, publishedCourses, totalEnrollments, averageRating }))],
  ['get', /^\/admin\/reports\/export$/, () => raw(blob('Metric,Value\nTotal users,128\nActive courses,3\n', 'text/csv'), 'text/csv')],
  ['get', /^\/admin\/users$/, (c) => { const p = c.params || {}; const q = String(p.search || '').toLowerCase(); return paged(users.filter((u) => (!p.role || u.role === p.role) && (!p.status || u.accountStatus === p.status) && (!q || `${u.name} ${u.email}`.toLowerCase().includes(q))), p); }],
  ['post', /^\/admin\/users$/, (c) => { const b = body(c); const n = { id: nextId(), accountStatus: 'active', ...b }; delete n.password; users.unshift(n); return n; }],
  ['put', /^\/admin\/users\/(\d+)$/, (c, m) => Object.assign(user(m[1]), body(c))],
  ['put', /^\/admin\/users\/(\d+)\/(suspend|activate)$/, (c, m) => { const u = user(m[1]); const prev = u.accountStatus; u.accountStatus = m[2] === 'suspend' ? 'suspended' : 'active'; log(m[2] === 'suspend' ? 'USER_SUSPENDED' : 'USER_ACTIVATED', 'USER', u.id, u.name, prev, u.accountStatus); return u; }],
  ['post', /^\/admin\/users\/(\d+)\/password-reset$/, () => ({})],
  ['delete', /^\/admin\/users\/(\d+)$/, (c, m) => { const u = user(m[1]); users.splice(users.indexOf(u), 1); log('USER_DELETED', 'USER', u.id, u.name, u.accountStatus, 'deleted'); return null; }],
  ['get', /^\/admin\/roles(?:\/assignments)?$/, () => roles],
  ['get', /^\/admin\/roles\/permissions$/, () => permissions],
  ['post', /^\/admin\/roles\/assign$/, (c) => { const b = body(c); const u = user(b.userId); roles = [{ userId: b.userId, name: u?.name || `User #${b.userId}`, email: u?.email, adminRole: b.adminRole, active: true }, ...roles.filter((r) => r.userId !== b.userId)]; return {}; }],
  ['delete', /^\/admin\/roles\/(\d+)$/, (c, m) => { roles = roles.map((r) => (r.userId === Number(m[1]) ? { ...r, active: false } : r)); return null; }],

  ['get', /^\/admin\/instructors\/pending$/, (c) => paged(pendingInstructors, c.params)],
  ['get', /^\/admin\/instructors\/(\d+)\/credentials$/, (c, m) => creds[m[1]] || []],
  ['put', /^\/admin\/instructors\/(\d+)\/(approve|reject)$/, (c, m) => { const i = pendingInstructors.find((x) => x.id === Number(m[1])); pendingInstructors = pendingInstructors.filter((x) => x !== i); log(m[2] === 'approve' ? 'INSTRUCTOR_APPROVED' : 'INSTRUCTOR_REJECTED', 'USER', i.id, i.name, 'pending', m[2] === 'approve' ? 'active' : 'rejected'); return {}; }],
  ['get', /^\/admin\/payout-accounts\/pending$/, () => payoutAccounts],
  ['post', /^\/admin\/payout-accounts\/(\d+)\/verify$/, (c, m) => { payoutAccounts = payoutAccounts.filter((a) => a.instructorId !== Number(m[1])); return {}; }],
  ['get', /^\/payments\/bank-accounts\/pending$/, () => bankAccounts],
  ['post', /^\/payments\/bank-accounts\/decide$/, (c) => { bankAccounts = bankAccounts.filter((a) => a.id !== body(c).accountId); return {}; }],

  ['get', /^\/admin\/courses\/pending$/, (c) => paged(courses.filter((x) => statusOf(x) === 'pending_review'), c.params)],
  ['get', /^\/admin\/courses$/, (c) => { const p = c.params || {}; const q = String(p.search || '').toLowerCase(); return paged(courses.filter((x) => (!p.status || statusOf(x) === p.status) && (!q || `${x.title} ${x.description} ${x.instructorName}`.toLowerCase().includes(q))), p); }],
  ['put', /^\/admin\/courses\/(\d+)\/(approve|unpublish|archive|reject|request-changes)$/, (c, m) => { const x = courses.find((k) => k.id === Number(m[1])); const prev = x.status; x.status = { approve: 'PUBLISHED', unpublish: 'DRAFT', archive: 'ARCHIVED', reject: 'REJECTED', 'request-changes': 'CHANGES_REQUESTED' }[m[2]]; log({ approve: 'COURSE_APPROVED', unpublish: 'COURSE_UNPUBLISHED', reject: 'COURSE_REJECTED', 'request-changes': 'COURSE_CHANGES_REQUESTED', archive: 'COURSE_UNPUBLISHED' }[m[2]], 'COURSE', x.id, x.title, prev.toLowerCase(), x.status.toLowerCase(), body(c).reason); return x; }],
  ['delete', /^\/admin\/courses\/(\d+)$/, (c, m) => { const x = courses.find((k) => k.id === Number(m[1])); courses = courses.filter((k) => k !== x); log('COURSE_DELETED', 'COURSE', x.id, x.title, x.status.toLowerCase(), 'deleted'); return null; }],
  ['get', /^\/admin\/courses\/(\d+)\/instructors$/, (c, m) => team[m[1]] || (team[m[1]] = [{ instructorId: 18, name: courses.find((k) => k.id === Number(m[1]))?.instructorName || 'Owner', role: 'OWNER' }])],
  ['post', /^\/admin\/courses\/(\d+)\/instructors$/, (c, m) => { const b = body(c); (team[m[1]] = team[m[1]] || []).push({ instructorId: b.instructorId, name: user(b.instructorId)?.name || `Instructor #${b.instructorId}`, role: b.role }); return {}; }],
  ['delete', /^\/admin\/courses\/(\d+)\/instructors\/(\d+)$/, (c, m) => { team[m[1]] = (team[m[1]] || []).filter((t) => t.instructorId !== Number(m[2])); return null; }],
  ['get', /^\/admin\/association-requests$/, () => associations],
  ['put', /^\/admin\/association-requests\/(\d+)\/(approve|reject)$/, (c, m) => { associations = associations.map((a) => (a.id === Number(m[1]) ? { ...a, status: m[2] === 'approve' ? 'APPROVED' : 'REJECTED' } : a)); return {}; }],

  ['get', /^\/admin\/moderation\/queue$/, (c) => (c.params?.status ? reports.filter((r) => r.status === c.params.status) : reports)],
  ['post', /^\/admin\/moderation\/reports\/(\d+)\/action$/, (c, m) => { const a = body(c).action; reports = reports.map((r) => (r.id === Number(m[1]) ? { ...r, status: a === 'DISMISS' ? 'DISMISSED' : a === 'EDIT' ? 'EDITED' : 'REMOVED' } : r)); return {}; }],
  ['get', /^\/admin\/reported-questions\/escalated$/, () => questions],
  ['post', /^\/admin\/reported-questions\/(\d+)\/override$/, (c, m) => { questions = questions.map((q) => (q.id === Number(m[1]) ? { ...q, status: body(c).action === 'INVALIDATE' ? 'RESOLVED_INVALIDATED' : 'DISMISSED' } : q)); return {}; }],
  ['get', /^\/admin\/exams\/schedules$/, () => exams],
  ['get', /^\/admin\/exams\/(\d+)\/monitoring-logs$/, (c, m) => (m[1] === '10' ? timeline(13).events.map((e) => ({ ...e, studentName: 'Kabir Singh' })) : [])],
  ['get', /^\/admin\/exams\/incidents$/, () => attempts],
  ['get', /^\/admin\/exams\/attempts\/(\d+)\/monitoring-timeline$/, (c, m) => timeline(Number(m[1]))],
  ['post', /^\/admin\/exams\/attempts\/(\d+)\/invalidate$/, (c, m) => { attempts = attempts.map((a) => (a.attemptId === Number(m[1]) ? { ...a, reviewStatus: 'INVALIDATED' } : a)); return {}; }],

  ['get', /^\/payments\/reconciliation\/report$/, () => { const ok = orders.filter((o) => o.refundStatus !== 'refunded'); const gross = orders.reduce((s, o) => s + o.amount, 0); return { status: 'BALANCED', discrepancyDetails: [], grossCapturedVolume: gross, successfulOrdersCount: orders.length, netPlatformRevenue: ok.reduce((s, o) => s + o.amount * 0.2, 0), totalInstructorLiabilities: ok.reduce((s, o) => s + o.amount * 0.8, 0), totalRefundedAmount: gross - ok.reduce((s, o) => s + o.amount, 0), refundedOrdersCount: orders.length - ok.length }; }],
  ['get', /^\/payments\/admin\/transactions$/, (c) => paged(orders, { ...c.params, size: 50 })],
  ['get', /^\/payments\/refunds\/page$/, () => paged(refundQueue.filter((r) => r.status === 'approved').map((r) => ({ refundId: r.eventId, orderId: r.orderId, courseTitle: r.courseTitle, amount: r.decisionRecord?.approvedAmount ?? r.amount, reason: r.decisionRecord?.reason, status: 'completed' })), { size: 50 })],
  ['get', /^\/payments\/governance\/audit$/, () => finAudit],
  ['get', /^\/payments\/disputes\/([^/]+)\/evidence$/, (c, m) => ({ orderId: decodeURIComponent(m[1]), gatewayReference: 'pay_DEMO8812', capturedAt: iso(-6 * D), paymentMethod: 'UPI', ipCountry: 'IN', courseAccess: { firstOpenedAt: iso(-6 * D + 1), lessonsCompleted: 4, lastActiveAt: iso(-1 * D) }, receiptSent: true })],
  ['get', /^\/payments\/invoices\/([^/]+)\/(download|commission)$/, () => raw(blob('<!doctype html><title>Receipt</title><p>Sample receipt</p>', 'text/html'), 'text/html')],
  ['post', /^\/payments\/refunds\/exceptions$/, (c) => { const b = body(c); const o = orders.find((x) => x.orderId === b.paymentId); refundQueue.unshift({ eventId: nextId(), paymentId: o?.id, orderId: b.paymentId, studentName: o?.studentName, courseTitle: o?.courseTitle, amount: o?.amount, reason: b.reason, status: 'pending', createdAt: iso(0) }); return {}; }],
  ['get', /^\/payments\/refunds\/exceptions\/queue$/, (c) => { const p = c.params || {}; const s = String(p.search || '').toLowerCase(); const list = refundQueue.filter((r) => (p.status === 'history' || !p.status ? true : r.status === p.status) && (!s || `${r.orderId} ${r.studentName}`.toLowerCase().includes(s))); const pend = refundQueue.filter((r) => r.status === 'pending'); return { ...paged(list, { page: p.page, size: 10 }), pendingCount: pend.length, oldestPendingAt: pend.map((r) => r.createdAt).sort()[0] || null }; }],
  ['post', /^\/payments\/refunds\/exceptions\/(\d+)\/decision$/, (c, m) => { const b = body(c); const r = refundQueue.find((x) => x.eventId === Number(m[1])); r.status = b.decision; r.decisionRecord = { reason: b.reason, approvedAmount: b.approvedAmount != null ? Number(b.approvedAmount) : null }; if (b.decision === 'approved') { const o = orders.find((x) => x.orderId === r.orderId); if (o) o.refundStatus = 'refunded'; } finAudit.unshift({ eventId: nextId(), recordedAt: iso(0), type: `REFUND_${b.decision.toUpperCase()}`, orderId: r.orderId, reason: b.reason, actorId: adminUser.id }); return r; }],
  ['get', /^\/payments\/instructor\/earnings\/page$/, () => ({ summary: { sales: earnings }, totalPages: 1 })],
  ['post', /^\/payments\/instructor\/payouts\/(\d+)\/(settle|halt|unhalt)$/, (c, m) => { const e = earnings.find((x) => x.id === Number(m[1])); e.payoutStatus = { settle: 'paid', halt: 'halted', unhalt: 'unpaid' }[m[2]]; finAudit.unshift({ eventId: nextId(), recordedAt: iso(0), type: `PAYOUT_${m[2].toUpperCase()}`, earningId: e.id, reason: body(c).reason, actorId: adminUser.id }); return e; }],

  ['get', /^\/payments\/policy$/, () => policy],
  ['put', /^\/payments\/policy$/, (c) => (policy = { ...policy, ...body(c) })],
  ['put', /^\/payments\/policy\/courses\/(\d+)$/, () => ({})],
  ['patch', /^\/payments\/currencies\/rates$/, (c) => { finAudit.unshift({ eventId: nextId(), recordedAt: iso(0), type: 'FX_RATE_UPDATED', currency: body(c).currency, rate: body(c).rate, actorId: adminUser.id }); return {}; }],
  ['get', /^\/payments\/coupons\/admin\/all$/, () => coupons],
  ['post', /^\/payments\/coupons\/create$/, (c) => { const n = { id: nextId(), timesUsed: 0, isActive: true, ...body(c) }; coupons = [n, ...coupons]; return n; }],
  ['patch', /^\/payments\/coupons\/(\d+)\/toggle$/, (c, m) => { coupons = coupons.map((k) => (k.id === Number(m[1]) ? { ...k, isActive: !k.isActive } : k)); return {}; }],
  ['get', /^\/payments\/governance\/policy$/, () => governance],
  ['put', /^\/payments\/governance\/policy$/, (c) => (governance = { ...governance, ...body(c) })],

  ['get', /^\/admin\/settings$/, () => settings],
  ['put', /^\/admin\/settings$/, (c) => (settings = { ...settings, ...body(c) })],
  ['get', /^\/admin\/announcements$/, () => announcements],
  ['post', /^\/admin\/announcements$/, (c) => { const b = body(c); const n = { id: nextId(), ...b, status: 'SENT', recipientCount: { ALL: 128, STUDENTS: 108, INSTRUCTORS: 12, ADMINS: 3, COURSE: 41 }[b.targetSegment], sentAt: iso(0) }; announcements = [n, ...announcements]; log('ANNOUNCEMENT_PUBLISHED', 'ANNOUNCEMENT', n.id, n.title, 'draft', 'sent'); return n; }],
  ['get', /^\/admin\/notification-templates$/, () => templates],
  ['put', /^\/admin\/notification-templates\/([^/]+)$/, (c, m) => { templates = templates.map((t) => (t.templateKey === decodeURIComponent(m[1]) ? { ...t, ...body(c) } : t)); return {}; }],
  ['post', /^\/admin\/notification-templates\/([^/]+)\/preview$/, (c, m) => { const t = templates.find((x) => x.templateKey === decodeURIComponent(m[1])); const fill = (s = '') => s.replace(/{{name}}/g, 'Aarav').replace(/{{courseTitle}}/g, 'Web Development Foundations').replace(/{{certificateCode}}/g, 'OLP-7F3K-92QD'); return { subject: fill(t.subject), body: fill(t.bodyTemplate) }; }],
  ['get', /^\/admin\/integrations$/, () => integrations],
  ['put', /^\/admin\/integrations\/([^/]+)$/, (c, m) => { const b = body(c); delete b.apiKey; integrations = integrations.map((i) => (i.integrationType === decodeURIComponent(m[1]) ? { ...i, ...b } : i)); return {}; }],
  ['post', /^\/admin\/integrations\/([^/]+)\/health-check$/, (c, m) => { integrations = integrations.map((i) => (i.integrationType === decodeURIComponent(m[1]) ? { ...i, status: i.enabled ? 'HEALTHY' : 'UNKNOWN', lastCheckedAt: iso(0) } : i)); return {}; }],
  ['get', /^\/admin\/compliance\/retention$/, () => retention],
  ['put', /^\/admin\/compliance\/retention$/, (c) => (retention = { ...retention, ...body(c) })],
  ['get', /^\/admin\/compliance\/users\/(\d+)\/export$/, (c, m) => ({ user: user(m[1]) || { id: Number(m[1]) }, enrolments: [], payments: [] })],
  ['post', /^\/admin\/compliance\/users\/(\d+)\/anonymize$/, () => ({})],
  ['get', /^\/admin\/audit-logs$/, (c) => { const p = c.params || {}; const q = String(p.search || '').toLowerCase(); return paged(audit.filter((l) => (!p.action || l.action === p.action) && (!p.targetType || l.targetType === p.targetType) && (!q || `${l.actorName} ${l.targetName} ${l.details || ''}`.toLowerCase().includes(q))), p); }],
];

export function installAdminPreview() {
  window.__OLP_ADMIN_PREVIEW__ = true;
  try {
    localStorage.setItem('olp_token', 'preview-token');
    localStorage.setItem('olp_user', JSON.stringify(adminUser));
  } catch { /* storage can be unavailable in sandboxed previews */ }
  if (!window.location.hash.startsWith('#dashboard')) window.location.hash = 'dashboard';
  api.defaults.adapter = async (config) => {
    const method = (config.method || 'get').toLowerCase();
    const url = (config.url || '').replace(/\?.*$/, '');
    for (const [m, re, fn] of routes) {
      const match = m === method && url.match(re);
      if (match) {
        await new Promise((r) => setTimeout(r, 120));
        const out = fn(config, match);
        if (out && out.__raw) return { data: out.data, status: 200, statusText: 'OK', headers: { 'content-type': out.type }, config, request: {} };
        return { data: out ?? null, status: 200, statusText: 'OK', headers: { 'content-type': 'application/json' }, config, request: {} };
      }
    }
    const error = new Error(`Preview has no sample for ${method.toUpperCase()} ${url}`);
    error.config = config; error.response = { status: 404, data: { message: 'Not available in the UI preview.' }, headers: {}, config };
    throw error;
  };
}
