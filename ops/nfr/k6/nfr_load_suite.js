import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const UPLOAD_ID = __ENV.UPLOAD_ID || 'upload-123';
const ATTEMPT_ID = __ENV.ATTEMPT_ID || '1';
const STUDENT_JWT = __ENV.STUDENT_JWT || '';

export const options = {
  scenarios: {
    nfr01_06_video_streams: {
      executor: 'ramping-vus',
      exec: 'videoStream',
      startVUs: 10,
      stages: [
        { duration: '30s', target: Number(__ENV.STREAM_VUS || 5000) },
        { duration: '1m', target: Number(__ENV.STREAM_VUS || 5000) },
        { duration: '15s', target: 0 },
      ],
    },
    nfr02_catalog_search: {
      executor: 'constant-vus',
      exec: 'catalogSearch',
      vus: 50,
      duration: '1m',
    },
    nfr07_concurrent_exams: {
      executor: 'ramping-vus',
      exec: 'examAutosave',
      startVUs: 10,
      stages: [
        { duration: '30s', target: Number(__ENV.EXAM_VUS || 2000) },
        { duration: '1m', target: Number(__ENV.EXAM_VUS || 2000) },
        { duration: '15s', target: 0 },
      ],
    },
  },
  thresholds: {
    'http_req_duration{scenario:nfr01_06_video_streams}': ['p(95)<3000'],
    'http_req_duration{scenario:nfr02_catalog_search}': ['p(95)<2000'],
    'http_req_duration{scenario:nfr07_concurrent_exams}': ['p(95)<1000'],
    http_req_failed: ['rate<0.01'],
  },
};

export function videoStream() {
  const res = http.get(`${BASE_URL}/api/media/hls/${UPLOAD_ID}/master.m3u8`);
  check(res, { 'HLS status 200': (r) => r.status === 200 });
  sleep(1);
}

export function catalogSearch() {
  const res = http.get(`${BASE_URL}/api/courses/page?search=Java&page=0&size=20`);
  check(res, { 'Catalog status 200': (r) => r.status === 200 });
  sleep(1);
}

export function examAutosave() {
  const headers = {
    'Content-Type': 'application/json',
    Authorization: `Bearer ${STUDENT_JWT}`,
  };
  const payload = JSON.stringify({ questionId: 1, answerText: 'Sample answer' });
  const res = http.put(`${BASE_URL}/api/student/exams/attempts/${ATTEMPT_ID}/answers`, payload, { headers });
  check(res, { 'Autosave 2xx': (r) => r.status >= 200 && r.status < 300 });
  sleep(2);
}
