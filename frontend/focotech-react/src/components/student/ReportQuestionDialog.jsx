import React, { useEffect, useState } from 'react';
import { portalAPI, errorText } from './studentApi';
import { Modal, useToast } from './ui';

// FR-S41/S42: report a question with a reason and an explanation.
// Reasons come from GET /api/student/question-reports/reasons.
export default function ReportQuestionDialog({ assessmentType, assessmentId, questionId, attemptId, onClose }) {
  const toast = useToast();
  const [reasons, setReasons] = useState([]);
  const [reason, setReason] = useState('');
  const [explanation, setExplanation] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    portalAPI.reportReasons()
      .then((list) => { const items = Array.isArray(list) ? list : []; setReasons(items); setReason(items[0] || ''); })
      .catch((e) => setError(errorText(e, 'Report reasons could not be loaded.')));
  }, []);

  const submit = async (e) => {
    e.preventDefault();
    if (!reason) { setError('Choose a reason.'); return; }
    if (!explanation.trim()) { setError('Explain what is wrong so your instructor can check it.'); return; }
    setSaving(true); setError('');
    try {
      await portalAPI.reportQuestion({ assessmentType, assessmentId, questionId, attemptId, reason, explanation: explanation.trim() });
      toast('Report sent. You can follow its status under Results → Question reports.');
      onClose(true);
    } catch (err) {
      setError(errorText(err, 'The report could not be sent.'));
    } finally { setSaving(false); }
  };

  const pretty = (r) => r.replace(/_/g, ' ').toLowerCase().replace(/^./, (c) => c.toUpperCase());

  return (
    <Modal title="Report this question" onClose={() => onClose(false)} labelledBy="report-q-title">
      <form onSubmit={submit} style={{ display: 'grid', gap: 12 }}>
        <div className="sp-field">
          <label htmlFor="report-reason">Reason</label>
          <select id="report-reason" className="sp-select" value={reason} onChange={(e) => setReason(e.target.value)} disabled={!reasons.length}>
            {reasons.map((r) => <option key={r} value={r}>{pretty(r)}</option>)}
          </select>
        </div>
        <div className="sp-field">
          <label htmlFor="report-explain">What is the problem?</label>
          <textarea id="report-explain" className="sp-textarea" maxLength={2000} value={explanation} onChange={(e) => setExplanation(e.target.value)} placeholder="For example: options B and C are both correct." />
        </div>
        {error && <p role="alert" className="sp-error">{error}</p>}
        <div className="sp-row" style={{ justifyContent: 'flex-end' }}>
          <button type="button" className="sp-btn sp-btn-ghost" onClick={() => onClose(false)}>Cancel</button>
          <button type="submit" className="sp-btn sp-btn-primary" disabled={saving}>{saving ? 'Sending…' : 'Send report'}</button>
        </div>
      </form>
    </Modal>
  );
}
