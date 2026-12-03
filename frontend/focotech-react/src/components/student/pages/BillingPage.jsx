import React, { useEffect, useMemo, useState } from 'react';
import { Download, Printer, RotateCcw } from 'lucide-react';
import { usePortal } from '../StudentPortal';
import { portalAPI, errorText } from '../studentApi';
import WalletPanel from './WalletPanel';
import SubscriptionsPanel from './SubscriptionsPanel';
import {
  AsyncBlock, Empty, ErrorNote, Modal, PageHead, Panel, Tabs, asList, fmtDate, fmtMoney, go, useAsync, useToast, Loading,
} from '../ui';

// Purchases, invoices, subscriptions, wallet and refunds (page 10).
// Subscriptions and wallet reuse the existing components unchanged.
const TABS = [
  { id: 'purchases', label: 'Purchases & invoices' },
  { id: 'subscriptions', label: 'Subscriptions' },
  { id: 'wallet', label: 'Wallet' },
  { id: 'refunds', label: 'Refunds' },
];
const paidTotal = (tx) => Number(tx.amount || 0) + Number(tx.walletAmountUsed || 0);
const isSettled = (tx) => tx.status && !['created', 'pending', 'initiated'].includes(String(tx.status).toLowerCase());

export default function BillingPage({ tab }) {
  const { user, courses, billingRevision, bumpBilling } = usePortal();
  const current = TABS.some((t) => t.id === tab) ? tab : 'purchases';
  const tx = useAsync(() => portalAPI.transactions(), [billingRevision]);
  const reviews = useAsync(() => portalAPI.refundReviews(), [billingRevision]);
  const catalog = useAsync(() => portalAPI.catalog(), [], { enabled: tab === 'subscriptions' });
  // Courses that can be subscribed to: the published catalog, plus enrolled courses as a fallback.
  const subscribable = useMemo(() => {
    const byId = new Map(asList(catalog.data).map((c) => [String(c.id), c]));
    asList(courses.data).forEach((c) => { if (!byId.has(String(c.courseId))) byId.set(String(c.courseId), { id: c.courseId, title: c.title }); });
    return [...byId.values()];
  }, [catalog.data, courses.data]);
  const list = asList(tx.data);
  const settled = list.filter(isSettled);
  const kept = settled.filter((t) => t.status === 'success' && t.refundStatus !== 'refunded');
  const spent = kept.reduce((s, t) => s + paidTotal(t), 0);
  const pendingRefunds = list.filter((t) => ['pending', 'processing'].includes(t.refundStatus)).length + asList(reviews.data).filter((r) => r.status === 'pending').length;

  // Keep decisions made in another session visible without reloading the page.
  useEffect(() => {
    if (current !== 'refunds') return;
    let active = true;
    let refreshing = false;
    const refresh = async () => {
      if (!active || refreshing || document.visibilityState === 'hidden') return;
      refreshing = true;
      try {
        await Promise.all([tx.reload(), reviews.reload(), courses.reload()]);
      } finally {
        refreshing = false;
      }
    };
    const timer = pendingRefunds > 0 ? window.setInterval(refresh, 15000) : null;
    window.addEventListener('focus', refresh);
    document.addEventListener('visibilitychange', refresh);
    return () => {
      active = false;
      if (timer !== null) window.clearInterval(timer);
      window.removeEventListener('focus', refresh);
      document.removeEventListener('visibilitychange', refresh);
    };
  }, [current, pendingRefunds, tx.reload, reviews.reload, courses.reload]);


  return (
    <div className="sp-billing sp-stack">
      <PageHead eyebrow="Billing" title="Payments, invoices and refunds" description="Card details are handled by the payment gateway and are never stored on this platform." />
      <div className="sp-billing-hero" aria-label="Billing summary">
        <div><span>Total paid (excluding refunds)</span><strong className="sp-num">{tx.loading ? '…' : fmtMoney(spent)}</strong></div>
        <div><span>Active purchases</span><strong className="sp-num">{tx.loading ? '…' : kept.length}</strong></div>
        <div><span>Refunds in progress</span><strong className="sp-num">{tx.loading ? '…' : pendingRefunds}</strong></div>
      </div>
      <Tabs label="Billing sections" value={current} onChange={(id) => go(`billing/${id}`)} tabs={TABS} />
      {current === 'purchases' && <Purchases state={tx} />}
      {current === 'subscriptions' && <SubscriptionsPanel user={user} courses={subscribable} onChanged={bumpBilling} />}
      {current === 'wallet' && <WalletPanel revision={billingRevision} onChanged={bumpBilling} />}
      {current === 'refunds' && <Refunds tx={tx} reviews={reviews} onChanged={() => { bumpBilling(); courses.reload(); }} />}
    </div>
  );
}

function Purchases({ state }) {
  const toast = useToast();
  const receipt = async (t, print) => {
    const win = print ? window.open('about:blank', '_blank') : null;
    if (print && !win) { toast('Allow pop-ups to print your receipt.', 'error'); return; }
    try {
      const res = await portalAPI.receiptBlob(t.orderId);
      const url = URL.createObjectURL(new Blob([res.data], { type: 'text/html' }));
      if (print) { win.onload = () => win.print(); win.location.href = url; }
      else { const a = document.createElement('a'); a.href = url; a.download = `Receipt-${t.invoiceNumber || t.orderId}.html`; document.body.appendChild(a); a.click(); a.remove(); }
      setTimeout(() => URL.revokeObjectURL(url), 60000);
    } catch (e) { win?.close(); toast(errorText(e, 'Could not load your receipt. Try again.'), 'error'); }
  };
  return (
    <Panel title="Purchase history" description="Download or print the invoice for any completed purchase.">
      <AsyncBlock state={state} empty={(d) => asList(d).filter(isSettled).length === 0} emptyTitle="No purchases yet" rows={4}>
        {(rows) => {
          const list = rows.filter(isSettled).sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0));
          const status = (t) => (t.refundStatus === 'refunded' ? <span className="sp-pill">Refunded</span> : t.status === 'success' ? <span className="sp-pill sp-pill-green">Paid</span> : <span className="sp-pill sp-pill-red">{t.status}</span>);
          const actions = (t) => t.status === 'success' && t.orderId && (
            <div className="sp-row" style={{ gap: 6 }}>
              <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => receipt(t, false)}><Download size={14} aria-hidden="true" />Invoice</button>
              <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => receipt(t, true)} aria-label={`Print invoice ${t.invoiceNumber || t.orderId}`}><Printer size={14} /></button>
            </div>
          );
          return (
            <>
              <div className="sp-table-wrap sp-table-desktop">
                <table className="sp-table">
                  <thead><tr><th scope="col">Course</th><th scope="col">Invoice</th><th scope="col">Date</th><th scope="col">Method</th><th scope="col">Amount</th><th scope="col">Status</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead>
                  <tbody>
                    {list.map((t) => (
                      <tr key={t.id || t.orderId}>
                        <td><strong>{t.courseTitle || 'Course'}</strong></td>
                        <td className="sp-small">{t.invoiceNumber || t.orderId}</td>
                        <td>{fmtDate(t.createdAt)}</td>
                        <td>{(t.paymentMethod || '—').toString().toUpperCase()}</td>
                        <td className="sp-num">{fmtMoney(paidTotal(t), t.currency || 'INR')}{Number(t.discountAmount) > 0 && <span className="sp-muted sp-small" style={{ display: 'block' }}>−{fmtMoney(t.discountAmount, t.currency || 'INR')} discount</span>}</td>
                        <td>{status(t)}</td>
                        <td>{actions(t)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="sp-cards-mobile">
                {list.map((t) => (
                  <div key={t.id || t.orderId} className="sp-thread">
                    <div className="sp-between"><strong>{t.courseTitle || 'Course'}</strong>{status(t)}</div>
                    <span className="sp-muted sp-small">{t.invoiceNumber || t.orderId} · {fmtDate(t.createdAt)}</span>
                    <div className="sp-between"><span className="sp-num">{fmtMoney(paidTotal(t), t.currency || 'INR')}</span>{actions(t)}</div>
                  </div>
                ))}
              </div>
            </>
          );
        }}
      </AsyncBlock>
    </Panel>
  );
}

const REASONS = ['Purchased by mistake', 'Course content did not match expectations', 'Encountered technical issues with video playback', 'Found an alternative course', 'Other'];

// Same grouping rules as the previous dashboard's Refunds tab.
export function Refunds({ tx, reviews, onChanged }) {
  const toast = useToast();
  const [target, setTarget] = useState(null);
  const transactions = asList(tx.data);
  const rev = asList(reviews.data);
  const groups = useMemo(() => [
    { title: 'Available to request', description: 'Paid purchases without a refund. Free purchases have no refundable balance. Eligibility is checked when you submit.', action: true,
      rows: transactions.filter((t) => t.status === 'success' && paidTotal(t) > 0 && (!t.refundStatus || t.refundStatus === 'none') && !rev.some((r) => r.orderId === t.orderId)) },
    { title: 'In progress', description: 'Requests being processed or waiting for an administrator.',
      rows: [...transactions.filter((t) => ['pending', 'processing'].includes(t.refundStatus) && !rev.some((r) => r.orderId === t.orderId)),
        ...rev.filter((r) => r.status === 'pending').map((r) => ({ ...transactions.find((t) => t.orderId === r.orderId), orderId: r.orderId, refundStatus: 'pending_review', review: r }))] },
    { title: 'History', description: 'Completed refunds and other outcomes.',
      rows: [...transactions.filter((t) => t.refundStatus && !['none', 'pending', 'processing'].includes(t.refundStatus) && !rev.some((r) => r.orderId === t.orderId && r.status !== 'pending')),
        ...rev.filter((r) => r.status !== 'pending').map((r) => ({ ...transactions.find((t) => t.orderId === r.orderId), orderId: r.orderId, refundStatus: r.status, review: r }))] },
  ], [transactions, rev]);

  const label = (s) => ({ pending_review: 'Waiting for admin review', pending: 'Pending', processing: 'Processing', approved: 'Approved', refunded: 'Refunded', rejected: 'Rejected' }[s] || s);
  const tone = (s) => (s === 'rejected' ? 'sp-pill-red' : ['approved', 'refunded'].includes(s) ? 'sp-pill-green' : 'sp-pill-yellow');

  return (
    <div className="sp-stack">
      <p className="sp-small sp-muted">Purchases within 30 days are refunded to the original payment method straight away. Older purchases go to an administrator for review. </p>
      {tx.error && <ErrorNote error={tx.error} onRetry={tx.reload} fallback="Your purchases could not be loaded." />}
      {reviews.error && <ErrorNote error={reviews.error} onRetry={reviews.reload} fallback="Administrator review statuses could not be loaded." />}
      {tx.loading && !tx.data ? <Panel><Loading rows={4} /></Panel> : groups.map((g) => (
        <Panel key={g.title} title={g.title} description={g.description}>
          {g.rows.length === 0 ? <Empty title="Nothing here" /> : (
            <ul className="sp-list">
              {g.rows.map((t) => {
                const refunded = ['approved', 'refunded'].includes(t.refundStatus) && t.refundAmount != null ? Number(t.refundAmount) : null;
                return (
                  <li key={`${g.title}-${t.orderId}`} className="sp-list-item" style={{ background: '#fff', marginBottom: 6, border: '1px solid var(--sp-line)' }}>
                    <div className="sp-grow">
                      <strong>{t.courseTitle || 'Course'}</strong>
                      <span className="sp-muted sp-small">{t.invoiceNumber || t.orderId} · paid {fmtMoney(paidTotal(t))}{refunded != null ? ` · refunded ${fmtMoney(refunded)}` : ''}</span>
                      {(t.review?.reason || t.refundReason) && <span className="sp-small" style={{ display: 'block', whiteSpace: 'pre-wrap' }}>{t.review?.reason || t.refundReason}</span>}
                      {t.review?.decisionRecord?.reason && (
                        <p className="sp-small" style={{ whiteSpace: 'pre-wrap' }}>
                          <strong>{t.refundStatus === 'rejected' ? 'Rejection reason:' : 'Admin decision reason:'}</strong> {t.review.decisionRecord.reason}
                        </p>
                      )}
                    </div>
                    {g.action
                      ? <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setTarget(t)}><RotateCcw size={14} aria-hidden="true" />Request refund</button>
                      : <span className={`sp-pill ${tone(t.refundStatus)}`}>{label(t.refundStatus)}</span>}
                  </li>
                );
              })}
            </ul>
          )}
        </Panel>
      ))}
      {target && (
        <RefundDialog tx={target} onClose={(result) => {
          setTarget(null);
          if (!result) return;
          toast(result.status === 'pending_review'
            ? 'This purchase is older than 30 days, so your request was sent to an administrator.'
            : `Refund of ${fmtMoney(result.amount)} processed. Your access to the course has been removed.`);
          onChanged();
        }} />
      )}
    </div>
  );
}

function RefundDialog({ tx, onClose }) {
  const [reason, setReason] = useState(REASONS[0]);
  const [custom, setCustom] = useState('');
  const [comment, setComment] = useState('');
  const [error, setError] = useState(''); const [saving, setSaving] = useState(false);
  const submit = async (e) => {
    e.preventDefault();
    if (reason === 'Other' && !custom.trim()) { setError('Tell us the reason for the refund.'); return; }
    const base = reason === 'Other' ? custom.trim() : reason;
    const finalReason = comment.trim() ? `${base}\nStudent comment: ${comment.trim()}` : base;
    if (finalReason.length > 1000) { setError('Keep the reason and comment under 1,000 characters.'); return; }
    setSaving(true); setError('');
    try { onClose(await portalAPI.requestRefund(tx.paymentId || tx.orderId, finalReason)); }
    catch (err) { setError(errorText(err, 'The refund request failed. Contact support if it keeps happening.')); } finally { setSaving(false); }
  };
  return (
    <Modal title="Request a refund" onClose={() => onClose(null)} labelledBy="refund-title">
      <p className="sp-small"><strong>{tx.courseTitle}</strong> · {fmtMoney(paidTotal(tx))}. If the refund is approved, your enrolment in this course ends.</p>
      <form onSubmit={submit} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-field"><label htmlFor="refund-reason">Reason</label>
          <select id="refund-reason" className="sp-select" value={reason} onChange={(e) => setReason(e.target.value)}>{REASONS.map((r) => <option key={r} value={r}>{r === 'Other' ? 'Other reason (specify below)' : r}</option>)}</select></div>
        {reason === 'Other' && <div className="sp-field"><label htmlFor="refund-custom">Your reason</label><input id="refund-custom" className="sp-input" maxLength={500} value={custom} onChange={(e) => setCustom(e.target.value)} /></div>}
        <div className="sp-field"><label htmlFor="refund-comment">Comment (optional)</label><textarea id="refund-comment" className="sp-textarea" style={{ minHeight: 70 }} value={comment} onChange={(e) => setComment(e.target.value)} /></div>
        {error && <p className="sp-error" role="alert">{error}</p>}
        <div className="sp-row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(null)}>Cancel</button>
          <button type="submit" className="sp-btn sp-btn-primary" disabled={saving}>{saving ? 'Sending…' : 'Confirm refund request'}</button>
        </div>
      </form>
    </Modal>
  );
}
