import React, { useEffect, useState } from 'react';
import { Plus, Save } from 'lucide-react';
import { admAPI, money, rows, Status } from '../adminApi';
import { Stat, TabbedPage } from '../common';
import { errorText } from '../../student/studentApi';
import { AsyncBlock, ErrorNote, Loading, Modal, Panel, fmtDate, useAsync, useToast } from './_ui';

// Page 24 — Pricing & promotions (commission, tax, course overrides, coupons, governance policy).
const TABS = [{ id: 'policy', label: 'Commission & tax' }, { id: 'coupons', label: 'Coupons' }, { id: 'governance', label: 'Retention & withholding' }];
const pct = (v) => (v == null || v === '' ? '—' : `${(Number(v) * 100).toFixed(2).replace(/\.00$/, '')}%`);

export default function PricingPage({ tab }) {
  return (
    <TabbedPage eyebrow="Money" title="Pricing & promotions" description="Rules that decide what students pay and what instructors earn. Changes apply to new orders only." tabs={TABS} tab={tab} base="pricing">
      {(t) => (t === 'coupons' ? <Coupons /> : t === 'governance' ? <Governance /> : <Policy />)}
    </TabbedPage>
  );
}

function Policy() {
  const toast = useToast();
  const pol = useAsync(() => admAPI.policy(), []);
  const [f, setF] = useState(null); const [busy, setBusy] = useState(false);
  const [c, setC] = useState({ id: '', price: '', tax: '0.18' }); const [cBusy, setCBusy] = useState(false);
  const [fx, setFx] = useState({ currency: 'USD', rate: '' }); const [fxBusy, setFxBusy] = useState(false);
  useEffect(() => { if (pol.data) setF({ commissionRate: pol.data.commissionRate ?? '', taxRate: pol.data.taxRate ?? '', defaultPrice: pol.data.defaultPrice ?? '' }); }, [pol.data]);
  const inRange = (v, lo, hi) => v !== '' && Number(v) >= lo && Number(v) <= hi;
  const save = async () => {
    if (!inRange(f.commissionRate, 0, 1) || !inRange(f.taxRate, 0, 1)) { toast('Rates are fractions between 0 and 1. For 20%, enter 0.2.', 'error'); return; }
    if (!(Number(f.defaultPrice) > 0)) { toast('Enter a default price above zero.', 'error'); return; }
    setBusy(true);
    try { await admAPI.savePolicy({ commissionRate: Number(f.commissionRate), taxRate: Number(f.taxRate), defaultPrice: Number(f.defaultPrice) }); toast('Policy saved. Existing orders keep their original terms.'); pol.reload(); }
    catch (e) { toast(errorText(e, 'The policy could not be saved.'), 'error'); } finally { setBusy(false); }
  };
  const saveCourse = async (e) => {
    e.preventDefault();
    if (!(Number(c.id) > 0) || !(Number(c.price) > 0) || !inRange(c.tax, 0, 1)) { toast('Enter a course ID, a price above zero and a tax rate between 0 and 1.', 'error'); return; }
    setCBusy(true);
    try { await admAPI.saveCoursePolicy(Number(c.id), { price: Number(c.price), taxRate: Number(c.tax) }); toast(`Course #${c.id} price saved for new orders.`); setC({ id: '', price: '', tax: '0.18' }); }
    catch (err) { toast(errorText(err, 'The course price could not be saved.'), 'error'); } finally { setCBusy(false); }
  };
  const saveFx = async (e) => {
    e.preventDefault();
    if (!(Number(fx.rate) > 0)) { toast('Enter a rate above zero.', 'error'); return; }
    setFxBusy(true);
    try { await admAPI.saveFxRate({ currency: fx.currency, rate: Number(fx.rate) }); toast(`${fx.currency} rate updated.`); }
    catch (err) { toast(errorText(err, 'The rate could not be updated.'), 'error'); } finally { setFxBusy(false); }
  };
  return (
    <div className="sp-stack">
      {pol.data && (
        <div className="sp-grid sp-grid-3">
          <Stat label="Platform commission" value={pct(pol.data.commissionRate)} tone="blue" hint="Of each sale, before tax" />
          <Stat label="Default tax rate" value={pct(pol.data.taxRate)} />
          <Stat label="Default course price" value={money(pol.data.defaultPrice)} tone="yellow" hint="Tax included" />
        </div>
      )}
      <div className="sp-grid sp-grid-main">
        <Panel title="Platform policy">
          {pol.loading && !f ? <Loading rows={3} /> : pol.error ? <ErrorNote error={pol.error} onRetry={pol.reload} /> : f && (
            <div style={{ display: 'grid', gap: 12 }}>
              <div className="sp-grid sp-grid-3" style={{ gap: 10 }}>
                <div className="sp-field"><label htmlFor="p-com">Commission (0–1)</label><input id="p-com" className="sp-input sp-num" type="number" min="0" max="1" step="0.0001" value={f.commissionRate} onChange={(e) => setF({ ...f, commissionRate: e.target.value })} /><span className="sp-hint">{pct(f.commissionRate)}</span></div>
                <div className="sp-field"><label htmlFor="p-tax">Tax (0–1)</label><input id="p-tax" className="sp-input sp-num" type="number" min="0" max="1" step="0.0001" value={f.taxRate} onChange={(e) => setF({ ...f, taxRate: e.target.value })} /><span className="sp-hint">{Number(f.taxRate) === 0 ? 'Exempt' : pct(f.taxRate)}</span></div>
                <div className="sp-field"><label htmlFor="p-price">Default price (₹)</label><input id="p-price" className="sp-input sp-num" type="number" min="0.01" step="0.01" value={f.defaultPrice} onChange={(e) => setF({ ...f, defaultPrice: e.target.value })} /><span className="sp-hint">Tax included</span></div>
              </div>
              <p className="sp-hint">Courses with their own price keep it. Commission and tax changes apply to orders placed after you save.</p>
              <div><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save policy'}</button></div>
            </div>
          )}
        </Panel>
        <div className="sp-stack">
          <Panel title="Price one course differently">
            <form onSubmit={saveCourse} style={{ display: 'grid', gap: 10 }}>
              <div className="sp-grid sp-grid-3" style={{ gap: 8 }}>
                <div className="sp-field"><label htmlFor="cp-id">Course ID</label><input id="cp-id" className="sp-input sp-num" type="number" min="1" value={c.id} onChange={(e) => setC({ ...c, id: e.target.value })} /></div>
                <div className="sp-field"><label htmlFor="cp-p">Price (₹)</label><input id="cp-p" className="sp-input sp-num" type="number" min="0.01" step="0.01" value={c.price} onChange={(e) => setC({ ...c, price: e.target.value })} /></div>
                <div className="sp-field"><label htmlFor="cp-t">Tax</label><input id="cp-t" className="sp-input sp-num" type="number" min="0" max="1" step="0.0001" value={c.tax} onChange={(e) => setC({ ...c, tax: e.target.value })} /></div>
              </div>
              <div><button type="submit" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={cBusy}>{cBusy ? 'Saving…' : 'Save course price'}</button></div>
            </form>
          </Panel>
          <Panel title="Demo exchange rate" description="Rupees per unit. Checkout stays in INR; this only changes the estimates students see.">
            <form onSubmit={saveFx} className="adm-filters adm-filters-bare">
              <div className="sp-field"><label htmlFor="fx-c">Currency</label><select id="fx-c" className="sp-select" value={fx.currency} onChange={(e) => setFx({ ...fx, currency: e.target.value })}>{['USD', 'EUR', 'GBP', 'AED', 'SGD'].map((x) => <option key={x}>{x}</option>)}</select></div>
              <div className="sp-field adm-grow"><label htmlFor="fx-r">₹ per 1 {fx.currency}</label><input id="fx-r" className="sp-input sp-num" type="number" min="0.000001" step="0.000001" value={fx.rate} onChange={(e) => setFx({ ...fx, rate: e.target.value })} placeholder="84.50" /></div>
              <button type="submit" className="sp-btn sp-btn-ghost sp-btn-sm adm-clear" disabled={fxBusy}>{fxBusy ? 'Saving…' : 'Update rate'}</button>
            </form>
          </Panel>
        </div>
      </div>
    </div>
  );
}

function Coupons() {
  const toast = useToast();
  const list = useAsync(() => admAPI.coupons(), []);
  const [create, setCreate] = useState(false);
  const toggle = async (c) => { try { await admAPI.toggleCoupon(c.id); toast(c.isActive ? `${c.code} switched off.` : `${c.code} switched on.`); list.reload(); } catch (e) { toast(errorText(e), 'error'); } };
  return (
    <Panel title="Coupons" actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setCreate(true)}><Plus size={14} aria-hidden="true" />New coupon</button>}>
      <AsyncBlock state={{ ...list, data: list.data && rows(list.data) }} emptyTitle="No coupons yet" rows={3}>
        {(items) => (
          <div className="adm-coupons">
            {items.map((c) => {
              const used = Number(c.timesUsed || 0); const cap = Number(c.usageLimit || 0);
              return (
                <article key={c.id} className={`adm-coupon ${c.isActive ? '' : 'is-off'}`}>
                  <div className="adm-coupon-top"><code>{c.code}</code><Status value={c.isActive ? 'ACTIVE' : 'INACTIVE'}>{c.isActive ? 'On' : 'Off'}</Status></div>
                  <strong className="adm-coupon-off">{c.fixedDiscountAmount != null ? `${money(c.fixedDiscountAmount)} off` : `${c.discountPercentage}% off`}</strong>
                  <span className="sp-small">{c.maxDiscountAmount ? `Up to ${money(c.maxDiscountAmount)}` : 'No cap'}{c.minOrderAmount ? ` · orders over ${money(c.minOrderAmount)}` : ''}</span>
                  <div className="adm-meter" aria-label={`${used} of ${cap || 'unlimited'} uses`}><i style={{ width: cap ? `${Math.min(100, (used / cap) * 100)}%` : '0%' }} /></div>
                  <div className="sp-between sp-small"><span>{used} of {cap || '∞'} used</span><span>{c.validUntil ? `Ends ${fmtDate(c.validUntil)}` : 'No end date'}</span></div>
                  <button type="button" className={`sp-btn sp-btn-sm ${c.isActive ? 'sp-btn-ghost' : 'sp-btn-green'}`} onClick={() => toggle(c)}>{c.isActive ? 'Switch off' : 'Switch on'}</button>
                </article>
              );
            })}
          </div>
        )}
      </AsyncBlock>
      {create && <CouponDialog onClose={(ok) => { setCreate(false); if (ok) list.reload(); }} />}
    </Panel>
  );
}

function CouponDialog({ onClose }) {
  const toast = useToast();
  const [f, setF] = useState({ code: '', kind: 'percent', discountPercentage: 20, fixedDiscountAmount: '', maxDiscountAmount: 200, minOrderAmount: 0, usageLimit: 500, validUntil: '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async () => {
    const code = f.code.trim().toUpperCase();
    if (!/^[A-Z0-9_-]{3,30}$/.test(code)) return setError('Codes use 3–30 letters, numbers, dashes or underscores.');
    if (f.kind === 'percent' && !(f.discountPercentage >= 1 && f.discountPercentage <= 100)) return setError('Percentage must be between 1 and 100.');
    if (f.kind === 'fixed' && !(Number(f.fixedDiscountAmount) > 0)) return setError('Enter the fixed amount off.');
    if (!f.validUntil || new Date(f.validUntil) <= new Date()) return setError('Pick an end date in the future.');
    setBusy(true); setError('');
    try {
      await admAPI.createCoupon({ code, discountPercentage: Number(f.discountPercentage), fixedDiscountAmount: f.kind === 'fixed' ? Number(f.fixedDiscountAmount) : null, maxDiscountAmount: Number(f.maxDiscountAmount), minOrderAmount: Number(f.minOrderAmount), usageLimit: Number(f.usageLimit), validUntil: f.validUntil });
      toast(`${code} created.`); onClose(true);
    } catch (e) { setError(errorText(e, 'The coupon could not be created.')); } finally { setBusy(false); }
  };
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'number' ? (e.target.value === '' ? '' : Number(e.target.value)) : e.target.value });
  return (
    <Modal title="New coupon" onClose={() => onClose(false)} labelledBy="cp-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Creating…' : 'Create coupon'}</button></>}>
      <div className="sp-field"><label htmlFor="cp-code">Code</label><input id="cp-code" className="sp-input adm-code" style={{ textTransform: 'uppercase' }} value={f.code} onChange={(e) => setF({ ...f, code: e.target.value })} placeholder="DECEMBER20" /></div>
      <div className="sp-row" role="radiogroup" aria-label="Discount type">{[['percent', 'Percentage off'], ['fixed', 'Fixed amount off']].map(([v, l]) => <label key={v} className="sp-check"><input type="radio" name="cp-kind" checked={f.kind === v} onChange={() => setF({ ...f, kind: v })} />{l}</label>)}</div>
      <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
        {f.kind === 'percent' ? <div className="sp-field"><label htmlFor="cp-pct">Percent off</label><input id="cp-pct" className="sp-input sp-num" type="number" min="1" max="100" value={f.discountPercentage} onChange={set('discountPercentage')} /></div>
          : <div className="sp-field"><label htmlFor="cp-fix">Amount off (₹)</label><input id="cp-fix" className="sp-input sp-num" type="number" min="0.01" step="0.01" value={f.fixedDiscountAmount} onChange={set('fixedDiscountAmount')} /></div>}
        <div className="sp-field"><label htmlFor="cp-max">Most it can take off (₹)</label><input id="cp-max" className="sp-input sp-num" type="number" min="1" value={f.maxDiscountAmount} onChange={set('maxDiscountAmount')} /></div>
        <div className="sp-field"><label htmlFor="cp-min">Minimum order (₹)</label><input id="cp-min" className="sp-input sp-num" type="number" min="0" value={f.minOrderAmount} onChange={set('minOrderAmount')} /></div>
        <div className="sp-field"><label htmlFor="cp-lim">Total uses</label><input id="cp-lim" className="sp-input sp-num" type="number" min="1" value={f.usageLimit} onChange={set('usageLimit')} /></div>
      </div>
      <div className="sp-field"><label htmlFor="cp-end">Ends</label><input id="cp-end" className="sp-input" type="datetime-local" value={f.validUntil} onChange={set('validUntil')} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function Governance() {
  const toast = useToast();
  const pol = useAsync(() => admAPI.governancePolicy(), []);
  const [f, setF] = useState(null); const [busy, setBusy] = useState(false);
  useEffect(() => { if (pol.data) setF({ ...pol.data, commissionTaxRate: pol.data.commissionTaxRate ?? 0.18 }); }, [pol.data]);
  const save = async () => {
    const body = { financialRetentionDays: Number(f.financialRetentionDays), adminAuditRetentionDays: Number(f.adminAuditRetentionDays), withholdingRate: Number(f.withholdingRate), commissionTaxRate: Number(f.commissionTaxRate) };
    if (body.financialRetentionDays < 2557) { toast('Financial records must be kept for at least 2,557 days (7 years).', 'error'); return; }
    if (body.adminAuditRetentionDays < 365) { toast('Admin audit records must be kept for at least 365 days.', 'error'); return; }
    if (![body.withholdingRate, body.commissionTaxRate].every((v) => v >= 0 && v <= 1)) { toast('Rates are fractions between 0 and 1.', 'error'); return; }
    setBusy(true);
    try { await admAPI.saveGovernancePolicy(body); toast('Governance policy saved.'); pol.reload(); }
    catch (e) { toast(errorText(e, 'The policy could not be saved.'), 'error'); } finally { setBusy(false); }
  };
  const field = (k, lbl, attrs, hint) => <div className="sp-field"><label htmlFor={`g-${k}`}>{lbl}</label><input id={`g-${k}`} className="sp-input sp-num" type="number" value={f[k] ?? ''} onChange={(e) => setF({ ...f, [k]: e.target.value })} {...attrs} />{hint && <span className="sp-hint">{hint}</span>}</div>;
  return (
    <Panel title="Retention and withholding" description="Minimum record-keeping periods and the simulated tax withheld from instructor payouts.">
      {pol.loading && !f ? <Loading rows={3} /> : pol.error ? <ErrorNote error={pol.error} onRetry={pol.reload} /> : f && (
        <div style={{ display: 'grid', gap: 12, maxWidth: 720 }}>
          <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
            {field('financialRetentionDays', 'Keep financial records (days)', { min: 2557, max: 36500 }, 'At least 2,557 days (7 years).')}
            {field('adminAuditRetentionDays', 'Keep admin audit records (days)', { min: 365, max: 36500 }, 'At least 365 days.')}
            {field('withholdingRate', 'Withholding on payouts (0–1)', { min: 0, max: 1, step: 0.0001 }, pct(f.withholdingRate))}
            {field('commissionTaxRate', 'Tax on platform commission (0–1)', { min: 0, max: 1, step: 0.0001 }, pct(f.commissionTaxRate))}
          </div>
          <p className="sp-hint">Online records are kept indefinitely; backup retention is configured separately. The withholding rate models an admin-chosen rate and does not decide whether withholding legally applies.</p>
          <div><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save policy'}</button></div>
        </div>
      )}
    </Panel>
  );
}
