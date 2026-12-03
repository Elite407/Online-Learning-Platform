// UI-preview-only sample data for the instructor portal. Never imported by the production app.
// It plugs into the same axios instance (api.defaults.adapter) as studentPreviewMocks.
import api from '../services/api';

const now = Date.now();
const iso = (h) => new Date(now + h * 3600 * 1000).toISOString().slice(0, 19);
const D = 24;
let seq = 9000;
const nextId = () => ++seq;
const body = (c) => { try { return typeof c.data === 'string' ? JSON.parse(c.data) : c.data || {}; } catch { return {}; } };

export const instructorUser = { id: 21, name: 'Dr. Sarah Chen', email: 'sarah.chen@instructor.example', role: 'instructor' };

let courses = [
  { id: 101, title: 'Full-Stack React & Node', description: 'Build and deploy a production-ready web app with React, Node.js and PostgreSQL.', category: 'Web development', status: 'PUBLISHED', enrollmentCount: 148, price: 1999, isFree: false, createdAt: iso(-120 * D), learningOutcomes: ['Build React apps', 'Design REST APIs', 'Deploy with CI'] },
  { id: 102, title: 'Data Structures in Java', description: 'Arrays to graphs, with complexity analysis and interview practice.', category: 'Computer science', status: 'PUBLISHED', enrollmentCount: 96, price: 899, isFree: false, createdAt: iso(-90 * D), learningOutcomes: [] },
  { id: 103, title: 'TypeScript for Teams', description: 'Typing large codebases without slowing the team down.', category: 'Web development', status: 'CHANGES_REQUESTED', enrollmentCount: 0, price: 1499, isFree: false, createdAt: iso(-14 * D), rejectionReason: 'Add captions to modules 2 and 3.' },
  { id: 104, title: 'Intro to SQL', description: 'Querying, joining and modelling relational data.', category: 'Databases', status: 'DRAFT', enrollmentCount: 0, price: 0, isFree: true, createdAt: iso(-3 * D) },
];
const course = (id) => courses.find((c) => c.id === Number(id));

const reviewStatus = {
  101: { canEdit: true, submittedAt: iso(-118 * D), reviewedAt: iso(-115 * D), submissionHistory: [{ id: 1, submissionNumber: 1, status: 'PUBLISHED', submittedAt: iso(-118 * D), reviewComments: 'Approved.' }] },
  103: { canEdit: true, canResubmit: true, submittedAt: iso(-6 * D), reviewedAt: iso(-4 * D), changeRequestReason: 'Add captions to the videos in modules 2 and 3, then resubmit.', submissionHistory: [{ id: 2, submissionNumber: 1, status: 'CHANGES_REQUESTED', submittedAt: iso(-6 * D), reviewComments: 'Captions missing.' }] },
};

const L = (id, title, type, min, extra = {}) => ({ id, title, lessonType: type, durationMinutes: min, orderIndex: id % 10, ...extra });
const structures = {
  101: { modules: [
    { id: 1, title: 'Foundations', orderIndex: 0, sections: [
      { id: 11, title: 'Getting set up', orderIndex: 0, lessons: [L(111, 'Course overview', 'VIDEO', 6), L(112, 'Tooling and editor setup', 'VIDEO', 14), L(113, 'Setup checklist (PDF)', 'MATERIAL', 0)] },
      { id: 12, title: 'React basics', orderIndex: 1, lessons: [L(121, 'Components and props', 'VIDEO', 18), L(122, 'State and effects', 'VIDEO', 22), L(123, 'Check your understanding', 'QUIZ', 15)] },
    ] },
    { id: 2, title: 'APIs and data', orderIndex: 1, sections: [
      { id: 21, title: 'Node and Express', orderIndex: 0, lessons: [L(211, 'Routing', 'VIDEO', 16), L(212, 'Validation and errors', 'VIDEO', 19, { releaseAt: iso(5 * D), isReleased: false })] },
    ] },
  ] },
};
const stats = (s) => { const mods = s.modules; const secs = mods.flatMap((m) => m.sections); return { ...s, totalModules: mods.length, totalSections: secs.length, totalLessons: secs.flatMap((x) => x.lessons).length }; };
const structure = (id) => { if (!structures[id]) structures[id] = { modules: [] }; return structures[id]; };
const findSection = (cid, mid, sid) => structure(cid).modules.find((m) => m.id === Number(mid))?.sections.find((s) => s.id === Number(sid));

const materials = { 113: [{ id: 501, title: 'Setup checklist', originalFilename: 'setup-checklist.pdf', fileType: 'pdf', isDownloadable: true, scanStatus: 'CLEAN' }] };
let lectures = { 101: [{ id: 801, title: 'Welcome and course map', youtubeUrl: 'https://www.youtube.com/watch?v=preview01', orderIndex: 0 }, { id: 802, title: 'Deploying your first app', youtubeUrl: 'https://www.youtube.com/watch?v=preview02', orderIndex: 1 }] };

const pricing = (id) => { const c = course(id) || {}; const base = Number(c.price || 0); const disc = id === 101 ? 300 : 0; const taxed = (base - disc) * 0.18; return { basePrice: base, instructorPrice: base, discountType: id === 101 ? 'FIXED' : null, discountValue: id === 101 ? 300 : null, discountStartDate: id === 101 ? iso(-2 * D) : null, discountEndDate: id === 101 ? iso(10 * D) : null, isDiscountActive: id === 101, discountAmount: disc, discountedPrice: base - disc, taxRate: 18, taxAmount: taxed, finalPayableAmount: base - disc + taxed, isFree: !!c.isFree, enrollmentLimit: id === 101 ? 250 : null, currentEnrollmentCount: c.enrollmentCount || 0, isEnrollmentLimitReached: false }; };

let announcements = { 101: [{ id: 301, title: 'Module 2 is live', content: 'APIs and data is now open. Start with Routing.', createdAt: iso(-3 * D) }] };
let discussions = { 101: [
  { id: 401, title: 'useEffect runs twice in development?', body: 'My fetch fires twice locally. Is that a bug in my code?', authorName: 'Aarav Mehta', createdAt: iso(-20), answered: false, pinned: false, hidden: false, replyCount: 0 },
  { id: 402, title: 'Which Node version should we use?', body: 'The setup video uses 18 but 22 is out.', authorName: 'Priya Nair', createdAt: iso(-4 * D), answered: true, pinned: true, hidden: false, replyCount: 2 },
] };
const rules = {}; const toggles = {}; const criteria = { 101: { minLessonCompletionPercentage: 80, minQuizPassingPercentage: 60, requireAllQuizzesPassed: true, isLocked: true, certificatesIssuedCount: 23 } };

let bank = [
  { id: 601, questionText: 'Which hook runs side effects after render?', questionType: 'MULTIPLE_CHOICE', options: ['useState', 'useEffect', 'useMemo', 'useRef'], correctAnswers: ['useEffect'], defaultMarks: 2, topic: 'React hooks', difficulty: 'EASY', version: 1 },
  { id: 602, questionText: 'Select every HTTP method that is idempotent.', questionType: 'MULTIPLE_SELECT', options: ['GET', 'POST', 'PUT', 'DELETE'], correctAnswers: ['GET', 'PUT', 'DELETE'], defaultMarks: 2, topic: 'REST', difficulty: 'MEDIUM', version: 2 },
  { id: 603, questionText: 'JSX must return a single root element.', questionType: 'TRUE_FALSE', options: ['True', 'False'], correctAnswers: ['True'], defaultMarks: 2, topic: 'JSX', difficulty: 'EASY', version: 1 },
  { id: 604, questionText: 'A list has 1,024 items. How many comparisons does binary search need at most?', questionType: 'NUMERICAL', correctAnswer: '10', numericalTolerance: 0, defaultMarks: 2, topic: 'Complexity', difficulty: 'MEDIUM', version: 1 },
  { id: 605, questionText: 'Explain when you would choose server-side rendering over client-side rendering.', questionType: 'DESCRIPTIVE', gradingRubric: 'Mentions SEO, first paint and caching trade-offs.', requiresManualGrading: true, defaultMarks: 5, topic: 'Rendering', difficulty: 'HARD', version: 1 },
  { id: 606, questionText: 'What does the second argument of useEffect control?', questionType: 'SHORT_ANSWER', defaultMarks: 2, topic: 'React hooks', difficulty: 'MEDIUM', version: 1 },
];
let quizzes = { 101: [
  { id: 201, title: 'React fundamentals check', status: 'PUBLISHED', totalMarks: 10, passingMarks: 6, timeLimitMinutes: 15, maxAttempts: 2, moduleTitle: 'Foundations', isExam: false, showCorrectAnswers: true, showFeedback: true, answerReleaseTiming: 'IMMEDIATELY', partialMarking: true },
  { id: 202, title: 'APIs and validation', status: 'DRAFT', totalMarks: 12, passingMarks: 6, timeLimitMinutes: 20, maxAttempts: 1, moduleTitle: 'APIs and data', isExam: false, answerReleaseTiming: 'AFTER_DEADLINE' },
] };
let quizQs = { 201: [601, 602, 603, 604, 606].map((q, i) => ({ id: 7000 + i, questionId: q, orderIndex: i })), 202: [602, 605].map((q, i) => ({ id: 7100 + i, questionId: q, orderIndex: i })) };
const qq = (quizId) => (quizQs[quizId] || []).map((x) => { const q = bank.find((b) => b.id === x.questionId) || {}; return { ...q, ...x, marks: q.defaultMarks, effectiveMarks: q.defaultMarks }; });
const recount = (cid) => (quizzes[cid] || []).forEach((q) => { q.questionCount = (quizQs[q.id] || []).length; });

let exams = { 101: [{ id: 701, title: 'Mid-course exam', status: 'SCHEDULED', startWindow: iso(6 * D), endWindow: iso(6 * D + 48), durationMinutes: 60, maxMarks: 20, passingMarks: 8, maxAttempts: 1, questionCount: 6, isRandomized: true, totalSets: 2, requireEnrollment: true, minProgressPercentage: 40, questionCorrectionPolicy: 'AWARD_FULL_MARKS' }] };
const monitoring = { 701: { tabSwitchDetection: true, tabSwitchLimit: 3, requireFullscreen: true, fullscreenExitLimit: 2, requireScreenShare: false, requireStudentConsent: true, unsupportedBrowserPolicy: 'WARN', consentText: 'We record tab switches and fullscreen exits during this exam. Your instructor reviews them before any decision.' } };

let grading = [
  { answerId: 901, attemptId: 51, quizTitle: 'APIs and validation', courseTitle: 'Full-Stack React & Node', studentName: 'Aarav Mehta', questionText: bank[4].questionText, gradingRubric: bank[4].gradingRubric, submittedAnswer: 'SSR helps when content must be indexed by search engines and when the first paint matters on slow devices. The cost is more server work and harder caching for personalised pages.', maxMarks: 5, awardedMarks: null, gradingStatus: 'PENDING', submittedAt: iso(-30) },
  { answerId: 902, attemptId: 52, quizTitle: 'APIs and validation', courseTitle: 'Full-Stack React & Node', studentName: 'Priya Nair', questionText: bank[4].questionText, gradingRubric: bank[4].gradingRubric, submittedAnswer: 'When you need SEO.', maxMarks: 5, awardedMarks: null, gradingStatus: 'PENDING', submittedAt: iso(-26) },
  { answerId: 903, attemptId: 53, quizTitle: 'APIs and validation', courseTitle: 'Full-Stack React & Node', studentName: 'Rohan Gupta', questionText: bank[4].questionText, gradingRubric: bank[4].gradingRubric, submittedAnswer: 'SSR improves first contentful paint and SEO; CSR is simpler to cache at the CDN for static shells.', maxMarks: 5, awardedMarks: 4, feedback: 'Good. Mention personalisation.', gradingStatus: 'GRADED', submittedAt: iso(-3 * D) },
];
const versions = { 903: [{ versionId: 1, versionNumber: 1, previousMarks: null, newMarks: 4, maxMarks: 5, instructorName: 'Dr. Sarah Chen', createdAt: iso(-2 * D), statusAfter: 'GRADED' }] };

let reported = [
  { id: 1001, assessmentType: 'QUIZ', assessmentTitle: 'React fundamentals check', courseTitle: 'Full-Stack React & Node', questionText: bank[1].questionText, correctAnswer: 'GET, PUT, DELETE', reportCount: 3, status: 'PENDING', latestReason: 'Answer key looks wrong', latestExplanation: 'DELETE can return 404 the second time.', escalateAt: iso(30), affectedAttemptsCount: 41, reports: [{ id: 1, reason: 'Answer key looks wrong', explanation: 'DELETE can return 404 on a second call, so is it idempotent?', reportedAt: iso(-20) }, { id: 2, reason: 'Ambiguous wording', explanation: 'Idempotent for the server state or the response?', reportedAt: iso(-12) }] },
];
let flagged = [
  { attemptId: 61, examTitle: 'Practice exam · React', studentName: 'Kabir Shah', attemptNumber: 1, tabSwitchCount: 5, fullscreenExitCount: 2, reviewStatus: 'PENDING' },
  { attemptId: 62, examTitle: 'Practice exam · React', studentName: 'Meera Iyer', attemptNumber: 1, tabSwitchCount: 4, fullscreenExitCount: 0, reviewStatus: 'PENDING' },
];
const timeline = (id) => ({ events: [
  { id: 1, eventType: 'EXAM_STARTED', eventTimestamp: iso(-50), severity: 'LOW' },
  { id: 2, eventType: 'TAB_SWITCH', eventTimestamp: iso(-49.8), durationSeconds: 12, severity: 'MEDIUM' },
  { id: 3, eventType: 'FULLSCREEN_EXIT', eventTimestamp: iso(-49.5), durationSeconds: 40, severity: 'HIGH' },
  { id: 4, eventType: 'TAB_SWITCH', eventTimestamp: iso(-49.2), durationSeconds: 6, severity: 'MEDIUM' },
  ...(id === 61 ? [{ id: 5, eventType: 'TAB_SWITCH', eventTimestamp: iso(-49), durationSeconds: 95, severity: 'HIGH' }] : []),
  { id: 6, eventType: 'EXAM_SUBMITTED', eventTimestamp: iso(-49 + 0.9), severity: 'LOW' },
] });
const published = { 'QUIZ-201': { resultsPublished: true, totalSubmissions: 132, gradedCount: 132, ungradedCount: 0 }, 'QUIZ-202': { resultsPublished: false, resultsWithheld: false, totalSubmissions: 18, gradedCount: 16, ungradedCount: 2 }, 'EXAM-701': { resultsPublished: false, resultsWithheld: false, totalSubmissions: 0, gradedCount: 0, ungradedCount: 0 } };

const weeks = Array.from({ length: 13 }, (_, i) => ({ label: new Date(now - (12 - i) * 7 * D * 3600e3).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' }), count: [6, 9, 12, 8, 15, 21, 18, 14, 25, 19, 22, 27, 16][i] }));
let cum = 0; weeks.forEach((w) => { cum += w.count; w.cumulativeCount = cum; });
const names = ['Aarav Mehta', 'Priya Nair', 'Rohan Gupta', 'Kabir Shah', 'Meera Iyer', 'Ishaan Rao', 'Ananya Das', 'Vihaan Kapoor', 'Sara Thomas', 'Neel Joshi', 'Diya Menon', 'Arjun Pillai'];
const students = names.map((n, i) => ({ studentId: 300 + i, name: n, email: `${n.split(' ')[0].toLowerCase()}@student.example`, enrolledAt: iso(-(80 - i * 5) * D), progressPercentage: [100, 92, 76, 64, 58, 45, 38, 30, 22, 12, 6, 0][i], completedLessons: [8, 7, 6, 5, 5, 4, 3, 2, 2, 1, 0, 0][i], totalLessons: 8, lastActivityAt: i < 11 ? iso(-(i + 1) * 9) : null, certificateIssued: i === 0 }));

let account = { configured: true, accountType: 'BANK', accountHolderName: 'Sarah Chen', maskedAccount: '•••• 4821', bankName: 'HDFC Bank', ifscCode: 'HDFC0001234', verificationStatus: 'VERIFIED', eligibleForPayout: true };
let payoutList = [
  { payoutId: 1, payoutDate: iso(-35 * D), amount: 41820, grossRoyalty: 46467, withholdingAmount: 4647, refundDebtRecovered: 0, currency: 'INR', status: 'SUCCESS', gatewayReference: 'PO-24-0931', maskedAccount: '•••• 4821' },
  { payoutId: 2, payoutDate: iso(-5 * D), amount: 28390, grossRoyalty: 32544, withholdingAmount: 3254, refundDebtRecovered: 900, currency: 'INR', status: 'PROCESSING', gatewayReference: 'PO-24-1102', maskedAccount: '•••• 4821' },
];
let unpaid = 18640;
let credentials = [{ id: 1, originalFileName: 'msc-computer-science.pdf', documentType: 'DEGREE', status: 'APPROVED', uploadedAt: iso(-200 * D), fileSize: 482000 }, { id: 2, originalFileName: 'aws-developer-associate.pdf', documentType: 'CERTIFICATION', status: 'PENDING', uploadedAt: iso(-2 * D), fileSize: 210000 }];
let profile = { id: 21, name: 'Dr. Sarah Chen', email: instructorUser.email, qualifications: 'PhD Computer Science, AWS Certified Developer', expertiseAreas: 'React, Node.js, distributed systems', bio: 'I have taught web engineering for nine years and led platform teams at two product companies. My courses focus on shipping real software.', profilePictureUrl: null };
let assocReqs = [{ id: 1, courseId: 110, courseTitle: 'Cloud Fundamentals', status: 'PENDING', requestedRole: 'co-instructor', createdAt: iso(-2 * D) }];
let notes = [{ id: 1, title: '2 answers waiting to be graded', message: 'APIs and validation has descriptive answers to mark.', isRead: false, createdAt: iso(-5) }, { id: 2, title: 'Changes requested', message: 'Admins asked for captions on TypeScript for Teams.', isRead: false, createdAt: iso(-4 * D) }, { id: 3, title: 'Payout processing', message: 'PO-24-1102 is on its way to your bank.', isRead: true, createdAt: iso(-5 * D) }];

const blob = (text, type) => new Blob([text], { type });
const raw = (data, type) => ({ __raw: true, data, type });

const routes = [
  ['get', /^\/auth\/me$/, () => instructorUser],
  ['get', /^\/instructor\/courses$/, () => courses],
  ['post', /^\/instructor\/courses(\/draft)?$/, (c) => { const b = body(c); const n = { id: nextId(), status: 'DRAFT', enrollmentCount: 0, isFree: !Number(b.price), createdAt: iso(0), ...b }; courses = [...courses, n]; return n; }],
  ['get', /^\/instructor\/courses\/(\d+)$/, (c, m) => course(m[1])],
  ['put', /^\/instructor\/courses\/(\d+)$/, (c, m) => Object.assign(course(m[1]), body(c))],
  ['patch', /^\/instructor\/courses\/(\d+)\/status$/, (c, m) => Object.assign(course(m[1]), { status: body(c).status })],
  ['post', /^\/instructor\/courses\/(\d+)\/(submit|resubmit)$/, (c, m) => { const x = course(m[1]); x.status = 'PENDING_REVIEW'; reviewStatus[x.id] = { ...(reviewStatus[x.id] || {}), canEdit: false, submittedAt: iso(0), changeRequestReason: null }; return x; }],
  ['get', /^\/instructor\/courses\/(\d+)\/review-status$/, (c, m) => reviewStatus[m[1]] || { canEdit: true, submissionHistory: [] }],
  ['get', /^\/instructor\/courses\/(\d+)\/pricing$/, (c, m) => pricing(Number(m[1]))],
  ['put', /^\/instructor\/courses\/(\d+)\/pricing$/, (c, m) => { const b = body(c); Object.assign(course(m[1]), { price: b.price, isFree: !Number(b.price) }); return pricing(Number(m[1])); }],
  ['get', /^\/instructor\/courses\/(\d+)\/instructors$/, (c, m) => [{ instructorId: 21, name: 'Dr. Sarah Chen', role: 'PRIMARY' }, ...(m[1] === '101' ? [{ instructorId: 22, name: 'Prof. James Wilson', role: 'CO_INSTRUCTOR' }] : [])]],
  ['get', /^\/instructor\/courses\/(\d+)\/completion-criteria$/, (c, m) => criteria[m[1]] || { minLessonCompletionPercentage: 80, minQuizPassingPercentage: 50, requireAllQuizzesPassed: false, isLocked: false, certificatesIssuedCount: 0 }],
  ['put', /^\/instructor\/courses\/(\d+)\/completion-criteria$/, (c, m) => { criteria[m[1]] = { ...body(c), isLocked: false, certificatesIssuedCount: 0 }; return criteria[m[1]]; }],

  ['get', /^\/instructor\/courses\/(\d+)\/structure$/, (c, m) => stats(structure(m[1]))],
  ['post', /^\/instructor\/courses\/(\d+)\/modules$/, (c, m) => { const s = structure(m[1]); const n = { id: nextId(), title: body(c).title, orderIndex: s.modules.length, sections: [] }; s.modules.push(n); return n; }],
  ['put', /^\/instructor\/courses\/(\d+)\/modules\/reorder$/, (c, m) => { const ids = body(c).orderedIds; const s = structure(m[1]); s.modules.forEach((x) => { x.orderIndex = ids.indexOf(x.id); }); return null; }],
  ['delete', /^\/instructor\/courses\/(\d+)\/modules\/(\d+)$/, (c, m) => { const s = structure(m[1]); s.modules = s.modules.filter((x) => x.id !== Number(m[2])); return null; }],
  ['post', /^\/instructor\/courses\/(\d+)\/modules\/(\d+)\/sections$/, (c, m) => { const mod = structure(m[1]).modules.find((x) => x.id === Number(m[2])); const n = { id: nextId(), title: body(c).title, orderIndex: mod.sections.length, lessons: [] }; mod.sections.push(n); return n; }],
  ['delete', /^\/instructor\/courses\/(\d+)\/modules\/(\d+)\/sections\/(\d+)$/, (c, m) => { const mod = structure(m[1]).modules.find((x) => x.id === Number(m[2])); mod.sections = mod.sections.filter((x) => x.id !== Number(m[3])); return null; }],
  ['post', /^\/instructor\/courses\/(\d+)\/modules\/(\d+)\/sections\/(\d+)\/lessons$/, (c, m) => { const s = findSection(m[1], m[2], m[3]); const n = { id: nextId(), orderIndex: s.lessons.length, ...body(c) }; s.lessons.push(n); return n; }],
  ['put', /^\/instructor\/courses\/(\d+)\/modules\/(\d+)\/sections\/(\d+)\/lessons\/reorder$/, (c, m) => { const ids = body(c).orderedIds; findSection(m[1], m[2], m[3]).lessons.forEach((x) => { x.orderIndex = ids.indexOf(x.id); }); return null; }],
  ['delete', /^\/instructor\/courses\/(\d+)\/modules\/(\d+)\/sections\/(\d+)\/lessons\/(\d+)$/, (c, m) => { const s = findSection(m[1], m[2], m[3]); s.lessons = s.lessons.filter((x) => x.id !== Number(m[4])); return null; }],
  ['put', /^\/instructor\/lessons\/(\d+)\/schedule-release$/, (c, m) => { const b = body(c); Object.values(structures).forEach((s) => s.modules.forEach((mm) => mm.sections.forEach((ss) => ss.lessons.forEach((l) => { if (l.id === Number(m[1])) { l.releaseAt = b.releaseAt; l.isReleased = !b.releaseAt || new Date(b.releaseAt) <= new Date(); } })))); return null; }],
  ['get', /^\/instructor\/courses\/(\d+)\/lectures$/, (c, m) => lectures[m[1]] || []],
  ['post', /^\/instructor\/courses\/(\d+)\/lectures$/, (c, m) => { const n = { id: nextId(), orderIndex: (lectures[m[1]] || []).length, ...body(c) }; lectures[m[1]] = [...(lectures[m[1]] || []), n]; return n; }],
  ['patch', /^\/instructor\/courses\/(\d+)\/lectures\/reorder$/, (c, m) => { const ids = body(c).lectureIds; (lectures[m[1]] || []).forEach((x) => { x.orderIndex = ids.indexOf(x.id); }); return null; }],
  ['put', /^\/instructor\/courses\/(\d+)\/lectures\/(\d+)$/, (c, m) => Object.assign(lectures[m[1]].find((x) => x.id === Number(m[2])), body(c))],
  ['delete', /^\/instructor\/courses\/(\d+)\/lectures\/(\d+)$/, (c, m) => { lectures[m[1]] = lectures[m[1]].filter((x) => x.id !== Number(m[2])); return null; }],
  ['get', /^\/instructor\/materials\/lesson\/(\d+)$/, (c, m) => materials[m[1]] || []],
  ['post', /^\/instructor\/materials\/upload$/, () => { const n = { id: nextId(), title: 'Uploaded file', originalFilename: 'upload.pdf', fileType: 'pdf', isDownloadable: false, scanStatus: 'PENDING' }; (materials[113] = materials[113] || []).push(n); return n; }],
  ['put', /^\/instructor\/materials\/(\d+)\/downloadable$/, (c, m) => { Object.values(materials).flat().forEach((x) => { if (x.id === Number(m[1])) x.isDownloadable = body(c).isDownloadable; }); return null; }],
  ['delete', /^\/instructor\/materials\/(\d+)$/, (c, m) => { Object.keys(materials).forEach((k) => { materials[k] = materials[k].filter((x) => x.id !== Number(m[1])); }); return null; }],

  ['get', /^\/instructor\/courses\/(\d+)\/announcements$/, (c, m) => (announcements[m[1]] || []).slice().reverse()],
  ['post', /^\/instructor\/courses\/(\d+)\/announcements$/, (c, m) => { const n = { id: nextId(), createdAt: iso(0), ...body(c) }; announcements[m[1]] = [...(announcements[m[1]] || []), n]; return { ...n, notifiedStudentCount: course(m[1])?.enrollmentCount || 0 }; }],
  ['put', /^\/instructor\/courses\/(\d+)\/announcements\/(\d+)$/, (c, m) => Object.assign(announcements[m[1]].find((x) => x.id === Number(m[2])), body(c))],
  ['delete', /^\/instructor\/courses\/(\d+)\/announcements\/(\d+)$/, (c, m) => { announcements[m[1]] = announcements[m[1]].filter((x) => x.id !== Number(m[2])); return null; }],
  ['get', /^\/instructor\/courses\/(\d+)\/discussions$/, (c, m) => discussions[m[1]] || []],
  ['post', /^\/instructor\/discussions\/(\d+)\/replies$/, (c, m) => { const d = Object.values(discussions).flat().find((x) => x.id === Number(m[1])); d.replyCount += 1; if (body(c).officialAnswer) d.answered = true; return {}; }],
  ['put', /^\/instructor\/discussions\/(\d+)\/(answered|pin|moderate)$/, (c, m) => { const d = Object.values(discussions).flat().find((x) => x.id === Number(m[1])); if (m[2] === 'answered') d.answered = true; if (m[2] === 'pin') d.pinned = !d.pinned; if (m[2] === 'moderate') d.hidden = body(c).action === 'HIDE'; return d; }],

  ['get', /^\/instructor\/courses\/(\d+)\/gamification\/rules$/, (c, m) => rules[m[1]] || (rules[m[1]] = { gamificationEnabled: true, pointsLectureCompleted: 10, pointsQuizPassed: 25, pointsExamPassed: 60, pointsAssignmentSubmitted: 15, pointsDiscussionPost: 5, pointsCourseCompleted: 150, streakEnabled: true, streakMilestoneDays: 7, streakBonusPoints: 40, badgesEnabled: true })],
  ['put', /^\/instructor\/courses\/(\d+)\/gamification\/rules$/, (c, m) => { rules[m[1]] = body(c); return rules[m[1]]; }],
  ['get', /^\/instructor\/courses\/(\d+)\/gamification\/toggles$/, (c, m) => toggles[m[1]] || (toggles[m[1]] = { leaderboardEnabled: true, challengesEnabled: false, leaderboardAliasAllowed: true })],
  ['patch', /^\/instructor\/courses\/(\d+)\/gamification\/toggles$/, (c, m) => Object.assign(toggles[m[1]], body(c))],

  ['get', /^\/instructor\/association-requests\/courses$/, () => [{ id: 110, title: 'Cloud Fundamentals', category: 'Cloud', instructorName: 'Prof. James Wilson' }, { id: 111, title: 'Machine Learning Basics', category: 'Data science', instructorName: 'Dr. Leah Kim' }]],
  ['get', /^\/instructor\/association-requests$/, () => assocReqs],
  ['post', /^\/instructor\/association-requests$/, (c) => { const b = body(c); const n = { id: nextId(), courseId: b.courseId, courseTitle: b.courseId === 111 ? 'Machine Learning Basics' : 'Cloud Fundamentals', status: 'PENDING', requestedRole: b.requestedRole, createdAt: iso(0) }; assocReqs = [...assocReqs, n]; return n; }],
  ['delete', /^\/instructor\/association-requests\/(\d+)$/, (c, m) => { assocReqs = assocReqs.filter((x) => x.id !== Number(m[1])); return null; }],

  ['get', /^\/instructor\/courses\/(\d+)\/quizzes$/, (c, m) => { recount(m[1]); return quizzes[m[1]] || []; }],
  ['post', /^\/instructor\/courses\/(\d+)\/quizzes$/, (c, m) => { const n = { id: nextId(), questionCount: 0, ...body(c) }; quizzes[m[1]] = [...(quizzes[m[1]] || []), n]; quizQs[n.id] = []; return n; }],
  ['put', /^\/instructor\/quizzes\/(\d+)(\/settings)?$/, (c, m) => { const q = Object.values(quizzes).flat().find((x) => x.id === Number(m[1])); return Object.assign(q, body(c)); }],
  ['delete', /^\/instructor\/quizzes\/(\d+)$/, (c, m) => { Object.keys(quizzes).forEach((k) => { quizzes[k] = quizzes[k].filter((x) => x.id !== Number(m[1])); }); return null; }],
  ['get', /^\/instructor\/quizzes\/(\d+)\/questions$/, (c, m) => qq(Number(m[1]))],
  ['post', /^\/instructor\/quizzes\/(\d+)\/questions$/, (c, m) => { const n = { id: nextId(), questionId: body(c).questionId, orderIndex: (quizQs[m[1]] || []).length }; quizQs[m[1]] = [...(quizQs[m[1]] || []), n]; return n; }],
  ['delete', /^\/instructor\/quizzes\/(\d+)\/questions\/(\d+)$/, (c, m) => { quizQs[m[1]] = quizQs[m[1]].filter((x) => x.id !== Number(m[2])); return null; }],
  ['get', /^\/instructor\/questions\/bank$/, (c) => (c.params?.type ? bank.filter((q) => q.questionType === c.params.type) : bank)],
  ['post', /^\/instructor\/courses\/(\d+)\/questions$/, (c) => { const n = { id: nextId(), version: 1, ...body(c) }; bank = [...bank, n]; return n; }],
  ['put', /^\/instructor\/questions\/(\d+)$/, (c, m) => { const q = bank.find((x) => x.id === Number(m[1])); return Object.assign(q, body(c), { version: (q.version || 1) + 1 }); }],
  ['delete', /^\/instructor\/questions\/(\d+)$/, (c, m) => { if (Object.values(quizQs).flat().some((x) => x.questionId === Number(m[1]))) { const e = new Error('in use'); e.status = 409; e.message = 'This question is used in a quiz.'; throw e; } bank = bank.filter((x) => x.id !== Number(m[1])); return null; }],

  ['get', /^\/courses\/(\d+)\/exams$/, (c, m) => exams[m[1]] || []],
  ['post', /^\/instructor\/exams$/, (c) => { const b = body(c); const n = { id: nextId(), questionCount: 0, ...b }; exams[b.courseId] = [...(exams[b.courseId] || []), n]; return n; }],
  ['put', /^\/instructor\/exams\/(\d+)$/, (c, m) => Object.assign(Object.values(exams).flat().find((x) => x.id === Number(m[1])), body(c))],
  ['post', /^\/instructor\/exams\/(\d+)\/questions$/, (c, m) => { const e = Object.values(exams).flat().find((x) => x.id === Number(m[1])); e.questionCount = (body(c) || []).length; return e; }],
  ['get', /^\/exams\/(\d+)\/monitoring$/, (c, m) => monitoring[m[1]] || {}],
  ['put', /^\/instructor\/exams\/(\d+)\/monitoring$/, (c, m) => { monitoring[m[1]] = body(c); return monitoring[m[1]]; }],

  ['get', /^\/instructor\/grading\/queue\/paged$/, (c) => { const s = c.params?.status; const rows = grading.filter((g) => !s || g.gradingStatus === s); return { content: rows, pageNumber: 0, pageSize: 15, totalElements: rows.length, totalPages: 1, last: true }; }],
  ['get', /^\/instructor\/grading\/(\d+)\/versions$/, (c, m) => versions[m[1]] || []],
  ['get', /^\/instructor\/grading\/(\d+)$/, (c, m) => grading.find((g) => g.answerId === Number(m[1]))],
  ['post', /^\/instructor\/grading\/(\d+)(\/override)?$/, (c, m) => { const b = body(c); const g = grading.find((x) => x.answerId === Number(m[1])); const prev = g.awardedMarks; g.awardedMarks = b.awardedMarks ?? b.updatedMarks; g.feedback = b.feedback ?? g.feedback; g.gradingStatus = b.publish ? 'PUBLISHED' : 'GRADED'; versions[g.answerId] = [...(versions[g.answerId] || []), { versionId: nextId(), versionNumber: (versions[g.answerId] || []).length + 1, previousMarks: prev, newMarks: g.awardedMarks, maxMarks: g.maxMarks, justification: b.justification, instructorName: 'Dr. Sarah Chen', createdAt: iso(0) }]; return g; }],
  ['get', /^\/instructor\/grading-alerts\/pending-count$/, () => ({ totalPendingCount: grading.filter((g) => g.gradingStatus === 'PENDING').length })],
  ['get', /^\/instructor\/grading-alerts$/, () => [{ id: 1, courseTitle: 'Full-Stack React & Node', title: 'Answers waiting over 48 hours', message: 'Two descriptive answers have waited more than two days.', pendingCount: 2, isRead: false, sentAt: iso(-6) }]],
  ['get', /^\/instructor\/reported-questions$/, (c) => reported.filter((r) => !c.params?.status || r.status === c.params.status)],
  ['get', /^\/instructor\/reported-questions\/(\d+)$/, (c, m) => reported.find((r) => r.id === Number(m[1]))],
  ['post', /^\/instructor\/reported-questions\/(\d+)\/review$/, (c, m) => { const r = reported.find((x) => x.id === Number(m[1])); const b = body(c); r.status = { CORRECT: 'RESOLVED_CORRECTED', INVALIDATE: 'RESOLVED_INVALIDATED', DISMISS: 'DISMISSED' }[b.action]; r.resolutionComment = b.comment; r.resolvedByName = 'Dr. Sarah Chen'; return r; }],
  ['post', /^\/instructor\/reported-questions\/(\d+)\/apply-correction$/, (c, m) => { const r = reported.find((x) => x.id === Number(m[1])); return { affectedAttemptsCount: r.affectedAttemptsCount, message: `Correction applied to ${r.affectedAttemptsCount} attempts. Affected students were notified.` }; }],
  ['get', /^\/instructor\/exams\/attempts\/flagged$/, (c) => flagged.filter((a) => !c.params?.status || a.reviewStatus === c.params.status)],
  ['get', /^\/instructor\/exam-attempts\/(\d+)\/monitoring-timeline$/, (c, m) => timeline(Number(m[1]))],
  ['post', /^\/instructor\/exams\/attempts\/(\d+)\/review$/, (c, m) => { const a = flagged.find((x) => x.attemptId === Number(m[1])); const b = body(c); a.reviewNotes = b.notes; if (b.action === 'CLEAR') a.reviewStatus = 'CLEARED'; if (b.action === 'ESCALATE') a.reviewStatus = 'ESCALATED'; return a; }],
  ['get', /^\/instructor\/assessments\/(\w+)\/(\d+)\/results\/status$/, (c, m) => published[`${m[1]}-${m[2]}`] || (published[`${m[1]}-${m[2]}`] = { resultsPublished: false, totalSubmissions: 0, gradedCount: 0, ungradedCount: 0 })],
  ['post', /^\/instructor\/assessments\/(\w+)\/(\d+)\/results\/(publish|withhold)$/, (c, m) => Object.assign(published[`${m[1]}-${m[2]}`], m[3] === 'publish' ? { resultsPublished: true, resultsWithheld: false } : { resultsPublished: false, resultsWithheld: true })],

  ['get', /^\/instructor\/analytics\/enrollments$/, () => ({ totalCourses: courses.length, totalEnrollments: 244, totalActiveStudents: 187, totalDroppedStudents: 11, overallCompletionRate: 31.5, overallTrend: weeks, courseBreakdown: [{ courseId: 101, courseTitle: 'Full-Stack React & Node', totalEnrollments: 148, activeStudents: 117, droppedStudents: 6, completionRate: 34.2, recentEnrollments: 27 }, { courseId: 102, courseTitle: 'Data Structures in Java', totalEnrollments: 96, activeStudents: 70, droppedStudents: 5, completionRate: 27.1, recentEnrollments: 12 }] })],
  ['get', /^\/instructor\/courses\/(\d+)\/roster$/, (c, m) => { const q = (c.params?.search || '').toLowerCase(); const list = m[1] === '101' || m[1] === '102' ? students.filter((s) => !q || s.name.toLowerCase().includes(q) || s.email.includes(q)) : []; return { courseId: Number(m[1]), summary: list.length || q ? { totalEnrolled: m[1] === '101' ? 148 : 96, completedCount: 41, inProgressCount: 88, notStartedCount: 19, averageProgressPercentage: 47.3, activeLast30DaysCount: 102 } : { totalEnrolled: 0, completedCount: 0, inProgressCount: 0, notStartedCount: 0, averageProgressPercentage: 0, activeLast30DaysCount: 0 }, students: list, pageNumber: 0, totalPages: 1, last: true }; }],
  ['get', /^\/instructor\/courses\/(\d+)\/analytics\/assessments$/, (c, m) => ({ assessments: m[1] === '101' ? [{ assessmentId: 201, title: 'React fundamentals check', assessmentType: 'QUIZ', averagePercentage: 72.4, passRatePercentage: 81.0, uniqueStudents: 132 }, { assessmentId: 202, title: 'APIs and validation', assessmentType: 'QUIZ', averagePercentage: 58.9, passRatePercentage: 61.1, uniqueStudents: 18 }] : [] })],
  ['get', /^\/instructor\/courses\/(\d+)\/analytics\/missed-topics$/, (c, m) => ({ topMissedTopics: m[1] === '101' ? [{ topic: 'REST', accuracyPercentage: 41.2, missedCount: 78, severity: 'HIGH' }, { topic: 'Rendering', accuracyPercentage: 55.6, missedCount: 36, severity: 'MEDIUM' }, { topic: 'React hooks', accuracyPercentage: 68.0, missedCount: 52, severity: 'MEDIUM' }, { topic: 'JSX', accuracyPercentage: 89.3, missedCount: 14, severity: 'LOW' }] : [] })],
  ['get', /^\/instructor\/courses\/(\d+)\/analytics\/exports\/download$/, () => raw(blob('assessment,students,average,pass_rate\nReact fundamentals check,132,72.4,81.0\n', 'text/csv'), 'text/csv')],
  ['get', /^\/instructor\/certificates\/all$/, (c) => [{ id: 1, courseId: 101, courseTitle: 'Full-Stack React & Node', studentName: 'Aarav Mehta', studentEmail: 'aarav@student.example', certificateCode: 'OLP-7F3K-92QD', issuedAt: iso(-3 * D), valid: true }, { id: 2, courseId: 102, courseTitle: 'Data Structures in Java', studentName: 'Priya Nair', studentEmail: 'priya@student.example', certificateCode: 'OLP-2M8C-41RT', issuedAt: iso(-11 * D), valid: true }].filter((x) => !c.params?.courseId || x.courseId === c.params.courseId)],

  ['get', /^\/instructor\/earnings\/summary$/, (c) => { const all = [{ courseId: 101, courseTitle: 'Full-Stack React & Node', confirmedSalesCount: 142, refundedCount: 4, sales: 212940, refunds: 5996, commission: 41389, taxes: 7450, netEarnings: 158105, shareOfTotalEarningsPercentage: 71.4 }, { courseId: 102, courseTitle: 'Data Structures in Java', confirmedSalesCount: 94, refundedCount: 2, sales: 84506, refunds: 1798, commission: 16542, taxes: 2977, netEarnings: 63189, shareOfTotalEarningsPercentage: 28.6 }]; const rows = c.params?.courseId ? all.filter((x) => x.courseId === c.params.courseId) : all; const s = (k) => rows.reduce((t, r) => t + r[k], 0); return { currency: 'INR', totalSales: s('sales'), totalRefunds: s('refunds'), totalCommission: s('commission'), totalTaxes: s('taxes'), netEarnings: s('netEarnings'), paidOutAmount: c.params?.courseId ? null : 70210, unpaidBalanceAmount: c.params?.courseId ? null : unpaid, courseBreakdowns: rows }; }],
  ['get', /^\/instructor\/payouts$/, () => ({ currency: 'INR', summary: { pendingCount: payoutList.filter((p) => p.status === 'PROCESSING').length, pendingAmount: payoutList.filter((p) => p.status === 'PROCESSING').reduce((t, p) => t + p.amount, 0), successfulCount: payoutList.filter((p) => p.status === 'SUCCESS').length, successfulAmount: payoutList.filter((p) => p.status === 'SUCCESS').reduce((t, p) => t + p.amount, 0), heldCount: 0, availableUnpaidBalance: unpaid }, payouts: payoutList.slice().reverse() })],
  ['get', /^\/instructor\/payout-account$/, () => account],
  ['put', /^\/instructor\/payout-account$/, (c) => { const b = body(c); account = { configured: true, accountType: b.accountType, accountHolderName: b.accountHolderName, maskedAccount: b.accountType === 'UPI' ? b.upiId.replace(/^(.{2}).*(@.*)$/, '$1••••$2') : `•••• ${b.accountNumber.slice(-4)}`, bankName: b.bankName, ifscCode: b.ifscCode, verificationStatus: 'PENDING', eligibleForPayout: false }; return account; }],
  ['get', /^\/payments\/instructor\/payouts\/quote$/, () => ({ grossRoyalty: Math.round(unpaid / 0.9), withholdingAmount: Math.round(unpaid / 0.9) - unpaid, refundDebtRecovered: 0, netPayout: unpaid })],
  ['post', /^\/payments\/instructor\/payouts\/withdraw-saved$/, () => { const amt = unpaid; payoutList = [...payoutList, { payoutId: nextId(), payoutDate: iso(0), amount: amt, grossRoyalty: Math.round(amt / 0.9), withholdingAmount: Math.round(amt / 0.9) - amt, refundDebtRecovered: 0, currency: 'INR', status: 'PROCESSING', gatewayReference: `PO-24-${String(nextId()).slice(-4)}`, maskedAccount: account.maskedAccount }]; unpaid = 0; return { amountWithdrawn: amt }; }],

  ['get', /^\/instructor\/profile$/, () => profile],
  ['put', /^\/instructor\/profile$/, (c) => Object.assign(profile, body(c))],
  ['post', /^\/instructor\/profile\/picture$/, () => { profile = { ...profile, profilePictureUrl: '/instructor/profile/picture' }; return profile; }],
  ['get', /^\/instructor\/profile\/picture$/, () => raw(blob('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 72 72"><rect width="72" height="72" fill="#2453e0"/><text x="36" y="45" font-family="system-ui" font-size="26" font-weight="700" fill="#fff" text-anchor="middle">SC</text></svg>', 'image/svg+xml'), 'image/svg+xml')],
  ['get', /^\/instructor\/credentials$/, () => credentials],
  ['post', /^\/instructor\/credentials$/, () => { const n = { id: nextId(), originalFileName: 'new-credential.pdf', documentType: 'CERTIFICATION', status: 'PENDING', uploadedAt: iso(0), fileSize: 120000 }; credentials = [...credentials, n]; return n; }],
  ['delete', /^\/instructor\/credentials\/(\d+)$/, (c, m) => { credentials = credentials.filter((x) => x.id !== Number(m[1])); return null; }],
  ['get', /^\/instructor\/credentials\/(\d+)\/download$/, () => raw(blob('%PDF-1.4 preview placeholder', 'application/pdf'), 'application/pdf')],

  ['get', /^\/instructor\/notifications$/, () => notes],
  ['get', /^\/instructor\/notifications\/unread-count$/, () => ({ unreadCount: notes.filter((n) => !n.isRead).length })],
  ['patch', /^\/instructor\/notifications\/(\d+)\/read$/, (c, m) => { notes = notes.map((n) => (n.id === Number(m[1]) ? { ...n, isRead: true } : n)); return null; }],
  ['patch', /^\/instructor\/grading-alerts\/(\d+)\/read$/, () => null],
];

export function installInstructorPreview() {
  window.__OLP_INSTRUCTOR_PREVIEW__ = true;
  try {
    localStorage.setItem('olp_token', 'preview-token');
    localStorage.setItem('olp_user', JSON.stringify(instructorUser));
  } catch { /* storage can be unavailable in sandboxed previews */ }
  if (!window.location.hash.startsWith('#dashboard')) window.location.hash = 'dashboard';
  api.defaults.adapter = async (config) => {
    const method = (config.method || 'get').toLowerCase();
    const url = (config.url || '').replace(/\?.*$/, '');
    for (const [m, re, fn] of routes) {
      const match = m === method && url.match(re);
      if (match) {
        await new Promise((r) => setTimeout(r, 120));
        try {
          const out = fn(config, match);
          if (out && out.__raw) return { data: out.data, status: 200, statusText: 'OK', headers: { 'content-type': out.type }, config, request: {} };
          return { data: out ?? null, status: 200, statusText: 'OK', headers: { 'content-type': 'application/json' }, config, request: {} };
        } catch (e) {
          const err = new Error(e.message); err.config = config; err.response = { status: e.status || 400, data: { message: e.message }, headers: {}, config };
          throw err;
        }
      }
    }
    const error = new Error(`Preview has no sample for ${method.toUpperCase()} ${url}`);
    error.config = config; error.response = { status: 404, data: { message: 'Not available in the UI preview.' }, headers: {}, config };
    throw error;
  };
}
