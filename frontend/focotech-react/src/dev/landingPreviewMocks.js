// UI-preview-only sample responses for the public landing page. Never imported by the production app.
import api from '../services/api';

const catalog = [
  { id: 101, title: 'Full-Stack React & Node', description: 'Build and deploy a production web app with React, Node.js and PostgreSQL, from the first component to CI.', instructorName: 'Dr. Sarah Chen', totalLectures: 42, averageRating: 4.7, totalReviews: 63, price: 1999, finalPayableAmount: 1999, isFree: false },
  { id: 102, title: 'Data Structures in Java', description: 'Arrays to graphs with complexity analysis, worked problems and timed practice exams.', instructorName: 'Dr. Sarah Chen', totalLectures: 36, averageRating: 4.6, totalReviews: 41, price: 899, finalPayableAmount: 899, isFree: false },
  { id: 106, title: 'SQL for Beginners', description: 'Select, join, group and model relational data. No setup needed: practise in the browser.', instructorName: 'Prof. James Wilson', totalLectures: 18, averageRating: null, totalReviews: 0, price: 0, isFree: true },
  { id: 107, title: 'UI Design Fundamentals', description: 'Layout, type, colour and accessible components, with critique on every assignment.', instructorName: 'Ananya Rao', totalLectures: 24, averageRating: 4.8, totalReviews: 29, price: 1299, finalPayableAmount: 1299, isFree: false },
  { id: 108, title: 'Cloud Fundamentals', description: 'Compute, storage, networking and cost basics across the major cloud providers.', instructorName: 'Prof. James Wilson', totalLectures: 21, averageRating: 4.5, totalReviews: 17, price: 1499, finalPayableAmount: 1499, isFree: false },
  { id: 109, title: 'Python for Data Analysis', description: 'pandas, plotting and clean, reproducible notebooks using real public datasets.', instructorName: 'Dr. Leah Kim', totalLectures: 30, averageRating: 4.6, totalReviews: 52, price: 1199, finalPayableAmount: 1199, isFree: false },
];
const certs = { 'OLP-7F3K-92QD': { certificateCode: 'OLP-7F3K-92QD', studentName: 'Aarav Mehta', courseTitle: 'Full-Stack React & Node', issuedAt: '2026-11-29T10:00:00', valid: true }, 'OLP-0REV-0KED': { certificateCode: 'OLP-0REV-0KED', studentName: 'Test Learner', courseTitle: 'SQL for Beginners', issuedAt: '2026-06-01T10:00:00', valid: false } };

export function installLandingPreview() {
  window.__OLP_LANDING_PREVIEW__ = true;
  api.defaults.adapter = async (config) => {
    await new Promise((r) => setTimeout(r, 160));
    const url = (config.url || '').replace(/\?.*$/, '');
    const ok = (data) => ({ data, status: 200, statusText: 'OK', headers: { 'content-type': 'application/json' }, config, request: {} });
    if (url === '/courses') { const q = (config.params?.search || '').toLowerCase(); return ok(q ? catalog.filter((c) => `${c.title} ${c.description}`.toLowerCase().includes(q)) : catalog); }
    const m = url.match(/^\/certificates\/verify\/(.+)$/);
    if (m && certs[decodeURIComponent(m[1])]) return ok(certs[decodeURIComponent(m[1])]);
    const err = new Error('Not found'); err.config = config; err.response = { status: 404, data: { message: 'Not found' }, headers: {}, config };
    throw err;
  };
}
