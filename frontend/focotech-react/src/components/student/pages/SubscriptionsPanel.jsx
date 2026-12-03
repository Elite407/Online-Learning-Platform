import React, { useMemo, useState } from 'react';
import { BadgeCheck, CalendarClock, CreditCard, Plus, Repeat, Trash2 } from 'lucide-react';
import { portalAPI, errorText, requestId } from '../studentApi';
import { methodLabel } from './WalletPanel';
import { AsyncBlock, ErrorNote, Loading, Modal, Panel, Tabs, asList, fmtDate, fmtMoney, timeZoneLabel, useAsync, useToast } from '../ui';

// Subscriptions (page 10 → Subscriptions tab). Same endpoints, payloads and
// rules as the previous StudentSubscriptions component:
//   GET/POST/DELETE /payments/subscriptions, GET …/{id}/quote, POST …/{id}/approve
//   GET/POST/DELETE /payments/methods (saved demo methods, tokens only)
// Renewals are never automatic: each one is reviewed and approved (DR-PY02).
const PLANS = [
  { months: 1, name: 'Monthly Plan', note: 'Month-to-month access' },
  { months: 3, name: 'Quarterly Plan', note: 'Enough time to finish most courses' },
  { months: 6, name: 'Semester Plan', note: 'Includes extended project support' },
  { months: 12, name: 'Annual Plan', note: 'Full year of access' },
];

export default function SubscriptionsPanel({ user, courses, onChanged }) {
  const toast = useToast();
  const subs = useAsync(() => portalAPI.subscriptions(), []);
  const methods = useAsync(() => portalAPI.savedMethods(), []);
  const [view, setView] = useState('manage');
  const [confirm, setConfirm] = useState(null); // { kind: 'cancel'|'revoke', id, label }
  const [quote, setQuote] = useState(null);
  const [busy, setBusy] = useState(false);

  const list = asList(subs.data);
  const active = list.filter((s) => s.status !== 'cancelled');
  const past = list.filter((s) => s.status === 'cancelled');
  const titleFor = (s) => s.courseTitle || courses.find((c) => String(c.id ?? c.courseId) === String(s.courseId))?.title || `Course #${s.courseId}`;

  const runConfirm = async () => {
    const c = confirm; setBusy(true);
    try {
      if (c.kind === 'cancel') { await portalAPI.cancelSubscription(c.id); toast('Subscription cancelled. Access continues until the end of the current period.'); subs.reload(); }
      else { await portalAPI.revokeMethod(c.id); toast('Saved method removed.'); methods.reload(); }
      setConfirm(null); onChanged?.();
    } catch (e) { toast(errorText(e, 'That did not work. Try again.'), 'error'); } finally { setBusy(false); }
  };
  const review = async (s) => {
    setBusy(true);
    try { const q = await portalAPI.renewalQuote(s.id); setQuote({ ...q, id: s.id, title: titleFor(s), requestId: requestId() }); }
    catch (e) { toast(errorText(e, 'The renewal quote is not available yet.'), 'error'); } finally { setBusy(false); }
  };

  return (
    <div className="sp-stack">
      <div className="sp-between" style={{ flexWrap: 'wrap' }}>
        <Tabs label="Subscription views" value={view} onChange={setView} tabs={[
          { id: 'manage', label: 'My subscriptions', count: subs.data ? active.length : null },
          { id: 'new', label: 'New subscription' },
          { id: 'methods', label: 'Saved methods', count: methods.data ? asList(methods.data).length : null },
        ]} />
      </div>

      {view === 'manage' && (
        <>
          <Panel title="Active subscriptions" description={`Renewals need your approval each time. You get a notice 24 hours before a renewal is due. Times in ${timeZoneLabel}.`}>
            <AsyncBlock state={subs} empty={() => active.length === 0} emptyTitle="No active subscriptions"
              emptyAction={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setView('new')}><Plus size={14} aria-hidden="true" />Start a subscription</button>} rows={3}>
              {() => (
                <div className="sp-grid sp-grid-2" style={{ gap: 12 }}>
                  {active.map((s) => {
                    const due = s.nextRenewalAt && new Date(s.nextRenewalAt) <= new Date();
                    const payable = s.payableAmount ?? s.monthlyPrice;
                    return (
                      <article key={s.id} className="sp-thread" style={{ gap: 10 }}>
                        <div className="sp-between" style={{ alignItems: 'flex-start' }}>
                          <div style={{ minWidth: 0 }}><h3>{titleFor(s)}</h3><span className="sp-muted sp-small">{s.planName || 'Subscription'}{s.durationMonths ? ` · ${s.durationMonths} month${s.durationMonths === 1 ? '' : 's'}` : ''}</span></div>
                          <span className={`sp-pill ${due ? 'sp-pill-yellow' : 'sp-pill-green'}`}>{due ? 'Renewal due' : 'Active'}</span>
                        </div>
                        <div className="sp-facts" style={{ gridTemplateColumns: 'repeat(2, minmax(0,1fr))', gap: 8 }}>
                          <div className="sp-fact"><span>Next payment</span><strong className="sp-num" style={{ fontSize: 16 }}>{fmtMoney(payable)}</strong></div>
                          <div className="sp-fact"><span>Renews</span><strong style={{ fontSize: 14 }}>{fmtDate(s.nextRenewalAt)}</strong></div>
                        </div>
                        {s.paymentMethodSummary && <span className="sp-small"><CreditCard size={13} aria-hidden="true" /> {s.paymentMethodSummary}</span>}
                        {s.notice?.message && <p className="sp-warning sp-small"><CalendarClock size={16} aria-hidden="true" style={{ flex: 'none' }} />{s.notice.message}</p>}
                        <div className="sp-between">
                          <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" disabled={busy || !s.notice || !due} onClick={() => review(s)} title={!due ? 'Available when the renewal is due' : undefined}><BadgeCheck size={14} aria-hidden="true" />Review renewal</button>
                          <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" disabled={busy} onClick={() => setConfirm({ kind: 'cancel', id: s.id, label: titleFor(s) })}>Cancel</button>
                        </div>
                      </article>
                    );
                  })}
                </div>
              )}
            </AsyncBlock>
          </Panel>
          {past.length > 0 && (
            <Panel title="Cancelled">
              <ul className="sp-list">
                {past.map((s) => (
                  <li key={s.id} className="sp-list-item"><div className="sp-grow"><strong>{titleFor(s)}</strong><span className="sp-muted sp-small">{s.planName || 'Subscription'}</span></div><span className="sp-pill">Cancelled</span></li>
                ))}
              </ul>
            </Panel>
          )}
        </>
      )}

      {view === 'new' && <NewSubscription user={user} courses={courses} methods={methods} onDone={() => { subs.reload(); methods.reload(); setView('manage'); onChanged?.(); }} />}

      {view === 'methods' && (
        <SavedMethods user={user} methods={methods} onRevoke={(m) => setConfirm({ kind: 'revoke', id: m.token, label: methodLabel(m) })} />
      )}

      {confirm && (
        <Modal title={confirm.kind === 'cancel' ? 'Cancel this subscription?' : 'Remove this saved method?'} onClose={() => !busy && setConfirm(null)} labelledBy="confirm-sub"
          footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => setConfirm(null)} disabled={busy}>Keep it</button><button type="button" className="sp-btn sp-btn-danger" onClick={runConfirm} disabled={busy}>{busy ? 'Working…' : confirm.kind === 'cancel' ? 'Cancel subscription' : 'Remove method'}</button></>}>
          <p className="sp-small">{confirm.kind === 'cancel' ? `“${confirm.label}” will not renew. You keep access until the end of the current period.` : `${confirm.label} will no longer be available for payments or renewals.`}</p>
        </Modal>
      )}

      {quote && (
        <Modal title="Approve renewal" onClose={() => !busy && setQuote(null)} labelledBy="quote-title"
          footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => setQuote(null)} disabled={busy}>Not now</button>
            <button type="button" className="sp-btn sp-btn-primary" disabled={busy} onClick={async () => {
              setBusy(true);
              try { await portalAPI.approveRenewal(quote.id, { approval: true, expectedAmount: quote.amount, requestId: quote.requestId }); toast('Renewal approved and paid. The next cycle is active.'); setQuote(null); subs.reload(); onChanged?.(); }
              catch (e) { toast(errorText(e, 'The renewal could not be approved.'), 'error'); } finally { setBusy(false); }
            }}>{busy ? 'Paying…' : `Approve & pay ${fmtMoney(quote.amount, quote.currency || 'INR')}`}</button></>}>
          <div className="sp-thread" style={{ background: 'var(--sp-green-soft)', borderColor: '#c6e6d2' }}>
            <strong>{quote.title}</strong>
            <div className="sp-between"><span>Amount</span><strong className="sp-num">{fmtMoney(quote.amount, quote.currency || 'INR')}</strong></div>
          </div>
          <p className="sp-small sp-muted">{quote.refundPolicy || 'Refunds follow the published refund policy and go back to the original payment method.'}</p>
        </Modal>
      )}
    </div>
  );
}

function NewSubscription({ user, courses, methods, onDone }) {
  const toast = useToast();
  const prices = useAsync(() => portalAPI.catalogPrices(), []);
  const [courseId, setCourseId] = useState('');
  const [months, setMonths] = useState(1);
  const [token, setToken] = useState('');
  const [consent, setConsent] = useState(false);
  const [adding, setAdding] = useState(false);
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);

  const priceMap = useMemo(() => Object.fromEntries(asList(prices.data).filter((r) => r.courseId).map((r) => [String(r.courseId), Number(r.amount)])), [prices.data]);
  const course = courses.find((c) => String(c.id ?? c.courseId) === String(courseId));
  const monthly = courseId ? (priceMap[courseId] ?? (course?.price != null ? Number(course.price) : null)) : null;
  const plan = PLANS.find((p) => p.months === months);
  const total = monthly != null ? monthly * months : null;
  const methodList = asList(methods.data);

  const submit = async (e) => {
    e.preventDefault(); setError('');
    if (!courseId) return setError('Choose a course.');
    if (monthly == null) return setError('The price for this course is not available yet. Try again shortly.');
    if (!token) return setError('Choose a saved payment method, or add one.');
    if (!consent) return setError('Tick the consent box to continue.');
    setBusy(true);
    try {
      const res = await portalAPI.createSubscription({ courseId: Number(courseId), token, consent, durationMonths: months, planName: plan.name, monthlyPrice: monthly, totalAmount: total });
      toast(`Subscribed to “${course?.title || res?.courseTitle || 'course'}”. Next renewal ${fmtDate(res?.nextRenewalAt)}.`);
      onDone();
    } catch (err) { setError(errorText(err, 'The subscription could not be created.')); } finally { setBusy(false); }
  };

  return (
    <div className="sp-grid sp-grid-main">
      <Panel title="Start a subscription" description="Choose a course, a plan length and a saved payment method.">
        <form onSubmit={submit} style={{ display: 'grid', gap: 14 }}>
          <div className="sp-field">
            <label htmlFor="sub-course">Course</label>
            <select id="sub-course" className="sp-select" value={courseId} onChange={(e) => setCourseId(e.target.value)}>
              <option value="">Choose a course</option>
              {courses.map((c) => <option key={c.id ?? c.courseId} value={c.id ?? c.courseId}>{c.title}</option>)}
            </select>
          </div>
          <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 8 }}>
            <legend className="sp-label" style={{ marginBottom: 6 }}>Plan length</legend>
            <div className="sp-grid sp-grid-2" style={{ gap: 8 }}>
              {PLANS.map((p) => (
                <label key={p.months} className="sp-option" style={{ alignItems: 'center' }}>
                  <input type="radio" name="sub-plan" checked={months === p.months} onChange={() => setMonths(p.months)} />
                  <span style={{ display: 'grid' }}><strong>{p.name}</strong><span className="sp-muted sp-small">{p.note}</span></span>
                </label>
              ))}
            </div>
          </fieldset>
          <div className="sp-field">
            <label htmlFor="sub-method">Payment method</label>
            {methods.loading && !methods.data ? <Loading rows={1} /> : (
              <div className="sp-row">
                <select id="sub-method" className="sp-select" style={{ flex: 1, minWidth: 200 }} value={token} onChange={(e) => setToken(e.target.value)}>
                  <option value="">{methodList.length ? 'Choose a saved method' : 'No saved methods yet'}</option>
                  {methodList.map((m) => <option key={m.token} value={m.token}>{methodLabel(m)}</option>)}
                </select>
                <button type="button" className="sp-btn sp-btn-ghost" onClick={() => setAdding(true)}><Plus size={15} aria-hidden="true" />Add method</button>
              </div>
            )}
            <span className="sp-hint">Only a gateway token is stored for renewals, never card numbers.</span>
          </div>
          <label className="sp-check sp-small" style={{ alignItems: 'flex-start' }}>
            <input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} style={{ marginTop: 2 }} />
            <span>I agree to the subscription terms. Each renewal is charged only after I review and approve it, and I can cancel any time.</span>
          </label>
          {error && <p className="sp-error" role="alert">{error}</p>}
          <div><button type="submit" className="sp-btn sp-btn-primary" disabled={busy}><Repeat size={15} aria-hidden="true" />{busy ? 'Subscribing…' : 'Subscribe'}</button></div>
        </form>
      </Panel>
      <Panel title="Summary" className="sp-green-panel">
        {!courseId ? <p className="sp-muted sp-small">Pick a course to see the price.</p> : (
          <div style={{ display: 'grid', gap: 8 }}>
            <strong>{course?.title}</strong>
            <div className="sp-between sp-small"><span>Monthly price</span><span className="sp-num">{monthly != null ? fmtMoney(monthly) : 'Loading…'}</span></div>
            <div className="sp-between sp-small"><span>Plan</span><span>{plan.name} · {months} month{months === 1 ? '' : 's'}</span></div>
            <hr className="sp-divider" style={{ margin: '4px 0' }} />
            <div className="sp-between"><strong>Total for this plan</strong><strong className="sp-num">{total != null ? fmtMoney(total) : '—'}</strong></div>
            <p className="sp-hint">Shown before you pay, with no hidden charges. Taxes appear on the invoice.</p>
          </div>
        )}
      </Panel>
      {adding && <AddMethodDialog user={user} onClose={(saved) => { setAdding(false); if (saved) { methods.reload(); setToken(saved.token); toast(`${methodLabel(saved)} saved.`); } }} />}
    </div>
  );
}

function SavedMethods({ user, methods, onRevoke }) {
  const toast = useToast();
  const [adding, setAdding] = useState(false);
  return (
    <Panel title="Saved payment methods" description="Demo methods used for subscriptions and quick top-ups. Only gateway tokens are kept."
      actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setAdding(true)}><Plus size={14} aria-hidden="true" />Add method</button>}>
      <AsyncBlock state={methods} emptyTitle="No saved methods" empty="Add one to start a subscription." rows={2}>
        {(list) => (
          <ul className="sp-list">
            {list.map((m) => (
              <li key={m.token} className="sp-list-item">
                <span className="sp-chip-icon" aria-hidden="true"><CreditCard size={16} /></span>
                <div className="sp-grow"><strong>{methodLabel(m)}</strong><span className="sp-muted sp-small">{(m.method || '').toUpperCase()}{m.cardholderName ? ` · ${m.cardholderName}` : ''}</span></div>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Remove ${methodLabel(m)}`} onClick={() => onRevoke(m)}><Trash2 size={15} /></button>
              </li>
            ))}
          </ul>
        )}
      </AsyncBlock>
      {methods.error && <ErrorNote error={methods.error} onRetry={methods.reload} />}
      {adding && <AddMethodDialog user={user} onClose={(saved) => { setAdding(false); if (saved) { methods.reload(); toast(`${methodLabel(saved)} saved.`); } }} />}
    </Panel>
  );
}

// Saves a simulated method (POST /payments/methods). Only display details are
// sent — never a full card number or CVV.
function AddMethodDialog({ user, onClose }) {
  const [type, setType] = useState('card');
  const [f, setF] = useState({ cardBrand: 'Visa', last4: '4242', expiryMonth: '12', expiryYear: '28', cardholderName: user?.name || '', upiId: `${(user?.email || 'student').split('@')[0]}@okhdfcbank`, bankName: 'HDFC Bank NetBanking', walletProvider: 'OLP Learner Wallet' });
  const [consent, setConsent] = useState(false);
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF((x) => ({ ...x, [k]: e.target.value }));
  const save = async (e) => {
    e.preventDefault();
    if (!consent) { setError('Tick the consent box to save this method.'); return; }
    if (type === 'card' && !/^\d{4}$/.test(f.last4)) { setError('Enter only the last 4 digits.'); return; }
    setBusy(true); setError('');
    try { onClose(await portalAPI.saveMethod(type, true, f)); }
    catch (err) { setError(errorText(err, 'The method could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title="Add a demo payment method" onClose={() => !busy && onClose(null)} labelledBy="add-method-title">
      <form onSubmit={save} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-field"><label htmlFor="m-type">Type</label>
          <select id="m-type" className="sp-select" value={type} onChange={(e) => setType(e.target.value)}>
            <option value="card">Card</option><option value="upi">UPI</option><option value="netbanking">Net banking</option><option value="wallet">Digital wallet</option>
          </select></div>
        {type === 'card' && (
          <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
            <div className="sp-field"><label htmlFor="m-brand">Brand</label><select id="m-brand" className="sp-select" value={f.cardBrand} onChange={set('cardBrand')}>{['Visa', 'Mastercard', 'RuPay', 'Amex'].map((b) => <option key={b}>{b}</option>)}</select></div>
            <div className="sp-field"><label htmlFor="m-last4">Last 4 digits</label><input id="m-last4" className="sp-input sp-num" inputMode="numeric" maxLength={4} value={f.last4} onChange={set('last4')} /></div>
            <div className="sp-field"><label htmlFor="m-exp">Expiry (MM/YY)</label><div className="sp-row" style={{ gap: 6 }}><input id="m-exp" aria-label="Expiry month" className="sp-input sp-num" style={{ width: 64 }} maxLength={2} value={f.expiryMonth} onChange={set('expiryMonth')} /><input aria-label="Expiry year" className="sp-input sp-num" style={{ width: 64 }} maxLength={2} value={f.expiryYear} onChange={set('expiryYear')} /></div></div>
            <div className="sp-field"><label htmlFor="m-name">Name on card</label><input id="m-name" className="sp-input" value={f.cardholderName} onChange={set('cardholderName')} /></div>
          </div>
        )}
        {type === 'upi' && <div className="sp-field"><label htmlFor="m-upi">UPI ID</label><input id="m-upi" className="sp-input" value={f.upiId} onChange={set('upiId')} /></div>}
        {type === 'netbanking' && <div className="sp-field"><label htmlFor="m-bank">Bank</label><input id="m-bank" className="sp-input" value={f.bankName} onChange={set('bankName')} /></div>}
        {type === 'wallet' && <div className="sp-field"><label htmlFor="m-wallet">Wallet provider</label><input id="m-wallet" className="sp-input" value={f.walletProvider} onChange={set('walletProvider')} /></div>}
        <p className="sp-warning sp-small">Demo only. Do not enter a real full card number, CVV, bank password or UPI PIN.</p>
        <label className="sp-check sp-small" style={{ alignItems: 'flex-start' }}><input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} style={{ marginTop: 2 }} /><span>Save this method for future payments and renewals I approve.</span></label>
        {error && <p className="sp-error" role="alert">{error}</p>}
        <div className="sp-row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(null)} disabled={busy}>Cancel</button>
          <button type="submit" className="sp-btn sp-btn-primary" disabled={busy}>{busy ? 'Saving…' : 'Save method'}</button>
        </div>
      </form>
    </Modal>
  );
}
