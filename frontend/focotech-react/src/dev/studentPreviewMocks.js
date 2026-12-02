// DEV-ONLY sample responses for previewing the student portal without a backend.
// Loaded only by src/dev/studentPreview.jsx when VITE_STUDENT_UI_PREVIEW=true.
// None of this ships in the production bundle, and the portal shows a banner
// saying the data is sample data whenever this mode is on.
import api from '../services/api';

const now = Date.now();
const iso = (offsetHours) => new Date(now + offsetHours * 3600 * 1000).toISOString().slice(0, 19);
const day = 24;

const courses = [
  { courseId: 101, title: 'Full-Stack Web Development with React & Spring', instructorName: 'Dr. Sarah Chen', enrolledAt: iso(-40 * day) },
  { courseId: 102, title: 'Relational Databases and SQL Design', instructorName: 'Dr. Sarah Chen', enrolledAt: iso(-25 * day) },
  { courseId: 103, title: 'Python for Data Analysis', instructorName: 'Prof. James Wilson', enrolledAt: iso(-12 * day) },
  { courseId: 104, title: 'Machine Learning Foundations', instructorName: 'Prof. James Wilson', enrolledAt: iso(-3 * day) },
];
const lectureTitles = {
  101: ['Course orientation', 'How the web works', 'React components and props', 'State and effects', 'REST APIs with Spring Boot', 'JWT authentication', 'Deploying with Docker'],
  102: ['Why relational?', 'Entities and relationships', 'Normalisation to 3NF', 'Indexes and query plans', 'Transactions and isolation', 'Designing for analytics'],
  103: ['NumPy arrays', 'Pandas DataFrames', 'Cleaning messy data', 'Grouping and aggregation', 'Visualising with Matplotlib'],
  104: ['What is learning?', 'Linear regression', 'Gradient descent', 'Classification and logistic regression', 'Evaluating models'],
};
const placeholder = (t) => `data:text/html;charset=utf-8,${encodeURIComponent(`<body style="margin:0;display:grid;place-items:center;height:100vh;background:#16181d;color:#e9e4da;font:600 16px system-ui"><div style="text-align:center"><div style="font-size:44px">▶</div>${t}<div style="font:400 12px system-ui;color:#9b958b;margin-top:6px">Video player · preview placeholder</div></div></body><!--`)}`;
const lectures = Object.fromEntries(Object.entries(lectureTitles).map(([cid, titles]) => [cid, titles.map((title, i) => ({
  id: Number(cid) * 100 + i + 1, courseId: Number(cid), title, orderIndex: i, position: i, locked: Number(cid) === 104 && i === 4,
  embedUrl: placeholder(title), thumbnailUrl: null, createdAt: iso(-30 * day),
}))]));
const completed = { 101: [10101, 10102, 10103, 10104, 10105], 102: [10201, 10202, 10203], 103: [10301, 10302, 10303, 10304], 104: [] };

const topics = [
  { topic: 'React state', evaluatedAnswers: 14, awardedMarks: 25, maximumMarks: 28, percentage: 89.3, needsPractice: false },
  { topic: 'REST design', evaluatedAnswers: 10, awardedMarks: 16, maximumMarks: 20, percentage: 80, needsPractice: false },
  { topic: 'SQL joins', evaluatedAnswers: 12, awardedMarks: 14, maximumMarks: 22, percentage: 63.6, needsPractice: false },
  { topic: 'Normalisation', evaluatedAnswers: 8, awardedMarks: 7, maximumMarks: 16, percentage: 43.8, needsPractice: true },
  { topic: 'Indexes', evaluatedAnswers: 6, awardedMarks: 9, maximumMarks: 12, percentage: 75, needsPractice: false },
  { topic: 'Pandas', evaluatedAnswers: 7, awardedMarks: 10, maximumMarks: 14, percentage: 71.4, needsPractice: false },
  { topic: 'JWT security', evaluatedAnswers: 5, awardedMarks: 4, maximumMarks: 10, percentage: 40, needsPractice: true },
  { topic: 'Transactions', evaluatedAnswers: 4, awardedMarks: 6, maximumMarks: 8, percentage: 75, needsPractice: false },
];
const results = [
  { attemptId: 9001, courseId: 101, courseTitle: courses[0].title, type: 'QUIZ', assessmentId: 501, title: 'React fundamentals quiz', awardedMarks: 18, maximumMarks: 20, percentage: 90, assessedAt: iso(-20 * day) },
  { attemptId: 9002, courseId: 102, courseTitle: courses[1].title, type: 'QUIZ', assessmentId: 502, title: 'ER modelling check', awardedMarks: 12, maximumMarks: 20, percentage: 60, assessedAt: iso(-16 * day) },
  { attemptId: 9003, courseId: 101, courseTitle: courses[0].title, type: 'EXAM', assessmentId: 701, title: 'Mid-term: frontend', awardedMarks: 41, maximumMarks: 50, percentage: 82, assessedAt: iso(-11 * day) },
  { attemptId: 9004, courseId: 102, courseTitle: courses[1].title, type: 'QUIZ', assessmentId: 503, title: 'Normalisation quiz', awardedMarks: 7, maximumMarks: 16, percentage: 43.8, assessedAt: iso(-7 * day) },
  { attemptId: 9005, courseId: 103, courseTitle: courses[2].title, type: 'ASSIGNMENT', assessmentId: 801, title: 'Cleaning a sales dataset', awardedMarks: 17, maximumMarks: 20, percentage: 85, assessedAt: iso(-4 * day) },
  { attemptId: 9006, courseId: 101, courseTitle: courses[0].title, type: 'QUIZ', assessmentId: 504, title: 'Spring REST quiz', awardedMarks: 16, maximumMarks: 20, percentage: 80, assessedAt: iso(-2 * day) },
];
const trend = (() => { let sum = 0; return results.slice().sort((a, b) => a.assessedAt.localeCompare(b.assessedAt)).map((r, i) => { sum += r.percentage; return { assessedAt: r.assessedAt, type: r.type, assessmentId: r.assessmentId, attemptId: r.attemptId, percentage: r.percentage, runningAveragePercentage: sum / (i + 1) }; }); })();

const quizzes = [
  { quizId: 504, courseId: 101, title: 'Spring REST quiz', status: 'PUBLISHED', timeLimitMinutes: 15, numberOfQuestions: 4, totalMarks: 20, passingMarks: 10, maxAttempts: 3, attemptsUsed: 1, remainingAttempts: 2, currentlyAvailable: true, negativeMarking: true, partialMarking: true, numericTolerance: 0.5, markingRulesSummary: 'Each wrong single-choice answer deducts 1 mark. Multi-select earns partial marks. Numerical answers accept ±0.5.' },
  { quizId: 505, courseId: 101, title: 'JWT and security basics', status: 'PUBLISHED', timeLimitMinutes: 10, numberOfQuestions: 5, totalMarks: 10, maxAttempts: 2, attemptsUsed: 0, remainingAttempts: 2, currentlyAvailable: false, availabilityMessage: `Opens ${new Date(now + 2 * day * 3600e3).toDateString()}` },
];
const quizQuestions = [
  { questionId: 1, questionText: 'Which HTTP method should a REST API use to partially update a resource?', questionType: 'MULTIPLE_CHOICE', optionsJson: JSON.stringify(['GET', 'PUT', 'PATCH', 'DELETE']), marks: 5, orderIndex: 0, savedAnswer: null },
  { questionId: 2, questionText: 'Select every annotation that maps an HTTP request to a Spring controller method.', questionType: 'MULTIPLE_SELECT', optionsJson: JSON.stringify(['@GetMapping', '@Entity', '@PostMapping', '@RequestMapping']), marks: 5, orderIndex: 1, savedAnswer: null },
  { questionId: 3, questionText: 'A 401 response means the client is authenticated but not allowed to access the resource.', questionType: 'TRUE_FALSE', optionsJson: null, marks: 5, orderIndex: 2, savedAnswer: null },
  { questionId: 4, questionText: 'In one or two sentences, explain why APIs should be stateless.', questionType: 'DESCRIPTIVE', optionsJson: null, marks: 5, orderIndex: 3, savedAnswer: null },
];
const exams = [
  { examId: 702, courseId: 101, title: 'Final exam: full-stack', state: 'UPCOMING', instructions: 'Answer all questions. The exam saves automatically. Leaving the exam tab is recorded.', startsAt: iso(3 * day), endsAt: iso(3 * day + 3), durationMinutes: 90, maxMarks: 100 },
  { examId: 703, courseId: 102, title: 'SQL practical exam', state: 'ONGOING', instructions: 'Two hours window, 45 minutes per attempt.', startsAt: iso(-1), endsAt: iso(2), durationMinutes: 45, maxMarks: 40 },
  { examId: 701, courseId: 101, title: 'Mid-term: frontend', state: 'COMPLETED', startsAt: iso(-11 * day), endsAt: iso(-11 * day + 2), durationMinutes: 60, maxMarks: 50 },
];
let sessions = [
  { id: 1, courseId: 102, courseTitle: courses[1].title, title: 'Revise normalisation (2NF → 3NF)', notes: null, startsAt: new Date(now + 5 * 3600e3).toISOString(), endsAt: new Date(now + 6 * 3600e3).toISOString(), completed: false },
  { id: 2, courseId: 101, courseTitle: courses[0].title, title: 'Finish JWT lecture', notes: null, startsAt: new Date(now + 28 * 3600e3).toISOString(), endsAt: new Date(now + 29 * 3600e3).toISOString(), completed: false },
  { id: 3, courseId: 103, courseTitle: courses[2].title, title: 'Pandas practice set', notes: null, startsAt: new Date(now + 52 * 3600e3).toISOString(), endsAt: new Date(now + 53.5 * 3600e3).toISOString(), completed: false },
];
const transactions = [
  { id: 1, orderId: 'ORD-24011', paymentId: 'pay_24011', invoiceNumber: 'INV-2026-0412', courseTitle: courses[0].title, amount: 2499, walletAmountUsed: 0, discountAmount: 500, currency: 'INR', paymentMethod: 'upi', status: 'success', refundStatus: 'none', createdAt: iso(-40 * day) },
  { id: 2, orderId: 'ORD-24102', paymentId: 'pay_24102', invoiceNumber: 'INV-2026-0488', courseTitle: courses[1].title, amount: 1799, walletAmountUsed: 200, discountAmount: 0, currency: 'INR', paymentMethod: 'card', status: 'success', refundStatus: 'none', createdAt: iso(-25 * day) },
  { id: 3, orderId: 'ORD-24177', paymentId: 'pay_24177', invoiceNumber: 'INV-2026-0531', courseTitle: courses[2].title, amount: 1299, walletAmountUsed: 0, discountAmount: 0, currency: 'INR', paymentMethod: 'netbanking', status: 'success', refundStatus: 'none', createdAt: iso(-12 * day) },
  { id: 4, orderId: 'ORD-24203', paymentId: 'pay_24203', invoiceNumber: 'INV-2026-0560', courseTitle: 'Intro to Cloud Computing', amount: 999, walletAmountUsed: 0, discountAmount: 0, currency: 'INR', paymentMethod: 'upi', status: 'success', refundStatus: 'refunded', refundAmount: 999, refundReason: 'Found an alternative course', createdAt: iso(-60 * day) },
];

let certificates = [{ id: 1, courseId: 99, courseTitle: 'Intro to Git and GitHub', certificateCode: 'OLP-7F3K-92QA', issuedAt: iso(-70 * day), studentName: 'Aarav Mehta', valid: true }];
let wallet = { balance: 350, transactions: [{ id: 1, type: 'credit', amount: 550, balance: 550, description: 'Top-up via upi', createdAt: iso(-30 * day) }, { id: 2, type: 'debit', amount: 200, balance: 350, description: 'Used for ORD-24102', createdAt: iso(-25 * day) }] };
let methods = [{ token: 'tok_demo_visa_4242', method: 'card', cardBrand: 'Visa', last4: '4242', expiry: '12/28', cardholderName: 'Aarav Mehta' }];
let subscriptions = [
  { id: 301, courseId: 103, courseTitle: 'Python for Data Analysis', planName: 'Monthly Plan', durationMonths: 1, monthlyPrice: 499, payableAmount: 499, status: 'active', nextRenewalAt: iso(-2), paymentMethodSummary: 'Visa •••• 4242', notice: { message: 'Your monthly renewal of ₹499.00 is due. Review and approve it to keep access.' } },
  { id: 302, courseId: 104, courseTitle: 'Machine Learning Foundations', planName: 'Quarterly Plan', durationMonths: 3, monthlyPrice: 699, payableAmount: 699, status: 'active', nextRenewalAt: iso(40 * day), paymentMethodSummary: 'Visa •••• 4242' },
];
const user = { id: 7, name: 'Aarav Mehta', email: 'aarav@student.example', role: 'student' };
const routes = [
  ['get', /^\/auth\/me$/, () => user],
  ['get', /^\/students\/my-courses$/, () => courses],
  ['get', /^\/courses$/, (c) => { const s = (c.params?.search || '').toLowerCase(); const all = [...courses.map((x) => ({ id: x.courseId, title: x.title, category: 'Development', instructors: [{ name: x.instructorName }] })), { id: 105, title: 'Data Structures in Java', category: 'Computer science', isFree: false, instructors: [{ name: 'Dr. Sarah Chen' }] }, { id: 106, title: 'SQL for Beginners (free)', category: 'Databases', isFree: true, instructors: [{ name: 'Prof. James Wilson' }] }]; return s ? all.filter((x) => x.title.toLowerCase().includes(s) || x.category.toLowerCase().includes(s)) : all; }],
  ['get', /^\/courses\/(\d+)\/lectures$/, (c, m) => lectures[m[1]] || []],
  ['get', /^\/courses\/(\d+)\/progress$/, (c, m) => { const tot = (lectures[m[1]] || []).length; const done = completed[m[1]] || []; return { courseId: Number(m[1]), completedCount: done.length, totalCount: tot, percentage: tot ? (done.length / tot) * 100 : 0, completedLectureIds: done }; }],
  ['post', /^\/courses\/(\d+)\/lectures\/(\d+)\/complete$/, (c, m) => { completed[m[1]] = [...new Set([...(completed[m[1]] || []), Number(m[2])])]; return { completed: true }; }],
  ['delete', /^\/courses\/(\d+)\/lectures\/(\d+)\/complete$/, (c, m) => { completed[m[1]] = (completed[m[1]] || []).filter((x) => x !== Number(m[2])); return { completed: false }; }],
  ['get', /^\/student\/performance\/overview$/, () => ({ enrolledCourseCount: 4, publishedResultCount: results.length, averageAssessmentPercentage: 73.5, averageCourseCompletionPercentage: 44.6, courses: courses.map((c) => { const tot = lectures[c.courseId].length; const done = (completed[c.courseId] || []).length; const rs = results.filter((r) => r.courseId === c.courseId); return { courseId: c.courseId, title: c.title, lectureCompletionPercentage: (done / tot) * 100, completedLectures: done, totalLectures: tot, publishedResultCount: rs.length, averageAssessmentPercentage: rs.length ? rs.reduce((s, r) => s + r.percentage, 0) / rs.length : null }; }) })],
  ['get', /^\/student\/performance\/topics$/, (c) => (c.params?.courseId ? topics.filter((_, i) => (c.params.courseId === 102 ? [2, 3, 4, 7] : c.params.courseId === 101 ? [0, 1, 6] : [5]).includes(i)) : topics)],
  ['get', /^\/student\/performance\/practice-topics$/, () => topics.filter((t) => t.needsPractice)],
  ['get', /^\/student\/performance\/results$/, (c) => (c.params?.courseId ? results.filter((r) => r.courseId === c.params.courseId) : results)],
  ['get', /^\/student\/performance\/trend$/, (c) => (c.params?.courseId ? trend.filter((t) => results.find((r) => r.attemptId === t.attemptId)?.courseId === c.params.courseId) : trend)],
  ['get', /^\/student\/gamification\/profile$/, () => ({ totalPoints: 1240, currentStreakDays: 6, longestStreakDays: 14, level: 4, rank: 12, badges: [{ id: 1, name: 'First quiz passed', description: 'Passed a quiz on the first try', isEarned: true, awardedAt: iso(-20 * day) }, { id: 2, name: 'Week-long streak', description: 'Studied 7 days in a row', isEarned: true, awardedAt: iso(-9 * day) }, { id: 3, name: 'Course finisher', isEarned: false }] })],
  ['get', /^\/student\/exams$/, () => exams],
  ['get', /^\/student\/exams\/(\d+)\/eligibility$/, (c, m) => ({ examId: Number(m[1]), isEligible: m[1] !== '702', denialReason: m[1] === '702' ? 'BEFORE_START_WINDOW' : null, denialMessage: m[1] === '702' ? 'This exam has not opened yet.' : null, studentProgressPercentage: 50, requiredProgressPercentage: 40, attemptsUsed: 0, maxAttempts: 1 })],
  ['get', /^\/student\/study-schedule\/sessions$/, () => sessions],
  ['post', /^\/student\/study-schedule\/sessions$/, (c) => { const b = JSON.parse(c.data); const s = { id: Date.now(), ...b, courseTitle: courses.find((x) => x.courseId === b.courseId)?.title, completed: false }; sessions = [...sessions, s]; return s; }],
  ['patch', /^\/student\/study-schedule\/sessions\/(\d+)\/completion$/, (c, m) => { sessions = sessions.map((s) => (s.id === Number(m[1]) ? { ...s, completed: c.params.completed } : s)); return sessions.find((s) => s.id === Number(m[1])); }],
  ['delete', /^\/student\/study-schedule\/sessions\/(\d+)$/, (c, m) => { sessions = sessions.filter((s) => s.id !== Number(m[1])); return null; }],
  ['get', /^\/students\/bookmarks$/, () => [{ courseId: 104, title: courses[3].title, instructorName: courses[3].instructorName, bookmarkedAt: iso(-2 * day) }]],
  ['get', /^\/student\/learning\/bookmarks\/lectures$/, () => [{ bookmarkId: 1, lectureId: 10106, lectureTitle: 'JWT authentication', courseId: 101, courseTitle: courses[0].title, bookmarkedAt: iso(-1 * day) }, { bookmarkId: 2, lectureId: 10204, lectureTitle: 'Indexes and query plans', courseId: 102, courseTitle: courses[1].title, bookmarkedAt: iso(-3 * day) }]],
  ['post', /^\/student\/learning\/lectures\/(\d+)\/bookmark$/, () => ({ isBookmarked: true })],
  ['get', /^\/student\/learning\/lectures\/(\d+)\/playback-position$/, () => ({ playbackPositionSeconds: 0 })],
  ['post', /^\/student\/learning\/lectures\/(\d+)\/playback-position$/, () => ({ message: 'ok' })],
  ['get', /^\/student\/learning\/lectures\/(\d+)\/materials$/, (c, m) => [{ id: 1, lectureId: Number(m[1]), title: 'Lecture slides', fileType: 'pdf', isDownloadable: true, viewOnly: false, downloadUrl: '/api/x', viewUrl: '/api/x' }, { id: 2, lectureId: Number(m[1]), title: 'Reading notes', fileType: 'pdf', isDownloadable: false, viewOnly: true, viewUrl: '/api/x' }]],
  ['get', /^\/student\/courses\/(\d+)\/announcements$/, () => [{ id: 1, title: 'Office hours moved to Thursday', content: 'This week’s live Q&A is on Thursday at 6 pm IST.', instructorName: 'Dr. Sarah Chen', isPinned: true, createdAt: iso(-1 * day) }]],
  ['get', /^\/student\/courses\/(\d+)\/discussions$/, () => [{ id: 11, title: 'When should I use PATCH instead of PUT?', content: 'The lecture used PUT for updates. Is PATCH better for partial changes?', studentName: 'Riya S.', isAnswered: true, replyCount: 2, createdAt: iso(-2 * day), lectureTitle: 'REST APIs with Spring Boot' }]],
  ['get', /^\/student\/discussions\/(\d+)$/, () => ({ discussion: {}, replies: [{ id: 1, content: 'Yes — PATCH for partial updates, PUT to replace the whole resource.', authorName: 'Dr. Sarah Chen', isInstructorReply: true, officialAnswer: true, createdAt: iso(-1.5 * day) }] })],
  ['get', /^\/student\/courses\/(\d+)\/completion-status$/, (c, m) => {
    const id = Number(m[1]); const tot = lectures[id].length; const done = (completed[id] || []).length; const pct = (done / tot) * 100;
    const req = 70; const quizzes = { 101: [2, 3], 102: [1, 2], 103: [1, 1], 104: [0, 2] }[id] || [0, 0];
    const eligible = pct >= req && quizzes[0] >= quizzes[1];
    return { eligible, courseId: id, lessonCompletionPercentage: pct, requiredLessonCompletionPercentage: req, lessonCriteriaSatisfied: pct >= req, totalQuizzes: quizzes[1], passedQuizzes: quizzes[0], quizCriteriaSatisfied: quizzes[0] >= quizzes[1], unmetCriteriaReasons: [], certificateIssued: certificates.some((x) => x.courseId === id) };
  }],
  ['post', /^\/student\/courses\/(\d+)\/certificate\/claim$/, (c, m) => { const id = Number(m[1]); const cert = { id: Date.now(), courseId: id, courseTitle: courses.find((x) => x.courseId === id)?.title, certificateCode: `OLP-${Date.now().toString(36).toUpperCase().slice(-4)}-${id}`, issuedAt: iso(0), studentName: user.name, valid: true }; certificates = [...certificates, cert]; return cert; }],
  ['get', /^\/student\/certificates$/, () => certificates],
  ['get', /^\/student\/quizzes\/course\/(\d+)$/, (c, m) => quizzes.filter((q) => q.courseId === Number(m[1]))],
  ['get', /^\/student\/quizzes\/(\d+)\/settings$/, (c, m) => quizzes.find((q) => q.quizId === Number(m[1])) || quizzes[0]],
  ['get', /^\/student\/quizzes\/(\d+)\/attempts$/, () => [{ id: 9006, status: 'SUBMITTED', attemptNumber: 1 }]],
  ['post', /^\/student\/quizzes\/(\d+)\/attempts$/, (c, m) => ({ id: 9100, quizId: Number(m[1]), quizTitle: 'Spring REST quiz', status: 'IN_PROGRESS', attemptNumber: 2, remainingSeconds: 900 })],
  ['get', /^\/student\/quizzes\/(\d+)\/attempts\/(\d+)\/questions$/, () => quizQuestions],
  ['post', /^\/student\/quizzes\/(\d+)\/attempts\/(\d+)\/answers$/, () => ({ success: true })],
  ['post', /^\/student\/quizzes\/(\d+)\/attempts\/(\d+)\/submit$/, () => ({ id: 9100, status: 'SUBMITTED', attemptNumber: 2, obtainedMarks: null, totalMarks: 20 })],
  ['get', /^\/student\/quizzes\/(\d+)\/attempts\/(\d+)\/evaluation$/, () => ({ totalAwardedMarks: 7, totalMaxMarks: 16, passed: false, feedbackReleased: true, overallFeedback: 'Review the difference between 2NF and 3NF before the exam.', results: [{ questionId: 31, status: 'CORRECT', awardedMarks: 4, maxMarks: 4, submittedAnswer: 'Remove partial dependencies', correctAnswer: 'Remove partial dependencies' }, { questionId: 32, status: 'INCORRECT', awardedMarks: 0, maxMarks: 4, submittedAnswer: 'BCNF', correctAnswer: '3NF', feedback: 'A transitive dependency is removed in 3NF.' }, { questionId: 33, status: 'PARTIALLY_CORRECT', awardedMarks: 3, maxMarks: 8, submittedAnswer: 'Split into two tables', feedback: 'Name the keys of the new tables.' }] })],
  ['get', /^\/student\/exams\/attempts\/(\d+)\/result$/, () => ({ status: 'PUBLISHED', obtainedMarks: 41, totalMarks: 50, questionFeedbackAvailable: true, questions: [{ questionId: 71, obtainedMarks: 18, maximumMarks: 20, feedback: 'Clear component structure.' }, { questionId: 72, obtainedMarks: 23, maximumMarks: 30 }] })],
  ['get', /^\/student\/question-reports\/reasons$/, () => ['AMBIGUOUS', 'INCORRECT_ANSWER_KEY', 'TYPO_OR_FORMATTING', 'OUT_OF_SYLLABUS', 'OTHER']],
  ['get', /^\/student\/question-reports$/, () => [{ reportId: 1, assessmentType: 'QUIZ', assessmentId: 503, questionId: 32, reason: 'INCORRECT_ANSWER_KEY', reportedAt: iso(-6 * day), status: 'UNDER_REVIEW' }, { reportId: 2, assessmentType: 'QUIZ', assessmentId: 501, questionId: 4, reason: 'AMBIGUOUS', reportedAt: iso(-18 * day), status: 'RESOLVED_CORRECTED', resolutionComment: 'Option wording fixed; marks recalculated.', correctionApplied: true, correctionAppliedAt: iso(-15 * day) }]],
  ['post', /^\/student\/question-reports$/, () => ({ reportId: 3, status: 'PENDING' })],
  ['get', /^\/student\/notifications\/unread-count$/, () => ({ unreadCount: 2 })],
  ['get', /^\/student\/notifications$/, () => [{ id: 1, title: 'New lecture available', message: '“Deploying with Docker” is now open.', courseId: 101, courseTitle: courses[0].title, isRead: false, createdAt: iso(-3) }, { id: 2, title: 'Report update', message: 'Your report on question 4 was resolved.', courseId: 101, isRead: false, createdAt: iso(-20) }, { id: 3, title: 'Exam scheduled', message: 'Final exam opens in 3 days.', courseId: 101, isRead: true, createdAt: iso(-48) }]],
  ['get', /^\/student\/profile$/, () => ({ id: 7, name: user.name, email: user.email, role: 'student', educationLevel: 'Undergraduate', interests: 'Web development, databases', learningGoals: 'Build and deploy a full-stack project this semester.', bio: 'Second-year CS student.' })],
  ['put', /^\/student\/profile$/, (c) => ({ ...JSON.parse(c.data), email: user.email })],
  ['get', /^\/payments\/my-transactions$/, () => transactions],
  ['get', /^\/payments\/refunds\/exceptions$/, () => []],
  ['get', /^\/payments\/wallet$/, () => wallet],
  ['post', /^\/payments\/wallet\/top-up$/, (c) => { const b = JSON.parse(c.data); if (b.outcome !== 'success') return { status: b.outcome }; wallet = { balance: wallet.balance + b.amount, transactions: [...wallet.transactions, { id: Date.now(), type: 'credit', amount: b.amount, balance: wallet.balance + b.amount, description: `Top-up via ${b.method}`, createdAt: iso(0) }] }; return { status: 'success' }; }],
  ['get', /^\/payments\/methods$/, () => methods],
  ['post', /^\/payments\/methods$/, (c) => { const b = JSON.parse(c.data); const m = { token: `tok_${Date.now().toString(36)}`, method: b.method, cardBrand: b.cardBrand, last4: b.method === 'card' ? b.last4 : String(Date.now()).slice(-4), expiry: `${b.expiryMonth}/${b.expiryYear}`, cardholderName: b.cardholderName, upiId: b.upiId, bankName: b.bankName, walletProvider: b.walletProvider }; methods = [...methods, m]; return m; }],
  ['delete', /^\/payments\/methods\/([\w-]+)$/, (c, m) => { methods = methods.filter((x) => x.token !== m[1]); return null; }],
  ['get', /^\/payments\/subscriptions$/, () => subscriptions],
  ['post', /^\/payments\/subscriptions$/, (c) => { const b = JSON.parse(c.data); const sub = { id: Date.now(), courseId: b.courseId, courseTitle: [...courses.map((x) => ({ id: x.courseId, title: x.title })), { id: 105, title: 'Data Structures in Java' }, { id: 106, title: 'SQL for Beginners (free)' }].find((x) => x.id === b.courseId)?.title, planName: b.planName, durationMonths: b.durationMonths, monthlyPrice: b.monthlyPrice, payableAmount: b.monthlyPrice, status: 'active', nextRenewalAt: iso(b.durationMonths * 30 * day), paymentMethodSummary: methods.find((x) => x.token === b.token)?.cardBrand ? `${methods.find((x) => x.token === b.token).cardBrand} •••• ${methods.find((x) => x.token === b.token).last4}` : 'Saved method' }; subscriptions = [...subscriptions, sub]; return sub; }],
  ['delete', /^\/payments\/subscriptions\/(\d+)$/, (c, m) => { subscriptions = subscriptions.map((x) => (x.id === Number(m[1]) ? { ...x, status: 'cancelled' } : x)); return null; }],
  ['get', /^\/payments\/subscriptions\/(\d+)\/quote$/, (c, m) => { const x = subscriptions.find((y) => y.id === Number(m[1])); return { amount: x.payableAmount, currency: 'INR', refundPolicy: 'Refunds within 30 days go back to the original payment method.' }; }],
  ['post', /^\/payments\/subscriptions\/(\d+)\/approve$/, (c, m) => { subscriptions = subscriptions.map((x) => (x.id === Number(m[1]) ? { ...x, notice: null, nextRenewalAt: iso(30 * day) } : x)); return { status: 'success' }; }],
  ['get', /^\/payments\/policy\/catalog$/, () => [...courses.map((c) => ({ courseId: c.courseId, amount: 1999 })), { courseId: 105, amount: 899 }, { courseId: 106, amount: 0 }]],
  ['get', /^\/payments\/policy\/courses\/(\d+)$/, () => ({ amount: 1999 })],
];

export function installStudentPreview() {
  window.__OLP_STUDENT_PREVIEW__ = true;
  try {
    localStorage.setItem('olp_token', 'preview-token');
    localStorage.setItem('olp_user', JSON.stringify(user));
  } catch { /* storage can be unavailable in sandboxed previews */ }
  if (!window.location.hash.startsWith('#dashboard')) window.location.hash = 'dashboard';
  api.defaults.adapter = async (config) => {
    const method = (config.method || 'get').toLowerCase();
    const url = (config.url || '').replace(/\?.*$/, '');
    for (const [m, re, fn] of routes) {
      const match = m === method && url.match(re);
      if (match) {
        await new Promise((r) => setTimeout(r, 120));
        return { data: fn(config, match), status: 200, statusText: 'OK', headers: { 'content-type': 'application/json' }, config, request: {} };
      }
    }
    const error = new Error(`Preview has no sample for ${method.toUpperCase()} ${url}`);
    error.config = config; error.response = { status: 404, data: { message: 'Not available in the UI preview.' }, headers: {}, config };
    throw error;
  };
}
