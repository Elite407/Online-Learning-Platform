import React, { useState } from 'react';
import { Download, Landmark, Search, Wallet } from 'lucide-react';
import { useInstructor, statusLabel } from '../InstructorPortal';
import { insAPI } from '../instructorApi';
import { errorText } from '../../student/studentApi';
import { Confirm, CoursePicker, setQueryCourse } from '../common';
import {
  AsyncBlock, Empty, ErrorNote, Loading, Modal, PageHead, Panel, Progress, Tabs, asList, fmtDate, fmtDateTime, fmtMoney, fmtPct, saveBlob, useAsync, useToast,
} from '../../student/ui';

// Page 16 — Analytics & earnings (FR-I43–I50, FR-I58).
const TABS = [{ id: 'overview', label: 'Enrolments' }, { id: 'performance', label: 'Performance' }, { id: 'roster', label: 'Students' }, { id: 'earnings', label: 'Earnings' }, { id: 'payouts', label: 'Payouts' }, { id: 'certificates', label: 'Certificates' }];

export default function AnalyticsEarningsPage({ tab, courseId }) {
  const { courseList } = useInstructor();
  const current = TABS.some((t) => t.id === tab) ? tab : 'overview';
  const [cid, setCid] = useState(courseId || null);
  const needsCourse = ['performance', 'roster'].includes(current);
  const active = cid || (needsCourse ? courseList[0]?.id : null);
  const change = (id) => { setCid(id); setQueryCourse('analytics', current, id); };
  return (
    <>
      <PageHead eyebrow="Analytics & earnings" title="How your courses are doing" description="Figures come straight from enrolments, attempts and settled payments. Nothing here is estimated."
        actions={current !== 'payouts' && <CoursePicker value={active} onChange={change} allowAll={!needsCourse} />} />
      <Tabs label="Analytics sections" value={current} onChange={(t) => setQueryCourse('analytics', t, cid)} tabs={TABS} />
      {current === 'overview' && <Overview courseId={cid} />}
      {current === 'performance' && (active ? <Performance courseId={active} /> : <NoCourse />)}
      {current === 'roster' && (active ? <Roster courseId={active} /> : <NoCourse />)}
      {current === 'earnings' && <Earnings courseId={cid} />}
      {current === 'payouts' && <Payouts />}
      {current === 'certificates' && <Certificates courseId={cid} />}
    </>
  );
}
const NoCourse = () => <Panel><Empty title="Choose a course">This view is per course.</Empty></Panel>;

function Stat({ label, value, hint, tone }) {
  return <div className={`sp-stat ${tone ? `sp-stat-${tone}` : ''}`}><span className="sp-label">{label}</span><strong className="sp-num">{value}</strong>{hint && <span className="sp-muted sp-small">{hint}</span>}</div>;
}

// ---------------------------------------------------------------------------
function Overview({ courseId }) {
  const ov = useAsync(() => insAPI.enrollmentOverview(), []);
  const o = ov.data;
  const rows = asList(o?.courseBreakdown).filter((c) => !courseId || c.courseId === courseId);
  const trend = asList(o?.overallTrend);
  const max = Math.max(1, ...trend.map((t) => Number(t.count) || 0));
  return (
    <AsyncBlock state={ov} empty={() => !o} emptyTitle="No enrolment data yet" rows={4}>
      {() => (
        <div className="sp-stack">
          <div className="sp-grid sp-grid-4">
            <Stat label="Enrolments" value={o.totalEnrollments ?? 0} hint={`${o.totalCourses ?? 0} courses`} tone="blue" />
            <Stat label="Active students" value={o.totalActiveStudents ?? 0} tone="green" />
            <Stat label="Dropped" value={o.totalDroppedStudents ?? 0} />
            <Stat label="Completion rate" value={fmtPct(o.overallCompletionRate)} tone="yellow" />
          </div>
          <div className="sp-grid sp-grid-main">
            <Panel title="New enrolments per week" description="Last 90 days">
              {trend.length === 0 ? <Empty title="No enrolments in this period" /> : (
                <>
                  <div className="ins-bars" role="img" aria-label={`Weekly enrolments, highest ${max}`}>
                    {trend.map((t) => (
                      <div key={t.label} className="ins-bar" title={`${t.label}: ${t.count}`}>
                        <span className="ins-bar-fill" style={{ height: `${Math.max(2, (Number(t.count) / max) * 100)}%` }} />
                        <span className="ins-bar-label">{t.label}</span>
                      </div>
                    ))}
                  </div>
                  <details style={{ marginTop: 8 }}><summary className="sp-small" style={{ cursor: 'pointer' }}>Show as table</summary>
                    <table className="sp-table" style={{ marginTop: 6 }}><thead><tr><th scope="col">Week</th><th scope="col">New</th><th scope="col">Total</th></tr></thead><tbody>{trend.map((t) => <tr key={t.label}><td>{t.label}</td><td className="sp-num">{t.count}</td><td className="sp-num">{t.cumulativeCount}</td></tr>)}</tbody></table>
                  </details>
                </>
              )}
            </Panel>
            <Panel title="By course">
              {rows.length === 0 ? <Empty title="No courses to compare" /> : (
                <ul className="sp-list">{rows.map((c) => (
                  <li key={c.courseId} className="sp-list-item" style={{ display: 'grid', gap: 6 }}>
                    <div className="sp-between"><strong>{c.courseTitle}</strong><span className="sp-num sp-small">{c.totalEnrollments} enrolled</span></div>
                    <Progress value={c.completionRate} label={`${c.courseTitle} completion`} />
                    <span className="sp-muted sp-small">{fmtPct(c.completionRate)} complete · {c.activeStudents} active · {c.droppedStudents} dropped · {c.recentEnrollments} new recently</span>
                  </li>
                ))}</ul>
              )}
            </Panel>
          </div>
        </div>
      )}
    </AsyncBlock>
  );
}

// ---------------------------------------------------------------------------
const SEV = { HIGH: 'sp-pill-red', MEDIUM: 'sp-pill-yellow', LOW: 'sp-pill-green' };
function Performance({ courseId }) {
  const toast = useToast();
  const as = useAsync(() => insAPI.assessmentsOverview(courseId), [courseId]);
  const mt = useAsync(() => insAPI.missedTopics(courseId), [courseId]);
  const [busy, setBusy] = useState(false);
  const exportCsv = async () => {
    setBusy(true);
    try { const res = await insAPI.exportReport(courseId, 'CSV'); saveBlob(res, `course-${courseId}-performance.csv`); toast('Report downloaded.'); }
    catch (e) { toast(errorText(e, 'The report could not be exported.'), 'error'); } finally { setBusy(false); }
  };
  return (
    <div className="sp-grid sp-grid-main">
      <Panel title="Assessment results" actions={<button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={exportCsv} disabled={busy}><Download size={14} aria-hidden="true" />{busy ? 'Exporting…' : 'Export CSV'}</button>}>
        <AsyncBlock state={as} empty={(d) => asList(d?.assessments).length === 0} emptyTitle="No attempts yet" rows={3}>
          {(d) => (
            <div className="sp-table-wrap">
              <table className="sp-table">
                <thead><tr><th scope="col">Assessment</th><th scope="col">Students</th><th scope="col">Average</th><th scope="col">Pass rate</th></tr></thead>
                <tbody>{d.assessments.map((a, i) => (
                  <tr key={a.assessmentId || i}><td><strong>{a.title}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>{a.assessmentType === 'EXAM' ? 'Exam' : 'Quiz'}</span></td>
                    <td className="sp-num">{a.uniqueStudents ?? 0}</td><td className="sp-num">{fmtPct(a.averagePercentage)}</td><td className="sp-num">{fmtPct(a.passRatePercentage)}</td></tr>
                ))}</tbody>
              </table>
            </div>
          )}
        </AsyncBlock>
      </Panel>
      <Panel title="Most-missed topics" description="Where students lose marks most often.">
        <AsyncBlock state={mt} empty={(d) => asList(d?.topMissedTopics).length === 0} emptyTitle="Not enough answers yet" rows={3}>
          {(d) => (
            <ul className="sp-list">{d.topMissedTopics.map((t) => (
              <li key={t.topic} className="sp-list-item" style={{ display: 'grid', gap: 6 }}>
                <div className="sp-between"><strong>{t.topic}</strong>{t.severity && <span className={`sp-pill ${SEV[t.severity] || ''}`}>{String(t.severity).toLowerCase()}</span>}</div>
                <Progress value={t.accuracyPercentage} tone="blue" label={`${t.topic} accuracy`} />
                <span className="sp-muted sp-small">{fmtPct(t.accuracyPercentage)} correct · missed {t.missedCount} times</span>
              </li>
            ))}</ul>
          )}
        </AsyncBlock>
      </Panel>
    </div>
  );
}

// ---------------------------------------------------------------------------
function Roster({ courseId }) {
  const [q, setQ] = useState(''); const [search, setSearch] = useState(''); const [page, setPage] = useState(0);
  const roster = useAsync(() => insAPI.roster(courseId, { search: search || undefined, page, size: 15 }), [courseId, search, page]);
  const r = roster.data; const s = r?.summary;
  return (
    <div className="sp-stack">
      {s && (
        <div className="sp-grid sp-grid-4">
          <Stat label="Enrolled" value={s.totalEnrolled} tone="blue" /><Stat label="Completed" value={s.completedCount} tone="green" />
          <Stat label="In progress" value={s.inProgressCount} hint={`${s.notStartedCount} not started`} /><Stat label="Average progress" value={fmtPct(s.averageProgressPercentage)} hint={`${s.activeLast30DaysCount} active in 30 days`} tone="yellow" />
        </div>
      )}
      <Panel title="Students" description="Only students enrolled in your course are listed."
        actions={<form className="sp-row" onSubmit={(e) => { e.preventDefault(); setPage(0); setSearch(q.trim()); }}><label className="sr-only" htmlFor="ro-q">Search students</label><input id="ro-q" type="search" className="sp-input" placeholder="Name or email" value={q} onChange={(e) => setQ(e.target.value)} style={{ width: 200 }} /><button type="submit" className="sp-btn sp-btn-ghost sp-icon-btn" aria-label="Search"><Search size={15} /></button></form>}>
        <AsyncBlock state={roster} empty={() => asList(r?.students).length === 0} emptyTitle={search ? 'No students match' : 'No students yet'} rows={4}>
          {() => (
            <>
              <div className="sp-table-wrap">
                <table className="sp-table">
                  <thead><tr><th scope="col">Student</th><th scope="col">Enrolled</th><th scope="col">Progress</th><th scope="col">Last active</th><th scope="col">Certificate</th></tr></thead>
                  <tbody>{r.students.map((st) => (
                    <tr key={st.studentId}>
                      <td><strong>{st.name}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>{st.email}</span></td>
                      <td className="sp-small">{fmtDate(st.enrolledAt)}</td>
                      <td style={{ minWidth: 140 }}><Progress value={st.progressPercentage} label={`${st.name} progress`} /><span className="sp-small sp-muted">{fmtPct(st.progressPercentage)} · {st.completedLessons}/{st.totalLessons} lessons</span></td>
                      <td className="sp-small">{st.lastActivityAt ? fmtDateTime(st.lastActivityAt) : 'Not yet'}</td>
                      <td>{st.certificateIssued ? <span className="sp-pill sp-pill-green">Issued</span> : <span className="sp-muted sp-small">—</span>}</td>
                    </tr>
                  ))}</tbody>
                </table>
              </div>
              {r.totalPages > 1 && (
                <div className="sp-row" style={{ justifyContent: 'flex-end', marginTop: 10 }}>
                  <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
                  <span className="sp-small">Page {page + 1} of {r.totalPages}</span>
                  <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={r.last} onClick={() => setPage(page + 1)}>Next</button>
                </div>
              )}
            </>
          )}
        </AsyncBlock>
      </Panel>
    </div>
  );
}

// ---------------------------------------------------------------------------
function Earnings({ courseId }) {
  const sum = useAsync(() => insAPI.earningsSummary(courseId || undefined), [courseId]);
  const e = sum.data;
  const cur = e?.currency || 'INR';
  return (
    <AsyncBlock state={sum} empty={() => !e} emptyTitle="No sales yet" rows={4}>
      {() => (
        <div className="sp-stack">
          <div className="sp-grid sp-grid-4">
            <Stat label="Net earnings" value={fmtMoney(e.netEarnings, cur)} tone="green" />
            <Stat label="Unpaid balance" value={fmtMoney(e.unpaidBalanceAmount, cur)} hint={`${fmtMoney(e.paidOutAmount, cur)} paid out`} tone="yellow" />
            <Stat label="Gross sales" value={fmtMoney(e.totalSales, cur)} tone="blue" />
            <Stat label="Refunds" value={fmtMoney(e.totalRefunds, cur)} />
          </div>
          <div className="sp-grid sp-grid-main">
            <Panel title="By course">
              {asList(e.courseBreakdowns).length === 0 ? <Empty title="No course sales yet" /> : (
                <div className="sp-table-wrap">
                  <table className="sp-table">
                    <thead><tr><th scope="col">Course</th><th scope="col">Sales</th><th scope="col">Refunds</th><th scope="col">Fees & tax</th><th scope="col">Net</th></tr></thead>
                    <tbody>{e.courseBreakdowns.map((c) => (
                      <tr key={c.courseId}><td><strong>{c.courseTitle}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>{c.confirmedSalesCount} sales · {fmtPct(c.shareOfTotalEarningsPercentage)} of earnings</span></td>
                        <td className="sp-num">{fmtMoney(c.sales, cur)}</td><td className="sp-num">{fmtMoney(c.refunds, cur)}</td>
                        <td className="sp-num">{fmtMoney(Number(c.commission || 0) + Number(c.taxes || 0), cur)}</td><td className="sp-num"><strong>{fmtMoney(c.netEarnings, cur)}</strong></td></tr>
                    ))}</tbody>
                  </table>
                </div>
              )}
            </Panel>
            <Panel title="How net earnings are worked out" className="sp-blue-panel">
              <div style={{ display: 'grid', gap: 6 }}>
                <div className="sp-between sp-small"><span>Gross sales</span><span className="sp-num">{fmtMoney(e.totalSales, cur)}</span></div>
                <div className="sp-between sp-small"><span>Refunds</span><span className="sp-num">−{fmtMoney(e.totalRefunds, cur)}</span></div>
                <div className="sp-between sp-small"><span>Platform commission</span><span className="sp-num">−{fmtMoney(e.totalCommission, cur)}</span></div>
                <div className="sp-between sp-small"><span>Taxes</span><span className="sp-num">−{fmtMoney(e.totalTaxes, cur)}</span></div>
                <hr className="sp-divider" style={{ margin: '4px 0' }} />
                <div className="sp-between"><strong>Net earnings</strong><strong className="sp-num">{fmtMoney(e.netEarnings, cur)}</strong></div>
              </div>
            </Panel>
          </div>
        </div>
      )}
    </AsyncBlock>
  );
}

// ---------------------------------------------------------------------------
const PAYOUT_TONE = { SUCCESS: 'sp-pill-green', PAID: 'sp-pill-green', SETTLED: 'sp-pill-green', PENDING: 'sp-pill-yellow', PROCESSING: 'sp-pill-yellow', FAILED: 'sp-pill-red', HELD: 'sp-pill-red', DELAYED: 'sp-pill-yellow' };
function Payouts() {
  const toast = useToast();
  const hist = useAsync(() => insAPI.payouts(), []);
  const acct = useAsync(() => insAPI.payoutAccount(), []);
  const [editing, setEditing] = useState(false); const [quote, setQuote] = useState(null); const [busy, setBusy] = useState(false);
  const a = acct.data; const s = hist.data?.summary; const cur = hist.data?.currency || 'INR';
  const startWithdraw = async () => {
    setBusy(true);
    try { setQuote(await insAPI.payoutQuote()); } catch (e) { toast(errorText(e, 'A payout quote could not be prepared.'), 'error'); } finally { setBusy(false); }
  };
  const withdraw = async () => {
    try { const r = await insAPI.withdrawSaved(); toast(`Withdrawal of ${fmtMoney(r?.amountWithdrawn ?? quote?.netPayout, cur)} requested.`); hist.reload(); }
    catch (e) { toast(errorText(e, 'The withdrawal could not be started.'), 'error'); }
  };
  return (
    <div className="sp-stack">
      <div className="sp-grid sp-grid-main">
        <Panel title="Available to withdraw" className="sp-green-panel">
          {hist.loading && !s ? <Loading rows={2} /> : hist.error ? <ErrorNote error={hist.error} onRetry={hist.reload} /> : (
            <div style={{ display: 'grid', gap: 10 }}>
              <strong className="sp-num" style={{ fontSize: 28 }}>{fmtMoney(s?.availableUnpaidBalance, cur)}</strong>
              <span className="sp-small">{s?.pendingCount ?? 0} payouts pending ({fmtMoney(s?.pendingAmount, cur)}) · {s?.successfulCount ?? 0} paid ({fmtMoney(s?.successfulAmount, cur)}){s?.heldCount ? ` · ${s.heldCount} on hold` : ''}</span>
              <div className="sp-row">
                <button type="button" className="sp-btn sp-btn-primary" onClick={startWithdraw} disabled={busy || !a?.eligibleForPayout || !(Number(s?.availableUnpaidBalance) > 0)}><Wallet size={15} aria-hidden="true" />{busy ? 'Preparing…' : 'Withdraw'}</button>
                {a && !a.eligibleForPayout && <span className="sp-hint">Add and verify a payout account first.</span>}
              </div>
            </div>
          )}
        </Panel>
        <Panel title="Payout account" actions={<button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setEditing(true)}>{a?.configured ? 'Change' : 'Add account'}</button>}>
          {acct.loading && !a ? <Loading rows={2} /> : acct.error ? <ErrorNote error={acct.error} onRetry={acct.reload} /> : !a?.configured ? <Empty title="No payout account yet">Payouts need a verified bank account or UPI ID.</Empty> : (
            <div className="sp-list-item" style={{ background: 'transparent', padding: 0 }}>
              <span className="sp-chip-icon" aria-hidden="true"><Landmark size={16} /></span>
              <div className="sp-grow"><strong>{a.accountHolderName}</strong><span className="sp-muted sp-small">{a.accountType === 'UPI' ? 'UPI' : a.bankName || 'Bank'} · {a.maskedAccount}{a.ifscCode ? ` · ${a.ifscCode}` : ''}</span></div>
              <span className={`sp-pill ${a.verificationStatus === 'VERIFIED' ? 'sp-pill-green' : 'sp-pill-yellow'}`}>{statusLabel(a.verificationStatus)}</span>
            </div>
          )}
        </Panel>
      </div>
      <Panel title="Payout history">
        <AsyncBlock state={hist} empty={() => asList(hist.data?.payouts).length === 0} emptyTitle="No payouts yet" rows={3}>
          {() => (
            <div className="sp-table-wrap">
              <table className="sp-table">
                <thead><tr><th scope="col">Date</th><th scope="col">Gross</th><th scope="col">Deductions</th><th scope="col">Paid</th><th scope="col">Account</th><th scope="col">Status</th></tr></thead>
                <tbody>{hist.data.payouts.map((p) => (
                  <tr key={p.payoutId || p.gatewayReference}>
                    <td className="sp-small">{fmtDate(p.payoutDate)}{p.gatewayReference && <span className="sp-muted" style={{ display: 'block' }}>{p.gatewayReference}</span>}</td>
                    <td className="sp-num">{fmtMoney(p.grossRoyalty, p.currency || cur)}</td>
                    <td className="sp-num">{fmtMoney(Number(p.withholdingAmount || 0) + Number(p.refundDebtRecovered || 0), p.currency || cur)}</td>
                    <td className="sp-num"><strong>{fmtMoney(p.amount, p.currency || cur)}</strong></td>
                    <td className="sp-small">{p.maskedAccount || '—'}</td>
                    <td><span className={`sp-pill ${PAYOUT_TONE[p.status] || ''}`}>{statusLabel(p.status)}</span>{(p.holdReason || p.statusReason) && <span className="sp-muted sp-small" style={{ display: 'block' }}>{p.holdReason || p.statusReason}</span>}</td>
                  </tr>
                ))}</tbody>
              </table>
            </div>
          )}
        </AsyncBlock>
      </Panel>
      {editing && <PayoutAccountDialog current={a} onClose={(saved) => { setEditing(false); if (saved) { acct.reload(); toast('Payout account saved. Verification may take a little while.'); } }} />}
      {quote && (
        <Confirm title="Withdraw your balance?" confirmLabel={`Withdraw ${fmtMoney(quote.netPayout, cur)}`} onClose={() => setQuote(null)} onConfirm={withdraw}>
          <div style={{ display: 'grid', gap: 6 }}>
            <div className="sp-between sp-small"><span>Royalty earned</span><span className="sp-num">{fmtMoney(quote.grossRoyalty, cur)}</span></div>
            <div className="sp-between sp-small"><span>Tax withheld</span><span className="sp-num">−{fmtMoney(quote.withholdingAmount, cur)}</span></div>
            <div className="sp-between sp-small"><span>Refunds recovered</span><span className="sp-num">−{fmtMoney(quote.refundDebtRecovered, cur)}</span></div>
            <hr className="sp-divider" style={{ margin: '4px 0' }} />
            <div className="sp-between"><strong>You receive</strong><strong className="sp-num">{fmtMoney(quote.netPayout, cur)}</strong></div>
            <span className="sp-hint">Paid to {a?.maskedAccount}. Bank processing times vary.</span>
          </div>
        </Confirm>
      )}
    </div>
  );
}

function PayoutAccountDialog({ current, onClose }) {
  const [f, setF] = useState({ accountType: current?.accountType || 'BANK', accountHolderName: current?.accountHolderName || '', accountNumber: '', confirmNumber: '', ifscCode: current?.ifscCode || '', bankName: current?.bankName || '', upiId: '', panNumber: '', consent: false, changeReason: '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  const bank = f.accountType !== 'UPI';
  const save = async () => {
    if (!f.accountHolderName.trim()) return setError('Enter the account holder’s name.');
    if (bank && (!/^\d{6,18}$/.test(f.accountNumber) || f.accountNumber !== f.confirmNumber)) return setError('Enter the account number twice; both entries must match (6–18 digits).');
    if (bank && !/^[A-Z]{4}0[A-Z0-9]{6}$/.test(f.ifscCode.toUpperCase())) return setError('Enter a valid 11-character IFSC code.');
    if (!bank && !/^[\w.-]{2,}@[a-zA-Z]{2,}$/.test(f.upiId)) return setError('Enter a valid UPI ID, for example name@bank.');
    if (!/^[A-Z]{5}\d{4}[A-Z]$/.test(f.panNumber.toUpperCase())) return setError('Enter a valid PAN for tax withholding.');
    if (current?.configured && f.changeReason.trim().length < 5) return setError('Say why you are changing the account. It is kept for audit.');
    if (!f.consent) return setError('Confirm that the account is yours.');
    setBusy(true); setError('');
    const body = { accountType: f.accountType, accountHolderName: f.accountHolderName.trim(), accountNumber: bank ? f.accountNumber : null, ifscCode: bank ? f.ifscCode.toUpperCase() : null, bankName: bank ? f.bankName.trim() || null : null, upiId: bank ? null : f.upiId.trim(), panNumber: f.panNumber.toUpperCase(), consent: true, changeReason: f.changeReason.trim() || null };
    try { await insAPI.savePayoutAccount(body); onClose(true); } catch (e) { setError(errorText(e, 'The account could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={current?.configured ? 'Change payout account' : 'Add payout account'} onClose={() => onClose(false)} labelledBy="pa-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Saving…' : 'Save account'}</button></>}>
      <div className="sp-row" role="radiogroup" aria-label="Account type">{[['BANK', 'Bank account'], ['UPI', 'UPI']].map(([k, l]) => <label key={k} className="sp-check"><input type="radio" name="pa-type" checked={f.accountType === k} onChange={() => setF({ ...f, accountType: k })} />{l}</label>)}</div>
      <div className="sp-field"><label htmlFor="pa-name">Account holder</label><input id="pa-name" className="sp-input" autoComplete="name" value={f.accountHolderName} onChange={set('accountHolderName')} /></div>
      {bank ? (
        <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
          <div className="sp-field"><label htmlFor="pa-num">Account number</label><input id="pa-num" className="sp-input sp-num" inputMode="numeric" autoComplete="off" value={f.accountNumber} onChange={set('accountNumber')} /></div>
          <div className="sp-field"><label htmlFor="pa-num2">Confirm account number</label><input id="pa-num2" className="sp-input sp-num" inputMode="numeric" autoComplete="off" value={f.confirmNumber} onChange={set('confirmNumber')} onPaste={(e) => e.preventDefault()} /></div>
          <div className="sp-field"><label htmlFor="pa-ifsc">IFSC</label><input id="pa-ifsc" className="sp-input" value={f.ifscCode} onChange={set('ifscCode')} style={{ textTransform: 'uppercase' }} /></div>
          <div className="sp-field"><label htmlFor="pa-bank">Bank name</label><input id="pa-bank" className="sp-input" value={f.bankName} onChange={set('bankName')} /></div>
        </div>
      ) : <div className="sp-field"><label htmlFor="pa-upi">UPI ID</label><input id="pa-upi" className="sp-input" value={f.upiId} onChange={set('upiId')} placeholder="name@bank" /></div>}
      <div className="sp-field"><label htmlFor="pa-pan">PAN</label><input id="pa-pan" className="sp-input" value={f.panNumber} onChange={set('panNumber')} style={{ textTransform: 'uppercase' }} /><span className="sp-hint">Used only for tax withholding. Stored encrypted; only the last digits are shown.</span></div>
      {current?.configured && <div className="sp-field"><label htmlFor="pa-why">Reason for the change</label><input id="pa-why" className="sp-input" value={f.changeReason} onChange={set('changeReason')} /></div>}
      <label className="sp-check sp-small"><input type="checkbox" checked={f.consent} onChange={set('consent')} />This account is in my name and I agree to receive payouts to it.</label>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

// ---------------------------------------------------------------------------
function Certificates({ courseId }) {
  const certs = useAsync(() => insAPI.issuedCertificates(courseId || undefined), [courseId]);
  return (
    <Panel title="Certificates issued" description="Platform completion certificates your students have earned.">
      <AsyncBlock state={certs} emptyTitle="No certificates issued yet" rows={3}>
        {(list) => (
          <div className="sp-table-wrap">
            <table className="sp-table">
              <thead><tr><th scope="col">Student</th><th scope="col">Course</th><th scope="col">Issued</th><th scope="col">Certificate ID</th><th scope="col">Status</th></tr></thead>
              <tbody>{list.map((c) => (
                <tr key={c.id || c.certificateCode}>
                  <td><strong>{c.studentName || c.learnerName}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>{c.studentEmail || c.learnerEmail}</span></td>
                  <td>{c.courseTitle || c.courseName}</td><td className="sp-small">{fmtDate(c.issuedAt || c.issueDate)}</td>
                  <td><code className="sp-small">{c.certificateCode}</code></td>
                  <td><span className={`sp-pill ${c.valid === false || c.status === 'REVOKED' ? 'sp-pill-red' : 'sp-pill-green'}`}>{c.valid === false ? statusLabel(c.status || 'REVOKED') : 'Valid'}</span></td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        )}
      </AsyncBlock>
    </Panel>
  );
}
