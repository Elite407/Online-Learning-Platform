import React, { useEffect, useRef, useState } from 'react';
import { Camera, Download, FileText, Save, Trash2, Upload } from 'lucide-react';
import { statusLabel } from '../InstructorPortal';
import { insAPI } from '../instructorApi';
import { errorText } from '../../student/studentApi';
import { Confirm } from '../common';
import { AsyncBlock, ErrorNote, Loading, PageHead, Panel, fmtDate, initials, saveBlob, useAsync, useToast } from '../../student/ui';

// Page 17 — Instructor profile & credentials (FR-I01–I04).
const DOC_TYPES = [['DEGREE', 'Degree certificate'], ['CERTIFICATION', 'Professional certification'], ['EXPERIENCE', 'Experience letter'], ['ID_PROOF', 'Identity proof'], ['OTHER', 'Other']];
const MAX_MB = 5;
const CRED_TONE = { APPROVED: 'sp-pill-green', VERIFIED: 'sp-pill-green', PENDING: 'sp-pill-yellow', UPLOADED: 'sp-pill-yellow', REJECTED: 'sp-pill-red' };

export default function InstructorProfilePage() {
  const profile = useAsync(() => insAPI.profile(), []);
  return (
    <>
      <PageHead eyebrow="Profile" title="Your instructor profile" description="Students see your name, bio and expertise on your course pages. Credentials are only visible to admins." />
      {profile.error ? <ErrorNote error={profile.error} onRetry={profile.reload} /> : (
        <div className="sp-grid sp-grid-main">
          <div className="sp-stack">
            {profile.loading && !profile.data ? <Panel><Loading rows={5} /></Panel> : <ProfileForm profile={profile.data} onSaved={profile.reload} />}
          </div>
          <div className="sp-stack">
            <PictureCard profile={profile.data} onUploaded={profile.reload} />
            <Credentials />
          </div>
        </div>
      )}
    </>
  );
}

function ProfileForm({ profile, onSaved }) {
  const toast = useToast();
  const [f, setF] = useState({ name: profile?.name || '', qualifications: profile?.qualifications || '', expertiseAreas: profile?.expertiseAreas || '', bio: profile?.bio || '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const save = async (e) => {
    e.preventDefault();
    if (f.name.trim().length < 2) return setError('Enter your full name.');
    if (f.bio.length > 2000) return setError('Keep your bio under 2,000 characters.');
    setBusy(true); setError('');
    try { await insAPI.updateProfile({ name: f.name.trim(), qualifications: f.qualifications.trim() || null, expertiseAreas: f.expertiseAreas.trim() || null, bio: f.bio.trim() || null }); toast('Profile saved.'); onSaved(); }
    catch (err) { setError(errorText(err, 'Your profile could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Panel title="About you">
      <form onSubmit={save} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
          <div className="sp-field"><label htmlFor="ip-name">Full name</label><input id="ip-name" className="sp-input" autoComplete="name" value={f.name} onChange={set('name')} /></div>
          <div className="sp-field"><label htmlFor="ip-email">Email</label><input id="ip-email" className="sp-input" value={profile?.email || ''} readOnly aria-describedby="ip-email-hint" /><span id="ip-email-hint" className="sp-hint">Contact support to change your sign-in email.</span></div>
        </div>
        <div className="sp-field"><label htmlFor="ip-q">Qualifications</label><input id="ip-q" className="sp-input" value={f.qualifications} onChange={set('qualifications')} placeholder="MSc Computer Science, AWS Certified Developer" /></div>
        <div className="sp-field"><label htmlFor="ip-x">Areas of expertise</label><input id="ip-x" className="sp-input" value={f.expertiseAreas} onChange={set('expertiseAreas')} placeholder="React, Node.js, system design" /><span className="sp-hint">Separate with commas.</span></div>
        <div className="sp-field"><label htmlFor="ip-bio">Bio</label><textarea id="ip-bio" className="sp-textarea" style={{ minHeight: 160 }} value={f.bio} onChange={set('bio')} maxLength={2000} /><span className="sp-hint">{f.bio.length} / 2,000</span></div>
        {error && <p className="sp-error" role="alert">{error}</p>}
        <div><button type="submit" className="sp-btn sp-btn-primary" disabled={busy}><Save size={15} aria-hidden="true" />{busy ? 'Saving…' : 'Save profile'}</button></div>
      </form>
    </Panel>
  );
}

function PictureCard({ profile, onUploaded }) {
  const toast = useToast();
  const [url, setUrl] = useState(null); const [busy, setBusy] = useState(false); const [v, setV] = useState(0);
  const input = useRef(null);
  useEffect(() => {
    let alive = true; let made = null;
    if (!profile?.profilePictureUrl && v === 0) { setUrl(null); return undefined; }
    insAPI.pictureBlob().then((res) => { if (!alive) return; made = URL.createObjectURL(res.data); setUrl(made); }).catch(() => alive && setUrl(null));
    return () => { alive = false; if (made) URL.revokeObjectURL(made); };
  }, [profile?.profilePictureUrl, v]);
  const upload = async (file) => {
    if (!file) return;
    if (!/^image\/(png|jpe?g|webp)$/.test(file.type)) { toast('Choose a PNG, JPG or WebP image.', 'error'); return; }
    if (file.size > 2 * 1024 * 1024) { toast('Images must be 2 MB or smaller.', 'error'); return; }
    setBusy(true);
    try { await insAPI.uploadPicture(file); setV((n) => n + 1); onUploaded?.(); toast('Profile picture updated.'); }
    catch (e) { toast(errorText(e, 'The picture could not be uploaded.'), 'error'); } finally { setBusy(false); if (input.current) input.current.value = ''; }
  };
  return (
    <Panel title="Profile picture">
      <div className="sp-row" style={{ gap: 14, flexWrap: 'nowrap' }}>
        {url ? <img src={url} alt="Your profile" style={{ width: 72, height: 72, borderRadius: '50%', objectFit: 'cover', flex: 'none' }} />
          : <span className="sp-avatar" aria-hidden="true" style={{ width: 72, height: 72, fontSize: 24, flex: 'none' }}>{initials(profile?.name)}</span>}
        <div style={{ display: 'grid', gap: 6 }}>
          <input ref={input} id="ip-pic" type="file" accept="image/png,image/jpeg,image/webp" className="sr-only" onChange={(e) => upload(e.target.files?.[0])} />
          <label htmlFor="ip-pic" className="sp-btn sp-btn-ghost sp-btn-sm" style={{ cursor: busy ? 'wait' : 'pointer' }}><Camera size={14} aria-hidden="true" />{busy ? 'Uploading…' : url ? 'Change picture' : 'Upload picture'}</label>
          <span className="sp-hint">PNG, JPG or WebP, up to 2 MB.</span>
        </div>
      </div>
    </Panel>
  );
}

function Credentials() {
  const toast = useToast();
  const list = useAsync(() => insAPI.credentials(), []);
  const [file, setFile] = useState(null); const [type, setType] = useState('DEGREE'); const [busy, setBusy] = useState(false); const [confirm, setConfirm] = useState(null);
  const upload = async (e) => {
    e.preventDefault(); if (!file) return;
    if (!/(pdf|png|jpe?g)$/i.test(file.name)) { toast('Upload a PDF, PNG or JPG file.', 'error'); return; }
    if (file.size > MAX_MB * 1024 * 1024) { toast(`Files must be ${MAX_MB} MB or smaller.`, 'error'); return; }
    setBusy(true);
    try { await insAPI.uploadCredential(file, type); setFile(null); e.target.reset(); list.reload(); toast('Credential uploaded for admin verification.'); }
    catch (err) { toast(errorText(err, 'The file could not be uploaded.'), 'error'); } finally { setBusy(false); }
  };
  const download = async (c) => {
    try { const res = await insAPI.credentialBlob(c.id); saveBlob(res, c.originalFileName || `credential-${c.id}`); }
    catch (e) { toast(errorText(e, 'The file could not be downloaded.'), 'error'); }
  };
  return (
    <Panel title="Credentials" description="Admins verify these before approving your courses.">
      <AsyncBlock state={list} emptyTitle="No credentials uploaded" rows={2}>
        {(items) => (
          <ul className="sp-list">
            {items.map((c) => (
              <li key={c.id} className="sp-list-item">
                <span className="sp-chip-icon" aria-hidden="true"><FileText size={16} /></span>
                <div className="sp-grow"><strong>{c.originalFileName}</strong><span className="sp-muted sp-small">{(DOC_TYPES.find(([k]) => k === c.documentType) || [null, statusLabel(c.documentType || 'OTHER')])[1]} · {fmtDate(c.uploadedAt)}{c.fileSize ? ` · ${Math.max(1, Math.round(c.fileSize / 1024))} KB` : ''}</span></div>
                <span className={`sp-pill ${CRED_TONE[c.status] || ''}`}>{statusLabel(c.status)}</span>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Download ${c.originalFileName}`} onClick={() => download(c)}><Download size={14} /></button>
                <button type="button" className="sp-btn sp-btn-ghost sp-icon-btn" style={{ width: 30, height: 30 }} aria-label={`Delete ${c.originalFileName}`} onClick={() => setConfirm(c)}><Trash2 size={14} /></button>
              </li>
            ))}
          </ul>
        )}
      </AsyncBlock>
      <form onSubmit={upload} style={{ display: 'grid', gap: 8, borderTop: '1px dashed var(--sp-line)', paddingTop: 12, marginTop: 12 }}>
        <div className="sp-field"><label htmlFor="cr-type">Document type</label><select id="cr-type" className="sp-select" value={type} onChange={(e) => setType(e.target.value)}>{DOC_TYPES.map(([k, l]) => <option key={k} value={k}>{l}</option>)}</select></div>
        <div className="sp-field"><label htmlFor="cr-file">File (PDF, PNG or JPG, up to {MAX_MB} MB)</label><input id="cr-file" type="file" accept=".pdf,.png,.jpg,.jpeg" className="sp-input" onChange={(e) => setFile(e.target.files?.[0] || null)} /></div>
        <div><button type="submit" className="sp-btn sp-btn-primary sp-btn-sm" disabled={!file || busy}><Upload size={14} aria-hidden="true" />{busy ? 'Uploading…' : 'Upload credential'}</button></div>
      </form>
      {confirm && <Confirm title={`Delete ${confirm.originalFileName}?`} confirmLabel="Delete" onClose={() => setConfirm(null)} onConfirm={async () => { try { await insAPI.deleteCredential(confirm.id); list.reload(); toast('Credential deleted.'); } catch (e) { toast(errorText(e), 'error'); } }}>Admins will no longer see this document. Verified courses are not affected.</Confirm>}
    </Panel>
  );
}
