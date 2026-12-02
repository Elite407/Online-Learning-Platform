import React, { useRef, useState } from 'react';
import { CircleCheck, CircleX, CreditCard, Landmark, QrCode, RefreshCw, Wallet } from 'lucide-react';
import { portalAPI, errorText, requestId } from '../studentApi';
import { AsyncBlock, Empty, Modal, Panel, asList, fmtDateTime, fmtMoney, useAsync, useToast } from '../ui';

// Wallet (page 10 → Wallet tab). Same endpoints and rules as the previous
// StudentWallet component: GET /payments/wallet, POST /payments/wallet/top-up
// with an idempotent requestId and a simulated outcome. No real money moves.
const NEW_METHODS = [
  { id: 'upi', label: 'UPI', icon: QrCode },
  { id: 'card', label: 'Card', icon: CreditCard },
  { id: 'netbanking', label: 'Net banking', icon: Landmark },
];

export default function WalletPanel({ revision, onChanged }) {
  const wallet = useAsync(() => portalAPI.wallet(), [revision]);
  const [amount, setAmount] = useState('500');
  const [checkout, setCheckout] = useState(false);
  const w = wallet.data;
  const history = asList(w?.transactions).slice().sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
  const valid = Number(amount) > 0 && Number(amount) <= 100000;

  return (
    <div className="sp-stack">
      <div className="sp-grid sp-grid-2">
        <section className="sp-panel sp-green-panel" aria-labelledby="wallet-balance-title">
          <div className="sp-between">
            <h2 id="wallet-balance-title">Wallet balance</h2>
            <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={wallet.reload} aria-label="Refresh wallet"><RefreshCw size={14} aria-hidden="true" />Refresh</button>
          </div>
          <strong className="sp-num" style={{ display: 'block', fontSize: 34, fontWeight: 800, margin: '10px 0 4px' }}>
            {wallet.loading && !w ? '…' : wallet.error ? '—' : fmtMoney(w?.balance)}
          </strong>
          <p className="sp-muted sp-small">Demo credit you can use towards course purchases. No real money moves.</p>
          {wallet.error && <p className="sp-small" style={{ color: 'var(--sp-red)', marginTop: 8 }}>{errorText(wallet.error, 'Your wallet could not be loaded.')}</p>}
        </section>

        <Panel title="Add money" description="Top-ups are credited only after the simulated payment succeeds.">
          <form onSubmit={(e) => { e.preventDefault(); if (valid) setCheckout(true); }} style={{ display: 'grid', gap: 12 }}>
            <div className="sp-field">
              <label htmlFor="wallet-amount">Amount (₹)</label>
              <input id="wallet-amount" className="sp-input sp-num" type="number" min="1" max="100000" step="1" required value={amount} onChange={(e) => setAmount(e.target.value)} />
            </div>
            <div className="sp-row" style={{ gap: 6 }}>
              {[200, 500, 1000, 2000].map((v) => (
                <button key={v} type="button" className="sp-btn sp-btn-ghost sp-btn-sm" aria-pressed={Number(amount) === v} onClick={() => setAmount(String(v))}>{fmtMoney(v)}</button>
              ))}
            </div>
            {!valid && <p className="sp-hint" role="alert">Enter an amount between ₹1 and ₹1,00,000.</p>}
            <button type="submit" className="sp-btn sp-btn-primary" disabled={!valid || !w}><Wallet size={15} aria-hidden="true" />Add {valid ? fmtMoney(amount) : 'money'}</button>
          </form>
        </Panel>
      </div>

      <Panel title="Wallet history" description="Top-ups and wallet credit used for purchases.">
        <AsyncBlock state={wallet} empty={(d) => asList(d?.transactions).length === 0} emptyTitle="No wallet activity yet" rows={3}>
          {() => (
            <ul className="sp-list">
              {history.map((t) => {
                const credit = /credit|top/i.test(t.type || '');
                return (
                  <li key={t.id} className="sp-list-item">
                    <span className="sp-chip-icon" style={credit ? { background: 'var(--sp-green-soft)', color: 'var(--sp-green-ink)' } : { background: 'var(--sp-sand)', color: 'var(--sp-ink-2)' }} aria-hidden="true"><Wallet size={16} /></span>
                    <div className="sp-grow">
                      <strong>{t.description || (credit ? 'Wallet top-up' : 'Wallet payment')}</strong>
                      <span className="sp-muted sp-small">{fmtDateTime(t.createdAt)}{t.balance != null ? ` · balance ${fmtMoney(t.balance)}` : ''}</span>
                    </div>
                    <strong className="sp-num" style={{ color: credit ? 'var(--sp-green-ink)' : 'var(--sp-ink)' }}>{credit ? '+' : '−'}{fmtMoney(t.amount)}</strong>
                  </li>
                );
              })}
            </ul>
          )}
        </AsyncBlock>
      </Panel>

      {checkout && (
        <TopUpCheckout amount={Number(amount)} onClose={(changed) => { setCheckout(false); if (changed) { wallet.reload(); onChanged?.(); } }} />
      )}
    </div>
  );
}

function TopUpCheckout({ amount, onClose }) {
  const toast = useToast();
  const methods = useAsync(() => portalAPI.savedMethods().then((list) => asList(list).filter((m) => m.method !== 'wallet')), []);
  const [selected, setSelected] = useState('new:upi');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState(null);
  const pending = useRef(null);

  const pay = async (outcome) => {
    setBusy(true); setError('');
    // Retrying the same amount + method + outcome reuses the requestId so the server never double-credits.
    const signature = `${amount}:${selected}:${outcome}`;
    if (!pending.current || pending.current.signature !== signature) pending.current = { signature, requestId: requestId() };
    const saved = asList(methods.data).find((m) => m.token === selected);
    try {
      const res = await portalAPI.walletTopUp({ amount, outcome, requestId: pending.current.requestId, method: saved?.method || selected.replace('new:', ''), token: saved?.token || null });
      pending.current = null;
      setResult(res?.status || 'failed');
      if (res?.status === 'success') toast(`${fmtMoney(amount)} added to your wallet.`);
    } catch (e) {
      setError(errorText(e, 'Connection failed. You can retry safely — you will not be charged twice.'));
    } finally { setBusy(false); }
  };

  return (
    <Modal title="Add money to wallet" onClose={() => !busy && onClose(!!result)} labelledBy="topup-title">
      {result ? (
        <div style={{ display: 'grid', gap: 10, justifyItems: 'center', textAlign: 'center', padding: '8px 0' }} role="status">
          {result === 'success' ? <CircleCheck size={44} color="var(--sp-green)" aria-hidden="true" /> : <CircleX size={44} color="var(--sp-red)" aria-hidden="true" />}
          <h3>{result === 'success' ? 'Money added' : result === 'cancelled' ? 'Top-up cancelled' : 'Payment unsuccessful'}</h3>
          <p className="sp-small sp-muted">{result === 'success' ? `${fmtMoney(amount)} in demo credit is now in your wallet.` : 'No credit was added to your wallet.'}</p>
          <button type="button" className="sp-btn sp-btn-dark" onClick={() => onClose(true)}>Back to wallet</button>
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 14 }}>
          <div className="sp-thread" style={{ background: 'var(--sp-green-soft)', borderColor: '#c6e6d2' }}>
            <div className="sp-between"><span>Top-up amount</span><strong className="sp-num">{fmtMoney(amount)}</strong></div>
            <div className="sp-between sp-small sp-muted"><span>Fees</span><span className="sp-num">{fmtMoney(0)}</span></div>
            <div className="sp-between"><strong>Total payable</strong><strong className="sp-num">{fmtMoney(amount)}</strong></div>
          </div>
          {asList(methods.data).length > 0 && (
            <div className="sp-field">
              <label htmlFor="topup-saved">Saved method</label>
              <select id="topup-saved" className="sp-select" value={selected.startsWith('new:') ? '' : selected} onChange={(e) => { if (e.target.value) { setSelected(e.target.value); pending.current = null; } }} disabled={busy}>
                <option value="">Choose a saved method</option>
                {methods.data.map((m) => <option key={m.token} value={m.token}>{methodLabel(m)}</option>)}
              </select>
            </div>
          )}
          <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
            <legend className="sp-label">Or pay once with</legend>
            <div className="sp-row" style={{ gap: 8 }}>
              {NEW_METHODS.map(({ id, label, icon: Icon }) => (
                <button key={id} type="button" className="sp-btn sp-btn-ghost" aria-pressed={selected === `new:${id}`} disabled={busy}
                  style={selected === `new:${id}` ? { borderColor: 'var(--sp-green)', background: 'var(--sp-green-soft)', color: 'var(--sp-green-ink)' } : undefined}
                  onClick={() => { setSelected(`new:${id}`); pending.current = null; }}>
                  <Icon size={15} aria-hidden="true" />{label}
                </button>
              ))}
            </div>
          </fieldset>
          <p className="sp-warning">Simulation only. Never enter real card numbers, bank passwords or UPI PINs.</p>
          {methods.error && <p className="sp-hint">Saved methods could not be loaded; you can still pay once.</p>}
          {error && <p className="sp-error" role="alert">{error}</p>}
          <button type="button" className="sp-btn sp-btn-primary" onClick={() => pay('success')} disabled={busy}>{busy ? 'Processing…' : `Simulate payment of ${fmtMoney(amount)}`}</button>
          <div className="sp-between">
            <button type="button" className="sp-btn sp-btn-danger sp-btn-sm" onClick={() => pay('failed')} disabled={busy}>Simulate failure</button>
            <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => pay('cancelled')} disabled={busy}>Cancel payment</button>
          </div>
        </div>
      )}
    </Modal>
  );
}

export function methodLabel(m) {
  if (!m) return 'Unknown method';
  if (m.displayName) return m.displayName;
  const type = (m.method || '').toLowerCase();
  const last4 = m.last4 || (m.token ? m.token.slice(-4) : '');
  if (type === 'card') return `${m.cardBrand || 'Card'} •••• ${last4}${m.expiry ? ` · exp ${m.expiry}` : ''}`;
  if (type === 'upi') return `UPI · ${m.upiId || last4}`;
  if (type === 'netbanking') return `${m.bankName || 'Net banking'} · •••• ${last4}`;
  if (type === 'wallet') return m.walletProvider || 'Digital wallet';
  return `${m.method || 'Method'} · ${last4}`;
}
