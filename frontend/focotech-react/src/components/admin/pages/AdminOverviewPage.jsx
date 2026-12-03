import React, { useState } from 'react';
import { BadgeCheck, BookOpen, Download, Flag, Undo2 } from 'lucide-react';
import { admAPI, money, rows } from '../adminApi';
import { Stat } from '../common';
import { errorText } from '../../student/studentApi';
import { AsyncBlock, Loading, PageHead, Panel, go, saveBlob, useAsync, useToast } from '../../student/ui';

// Page 18 — Admin overview (FR-A01, FR-A25–A27). Counts come from the review queues themselves.
const QUEUES = [
  { key: 'instructors', label: 'Instructor applications', path: '/admin/instructors/pending', params: { size: 1 }, to: 'approvals/instructors', icon: BadgeCheck, tone: 'blue' },
  { key: 'courses', label: 'Courses awaiting review', path: '/admin/courses/pending', params: { size: 1 }, to: 'courses/catalog?status=pending_review', icon: BookOpen, tone: 'yellow' },
  { key: 'reports', label: 'Open content reports', path: '/admin/moderation/queue', params: { status: 'PENDING' }, to: 'safety/reports', icon: Flag, tone: 'green' },
  { key: 'refunds', label: 'Refund requests to decide', path: '/payments/refunds/exceptions/queue', params: { status: 'pending', page: 0 }, to: 'payments/refunds', icon: Undo2, tone: 'sand' },
];
const fmt = new Intl.NumberFormat('en-IN');

export default function AdminOverviewPage() {
  const toast = useToast();
  const stats = useAsync(() => admAPI.stats(), []);
  const counts = useAsync(() => Promise.all(QUEUES.map((q) => admAPI.count(q.path, q.params).catch(() => null))), []);
  const perf = useAsync(() => admAPI.instructorStats(), []);
  const [busy, setBusy] = useState(false);
  const s = stats.data;
  const exportCsv = async () => {
    setBusy(true);
    try { saveBlob(await admAPI.exportReport(), 'platform-report.csv'); toast('Report downloaded.'); }
    catch (e) { toast(errorText(e, 'The report could not be downloaded.'), 'error'); } finally { setBusy(false); }
  };
  const n = (v) => (v == null ? '—' : fmt.format(v));

  return (
    <>
      <PageHead eyebrow="Admin" title="Platform overview" description="What is happening across Focotech and what is waiting on you."
        actions={<button type="button" className="sp-btn sp-btn-ghost" onClick={exportCsv} disabled={busy}><Download size={15} aria-hidden="true" />{busy ? 'Downloading…' : 'Export report (CSV)'}</button>} />

      {stats.loading && !s ? <Panel><Loading rows={2} /></Panel> : (
        <div className="sp-grid sp-grid-4">
          <Stat label="Users" value={n(s?.totalUsers)} tone="blue" />
          <Stat label="Active courses" value={n(s?.activeCourses)} hint={s?.totalCourses != null ? `${fmt.format(s.totalCourses)} in total` : undefined} />
          <Stat label="Enrolments" value={n(s?.totalEnrollments)} tone="green" />
          <Stat label="Revenue" value={s?.revenueAvailable === false || s?.totalRevenue == null ? '—' : money(s.totalRevenue)} tone="yellow" />
        </div>
      )}
      {stats.error && <p className="sp-hint" style={{ marginTop: 8 }}>Platform metrics are unavailable right now. The queues below still work.</p>}

      <section className="adm-queues" aria-labelledby="adm-q-title">
        <h2 id="adm-q-title" className="sr-only">Waiting on you</h2>
        {QUEUES.map((q, i) => {
          const c = counts.data?.[i];
          const Icon = q.icon;
          return (
            <button key={q.key} type="button" className="sp-folder adm-queue" data-tone={q.tone} onClick={() => go(q.to)}>
              <Icon size={20} aria-hidden="true" />
              <strong className="adm-queue-n">{counts.loading ? '…' : c == null ? '—' : fmt.format(c)}</strong>
              <span>{q.label}</span>
            </button>
          );
        })}
      </section>

      <Panel title="Instructor performance" description="Published courses, enrolments and average rating per instructor.">
        <AsyncBlock state={{ ...perf, data: perf.data && rows(perf.data) }} emptyTitle="No instructors yet" rows={4}>
          {(list) => (
            <div className="sp-table-wrap">
              <table className="sp-table">
                <thead><tr><th scope="col">Instructor</th><th scope="col">Courses</th><th scope="col">Published</th><th scope="col">Enrolments</th><th scope="col">Rating</th></tr></thead>
                <tbody>{list.map((r) => (
                  <tr key={r.instructorId || r.instructorName}><td><strong>{r.instructorName}</strong></td><td className="sp-num">{r.totalCourses ?? 0}</td><td className="sp-num">{r.publishedCourses ?? 0}</td><td className="sp-num">{fmt.format(r.totalEnrollments ?? 0)}</td><td className="sp-num">{r.averageRating != null ? Number(r.averageRating).toFixed(1) : '—'}</td></tr>
                ))}</tbody>
              </table>
            </div>
          )}
        </AsyncBlock>
      </Panel>
    </>
  );
}
