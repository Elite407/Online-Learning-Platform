import React, { useState } from 'react';
import { KeyRound, Plus, Search, ShieldPlus, Trash2, UserCog } from 'lucide-react';
import { admAPI, label, rows, Status } from '../adminApi';
import { Pager, TabbedPage } from '../common';
import { Confirm } from '../../instructor/common';
import { errorText } from '../../student/studentApi';
import { AsyncBlock, Modal, Panel, initials, useAsync, useAuth, useToast } from './_ui';

// Page 19 — People & roles (FR-A02–A06, FR-A28).
const TABS = [{ id: 'users', label: 'User directory' }, { id: 'roles', label: 'Admin roles' }];

export default function PeoplePage({ tab }) {
  return (
    <TabbedPage eyebrow="People" title="People & roles" description="Find any account, change its status, and decide who can administer the platform." tabs={TABS} tab={tab} base="people">
      {(t) => (t === 'roles' ? <Roles /> : <Users />)}
    </TabbedPage>
  );
}

const ROLE_TONE = { admin: 'sp-pill-red', sub_admin: 'sp-pill-yellow', instructor: 'sp-pill-blue', student: '' };

function Users() {
  const toast = useToast();
  const { user: me } = useAuth();
  const [q, setQ] = useState('');
  const [f, setF] = useState({ search: '', role: '', status: '', page: 0 });
  const list = useAsync(() => admAPI.users({ search: f.search || undefined, role: f.role || undefined, status: f.status || undefined, page: f.page, size: 10 }), [f.search, f.role, f.status, f.page]);
  const [edit, setEdit] = useState(null); const [confirm, setConfirm] = useState(null);
  const set = (changes) => setF((x) => ({ ...x, page: 0, ...changes }));
  const people = rows(list.data);
  const run = async (fn, msg) => { try { await fn(); toast(msg); list.reload(); } catch (e) { toast(errorText(e), 'error'); } };

  return (
    <Panel title="User directory" description={list.data ? `${list.data.totalElements ?? people.length} matching accounts` : 'Every student, instructor and admin account'}
      actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setEdit({})}><Plus size={14} aria-hidden="true" />Create account</button>}>
      <form className="adm-filters" onSubmit={(e) => { e.preventDefault(); set({ search: q.trim() }); }}>
        <div className="sp-field adm-grow"><label htmlFor="u-q">Name or email</label><div className="adm-inline"><input id="u-q" type="search" className="sp-input" value={q} onChange={(e) => setQ(e.target.value)} /><button type="submit" className="sp-btn sp-btn-ghost sp-icon-btn" aria-label="Search"><Search size={16} /></button></div></div>
        <div className="sp-field"><label htmlFor="u-role">Role</label><select id="u-role" className="sp-select" value={f.role} onChange={(e) => set({ role: e.target.value })}><option value="">All roles</option><option value="student">Student</option><option value="instructor">Instructor</option><option value="admin">Admin</option><option value="sub_admin">Sub-admin</option></select></div>
        <div className="sp-field"><label htmlFor="u-status">Status</label><select id="u-status" className="sp-select" value={f.status} onChange={(e) => set({ status: e.target.value })}><option value="">All statuses</option><option value="active">Active</option><option value="pending">Pending</option><option value="suspended">Suspended</option><option value="rejected">Rejected</option></select></div>
        {(f.search || f.role || f.status) && <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm adm-clear" onClick={() => { setQ(''); set({ search: '', role: '', status: '' }); }}>Clear filters</button>}
      </form>
      <AsyncBlock state={{ ...list, data: list.data && people }} emptyTitle="No accounts match these filters" rows={5}>
        {() => (
          <>
            <div className="sp-table-wrap">
              <table className="sp-table">
                <thead><tr><th scope="col">Person</th><th scope="col">Role</th><th scope="col">Status</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead>
                <tbody>{people.map((u) => {
                  const isAdmin = ['admin', 'sub_admin'].includes(u.role);
                  const suspended = u.accountStatus === 'suspended';
                  return (
                    <tr key={u.id}>
                      <td><div className="adm-person"><span className="sp-avatar" aria-hidden="true">{initials(u.name)}</span><div><strong>{u.name}</strong><span className="sp-muted sp-small">{u.email} · #{u.id}</span></div></div></td>
                      <td><span className={`sp-pill ${ROLE_TONE[u.role] || ''}`}>{label(u.role)}</span></td>
                      <td><Status value={u.accountStatus} /></td>
                      <td>
                        {!isAdmin && u.id !== me?.id && (
                          <div className="adm-actions">
                            <button type="button" className={`sp-btn sp-btn-sm ${suspended ? 'sp-btn-green' : 'sp-btn-ghost'}`} onClick={() => (suspended ? run(() => admAPI.activateUser(u.id), `${u.name} reactivated.`) : setConfirm({ kind: 'suspend', u }))}>{suspended ? 'Reactivate' : 'Suspend'}</button>
                            <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setEdit(u)}><UserCog size={14} aria-hidden="true" />Manage</button>
                          </div>
                        )}
                      </td>
                    </tr>
                  );
                })}</tbody>
              </table>
            </div>
            <Pager page={f.page} pages={list.data?.totalPages} onPage={(p) => setF((x) => ({ ...x, page: p }))} label="User directory" />
          </>
        )}
      </AsyncBlock>
      {edit && <UserDialog user={edit.id ? edit : null} onClose={(changed) => { setEdit(null); if (changed) list.reload(); }} onAsk={(kind) => { setConfirm({ kind, u: edit }); setEdit(null); }} />}
      {confirm?.kind === 'suspend' && <Confirm title={`Suspend ${confirm.u.name}?`} confirmLabel="Suspend account" onClose={() => setConfirm(null)} onConfirm={() => run(() => admAPI.suspendUser(confirm.u.id), `${confirm.u.name} suspended.`)}>They are signed out and cannot sign in until you reactivate the account. Their courses, progress and payments are kept.</Confirm>}
      {confirm?.kind === 'reset' && <Confirm title="Send a password reset email?" danger={false} confirmLabel="Send email" onClose={() => setConfirm(null)} onConfirm={() => run(() => admAPI.resetPassword(confirm.u.id), `Reset email sent to ${confirm.u.email}.`)}>{confirm.u.name} gets a link to choose a new password. Their current password keeps working until they do.</Confirm>}
      {confirm?.kind === 'delete' && <Confirm title={`Delete ${confirm.u.name}’s account?`} confirmLabel="Delete account" onClose={() => setConfirm(null)} onConfirm={() => run(() => admAPI.deleteUser(confirm.u.id), 'Account deleted.')}>This cannot be undone from here. Financial and audit records are kept as the retention policy requires.</Confirm>}
    </Panel>
  );
}

function UserDialog({ user, onClose, onAsk }) {
  const toast = useToast();
  const [f, setF] = useState({ name: user?.name || '', email: user?.email || '', role: user?.role || 'student', password: '' });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const editableRole = !user || ['student', 'instructor'].includes(user.role);
  const save = async (e) => {
    e.preventDefault();
    if (!f.name.trim() || !/^\S+@\S+\.\S+$/.test(f.email)) return setError('Enter a name and a valid email.');
    if (!user && f.password.length < 8) return setError('The temporary password needs at least 8 characters.');
    setBusy(true); setError('');
    const body = { name: f.name.trim(), email: f.email.trim(), ...(editableRole ? { role: f.role } : {}), ...(!user ? { password: f.password } : {}) };
    try { await (user ? admAPI.updateUser(user.id, body) : admAPI.createUser(body)); toast(user ? 'Account saved.' : 'Account created.'); onClose(true); }
    catch (err) { setError(errorText(err, 'The account could not be saved.')); } finally { setBusy(false); }
  };
  return (
    <Modal title={user ? `Manage ${user.name}` : 'Create an account'} onClose={() => onClose(false)} labelledBy="u-dlg">
      <form onSubmit={save} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-field"><label htmlFor="ud-name">Name</label><input id="ud-name" className="sp-input" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></div>
        <div className="sp-field"><label htmlFor="ud-email">Email</label><input id="ud-email" type="email" className="sp-input" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></div>
        {editableRole && <div className="sp-field"><label htmlFor="ud-role">Role</label><select id="ud-role" className="sp-select" value={f.role} onChange={(e) => setF({ ...f, role: e.target.value })}><option value="student">Student</option><option value="instructor">Instructor</option></select><span className="sp-hint">Admin access is given on the Admin roles tab.</span></div>}
        {!user && <div className="sp-field"><label htmlFor="ud-pw">Temporary password</label><input id="ud-pw" type="password" className="sp-input" autoComplete="new-password" minLength={8} value={f.password} onChange={(e) => setF({ ...f, password: e.target.value })} /><span className="sp-hint">Share it privately. They should change it after signing in.</span></div>}
        {error && <p className="sp-error" role="alert">{error}</p>}
        <div className="sp-row" style={{ justifyContent: 'space-between' }}>
          {user ? <div className="sp-row"><button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => onAsk('reset')}><KeyRound size={14} aria-hidden="true" />Send password reset</button><button type="button" className="sp-btn sp-btn-danger sp-btn-sm" onClick={() => onAsk('delete')}><Trash2 size={14} aria-hidden="true" />Delete</button></div> : <span />}
          <div className="sp-row"><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="submit" className="sp-btn sp-btn-primary" disabled={busy}>{busy ? 'Saving…' : user ? 'Save account' : 'Create account'}</button></div>
        </div>
      </form>
    </Modal>
  );
}

function Roles() {
  const toast = useToast();
  const list = useAsync(() => admAPI.roleAssignments(), []);
  const perms = useAsync(() => admAPI.permissions(), []);
  const [assign, setAssign] = useState(false); const [revoke, setRevoke] = useState(null);
  return (
    <div className="sp-grid sp-grid-main">
      <Panel title="Who can administer Focotech" actions={<button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => setAssign(true)}><ShieldPlus size={14} aria-hidden="true" />Assign a role</button>}>
        <AsyncBlock state={{ ...list, data: list.data && rows(list.data) }} emptyTitle="No admin roles assigned" rows={3}>
          {(items) => (
            <ul className="sp-list">{items.map((r) => (
              <li key={r.userId} className="sp-list-item">
                <span className="sp-avatar" aria-hidden="true">{initials(r.name)}</span>
                <div className="sp-grow"><strong>{r.name || `User #${r.userId}`}</strong><span className="sp-muted sp-small">{r.email || `User #${r.userId}`}{r.userRole ? ` · ${label(r.userRole)} account` : ''}</span></div>
                <span className={`sp-pill ${String(r.adminRole).toUpperCase() === 'SUB_ADMIN' ? 'sp-pill-yellow' : 'sp-pill-red'}`}>{label(r.adminRole)}</span>
                {r.active ? <button type="button" className="sp-btn sp-btn-ghost sp-btn-sm" onClick={() => setRevoke(r)}>Revoke</button> : <span className="sp-pill">Inactive</span>}
              </li>
            ))}</ul>
          )}
        </AsyncBlock>
      </Panel>
      <Panel title="Permissions available" description="Granted together with a role.">
        <AsyncBlock state={{ ...perms, data: perms.data && rows(perms.data) }} emptyTitle="No permissions listed" rows={3}>
          {(items) => <div className="adm-chips">{items.map((p) => <span key={String(p.permission || p)} className="sp-pill">{label(p.permission || p)}</span>)}</div>}
        </AsyncBlock>
      </Panel>
      {assign && <AssignRole permissions={rows(perms.data).map((p) => p.permission || p)} onClose={(ok) => { setAssign(false); if (ok) list.reload(); }} />}
      {revoke && <Confirm title={`Revoke ${revoke.name || 'this user'}’s admin role?`} confirmLabel="Revoke role" onClose={() => setRevoke(null)} onConfirm={async () => { try { await admAPI.revokeRole(revoke.userId); toast('Admin role revoked.'); list.reload(); } catch (e) { toast(errorText(e), 'error'); } }}>They keep their normal account but lose access to this portal immediately.</Confirm>}
    </div>
  );
}

function AssignRole({ permissions, onClose }) {
  const toast = useToast();
  const [f, setF] = useState({ userId: '', adminRole: 'SUB_ADMIN', permissions: [] });
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const save = async () => {
    const id = Number(f.userId);
    if (!Number.isSafeInteger(id) || id < 1) return setError('Enter the user’s account number (shown as #ID in the directory).');
    setBusy(true); setError('');
    try { await admAPI.assignRole({ userId: id, adminRole: f.adminRole, permissions: f.permissions }); toast('Role assigned.'); onClose(true); }
    catch (e) { setError(errorText(e, 'The role could not be assigned.')); } finally { setBusy(false); }
  };
  return (
    <Modal title="Assign an admin role" onClose={() => onClose(false)} labelledBy="role-dlg"
      footer={<><button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button><button type="button" className="sp-btn sp-btn-primary" onClick={save} disabled={busy}>{busy ? 'Assigning…' : 'Assign role'}</button></>}>
      <div className="sp-grid sp-grid-2" style={{ gap: 10 }}>
        <div className="sp-field"><label htmlFor="r-user">User ID</label><input id="r-user" className="sp-input sp-num" type="number" min="1" value={f.userId} onChange={(e) => setF({ ...f, userId: e.target.value })} /></div>
        <div className="sp-field"><label htmlFor="r-role">Role</label><select id="r-role" className="sp-select" value={f.adminRole} onChange={(e) => setF({ ...f, adminRole: e.target.value })}><option value="SUB_ADMIN">Sub-admin</option><option value="ADMIN">Admin</option><option value="SUPER_ADMIN">Super admin</option></select></div>
      </div>
      {permissions.length > 0 && (
        <fieldset style={{ border: 0, margin: 0, padding: 0, display: 'grid', gap: 6 }}>
          <legend className="sp-label" style={{ marginBottom: 4 }}>Permissions</legend>
          <div className="adm-checks">{permissions.map((p) => <label key={p} className="sp-check sp-small"><input type="checkbox" checked={f.permissions.includes(p)} onChange={(e) => setF({ ...f, permissions: e.target.checked ? [...f.permissions, p] : f.permissions.filter((x) => x !== p) })} />{label(p)}</label>)}</div>
        </fieldset>
      )}
      <p className="sp-hint">The change is recorded in the audit log with your name.</p>
      {error && <p className="sp-error" role="alert">{error}</p>}
    </Modal>
  );
}
