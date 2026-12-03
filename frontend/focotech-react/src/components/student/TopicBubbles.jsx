import React, { useState } from 'react';
import { fmtMarks, fmtPct } from './ui';

// Clickable topic circles. The green fill height is the student's real topic
// percentage from GET /api/student/performance/topics (FR-S49). Size grows a
// little with the number of evaluated answers but never below a readable 66px,
// and labels sit under the circle so they are never clipped.
export default function TopicBubbles({ topics = [], onAction, actionLabel = 'Review results', limit = 12 }) {
  const [selected, setSelected] = useState(null);
  const sorted = [...topics].sort((a, b) => (b.evaluatedAnswers || 0) - (a.evaluatedAnswers || 0)).slice(0, limit);
  const maxCount = Math.max(1, ...sorted.map((t) => t.evaluatedAnswers || 0));
  const current = sorted.find((t) => t.topic === selected) || null;

  return (
    <div>
      <div className="sp-bubbles" role="group" aria-label="Topic progress" data-count={sorted.length > 6 ? 'many' : 'few'} style={sorted.length <= 6 ? { '--cols': undefined } : undefined}>
        {sorted.map((t) => {
          const pct = Math.max(0, Math.min(100, Number(t.percentage) || 0));
          const size = Math.round(62 + 14 * ((t.evaluatedAnswers || 0) / maxCount));
          return (
            <button
              key={t.topic}
              type="button"
              className="sp-bubble"
              style={{ '--size': `${size}px`, '--fill': `${pct}%` }}
              aria-pressed={selected === t.topic}
              data-practice={t.needsPractice ? 'true' : 'false'}
              onClick={() => setSelected(selected === t.topic ? null : t.topic)}
              aria-label={`${t.topic}: ${fmtPct(pct)} of marks${t.needsPractice ? ', needs practice' : ''}`}
            >
              <span className="sp-bubble-orb" aria-hidden="true"><strong>{fmtPct(pct)}</strong></span>
              <span className="sp-bubble-label">{t.topic}</span>
            </button>
          );
        })}
      </div>
      {current ? (
        <div className="sp-bubble-detail" aria-live="polite">
          <div className="sp-between">
            <h3>{current.topic}</h3>
            {current.needsPractice ? <span className="sp-pill sp-pill-yellow">Needs practice</span> : <span className="sp-pill sp-pill-green">On track</span>}
          </div>
          <p className="sp-muted sp-small">
            {fmtMarks(current.awardedMarks, current.maximumMarks)} marks across {current.evaluatedAnswers} evaluated answer{current.evaluatedAnswers === 1 ? '' : 's'}.
          </p>
          {onAction && (
            <div><button type="button" className="sp-btn sp-btn-primary sp-btn-sm" onClick={() => onAction(current)}>{actionLabel}</button></div>
          )}
        </div>
      ) : (
        <p className="sp-hint">Select a topic to see its marks. A yellow ring marks topics the system flags for more practice.</p>
      )}
    </div>
  );
}
