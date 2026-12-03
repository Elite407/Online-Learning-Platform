import { authErrorMessage } from '../utils/authError';
import React, { useState, useEffect, useRef } from 'react';
import { ArrowLeft, Eye, EyeOff, GraduationCap, Presentation } from 'lucide-react';
import './auth/auth.css';
import OtpAuthModal from './OtpAuthModal';
import { useAuth } from '../context/AuthContext';
import api, { authAPI } from '../services/api';

// Official Google OAuth 2.0 Web Client ID from Google Cloud Console
const GOOGLE_CLIENT_ID =
  import.meta.env.VITE_GOOGLE_CLIENT_ID ||
  '507577176126-kqjfjqqhsh8fc38gb8t5kpejielav77s.apps.googleusercontent.com';

let gsiInitialized = false;
let gsiCallback = null;

export default function SignInPage({ onNavigateHome, onNavigateDashboard, initialNotice, initialMode = 'signin', initialRole = 'student' }) {
  const { login, register, setSession } = useAuth();

  const googleButton = useRef(null);

  // Navigation & view modes
  const [isSignUp, setIsSignUpState] = useState(initialMode === 'signup');
  // Keep the address in step with the mode so #signin / #signup links and reloads land on the right form.
  const setIsSignUp = (next) => {
    setIsSignUpState(next);
    const target = next ? '#signup' : '#signin';
    if (/^#sign(in|up)$/.test(window.location.hash) && window.location.hash !== target) window.history.replaceState(null, '', target);
  };
  const [isVerifyingSignup, setIsVerifyingSignup] = useState(false);
  const [isForgotPassword, setIsForgotPassword] = useState(false);

  // Form inputs
  const [showPassword, setShowPassword] = useState(false);
  const [email, setEmail] = useState('');
  const [phoneSession, setPhoneSession] = useState(null);
  const [phoneCode, setPhoneCode] = useState('');
  const [phoneNotice, setPhoneNotice] = useState('');
  const [phoneBusy, setPhoneBusy] = useState(false);

  async function signupPhoneRequest(session, verify) {
    setPhoneBusy(true);
    try {
      await api.post('/auth/student-phone/' + (verify ? 'verify-otp' : 'send-otp'),
        verify ? { code: phoneCode } : {}, { headers: { Authorization: 'Bearer ' + session.token } });
      if (verify) finishPhoneSignup(session);
      else setPhoneNotice('We sent a 6-digit code to your mobile number. Enter it below to verify your number.');
    } catch (err) {
      setPhoneNotice(err.response?.data?.message || 'We couldn’t verify your mobile number. Check the code and try again, or skip this step.');
    } finally { setPhoneBusy(false); }
  }

  function finishPhoneSignup(session) {
    setPhoneSession(null);
    setPhoneCode('');
    setSession(session.token, session.user);
    onNavigateDashboard?.();
  }

  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [fullname, setFullname] = useState('');
  const [role, setRole] = useState(initialRole);
  const [expertise, setExpertise] = useState('');
  const [qualification, setQualification] = useState('');
  const [rememberMe, setRememberMe] = useState(true);

  useEffect(() => {
    setPassword('');
    setShowPassword(false);
  }, [isSignUp, isForgotPassword]);

  // Feedback states
  const [isLoading, setIsLoading] = useState(false);
  const [alertMessage, setAlertMessage] = useState(() =>
    initialNotice ? { type: 'info', text: initialNotice } : null
  );
  const [resendCooldown, setResendCooldown] = useState(0);

  const startCooldown = (seconds = 30) => {
    setResendCooldown(seconds);
    const timer = setInterval(() => {
      setResendCooldown((prev) => {
        if (prev <= 1) {
          clearInterval(timer);
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
  };

  // Check for email verification link in URL hash
  useEffect(() => {
    const hash = window.location.hash;
    if (hash && hash.includes('verify-email')) {
      const query = hash.includes('?') ? hash.split('?')[1] : '';
      const params = new URLSearchParams(query);
      const token = params.get('token');
      if (token) {
        setIsLoading(true);
        authAPI
          .verifyEmail(token)
          .then((res) => {
            setAlertMessage({
              type: 'pending_approval',
              text: res.data?.message || 'Email verified successfully! Your instructor account is awaiting administrator approval.'
            });
          })
          .catch((err) => {
            setAlertMessage({
              type: 'error',
              text: err.response?.data?.message || 'Email verification link is invalid or has expired.'
            });
          })
          .finally(() => setIsLoading(false));
      }
    }
  }, []);

  // =========================================================================
  // INITIALIZE GOOGLE IDENTITY SERVICES (OFFICIAL MODERN WEB SDK)
  // =========================================================================
  useEffect(() => {
    gsiCallback = (response) => completeGoogleAuth(response.credential);
    const script = document.querySelector('script[src="https://accounts.google.com/gsi/client"]');
    const render = () => {
      if (!googleButton.current || !window.google?.accounts?.id) return;
      const identity = window.google.accounts.id;
      if (!gsiInitialized) {
        identity.initialize({
          client_id: GOOGLE_CLIENT_ID,
          callback: (response) => gsiCallback?.(response),
        });
        gsiInitialized = true;
      }
      googleButton.current.innerHTML = '';
      identity.renderButton(googleButton.current, { theme: 'outline', size: 'large', shape: 'pill', width: 360, text: isSignUp ? 'signup_with' : 'signin_with' });
    };
    script?.addEventListener('load', render);
    render();
    return () => script?.removeEventListener('load', render);
  }, [isSignUp, isForgotPassword, isVerifyingSignup]);

  const completeGoogleAuth = async (idToken) => {
    setIsLoading(true);
    setAlertMessage(null);

    try {
      const { data } = await authAPI.loginWithGoogle({ idToken });
      localStorage.setItem('olp_token', data.token);
      localStorage.setItem('olp_user', JSON.stringify(data.user));
      if (setSession) setSession(data.token, data.user);

      setAlertMessage({
        type: 'success',
        text: `Connected with Google (${data.user.email})! Welcome, ${data.user.name}.`,
      });

      setTimeout(() => {
        setAlertMessage(null);
        if (onNavigateDashboard) {
          onNavigateDashboard();
        } else if (onNavigateHome) {
          onNavigateHome();
        }
      }, 1200);
    } catch (err) {
      const msg = authErrorMessage(err);
      setAlertMessage({ type: 'error', text: msg });
    } finally {
      setIsLoading(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setIsLoading(true);
    setAlertMessage({
      type: 'info',
      text: isSignUp ? 'Creating your account...' : 'Logging in to your account...'
    });

    try {
      if (isSignUp) {
        const extra = {
          ...(role === 'instructor' ? { expertise, qualification } : {}),
          ...(role === 'student' && phoneNumber.trim() ? { phoneNumber: phoneNumber.trim() } : {}),
        };
        const verifyPhone = role === 'student' && Boolean(phoneNumber.trim());
        const result = await register(fullname, email, password, role, extra, verifyPhone);
        setIsLoading(false);
        if (result.success) {
          if (verifyPhone) {
            setAlertMessage(null);
            setPhoneSession(result);
            await signupPhoneRequest(result, false);
            return;
          }
          if (role === 'instructor') {
            setAlertMessage({
              type: 'pending_approval',
              text: result.message || 'Registration submitted! Your instructor account is awaiting admin approval. Please check your email for the verification link.',
              verificationLink: result.verificationLink
            });
            setTimeout(() => {
              setIsSignUp(false);
            }, 3500);
          } else {
            setAlertMessage({
              type: 'success',
              text: result.message || 'Account created successfully! Redirecting...'
            });
            setTimeout(() => {
              setAlertMessage(null);
              if (onNavigateDashboard) {
                onNavigateDashboard();
              } else if (onNavigateHome) {
                onNavigateHome();
              }
            }, 1200);
          }
        } else {
          setAlertMessage({
            type: 'error',
            text: result.message
          });
        }
      } else {
        const result = await login(email, password);
        setIsLoading(false);
        if (result.success) {
          setAlertMessage({
            type: 'success',
            text: result.message || 'Login successful! Redirecting...'
          });
          setTimeout(() => {
            setAlertMessage(null);
            if (onNavigateDashboard) {
              onNavigateDashboard();
            } else if (onNavigateHome) {
              onNavigateHome();
            }
          }, 1200);
        } else {
          setAlertMessage({
            type: 'error',
            text: result.message
          });
        }
      }
    } catch {
      setIsLoading(false);
      setAlertMessage({
        type: 'error',
        text: 'We cannot complete your request right now. Please try again shortly.'
      });
    }
  };

  const handleOtpSuccess = (token, user) => {
    localStorage.setItem('olp_token', token);
    localStorage.setItem('olp_user', JSON.stringify(user));
    if (setSession) setSession(token, user);

    setAlertMessage({
      type: 'success',
      text: `Welcome to Focotech, ${user.name}! Workspace ready.`,
    });

    setTimeout(() => {
      setAlertMessage(null);
      if (onNavigateDashboard) {
        onNavigateDashboard();
      } else if (onNavigateHome) {
        onNavigateHome();
      }
    }, 1400);
  };

  const mode = isForgotPassword ? 'recover' : phoneSession ? 'phone' : isSignUp ? (role === 'instructor' ? 'teach' : 'join') : 'signin';
  const story = {
    signin: ['Back to', 'it.', 'Your courses, progress and certificates are where you left them.'],
    join: ['Start a', 'folder.', 'Free courses open straight away. Paid ones always show the full price first.'],
    teach: ['Open your', 'classroom.', 'Instructor accounts are reviewed by an admin before your first course goes live.'],
    recover: ['Let’s get', 'you back in.', 'We’ll send a code to your email or mobile number.'],
    phone: ['One last', 'check.', 'Verify your mobile number so you can use it to recover your account.'],
  }[mode];
  const alertTone = alertMessage ? ({ success: 'ok', pending_approval: 'wait', error: 'bad' }[alertMessage.type] || 'info') : null;

  return (
    <div className={`au au-mode-${mode}`}>
      <section className="au-stage" aria-hidden="true">
        <button type="button" className="au-brand" tabIndex={-1} onClick={onNavigateHome}><span className="au-mark">F</span>Focotech</button>
        <p className="au-big"><span>{story[0]}</span><span>{story[1]}</span></p>
        <p className="au-story">{story[2]}</p>
        <div className="au-folders">
          <span className="au-folder au-f-blue"><i />Learn</span>
          <span className="au-folder au-f-yellow"><i />Teach</span>
          <span className="au-folder au-f-green"><i />Verify</span>
        </div>
      </section>

      <main className="au-panel">
        <div className="au-top">
          <button type="button" className="au-brand au-brand-sm" onClick={onNavigateHome}><span className="au-mark">F</span>Focotech</button>
          <button type="button" className="au-back" onClick={onNavigateHome}><ArrowLeft size={16} aria-hidden="true" />Back to home</button>
        </div>

        <div className="au-card">
          {!isForgotPassword && !phoneSession && !isVerifyingSignup && (
            <div className="au-tabs" role="tablist" aria-label="Account">
              <button type="button" role="tab" aria-selected={!isSignUp} className={!isSignUp ? 'is-on' : ''} onClick={() => { setIsSignUp(false); setAlertMessage(null); }}>Sign in</button>
              <button type="button" role="tab" aria-selected={isSignUp} className={isSignUp ? 'is-on' : ''} onClick={() => { setIsSignUp(true); setAlertMessage(null); }}>Create account</button>
            </div>
          )}

          <div className="au-body">
            <h1 className="au-title">{isForgotPassword ? 'Reset your password' : phoneSession ? 'Verify your mobile number' : isSignUp ? (role === 'instructor' ? 'Apply to teach' : 'Create your account') : 'Sign in to Focotech'}</h1>

            {alertMessage && (
              <div role={alertMessage.type === 'error' ? 'alert' : 'status'} className={`au-alert au-alert-${alertTone}`}>
                <span>{alertMessage.text}</span>
                {alertMessage.verificationLink && (
                  <span className="au-alert-link">Development verification link: <a href={alertMessage.verificationLink}>{alertMessage.verificationLink}</a></span>
                )}
              </div>
            )}

            {phoneSession && (
              <form className="au-form" onSubmit={(e) => { e.preventDefault(); signupPhoneRequest(phoneSession, true); }}>
                <p className="au-note">We sent a code to the number ending in {phoneNumber.trim().slice(-4)}.</p>
                <div className="au-field">
                  <label htmlFor="au-sms">6-digit code</label>
                  <input id="au-sms" className="au-input au-code" required autoComplete="one-time-code" inputMode="numeric" pattern="[0-9]{6}" maxLength={6} value={phoneCode} onChange={(e) => setPhoneCode(e.target.value)} />
                </div>
                <button type="submit" disabled={phoneBusy} className="au-go">{phoneBusy ? 'Checking…' : 'Verify mobile number'}</button>
                <div className="au-row">
                  <button type="button" className="au-link" disabled={phoneBusy} onClick={() => signupPhoneRequest(phoneSession, false)}>Send a new code</button>
                  <button type="button" className="au-link" disabled={phoneBusy} onClick={() => finishPhoneSignup(phoneSession)}>Skip for now</button>
                </div>
                {phoneNotice && <p role="status" className="au-note">{phoneNotice}</p>}
              </form>
            )}

            {!phoneSession && !isForgotPassword && !isVerifyingSignup && (
              <>
                <form onSubmit={handleSubmit} className="au-form">
                  {isSignUp && (
                    <fieldset className="au-roles">
                      <legend>I want to</legend>
                      <label className={`au-role ${role === 'student' ? 'is-on' : ''}`}>
                        <input type="radio" name="au-role" value="student" checked={role === 'student'} onChange={() => setRole('student')} />
                        <GraduationCap size={26} aria-hidden="true" /><b>Learn</b><span>Take courses and earn certificates</span>
                      </label>
                      <label className={`au-role ${role === 'instructor' ? 'is-on' : ''}`}>
                        <input type="radio" name="au-role" value="instructor" checked={role === 'instructor'} onChange={() => setRole('instructor')} />
                        <Presentation size={26} aria-hidden="true" /><b>Teach</b><span>Publish courses after admin review</span>
                      </label>
                    </fieldset>
                  )}

                  {isSignUp && (
                    <div className="au-field">
                      <label htmlFor="auth-name">Full name</label>
                      <input id="auth-name" className="au-input" autoComplete="name" type="text" required value={fullname} onChange={(e) => setFullname(e.target.value)} />
                    </div>
                  )}

                  <div className="au-field">
                    <label htmlFor="auth-email">Email</label>
                    <input id="auth-email" className="au-input" autoComplete="username" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@example.com" />
                  </div>

                  {isSignUp && role === 'student' && (
                    <div className="au-field">
                      <label htmlFor="auth-phone">Mobile number <span className="au-opt">optional</span></label>
                      <input id="auth-phone" className="au-input" autoComplete="tel" type="tel" value={phoneNumber} onChange={(e) => setPhoneNumber(e.target.value)} placeholder="+91 98765 43210" aria-describedby="auth-phone-hint" />
                      <span id="auth-phone-hint" className="au-hint">Lets you reset your password by SMS.</span>
                    </div>
                  )}

                  <div className="au-field">
                    <div className="au-label-row">
                      <label htmlFor="auth-password">Password</label>
                      {!isSignUp && <button type="button" className="au-link" onClick={() => { setIsForgotPassword(true); setAlertMessage(null); }}>Forgot password?</button>}
                    </div>
                    <div className="au-pass">
                      <input id="auth-password" className="au-input" autoComplete={isSignUp ? 'new-password' : 'current-password'} type={showPassword ? 'text' : 'password'} required minLength={8} value={password} onChange={(e) => setPassword(e.target.value)} aria-describedby={isSignUp ? 'auth-pass-hint' : undefined} />
                      <button type="button" className="au-eye" onClick={() => setShowPassword(!showPassword)} aria-label={showPassword ? 'Hide password' : 'Show password'}>{showPassword ? <EyeOff size={19} /> : <Eye size={19} />}</button>
                    </div>
                    {isSignUp && <span id="auth-pass-hint" className="au-hint">At least 8 characters.</span>}
                  </div>

                  {isSignUp && role === 'instructor' && (
                    <div className="au-two">
                      <div className="au-field">
                        <label htmlFor="auth-expertise">Main area of expertise</label>
                        <input id="auth-expertise" className="au-input" autoComplete="off" type="text" required value={expertise} onChange={(e) => setExpertise(e.target.value)} placeholder="Web development" />
                      </div>
                      <div className="au-field">
                        <label htmlFor="auth-qualification">Highest qualification</label>
                        <input id="auth-qualification" className="au-input" autoComplete="off" type="text" required value={qualification} onChange={(e) => setQualification(e.target.value)} placeholder="M.Tech, Computer Science" />
                      </div>
                    </div>
                  )}

                  {!isSignUp && (
                    <label className="au-check"><input type="checkbox" checked={rememberMe} onChange={(e) => setRememberMe(e.target.checked)} />Keep me signed in on this device</label>
                  )}

                  <button type="submit" disabled={isLoading} className="au-go">
                    {isLoading ? <span className="au-spin" aria-hidden="true" /> : null}
                    {isLoading ? (isSignUp ? 'Creating account…' : 'Signing in…') : isSignUp ? (role === 'instructor' ? 'Send application' : 'Create account') : 'Sign in'}
                  </button>
                </form>

                <div className="au-or"><span>or</span></div>
                <div className="au-google" ref={googleButton} />

                <p className="au-switch">
                  {isSignUp ? 'Already have an account? ' : 'New to Focotech? '}
                  <button type="button" className="au-link" onClick={() => { setIsSignUp(!isSignUp); setAlertMessage(null); }}>{isSignUp ? 'Sign in' : 'Create an account'}</button>
                </p>
              </>
            )}

            {isSignUp && isVerifyingSignup && (
              <div className="au-otp">
                <OtpAuthModal mode="verify-signup" email={email} onSuccessSession={handleOtpSuccess}
                  onCancel={() => { setIsVerifyingSignup(false); setAlertMessage(null); }}
                  setAlertMessage={setAlertMessage} startCooldown={startCooldown} resendCooldown={resendCooldown} />
              </div>
            )}

            {isForgotPassword && (
              <div className="au-otp">
                <OtpAuthModal mode="forgot-password" email={email} onSuccessSession={handleOtpSuccess}
                  onCancel={() => { setIsForgotPassword(false); setAlertMessage(null); }}
                  setAlertMessage={setAlertMessage} startCooldown={startCooldown} resendCooldown={resendCooldown} />
              </div>
            )}
          </div>
        </div>
        {isSignUp && !phoneSession && <p className="au-fine">By creating an account you agree to the platform’s terms and privacy policy.</p>}
      </main>
    </div>
  );
}
