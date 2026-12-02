import { authErrorMessage } from '../utils/authError';
import React, { useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';
import api from '../services/api';

/**
 * OTP Verification & Password Recovery Module.
 */
export default function OtpAuthModal({
  mode, // 'verify-signup' | 'forgot-password'
  email,
  onSuccessSession, // callback with (token, user)
  onCancel,
  setAlertMessage,
  startCooldown,
  resendCooldown,
}) {
  // Common states
  const [isLoading, setIsLoading] = useState(false);

  // Sign up verification state
  const [signupOtpCode, setSignupOtpCode] = useState('');

  // Password reset states
  const [resetEmail, setResetEmail] = useState(email || '');
  const [resetOtpSent, setResetOtpSent] = useState(false);
  const [resetOtpCode, setResetOtpCode] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showNewPassword, setShowNewPassword] = useState(false);

  // =========================================================================
  // SIGN UP STEP 2: VERIFY REGISTRATION OTP
  // =========================================================================
  const handleVerifySignupOtp = async (e) => {
    e.preventDefault();
    if (signupOtpCode.trim().length !== 6) {
      setAlertMessage({ type: 'error', text: 'Please enter the 6-digit verification code.' });
      return;
    }

    setIsLoading(true);
    setAlertMessage(null);

    try {
      const data = await api.verifyRegistrationOtp(email.trim(), signupOtpCode.trim());
      if (onSuccessSession) {
        onSuccessSession(data.token, data.user);
      }
    } catch (err) {
      const msg = authErrorMessage(err);
      setAlertMessage({ type: 'error', text: msg });
    } finally {
      setIsLoading(false);
    }
  };

  const handleResendSignupOtp = async () => {
    if (resendCooldown > 0) return;
    setIsLoading(true);
    setAlertMessage(null);

    try {
      const res = await api.resendRegistrationOtp(email.trim());
      startCooldown(15);
      setAlertMessage(null);
    } catch (err) {
      const msg = authErrorMessage(err);
      setAlertMessage({ type: 'error', text: msg });
    } finally {
      setIsLoading(false);
    }
  };

  // =========================================================================
  // FORGOT PASSWORD FLOW (EMAIL OTP RESET)
  // =========================================================================
  const handleSendResetOtp = async (e) => {
    e.preventDefault();
    const targetEmail = resetEmail.trim();
    if (!targetEmail) {
      setAlertMessage({ type: 'error', text: 'Please enter your registered email address.' });
      return;
    }

    setIsLoading(true);
    setAlertMessage(null);

    try {
      const res = await api.sendPasswordResetOtp(targetEmail);
      setResetOtpSent(true);
      startCooldown(15);
      setAlertMessage(null);
    } catch (err) {
      const msg = authErrorMessage(err);
      setAlertMessage({ type: 'error', text: msg });
    } finally {
      setIsLoading(false);
    }
  };

  const handleResetPassword = async (e) => {
    e.preventDefault();
    const targetEmail = resetEmail.trim();
    if (newPassword.length < 8) {
      setAlertMessage({ type: 'error', text: 'New password must be at least 8 characters.' });
      return;
    }

    if (newPassword !== confirmPassword) {
      setAlertMessage({ type: 'error', text: 'New password and confirmation do not match.' });
      return;
    }

    setIsLoading(true);
    setAlertMessage(null);

    try {
      const res = await api.resetPasswordWithOtp(targetEmail, resetOtpCode.trim(), newPassword, confirmPassword);
      setAlertMessage({
        type: 'success',
        text: res.message || 'Password reset successfully! You can now log in.',
      });

      setTimeout(() => {
        if (onCancel) onCancel();
      }, 1600);
    } catch (err) {
      const msg = authErrorMessage(err);
      setAlertMessage({ type: 'error', text: msg });
    } finally {
      setIsLoading(false);
    }
  };

  // Styled by ./auth/auth.css (.au scope); rendered inside SignInPage.
  const spinner = <span className="au-spin" aria-hidden="true" />;

  // ── VIEW 1: SIGN UP EMAIL OTP VERIFICATION ─────────────────────────────────
  if (mode === 'verify-signup') {
    return (
      <form onSubmit={handleVerifySignupOtp} className="au-form">
        <p className="au-note">We sent a 6-digit code to <strong>{email}</strong>.</p>
        <div className="au-field">
          <label htmlFor="signup-code">Verification code</label>
          <input id="signup-code" className="au-input au-code" autoComplete="one-time-code" inputMode="numeric" type="text" maxLength="6" required autoFocus
            value={signupOtpCode} onChange={(e) => setSignupOtpCode(e.target.value.replace(/\D/g, ''))} />
        </div>
        <button type="submit" className="au-go" disabled={isLoading || signupOtpCode.length !== 6}>{isLoading ? spinner : null}{isLoading ? 'Checking…' : 'Verify and continue'}</button>
        <div className="au-row">
          <button type="button" className="au-link" onClick={onCancel}>Edit my details</button>
          <button type="button" className="au-link" onClick={handleResendSignupOtp} disabled={isLoading || resendCooldown > 0}>{resendCooldown > 0 ? `Send a new code in ${resendCooldown}s` : 'Send a new code'}</button>
        </div>
      </form>
    );
  }

  // ── VIEW 2: FORGOT PASSWORD (EMAIL OTP AUTHENTICATION) ───────────────────────
  return (
    <div className="au-form">
      {!resetOtpSent ? (
        <form onSubmit={handleSendResetOtp} className="au-form">
          <div className="au-field">
            <label htmlFor="reset-email">Email you signed up with</label>
            <input id="reset-email" className="au-input" autoComplete="email" type="email" required autoFocus value={resetEmail} onChange={(e) => setResetEmail(e.target.value)} placeholder="you@example.com" />
          </div>
          <button type="submit" className="au-go" disabled={isLoading || !resetEmail.trim()}>{isLoading ? spinner : null}{isLoading ? 'Sending…' : 'Send reset code'}</button>
        </form>
      ) : (
        <form onSubmit={handleResetPassword} className="au-form">
          <p className="au-note">We sent a 6-digit code to <strong>{resetEmail}</strong>.</p>
          <div className="au-field">
            <label htmlFor="reset-code">Reset code</label>
            <input id="reset-code" className="au-input au-code" autoComplete="one-time-code" inputMode="numeric" type="text" maxLength="6" required autoFocus
              value={resetOtpCode} onChange={(e) => setResetOtpCode(e.target.value.replace(/\D/g, ''))} />
          </div>
          <div className="au-field">
            <label htmlFor="reset-password">New password</label>
            <div className="au-pass">
              <input id="reset-password" className="au-input" autoComplete="new-password" type={showNewPassword ? 'text' : 'password'} required minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} aria-describedby="reset-password-hint" />
              <button type="button" className="au-eye" onClick={() => setShowNewPassword(!showNewPassword)} aria-label={showNewPassword ? 'Hide password' : 'Show password'}>{showNewPassword ? <EyeOff size={19} /> : <Eye size={19} />}</button>
            </div>
            <span id="reset-password-hint" className="au-hint">At least 8 characters.</span>
          </div>
          <div className="au-field">
            <label htmlFor="reset-confirm">Confirm new password</label>
            <input id="reset-confirm" className="au-input" autoComplete="new-password" type="password" required minLength={8} value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)} />
          </div>
          <button type="submit" className="au-go" disabled={isLoading || resetOtpCode.length !== 6}>{isLoading ? spinner : null}{isLoading ? 'Saving…' : 'Set new password'}</button>
          <button type="button" className="au-link" onClick={handleSendResetOtp} disabled={isLoading || resendCooldown > 0} style={{ justifySelf: 'start' }}>{resendCooldown > 0 ? `Send a new code in ${resendCooldown}s` : 'Send a new code'}</button>
        </form>
      )}
      <p className="au-switch"><button type="button" className="au-link" onClick={onCancel}>Back to sign in</button></p>
    </div>
  );
}
