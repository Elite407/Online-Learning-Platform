import React, { useState } from 'react';
import { BadgeCheck, FileText, Landmark, X } from 'lucide-react';
import { admAPI, label, rows, Status } from '../adminApi';
import { TabbedPage } from '../common';
import { Confirm } from '../../instructor/common';
import { errorText } from '../../student/studentApi';
import { AsyncBlock, Empty, Loading, Modal, Panel, fmtDate, initials, useAsync, useToast } from './_ui';

// Page 20 — Approvals (FR-A07–A09, payout identity checks).
const TABS = [{ id: 'instructors', label: 'Instructor applications' }, { id: 'payout-accounts', label: 'Payout accounts' }, { id: 'bank-accounts', label: 'Bank accounts' }];

export default function ApprovalsPage({ tab }) {
  return (
    <TabbedPage eyebrow="Approvals" title="Approvals" description="People and accounts waiting for a decision. Every decision is written to the audit log." tabs={TABS} tab={tab} base="approvals">
      {(t) => (t === 'payout-accounts' ? <PayoutAccounts /> : t === 'bank-accounts' ? <BankAccounts /> : <Instructors />)}
    </TabbedPage>
  );
}

function Instructors() {
  const toast = useToast();
  const list = useAsync(() => admAPI.pendingInstructors(), []);
  const [creds, setCreds] = useState(null); const [reject, setReject] = useState(null);
  const approve = async (i) => { try { await admAPI.approveInstructor(i.id); toast(`${i.name} can now publish courses.`); list.reload(); } catch (e) { toast(errorText(e, 'The application could not be approved.'), 'error'); } };
  return (
    <>
      <AsyncBlock state={{ ...list, data: list.data && rows(list.data) }} emptyTitle="No applications waiting" empty="New instructor sign-ups appear here after they verify their email." rows={4}>
        {(items) => (
          <div className="adm-cards">
            {items.map((i) => (
              <article key={i.id} className="sp-panel adm-card">
                <div className="adm-person"><span className="sp-avatar" aria-hidden="true">{initials(i.name)}</span><div><h3>{i.name}</h3><span className="sp-muted sp-small">{i.email}</span></div></div>
                <dl className="adm-facts">
                  <div><dt>Qualification</dt><dd>{i.qualifications || '—'}</dd></div>
                  <div><dt>Expertise</dt><dd>{i.expertiseAreas || '—'}</dd></div>
                  {i.createdAt && <div><dt>Applied</dt><dd>{fmtDate(i.createdAt)}</dd></div>}
                </dl>
                <div className="adm-card-foot">
                  <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setCreds(i)}><FileText size={14} aria-hidden="true" />Credentials</button>
                  <span className="adm-spacer" />
                  <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setReject(i)}>Reject</button>
                  <button type="button" className="sp-btn sp-btn-green sp-btn-sm" onClick={() => approve(i)}><BadgeCheck size={14} aria-hidden="true" />Approve</button>
                </div>
              </article>
            ))}
          </div>
        )}
      </AsyncBlock>
      {creds && <CredentialsDialog instructor={creds} onClose={() => setCreds(null)} />}
      {reject && <Confirm title={`Reject ${reject.name}’s application?`} confirmLabel="Reject application" onClose={() => setReject(null)} onConfirm={async () => { try { await admAPI.rejectInstructor(reject.id); toast('Application rejected.'); list.reload(); } catch (e) { toast(errorText(e), 'error'); } }}>They are told by email and cannot publish courses. They can apply again later.</Confirm>}
    </>
  );
}

function CredentialsDialog({ instructor, onClose }) {
  const docs = useAsync(() => admAPI.credentials(instructor.id), [instructor.id]);
  return (
    <Modal title={`Credentials · ${instructor.name}`} onClose={onClose} labelledBy="cred-dlg">
      {docs.loading ? <Loading rows={2} /> : docs.error ? <p className="sp-error">{errorText(docs.error, 'Credentials could not be loaded.')}</p> : rows(docs.data).length === 0 ? <Empty title="No documents uploaded">Ask the applicant to upload proof of their qualification before approving.</Empty> : (
        <ul className="sp-list">{rows(docs.data).map((d) => (
          <li key={d.id} className="sp-list-item"><span className="sp-chip-icon" aria-hidden="true"><FileText size={16} /></span><div className="sp-grow"><strong>{d.originalFileName}</strong><span className="sp-muted sp-small">{label(d.documentType || 'Document')}{d.uploadedAt ? ` · ${fmtDate(d.uploadedAt)}` : ''}</span></div><Status value={d.status} /></li>
        ))}</ul>
      )}
    </Modal>
  );
}

function PayoutAccounts() {
  const list = useAsync(() => admAPI.pendingPayoutAccounts(), []);
  const [open, setOpen] = useState(null);
  return (
    <Panel title="Payout accounts to verify" description="Check that the account holder matches the instructor before money can be paid to it.">
      <AsyncBlock state={{ ...list, data: list.data && rows(list.data) }} emptyTitle="No payout accounts waiting" rows={3}>
        {(items) => (
          <ul className="sp-list">{items.map((a) => (
            <li key={a.instructorId} className="sp-list-item">
              <span className="sp-chip-icon" aria-hidden="true"><Landmark size={16} /></span>
              <div className="sp-grow"><strong>{a.instructorName || `Instructor #${a.instructorId}`}</strong><span className="sp-muted sp-small">Holder: {a.accountHolderName || '—'} · Account {a.maskedAccount || '—'}{a.maskedPan ? ` · PAN ${a.maskedPan}` : ''}</span></div>
              <Status value={a.verificationStatus} />
              <button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setOpen(a)}>Verify</button>
            </li>
          ))}</ul>
        )}
      </AsyncBlock>
      {open && <VerifyDialog account={open} onClose={(ok) => { setOpen(null); if (ok) list.reload(); }} />}
    </Panel>
  );
}

function VerifyDialog({ account, onClose }) {
  const toast = useToast();
  const [f, setF] = useState({ identityChecked: false, nameVerified: false, reason: '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const decide = async (approved) => {
    if (f.reason.trim().length < 5) return setError('Write a short reason. It is kept in the audit record.');
    if (approved && !(f.identityChecked && f.nameVerified)) return setError('Tick both checks before approving.');
    setBusy(true); setError('');
    try { await admAPI.verifyPayoutAccount(account.instructorId, { approved, identityChecked: f.identityChecked, nameVerified: f.nameVerified, reason: f.reason.trim(), expectedVersion: account.verificationVersion }); toast(approved ? 'Payout account verified.' : 'Payout account rejected.'); onClose(true); }
    catch (e) { setError(errorText(e, 'The decision could not be saved. Someone may have changed this account; reload and try again.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={`Verify ${account.instructorName || 'payout account'}`} onClose={() => onClose(false)} labelledBy="pv-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => decide(false)} disabled={busy}><X size={14} aria-hidden="true" />Reject</button><button type="button" className="sp-btn sp-btn-green" onClick={() => decide(true)} disabled={busy}><BadgeCheck size={14} aria-hidden="true" />Approve</button></>}>
      <dl className="adm-facts"><div><dt>Account holder</dt><dd>{account.accountHolderName || '—'}</dd></div><div><dt>Account</dt><dd>{account.maskedAccount || '—'}</dd></div><div><dt>PAN</dt><dd>{account.maskedPan || '—'}</dd></div></dl>
      <label className="sp-check sp-small"><input type="checkbox" checked={f.identityChecked} onChange={(e) => setF({ ...f, identityChecked: e.target.checked })} />I checked the instructor’s identity</label>
      <label className="sp-check sp-small"><input type="checkbox" checked={f.nameVerified} onChange={(e) => setF({ ...f, nameVerified: e.target.checked })} />The account holder’s name matches the instructor</label>
      <div className="sp-field"><label htmlFor="pv-reason">Reason</label><textarea id="pv-reason" className="sp-textarea" style={{ minHeight: 70 }} value={f.reason} onChange={(e) => setF({ ...f, reason: e.target.value })} /></div>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}

function BankAccounts() {
  const toast = useToast();
  const list = useAsync(() => admAPI.pendingBankAccounts(), []);
  const [reason, setReason] = useState(''); const [checked, setChecked] = useState(false); const [busy, setBusy] = useState(null);
  const decide = async (a, approved) => {
    setBusy(a.id);
    try { await admAPI.decideBankAccount({ instructorId: a.instructorId, accountId: a.id, approved, identityChecked: checked, reason: reason.trim() }); toast(approved ? 'Bank account verified.' : 'Bank account rejected.'); list.reload(); }
    catch (e) { toast(errorText(e, 'The decision could not be saved.'), 'error'); } finally { setBusy(null); }
  };
  return (
    <div className="sp-grid sp-grid-main">
      <Panel title="Bank accounts to review" description="Demo verification only: no real bank or identity service is contacted.">
        <AsyncBlock state={{ ...list, data: list.data && rows(list.data) }} emptyTitle="No bank accounts waiting" rows={3}>
          {(items) => (
            <ul className="sp-list">{items.map((a) => (
              <li key={a.id} className="sp-list-item" style={{ flexWrap: 'wrap' }}>
                <span className="sp-chip-icon" aria-hidden="true"><Landmark size={16} /></span>
                <div className="sp-grow"><strong>{a.holderName}</strong><span className="sp-muted sp-small">Instructor #{a.instructorId} · {a.bankName} · {a.account} · {a.ifscCode}</span></div>
                <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" disabled={busy !== null || reason.trim().length < 5} onClick={() => decide(a, false)}>Reject</button>
                <button type="button" className="sp-btn sp-btn-green sp-btn-sm" disabled={busy !== null || reason.trim().length < 5 || !checked} onClick={() => decide(a, true)}>{busy === a.id ? 'Saving…' : 'Verify'}</button>
              </li>
            ))}</ul>
          )}
        </AsyncBlock>
      </Panel>
      <Panel title="Your decision" description="Applies to the account you act on next.">
        <div style={{ display: 'grid', gap: 10 }}>
          <div className="sp-field"><label htmlFor="ba-reason">Reason</label><textarea id="ba-reason" className="sp-textarea" style={{ minHeight: 80 }} maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} /></div>
          <label className="sp-check sp-small"><input type="checkbox" checked={checked} onChange={(e) => setChecked(e.target.checked)} />I reviewed the holder’s identity and ownership details</label>
          <p className="sp-hint">Verify stays disabled until both are filled in.</p>
        </div>
      </Panel>
    </div>
  );
}
