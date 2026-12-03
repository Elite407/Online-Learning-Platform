import React, { useState } from 'react';
import { Award, Copy, Download, ExternalLink } from 'lucide-react';
import { usePortal } from '../StudentPortal';
import { portalAPI, errorText } from '../studentApi';
import { AsyncBlock, Empty, ErrorNote, Loading, PageHead, Panel, Progress, asList, fmtDate, fmtPct, go, useAsync, useToast } from '../ui';

// Certificates (FR-S77–S79, DR-02, DR-ED01/02). Part of page 6 in the 25-page
// plan, reached from the Learn menu. Earned certificates come from
// GET /api/student/certificates; progress per course from
// GET /api/student/courses/{id}/completion-status.
export default function CertificatesPage() {
  const { courses } = usePortal();
  const certs = useAsync(() => portalAPI.certificates(), []);
  const issued = new Set(asList(certs.data).map((c) => Number(c.courseId)));
  const enrolled = asList(courses.data).filter((c) => !issued.has(Number(c.courseId)));

  return (
    <>
      <PageHead eyebrow="Certificates" title="Your certificates"
        description="Platform completion certificates. Each has a unique ID and a public link anyone can use to verify it. They are not accredited degrees or credits." />

      <Panel title="Earned" description="Share the verification link with an employer or add it to your profile." id="certs-earned">
        <AsyncBlock state={certs} emptyTitle="No certificates yet" empty="Meet a course’s completion criteria, then claim its certificate below." rows={3}>
          {(list) => (
            <div className="sp-grid sp-grid-2" style={{ gap: 12 }}>
              {list.map((c) => <CertificateCard key={c.id || c.certificateCode} cert={c} />)}
            </div>
          )}
        </AsyncBlock>
      </Panel>

      <Panel title="In progress" description="What each enrolled course still needs before you can claim its certificate." id="certs-progress">
        {courses.loading && !courses.data ? <Loading rows={3} /> : courses.error ? <ErrorNote error={courses.error} onRetry={courses.reload} /> : enrolled.length === 0 ? (
          <Empty title="Nothing in progress">{asList(courses.data).length ? 'You have certificates for all your enrolled courses.' : 'Enrol in a course to start working towards a certificate.'}</Empty>
        ) : (
          <div className="sp-grid sp-grid-2" style={{ gap: 12 }}>
            {enrolled.map((c) => <CourseProgressCard key={c.courseId} course={c} onClaimed={certs.reload} />)}
          </div>
        )}
      </Panel>
    </>
  );
}

function CertificateCard({ cert }) {
  const toast = useToast();
  const [downloading, setDownloading] = useState(false);
  const url = cert.certificateCode ? new URL('/certificates/verify?code=' + encodeURIComponent(cert.certificateCode), window.location.origin).href : null;
  const copy = async () => {
    try { await navigator.clipboard.writeText(url || cert.certificateCode); toast(url ? 'Verification link copied.' : 'Certificate ID copied.'); }
    catch { toast('Copy is blocked here. Select the ID and copy it manually.', 'error'); }
  };
  const downloadPdf = async () => {
    if (!cert.id) return;
    setDownloading(true);
    try {
      const res = await portalAPI.certificatePdfBlob(cert.id);
      const blobUrl = URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }));
      const a = document.createElement('a');
      a.href = blobUrl;
      a.download = `certificate-${cert.certificateCode || cert.id}.pdf`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(blobUrl), 60000);
    } catch (e) {
      toast(errorText(e, 'Could not download the certificate PDF. Try again.'), 'error');
    } finally {
      setDownloading(false);
    }
  };
  return (
    <article className="sp-folder" data-tone="green" style={{ marginTop: 12 }}>
      <div className="sp-row" style={{ gap: 10, flexWrap: 'nowrap' }}>
        <span className="sp-chip-icon" style={{ background: '#fff', color: 'var(--sp-green-ink)' }} aria-hidden="true"><Award size={18} /></span>
        <div style={{ minWidth: 0 }}>
          <h3>{cert.courseTitle || cert.courseName}</h3>
          <span className="sp-muted sp-small">Issued {fmtDate(cert.issuedAt || cert.issueDate)}{cert.studentName || cert.learnerName ? ` to ${cert.studentName || cert.learnerName}` : ''}</span>
        </div>
      </div>
      <div className="sp-folder-meta"><span>Certificate ID</span><strong className="sp-num" style={{ userSelect: 'all' }}>{cert.certificateCode}</strong></div>
      {cert.valid === false && <span className="sp-pill sp-pill-red" style={{ justifySelf: 'start' }}>{cert.status || 'Revoked'}</span>}
      <div className="sp-folder-foot">
        {cert.id && (
          <button type="button" className="sp-btn sp-btn-green sp-btn-sm" onClick={downloadPdf} disabled={downloading}>
            <Download size={14} aria-hidden="true" />
            {downloading ? 'Downloading…' : 'Download PDF'}
          </button>
        )}
        {url ? <a className="sp-btn sp-btn-dark sp-btn-sm" href={url} target="_blank" rel="noreferrer">Verify<ExternalLink size={13} aria-hidden="true" /></a> : <span className="sp-muted sp-small">No public link yet</span>}
        <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={copy}><Copy size={14} aria-hidden="true" />{url ? 'Copy link' : 'Copy ID'}</button>
      </div>
    </article>
  );
}

function CourseProgressCard({ course, onClaimed }) {
  const toast = useToast();
  const status = useAsync(() => portalAPI.completionStatus(course.courseId), [course.courseId]);
  const [claiming, setClaiming] = useState(false);
  const s = status.data;
  const claim = async () => {
    setClaiming(true);
    try { const c = await portalAPI.claimCertificate(course.courseId); toast(`Certificate issued · ID ${c?.certificateCode || ''}`); onClaimed(); status.reload(); }
    catch (e) { toast(errorText(e, 'The certificate could not be issued yet.'), 'error'); } finally { setClaiming(false); }
  };
  return (
    <article className="sp-thread" style={{ gap: 10 }}>
      <div className="sp-between" style={{ alignItems: 'flex-start' }}>
        <h3 style={{ minWidth: 0 }}>{course.title}</h3>
        {s && (s.eligible ? <span className="sp-pill sp-pill-green">Ready to claim</span> : <span className="sp-pill sp-pill-yellow">In progress</span>)}
      </div>
      {status.loading && !s ? <Loading rows={2} /> : status.error ? <ErrorNote error={status.error} onRetry={status.reload} fallback="Completion status could not be loaded." /> : s && (
        <>
          <div className="sp-between sp-small"><span>Lessons completed</span><strong className="sp-num">{fmtPct(s.lessonCompletionPercentage)}{s.requiredLessonCompletionPercentage != null ? ` · needs ${fmtPct(s.requiredLessonCompletionPercentage)}` : ''}</strong></div>
          <Progress value={s.requiredLessonCompletionPercentage ? (100 * (s.lessonCompletionPercentage || 0)) / s.requiredLessonCompletionPercentage : s.lessonCompletionPercentage} label={`${course.title} certificate progress`} />
          {s.totalQuizzes > 0 && <div className="sp-between sp-small"><span>Quizzes passed</span><strong className="sp-num">{s.passedQuizzes} of {s.totalQuizzes}</strong></div>}
          {asList(s.unmetCriteriaReasons).length > 0 && <ul className="sp-small" style={{ margin: 0, paddingLeft: 18 }}>{s.unmetCriteriaReasons.map((r) => <li key={r}>{r}</li>)}</ul>}
          <div className="sp-row">
            {s.eligible
              ? <button type="button" className="sp-btn sp-btn-green sp-btn-sm" onClick={claim} disabled={claiming}>{claiming ? 'Issuing…' : 'Claim certificate'}</button>
              : <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => go(`course/${course.courseId}`)}>Continue course</button>}
          </div>
        </>
      )}
    </article>
  );
}
