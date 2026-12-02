import React, { useEffect, useState } from 'react';
import { LogOut, Save, ShieldCheck } from 'lucide-react';
import { useAuth } from '../../../context/AuthContext';
import { portalAPI, errorText } from '../studentApi';
import { ErrorNote, Loading, PageHead, Panel, initials, useAsync, useToast } from '../ui';

const EMPTY = { name: '', educationLevel: '', interests: '', learningGoals: '', bio: '' };
const LEVELS = ['', 'High school', 'Undergraduate', 'Postgraduate', 'Working professional', 'Other'];

// Profile & settings (page 11, FR-S03). Fields match UpdateStudentProfileRequest.
export default function ProfilePage() {
  const toast = useToast();
  const { user, logout, refreshUser } = useAuth();
  const profile = useAsync(() => portalAPI.profile(), []);
  const [form, setForm] = useState(EMPTY);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [dirty, setDirty] = useState(false);

  useEffect(() => {
    const p = profile.data; if (!p) return;
    setForm({ name: p.name || user?.name || '', educationLevel: p.educationLevel || '', interests: p.interests || '', learningGoals: p.learningGoals || '', bio: p.bio || '' });
    setDirty(false);
  }, [profile.data]); // eslint-disable-line react-hooks/exhaustive-deps

  const set = (k) => (e) => { setForm((f) => ({ ...f, [k]: e.target.value })); setDirty(true); };
  const save = async (e) => {
    e.preventDefault();
    if (!form.name.trim()) { setError('Your name cannot be empty.'); return; }
    setSaving(true); setError('');
    try {
      const updated = await portalAPI.updateProfile({ ...form, name: form.name.trim() });
      profile.setData(updated); setDirty(false); refreshUser?.();
      toast('Profile saved.');
    } catch (err) { setError(errorText(err, 'Your profile could not be saved.')); } finally { setSaving(false); }
  };
  const reset = () => { if (profile.data) { setForm({ ...EMPTY, ...Object.fromEntries(Object.entries(profile.data).filter(([k]) => k in EMPTY).map(([k, v]) => [k, v || ''])) }); setDirty(false); } };
  const p = profile.data;
  const levelOptions = LEVELS.includes(form.educationLevel) ? LEVELS : [...LEVELS, form.educationLevel];

  return (
    <>
      <PageHead eyebrow="Profile & settings" title="Your profile" description="This is what instructors see on your submissions and in course discussions." />
      <div className="sp-grid sp-grid-main">
        <Panel title="Profile details" id="profile-form">
          {profile.loading && !p ? <Loading rows={6} /> : profile.error ? <ErrorNote error={profile.error} onRetry={profile.reload} fallback="Your profile could not be loaded." /> : (
            <form onSubmit={save} style={{ display: 'grid', gap: 14 }}>
              <div className="sp-grid sp-grid-2" style={{ gap: 12 }}>
                <div className="sp-field"><label htmlFor="pf-name">Full name</label><input id="pf-name" className="sp-input" autoComplete="name" maxLength={120} value={form.name} onChange={set('name')} /></div>
                <div className="sp-field"><label htmlFor="pf-level">Education level</label>
                  <select id="pf-level" className="sp-select" value={form.educationLevel} onChange={set('educationLevel')}>
                    {levelOptions.map((l) => <option key={l || 'none'} value={l}>{l || 'Choose one'}</option>)}
                  </select></div>
              </div>
              <div className="sp-field"><label htmlFor="pf-interests">Interests</label><input id="pf-interests" className="sp-input" maxLength={300} value={form.interests} onChange={set('interests')} placeholder="Databases, web development, machine learning" /><span className="sp-hint">Separate topics with commas.</span></div>
              <div className="sp-field"><label htmlFor="pf-goals">Learning goals</label><textarea id="pf-goals" className="sp-textarea" style={{ minHeight: 80 }} maxLength={1000} value={form.learningGoals} onChange={set('learningGoals')} /></div>
              <div className="sp-field"><label htmlFor="pf-bio">Short bio</label><textarea id="pf-bio" className="sp-textarea" maxLength={1000} value={form.bio} onChange={set('bio')} /></div>
              {error && <p className="sp-error" role="alert">{error}</p>}
              <div className="sp-row" style={{ justifyContent: 'flex-end' }}>
                <button type="button" className="sp-btn sp-btn-ghost" onClick={reset} disabled={!dirty || saving}>Discard changes</button>
                <button type="submit" className="sp-btn sp-btn-primary" disabled={!dirty || saving}><Save size={15} aria-hidden="true" />{saving ? 'Saving…' : 'Save changes'}</button>
              </div>
            </form>
          )}
        </Panel>

        <div className="sp-stack">
          <Panel title="Account">
            <div style={{ display: 'grid', gap: 12 }}>
              <div className="sp-row">
                <span className="sp-avatar" style={{ width: 46, height: 46, fontSize: 17 }} aria-hidden="true">{initials(form.name || user?.name)}</span>
                <div style={{ minWidth: 0 }}><strong style={{ display: 'block' }}>{form.name || user?.name}</strong><span className="sp-muted sp-small">{p?.email || user?.email}</span></div>
              </div>
              <span className="sp-pill sp-pill-blue" style={{ justifySelf: 'start' }}>Student account</span>
              <p className="sp-hint">To change your email or password, sign out and use “Forgot password” on the sign-in page.</p>
              <button type="button" className="sp-btn sp-btn-primary" onClick={logout}><LogOut size={15} aria-hidden="true" />Sign out</button>
            </div>
          </Panel>
          <Panel title="Your data">
            <div style={{ display: 'grid', gap: 8 }}>
              <div className="sp-row"><ShieldCheck size={18} aria-hidden="true" color="var(--sp-green)" /><strong>Privacy</strong></div>
              <p className="sp-small">Your marks, attempts and certificates are visible only to you, your course instructors and authorised admins.</p>
              <p className="sp-small sp-muted">Self-service export and deletion of your personal data is not available in the app yet. Until it is, contact platform support to make a request.</p>
            </div>
          </Panel>
        </div>
      </div>
    </>
  );
}
