import React, { useState } from 'react';
import { useInstructor } from './InstructorPortal';
import { Modal } from '../student/ui';

// Course selector shared by the builder, review and analytics pages.
// Writes the choice into the hash (?course=) so it survives reloads.
export function CoursePicker({ value, onChange, allowAll = false, label = 'Course', id = 'ins-course-pick' }) {
  const { courseList } = useInstructor();
  return (
    <div className="sp-field" style={{ minWidth: 220 }}>
      <label htmlFor={id}>{label}</label>
      <select id={id} className="sp-select" value={value || ''} onChange={(e) => onChange(e.target.value ? Number(e.target.value) : null)}>
        {allowAll ? <option value="">All courses</option> : <option value="" disabled>Choose a course</option>}
        {courseList.map((c) => <option key={c.id} value={c.id}>{c.title}</option>)}
      </select>
    </div>
  );
}

export function setQueryCourse(page, tab, courseId) {
  const target = `#dashboard/${page}${tab ? `/${tab}` : ''}${courseId ? `?course=${courseId}` : ''}`;
  if (window.location.hash !== target) {
    window.history.replaceState(null, '', target);
    window.dispatchEvent(new Event('hashchange'));
  }
}

// Confirmation dialog for destructive actions (no window.confirm).
export function Confirm({ title, children, confirmLabel = 'Confirm', danger = true, onConfirm, onClose }) {
  const [busy, setBusy] = useState(false);
  return (
    <Modal title={title} onClose={() => !busy && onClose()} labelledBy="ins-confirm"
      footer={<>
        <button type="button" className="sp-btn sp-btn-ghost" onClick={onClose} disabled={busy}>Cancel</button>
        <button type="button" className={`sp-btn ${danger ? 'sp-btn-danger' : 'sp-btn-primary'}`} disabled={busy} onClick={async () => { setBusy(true); try { await onConfirm(); onClose(); } finally { setBusy(false); } }}>{busy ? 'Working…' : confirmLabel}</button>
      </>}>
      <div className="sp-small">{children}</div>
    </Modal>
  );
}

// <input type="datetime-local"> helpers. The backend stores LocalDateTime and
// a separate time zone, so we send local wall-clock time plus the zone name (DR-ED08).
export const localZone = (() => { try { return Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Kolkata'; } catch { return 'Asia/Kolkata'; } })();
export const toInput = (v) => {
  if (!v) return '';
  const d = new Date(v); if (Number.isNaN(d.getTime())) return '';
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
};
export const fromInput = (v) => (v ? `${v}:00` : null);
export const num = (v) => (v === '' || v === null || v === undefined ? null : Number(v));
