import React, { useState } from 'react';
import { Download, FileSearch, Printer, ReceiptText, RefreshCw, Search, Undo2 } from 'lucide-react';
import { admAPI, label, money, rows, Status } from '../adminApi';
import { Details, Pager, ReasonDialog, Stat, TabbedPage } from '../common';
import { errorText } from '../../student/studentApi';
import { payoutStatusLabel } from '../../../utils/payoutStatus';
import { downloadFinancialDocument } from '../../../utils/financialDocument';
import { openPaymentReceipt } from '../../../utils/paymentReceipt';
import { AsyncBlock, Loading, Modal, Panel, fmtDateTime, useAsync, useToast } from './_ui';

// Page 23 — Payments & payouts (FR-A22–A24, refund exceptions, payout holds).
const TABS = [{ id: 'ledger', label: 'Ledger' }, { id: 'refunds', label: 'Refund requests' }, { id: 'payouts', label: 'Instructor payouts' }];

export default function PaymentsPage({ tab }) {
  return (
    <TabbedPage eyebrow="Money" title="Payments & payouts" description="Every order, refund and instructor payout. Amounts are in rupees and include tax." tabs={TABS} tab={tab} base="payments">
      {(t) => (t === 'refunds' ? <Refunds /> : t === 'payouts' ? <Payouts /> : <Ledger />)}
    </TabbedPage>
  );
}

function Ledger() {
  const toast = useToast();
  const rec = useAsync(() => admAPI.reconciliation(), []);
  const [pg, setPg] = useState(0); const [rpg, setRpg] = useState(0);
  const tx = useAsync(() => admAPI.transactions(pg), [pg]);
  const refunds = useAsync(() => admAPI.refundRecords(rpg), [rpg]);
  const audit = useAsync(() => admAPI.financialAudit(), []);
  const [refund, setRefund] = useState(null); const [evidence, setEvidence] = useState(null);
  const r = rec.data;
  const doc = (fn, fail) => fn().catch((e) => toast(e?.message || fail, 'error'));
  const balanced = String(r?.status || '').toUpperCase() === 'BALANCED';

  return (
    <div className="sp-stack">
      {rec.loading && !r ? <Panel><Loading rows={2} /></Panel> : (
        <div className="sp-grid sp-grid-4">
          <Stat label="Gross volume" value={money(r?.grossCapturedVolume)} hint={plural(r?.successfulOrdersCount, 'confirmed order')} tone="blue" />
          <Stat label="Platform revenue" value={money(r?.netPlatformRevenue)} hint="After instructor share" />
          <Stat label="Owed to instructors" value={money(r?.totalInstructorLiabilities)} tone="green" />
          <Stat label="Refunded" value={money(r?.totalRefundedAmount)} hint={`${plural(r?.refundedOrdersCount, 'order')} reversed`} tone="yellow" />
        </div>
      )}
      {r && (
        <div className={`adm-recon ${balanced ? 'is-ok' : 'is-bad'}`} role="status">
          <strong>Gateway reconciliation: {label(r.status)}</strong>
          {asArr(r.discrepancyDetails).length > 0 ? <ul>{r.discrepancyDetails.map((d, i) => <li key={i}>{d}</li>)}</ul> : <span>Captured payments match the ledger.</span>}
        </div>
      )}

      <Panel title="All orders" actions={<button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => { tx.reload(); rec.reload(); }}><RefreshCw size={14} aria-hidden="true" />Refresh</button>}>
        <AsyncBlock state={{ ...tx, data: tx.data && rows(tx.data) }} emptyTitle="No orders yet" rows={5}>
          {(items) => (
            <>
              <div className="sp-table-wrap">
                <table className="sp-table">
                  <thead><tr><th scope="col">Order</th><th scope="col">Student</th><th scope="col">Course</th><th scope="col">Amount</th><th scope="col">Status</th><th scope="col"><span className="sr-only">Documents and actions</span></th></tr></thead>
                  <tbody>{items.map((t) => {
                    const ok = String(t.status).toLowerCase() === 'success';
                    const refunded = String(t.refundStatus).toLowerCase() === 'refunded';
                    return (
                      <tr key={t.id || t.orderId}>
                        <td><strong className="sp-num">{t.invoiceNumber || t.orderId}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>{t.orderId}{t.paymentMethod ? ` · ${t.paymentMethod}` : ''}</span></td>
                        <td>{t.studentName || 'Student'}<span className="sp-muted sp-small" style={{ display: 'block' }}>{t.studentEmail}</span></td>
                        <td>{t.courseTitle}</td>
                        <td className="sp-num"><strong>{money(t.amount)}</strong></td>
                        <td>{refunded ? <Status value="REFUNDED">Refunded</Status> : ok ? <Status value="SUCCESS">Paid</Status> : <Status value={t.status} />}</td>
                        <td>
                          <div className="adm-actions">
                            <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 32, height: 32 }} aria-label={`Download receipt for ${t.orderId}`} title="Download receipt" onClick={() => doc(() => openPaymentReceipt(t), 'Receipt unavailable.')}><Download size={15} /></button>
                            <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 32, height: 32 }} aria-label={`Print receipt for ${t.orderId}`} title="Print receipt" onClick={() => doc(() => openPaymentReceipt(t, true), 'Receipt unavailable.')}><Printer size={15} /></button>
                            <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 32, height: 32 }} aria-label={`Commission invoice for ${t.orderId}`} title="Commission invoice" onClick={() => doc(() => downloadFinancialDocument(`/payments/invoices/${encodeURIComponent(t.orderId)}/commission`, 'commission-invoice.html'), 'The commission invoice is available after settlement.')}><ReceiptText size={15} /></button>
                            <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 32, height: 32 }} aria-label={`Dispute evidence for ${t.orderId}`} title="Dispute evidence" onClick={() => setEvidence(t)}><FileSearch size={15} /></button>
                            {ok && !refunded && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setRefund(t)}><Undo2 size={14} aria-hidden="true" />Refund</button>}
                          </div>
                        </td>
                      </tr>
                    );
                  })}</tbody>
                </table>
              </div>
              <Pager page={pg} pages={tx.data?.totalPages} onPage={setPg} label="Order" />
            </>
          )}
        </AsyncBlock>
      </Panel>

      <div className="sp-grid sp-grid-2">
        <Panel title="Refunds paid out">
          <AsyncBlock state={{ ...refunds, data: refunds.data && rows(refunds.data) }} emptyTitle="No refunds yet" rows={3}>
            {(items) => (
              <>
                <ul className="sp-list">{items.map((x) => (
                  <li key={x.refundId || x.orderId} className="sp-list-item"><div className="sp-grow"><strong>{x.courseTitle || x.orderId}</strong><span className="sp-muted sp-small">{x.orderId}{x.reason ? ` · ${x.reason}` : ''}</span></div><span className="sp-num"><strong>{money(x.amount)}</strong></span><Status value={x.status} /></li>
                ))}</ul>
                <Pager page={rpg} pages={refunds.data?.totalPages} onPage={setRpg} label="Refund" />
              </>
            )}
          </AsyncBlock>
        </Panel>
        <Panel title="Financial decision log" description="Refunds, holds and rate changes, newest first.">
          <AsyncBlock state={{ ...audit, data: audit.data && rows(audit.data) }} emptyTitle="No decisions recorded" rows={3}>
            {(items) => (
              <ol className="adm-log">{items.slice(0, 30).map((a) => (
                <li key={a.eventId}><strong>{label(a.type)}</strong><span className="sp-small">{a.orderId || a.earningId || a.reference || a.currency || ''}{a.reason || a.status || a.rate ? ` · ${a.reason || a.status || a.rate}` : ''}</span><span className="sp-muted sp-small">{a.recordedAt ? fmtDateTime(a.recordedAt) : ''}{(a.actorId || a.requesterId) ? ` · by #${a.actorId || a.requesterId}` : ''}</span></li>
              ))}</ol>
            )}
          </AsyncBlock>
        </Panel>
      </div>

      {refund && <ReasonDialog title="Start a discretionary refund" confirmLabel="Send for review" danger minLength={10}
        intro="Use this for refunds outside the normal 30-day policy. It goes to the refund queue, where it still needs an explicit approval."
        onSubmit={(why) => admAPI.exceptionalRefund(refund.orderId, why).then(() => toast('Refund request created. Decide it in Refund requests.'))} onClose={() => setRefund(null)}>
        <dl className="adm-facts"><div><dt>Order</dt><dd>{refund.orderId}</dd></div><div><dt>Student</dt><dd>{refund.studentName}</dd></div><div><dt>Course</dt><dd>{refund.courseTitle}</dd></div><div><dt>Amount</dt><dd><strong>{money(refund.amount)}</strong></dd></div></dl>
      </ReasonDialog>}
      {evidence && <EvidenceDialog order={evidence} onClose={() => setEvidence(null)} />}
    </div>
  );
}
const asArr = (v) => (Array.isArray(v) ? v : []);
const plural = (n, word) => `${n ?? 0} ${word}${Number(n) === 1 ? '' : 's'}`;

function EvidenceDialog({ order, onClose }) {
  const d = useAsync(() => admAPI.disputeEvidence(order.orderId), [order.orderId]);
  return (
    <Modal title={`Dispute evidence · ${order.orderId}`} onClose={onClose} labelledBy="ev-dlg" wide>
      {d.loading ? <Loading rows={4} /> : d.error ? <p className="sp-error">{errorText(d.error, 'No evidence is available for this order.')}</p> : <Details data={d.data} />}
    </Modal>
  );
}

function Refunds() {
  const toast = useToast();
  const [f, setF] = useState({ status: 'pending', search: '', page: 0 }); const [q, setQ] = useState('');
  const queue = useAsync(() => admAPI.refundQueue({ status: f.status, search: f.search, page: f.page }), [f.status, f.search, f.page]);
  const [open, setOpen] = useState(null);
  const items = rows(queue.data);
  const wait = (() => { const at = queue.data?.oldestPendingAt; if (!at) return '—'; const h = Math.max(0, Math.floor((Date.now() - new Date(at).getTime()) / 3600000)); return h >= 24 ? `${Math.floor(h / 24)}d ${h % 24}h` : h ? `${h}h` : 'Under 1h'; })();
  const pending = f.status === 'pending';
  return (
    <div className="sp-stack">
      <div className="sp-grid sp-grid-2">
        <Stat label="Waiting for a decision" value={queue.data?.pendingCount ?? '—'} tone="yellow" />
        <Stat label="Longest wait" value={wait} hint="Oldest requests are listed first" />
      </div>
      <Panel title="Refund requests">
        <form className="adm-filters" onSubmit={(e) => { e.preventDefault(); setF({ ...f, page: 0, search: q.trim() }); }}>
          <div className="adm-seg" role="radiogroup" aria-label="Status">
            {[['pending', 'To decide'], ['approved', 'Approved'], ['rejected', 'Rejected'], ['history', 'All history']].map(([v, l]) => <button key={v} type="button" role="radio" aria-checked={f.status === v} className={f.status === v ? 'is-on' : ''} onClick={() => setF({ ...f, status: v, page: 0 })}>{l}</button>)}
          </div>
          <div className="sp-field adm-grow"><label htmlFor="rf-q">Order ID or student email</label><div className="adm-inline"><input id="rf-q" type="search" maxLength={255} className="sp-input" value={q} onChange={(e) => setQ(e.target.value)} /><button type="submit" className="sp-btn sp-btn-ghost sp-icon-btn" aria-label="Search"><Search size={16} /></button></div></div>
        </form>
        <AsyncBlock state={{ ...queue, data: queue.data && items }} emptyTitle={pending ? 'No refunds waiting' : 'No matching requests'} rows={4}>
          {() => (
            <>
              <ul className="sp-list">{items.map((x) => (
                <li key={x.eventId} className="sp-list-item adm-refund" style={{ alignItems: 'flex-start' }}>
                  <div className="sp-grow">
                    <strong>{x.studentName || `Student #${x.requesterId}`}</strong>
                    <span className="sp-muted sp-small">{x.courseTitle || 'Course refund'} · {x.orderId}</span>
                    <p className="adm-quote adm-quote-sm">{x.reason || 'No comment provided.'}</p>
                    {!pending && x.decisionRecord?.reason && <p className="sp-small"><b>Decision:</b> {x.decisionRecord.reason}</p>}
                  </div>
                  <div className="adm-refund-side">
                    <strong className="sp-num">{money(x.amount)}</strong>
                    {!pending && x.status === 'approved' && x.decisionRecord?.approvedAmount != null && <span className="sp-small">Refunded {money(x.decisionRecord.approvedAmount)}{Number(x.decisionRecord.approvedAmount) < Number(x.amount) ? ' (partial)' : ''}</span>}
                    <Status value={x.status}>{x.status === 'pending' ? 'To decide' : undefined}</Status>
                    {x.status === 'pending' && <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setOpen(x)}>Decide</button>}
                  </div>
                </li>
              ))}</ul>
              <Pager page={f.page} pages={queue.data?.totalPages} onPage={(p) => setF({ ...f, page: p })} label="Refund request" />
            </>
          )}
        </AsyncBlock>
      </Panel>
      {open && <DecideRefund req={open} onClose={(ok) => { setOpen(null); if (ok) { queue.reload(); toast('Decision saved.'); } }} />}
    </div>
  );
}

function DecideRefund({ req, onClose }) {
  const [amount, setAmount] = useState(String(req.amount)); const [reason, setReason] = useState('');
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const decide = async (decision) => {
    if (reason.trim().length < 5) return setError('Write a reason. The student sees it.');
    if (decision === 'approved' && (!/^\d+(\.\d{1,2})?$/.test(amount) || Number(amount) <= 0 || Number(amount) > Number(req.amount))) return setError(`Enter an amount between ₹0.01 and ${money(req.amount)}, with at most two decimals.`);
    setBusy(true); setError('');
    try { await admAPI.decideRefund(req.eventId, decision, reason.trim(), decision === 'approved' ? amount : null); onClose(true); }
    catch (e) { setError(errorText(e, 'The decision could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={`Refund for ${req.studentName || 'student'}`} onClose={() => onClose(false)} labelledBy="dr-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => decide('rejected')} disabled={busy}>Reject request</button><button type="button" className="sp-btn sp-btn-green" onClick={() => decide('approved')} disabled={busy}>{busy ? 'Saving…' : `Approve ${amount && Number(amount) > 0 ? money(amount) : ''}`}</button></>}>
      <dl className="adm-facts"><div><dt>Course</dt><dd>{req.courseTitle}</dd></div><div><dt>Order</dt><dd>{req.orderId}</dd></div><div><dt>Requested</dt><dd><strong>{money(req.amount)}</strong></dd></div></dl>
      <blockquote className="adm-quote">{req.reason || 'No comment provided.'}</blockquote>
      <div className="sp-field"><label htmlFor="dr-amt">Amount to refund (₹)</label><input id="dr-amt" className="sp-input sp-num" type="number" min="0.01" max={req.amount} step="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} /><span className="sp-hint">Lower it for a partial refund. Approving removes the student’s course access.</span></div>
      <div className="sp-field"><label htmlFor="dr-why">Reason (shown to the student)</label><textarea id="dr-why" className="sp-textarea" style={{ minHeight: 70 }} maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

const PAYOUT_TONE = { paid: 'PAID', halted: 'HALTED', unpaid: 'UNPAID', processing: 'PROCESSING', failed: 'FAILED', delayed: 'DELAYED', disputed: 'DISPUTED' };
function Payouts() {
  const toast = useToast();
  const [pg, setPg] = useState(0);
  const list = useAsync(() => admAPI.earnings(pg), [pg]);
  const [busy, setBusy] = useState(null); const [hold, setHold] = useState(null);
  const sales = asArr(list.data?.summary?.sales);
  const settle = async (p) => { setBusy(p.id); try { await admAPI.settlePayout(p.id); toast(`Payout #${p.id} settled.`); list.reload(); } catch (e) { toast(errorText(e, 'The payout could not be settled.'), 'error'); } finally { setBusy(null); } };
  return (
    <Panel title="Instructor earnings" description="Each sale’s split between the platform and the instructor, and where its payout stands."
      actions={<button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={list.reload}><RefreshCw size={14} aria-hidden="true" />Refresh</button>}>
      <AsyncBlock state={{ ...list, data: list.data && sales }} emptyTitle="No instructor earnings yet" empty="Earnings appear here as students buy courses." rows={5}>
        {() => (
          <>
            <div className="sp-table-wrap">
              <table className="sp-table">
                <thead><tr><th scope="col">Sale</th><th scope="col">Gross</th><th scope="col">Platform fee</th><th scope="col">Instructor share</th><th scope="col">Payout</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead>
                <tbody>{sales.map((p) => (
                  <tr key={p.id}>
                    <td><strong>{p.courseTitle}</strong><span className="sp-muted sp-small" style={{ display: 'block' }}>#{p.id} · {p.orderId}</span></td>
                    <td className="sp-num">{money(p.grossAmount)}</td><td className="sp-num">−{money(p.platformFee)}</td><td className="sp-num"><strong>{money(p.netEarning)}</strong></td>
                    <td><Status value={PAYOUT_TONE[p.payoutStatus] || p.payoutStatus}>{payoutStatusLabel(p.payoutStatus)}</Status></td>
                    <td>
                      <div className="adm-actions">
                        {p.payoutStatus === 'halted' && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setHold({ p, release: true })}>Release hold</button>}
                        {['unpaid', 'processing', 'failed', 'delayed'].includes(p.payoutStatus) && <>
                          <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setHold({ p, release: false })}>Hold</button>
                          <button type="button" className="sp-btn sp-btn-green sp-btn-sm" disabled={busy === p.id} onClick={() => settle(p)}>{busy === p.id ? 'Settling…' : 'Settle'}</button>
                        </>}
                      </div>
                    </td>
                  </tr>
                ))}</tbody>
              </table>
            </div>
            <Pager page={pg} pages={list.data?.totalPages} onPage={setPg} label="Payout" />
          </>
        )}
      </AsyncBlock>
      {hold && <ReasonDialog title={hold.release ? `Release the hold on payout #${hold.p.id}?` : `Hold payout #${hold.p.id}?`} confirmLabel={hold.release ? 'Release hold' : 'Hold payout'} danger={!hold.release}
        intro={hold.release ? 'The payout goes back to pending and can be settled again.' : 'Use this while a dispute or policy review is open. The instructor sees the payout as on hold.'}
        onSubmit={(why) => (hold.release ? admAPI.releasePayout(hold.p.id, why) : admAPI.haltPayout(hold.p.id, why)).then(() => toast(hold.release ? 'Hold released.' : 'Payout on hold.'))}
        onClose={(ok) => { setHold(null); if (ok) list.reload(); }} />}
    </Panel>
  );
}
