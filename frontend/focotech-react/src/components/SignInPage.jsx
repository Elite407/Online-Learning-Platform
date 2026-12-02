import { authErrorMessage } from '../utils/authError';
import React, { useState, useEffect, useRef } from 'react';
import EarthCanvas from './EarthCanvas';
import OtpAuthModal from './OtpAuthModal';
import { useAuth } from '../context/AuthContext';
import api, { authAPI } from '../services/api';

// Must match GOOGLE_CLIENT_ID on the backend. Keeping this deployment-specific
// prevents a preview or production build from silently using the wrong audience.
const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim();

export default function SignInPage({ onNavigateHome, onNavigateDashboard, initialNotice }) {
  const { login, register, setSession } = useAuth();

  const googleButton = useRef(null);

  // Navigation & view modes
  const [isSignUp, setIsSignUp] = useState(false);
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
  const [role, setRole] = useState('student');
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
    const script = document.querySelector('script[src="https://accounts.google.com/gsi/client"]');
    const render = () => {
      if (!googleButton.current || !window.google?.accounts?.id) return;
      if (!GOOGLE_CLIENT_ID) {
        setAlertMessage({
          type: 'error',
          text: 'Google sign-in is not configured for this deployment.',
        });
        return;
      }
      const identity = window.google.accounts.id;
      identity.initialize({
        client_id: GOOGLE_CLIENT_ID,
        callback: response => completeGoogleAuth(response.credential),
      });
      identity.renderButton(googleButton.current, { theme: 'outline', size: 'large' });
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

  return (
    <div className="min-h-screen w-full flex flex-col bg-white font-body-md text-on-surface antialiased selection:bg-primary-container selection:text-on-primary">
      {/* Top Accent Line matching theme */}
      <div className="h-1 w-full bg-gradient-to-r from-primary via-primary-container to-secondary-container shrink-0" />

      {/* Main Split Screen Container */}
      <div className="flex-1 w-full grid grid-cols-1 lg:grid-cols-12 min-h-[calc(100vh-4px)]">
        {/* =========================================================================
            LEFT PANEL: Dark Ambient 3D Rotating Earth matching HackerRank design
            ========================================================================= */}
        <div className="lg:col-span-6 bg-[#0c0a09] text-white relative flex flex-col justify-between p-8 sm:p-12 lg:p-16 overflow-hidden min-h-[460px] lg:min-h-full">
          <EarthCanvas />

          <div className="relative z-10 flex items-center justify-between">
            <button
              type="button"
              onClick={onNavigateHome}
              className="flex items-center gap-2 group cursor-pointer focus:outline-none"
            >
              <div className="flex items-center gap-1">
                <div className="w-5 h-7 rounded-[3px] bg-primary-container flex items-center justify-center font-bold text-white text-xs shadow-md group-hover:scale-105 transition-transform">
                  F
                </div>
                <div className="w-1.5 h-7 rounded-[3px] bg-secondary-container" />
              </div>
              <span className="font-headline-md text-xl sm:text-2xl text-white font-bold tracking-tight ml-1 group-hover:text-primary-container transition-colors">
                Focotech
              </span>
            </button>

            <button
              type="button"
              onClick={onNavigateHome}
              className="lg:hidden text-white/70 hover:text-white flex items-center gap-1 text-xs sm:text-sm font-semibold transition-colors"
            >
              <span>Back</span>
              <span className="material-symbols-outlined text-[16px]">arrow_forward</span>
            </button>
          </div>

          <div className="relative z-10 mt-auto pt-16 flex flex-col gap-2 max-w-md">
            <span className="text-white/80 font-normal text-base sm:text-lg">
              Welcome to
            </span>
            <h1 className="font-headline-xl text-3xl sm:text-4xl lg:text-5xl font-extrabold text-white tracking-tight leading-tight">
              Focotech Community
            </h1>
            <p className="text-white/60 text-sm sm:text-base pt-1">
              Home to 120,000+ developers &amp; designers worldwide
            </p>
            <div className="pt-1">
              <button
                type="button"
                onClick={onNavigateHome}
                className="text-primary-container hover:text-secondary-container font-medium text-sm transition-colors hover:underline flex items-center gap-1 group cursor-pointer"
              >
                <span>Know more</span>
                <span className="material-symbols-outlined text-[14px] group-hover:translate-x-0.5 transition-transform">
                  arrow_forward
                </span>
              </button>
            </div>
          </div>
        </div>

        {/* =========================================================================
            RIGHT PANEL: Clean Login / Sign Up Form
            ========================================================================= */}
        <div className="lg:col-span-6 bg-white flex flex-col justify-center px-6 sm:px-12 lg:px-20 py-12 relative">
          {/* Top Return Link */}
          <div className="absolute top-8 right-8 hidden lg:flex items-center">
            <button
              type="button"
              onClick={onNavigateHome}
              className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-md hover:bg-neutral-100 text-neutral-600 hover:text-neutral-900 text-xs font-semibold transition-all duration-200 cursor-pointer"
            >
              <span className="material-symbols-outlined text-[16px]">arrow_back</span>
              <span>Back to Campus</span>
            </button>
          </div>

          <div className="w-full max-w-[420px] mx-auto flex flex-col gap-6">
            {/* Form Headers */}
            <div className="flex flex-col">
              <span className="text-neutral-700 font-semibold text-lg sm:text-xl">
                {isForgotPassword ? 'Account recovery' : isSignUp ? 'Create your profile' : 'Welcome back!'}
              </span>
              <h2 className="text-neutral-900 font-bold text-2xl sm:text-3xl tracking-tight mt-0.5">
                {isForgotPassword ? 'Reset your password' : isSignUp ? 'Sign up for Focotech' : 'Login to your account'}
              </h2>
              <p className="text-neutral-500 text-xs sm:text-sm mt-1.5">
                {isForgotPassword ? 'Use your registered email or mobile number to receive a reset code.' : isSignUp
                  ? 'Join 120,000+ builders mastering real-world software.'
                  : "It's nice to see you again. Ready to code?"}
              </p>
            </div>

            {/* Alert Banner */}
            {alertMessage && (
              <div role={alertMessage.type === 'error' ? 'alert' : 'status'}
                className={`p-3 rounded-md text-xs sm:text-sm font-medium flex flex-col gap-1 transition-all animate-fadeIn ${
                  alertMessage.type === 'success'
                    ? 'bg-emerald-50 text-emerald-800 border border-emerald-200'
                    : alertMessage.type === 'pending_approval'
                      ? 'bg-amber-50 text-amber-900 border border-amber-300'
                      : alertMessage.type === 'error'
                        ? 'bg-rose-50 text-rose-800 border border-rose-200'
                        : 'bg-primary-fixed/60 text-on-primary-fixed border border-primary-fixed'
                }`}
              >
                <div className="flex items-center gap-2">
                  <span className="material-symbols-outlined text-[18px]">
                    {alertMessage.type === 'success'
                      ? 'check_circle'
                      : alertMessage.type === 'pending_approval'
                        ? 'hourglass_top'
                        : alertMessage.type === 'error'
                          ? 'error'
                          : 'info'}
                  </span>
                  <span>{alertMessage.text}</span>
                </div>
                {alertMessage.verificationLink && (
                  <div className="mt-1 pt-1 border-t border-amber-200 text-xs">
                    <span className="font-semibold">Simulated Verification Link: </span>
                    <a
                      href={alertMessage.verificationLink}
                      className="underline break-all text-amber-950 font-mono hover:text-black"
                    >
                      {alertMessage.verificationLink}
                    </a>
                  </div>
                )}
              </div>
            )}

            {/* ===================================================================
                VIEW A: CREDENTIALS LOGIN & SIGN UP FORM
                =================================================================== */}
            {phoneSession && (
              <form className="grid gap-3" onSubmit={e => { e.preventDefault(); signupPhoneRequest(phoneSession, true); }}>
                <h2 className="font-semibold">Verify your mobile number</h2>
                <p>Verify the number ending in {phoneNumber.trim().slice(-4)} to use it for password recovery.</p>
                <label>6-digit SMS code
                  <input className="block w-full rounded border p-2" required autoComplete="one-time-code"
                    inputMode="numeric" pattern="[0-9]{6}" maxLength={6} value={phoneCode} onChange={e => setPhoneCode(e.target.value)} />
                </label>
                <button disabled={phoneBusy} className="rounded bg-neutral-900 p-2 text-white">Verify mobile number</button>
                <button type="button" disabled={phoneBusy} onClick={() => signupPhoneRequest(phoneSession, false)}>Resend SMS code</button>
                <button type="button" disabled={phoneBusy} onClick={() => finishPhoneSignup(phoneSession)}>Skip and continue</button>
                <p role="status">{phoneNotice}</p>
              </form>
            )}
            {!phoneSession && !isForgotPassword && !isVerifyingSignup && (
              <>
                {/* Form Inputs & Submit */}
                <form onSubmit={handleSubmit} className="flex flex-col gap-3.5">
                  {/* Role selection when signing up */}
                  {isSignUp && (
                    <div className="flex flex-col gap-1.5 animate-fadeIn">
                      <label className="text-xs font-semibold text-neutral-600">Register as:</label>
                      <div className="grid grid-cols-2 gap-2 p-1 bg-neutral-100 rounded-lg">
                        <button
                          type="button"
                          onClick={() => setRole('student')}
                          className={`py-1.5 px-3 rounded-md text-xs font-semibold transition-all cursor-pointer ${
                            role === 'student'
                              ? 'bg-white text-neutral-900 shadow-xs'
                              : 'text-neutral-500 hover:text-neutral-800'
                          }`}
                        >
                          🎓 Student
                        </button>
                        <button
                          type="button"
                          onClick={() => setRole('instructor')}
                          className={`py-1.5 px-3 rounded-md text-xs font-semibold transition-all cursor-pointer ${
                            role === 'instructor'
                              ? 'bg-white text-neutral-900 shadow-xs'
                              : 'text-neutral-500 hover:text-neutral-800'
                          }`}
                        >
                          👨‍🏫 Instructor
                        </button>
                      </div>
                    </div>
                  )}

                  {/* Optional Name for Sign Up */}
                  {isSignUp && (
                    <div className="animate-fadeIn">
                      <label htmlFor="auth-name" className="block mb-1 text-sm font-medium text-neutral-700">Full name</label>
                      <input id="auth-name" autoComplete="name"
                        type="text"
                        required
                        value={fullname}
                        onChange={(e) => setFullname(e.target.value)}
                        placeholder="Your full name"
                        className="w-full px-3.5 py-2.5 rounded-md border border-neutral-300 bg-white text-neutral-900 placeholder:text-neutral-400 focus:outline-none focus:border-neutral-500 focus:ring-1 focus:ring-neutral-500 text-sm transition-all"
                      />
                    </div>
                  )}

                  <div>
                    <label htmlFor="auth-email" className="block mb-1 text-sm font-medium text-neutral-700">Email address</label>
                      <input id="auth-email" autoComplete="username"
                      type="email"
                      required
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      placeholder="Email address"
                      className="w-full px-3.5 py-2.5 rounded-md border border-neutral-300 bg-white text-neutral-900 placeholder:text-neutral-400 focus:outline-none focus:border-neutral-500 focus:ring-1 focus:ring-neutral-500 text-sm transition-all"
                    />
                  </div>

                  {/* Optional Mobile Number for Sign Up (used for Mobile OTP password recovery) */}
                  {isSignUp && role === 'student' && (
                    <div className="animate-fadeIn">
                      <label htmlFor="auth-phone" className="block mb-1 text-sm font-medium text-neutral-700">
                        Mobile number <span className="text-neutral-400 font-normal">(optional, for SMS OTP recovery)</span>
                      </label>
                      <input id="auth-phone" autoComplete="tel"
                        type="tel"
                        value={phoneNumber}
                        onChange={(e) => setPhoneNumber(e.target.value)}
                        placeholder="e.g. +919876543210"
                        className="w-full px-3.5 py-2.5 rounded-md border border-neutral-300 bg-white text-neutral-900 placeholder:text-neutral-400 focus:outline-none focus:border-neutral-500 focus:ring-1 focus:ring-neutral-500 text-sm transition-all"
                      />
                    </div>
                  )}

                  {/* Password Input with show/hide toggle */}
                  <label htmlFor="auth-password" className="text-sm font-medium text-neutral-700 -mb-2">Password</label>
                  <div className="relative">
                    <input
                      id="auth-password" autoComplete={isSignUp ? 'new-password' : 'current-password'}
                      type={showPassword ? 'text' : 'password'}
                      required
                      minLength={8}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder={isSignUp ? "Password (min 8 characters)" : "Your password"}
                      className="w-full pl-3.5 pr-10 py-2.5 rounded-md border border-neutral-300 bg-white text-neutral-900 placeholder:text-neutral-400 focus:outline-none focus:border-neutral-500 focus:ring-1 focus:ring-neutral-500 text-sm transition-all"
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword(!showPassword)}
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-neutral-400 hover:text-neutral-700 transition-colors focus:outline-none p-0.5"
                      aria-label={showPassword ? 'Hide password' : 'Show password'}
                    >
                      <span className="material-symbols-outlined text-[19px]">
                        {showPassword ? 'visibility_off' : 'visibility'}
                      </span>
                    </button>
                  </div>

                  {/* FR-I01: Instructor specific registration fields */}
                  {isSignUp && role === 'instructor' && (
                    <>
                      <div className="animate-fadeIn">
                        <label htmlFor="auth-expertise" className="block mb-1 text-sm font-medium text-neutral-700">Primary expertise</label>
                      <input id="auth-expertise" autoComplete="off"
                          type="text"
                          required
                          value={expertise}
                          onChange={(e) => setExpertise(e.target.value)}
                          placeholder="Primary expertise (e.g. Distributed Systems, AI, Web)"
                          className="w-full px-3.5 py-2.5 rounded-md border border-neutral-300 bg-white text-neutral-900 placeholder:text-neutral-400 focus:outline-none focus:border-neutral-500 focus:ring-1 focus:ring-neutral-500 text-sm transition-all"
                        />
                      </div>
                      <div className="animate-fadeIn">
                        <label htmlFor="auth-qualification" className="block mb-1 text-sm font-medium text-neutral-700">Highest qualification</label>
                      <input id="auth-qualification" autoComplete="off"
                          type="text"
                          required
                          value={qualification}
                          onChange={(e) => setQualification(e.target.value)}
                          placeholder="Highest qualification (e.g. Ph.D. in CS, M.Tech, Lead Architect)"
                          className="w-full px-3.5 py-2.5 rounded-md border border-neutral-300 bg-white text-neutral-900 placeholder:text-neutral-400 focus:outline-none focus:border-neutral-500 focus:ring-1 focus:ring-neutral-500 text-sm transition-all"
                        />
                      </div>
                    </>
                  )}

                  {/* Primary Action Button */}
                  <button
                    type="submit"
                    disabled={isLoading}
                    className="w-full mt-1 py-2.5 px-4 rounded-md bg-primary-container hover:bg-secondary-container text-white font-medium text-sm shadow-xs hover:shadow-md transition-all duration-200 active:scale-[0.99] flex items-center justify-center gap-2 cursor-pointer disabled:opacity-75"
                  >
                    {isLoading ? (
                      <div className="w-4 h-4 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                    ) : (
                      <span>
                        {isSignUp
                          ? (role === 'instructor' ? 'Submit Instructor Registration' : 'Sign Up')
                          : 'Log In'}
                      </span>
                    )}
                  </button>

                  <div className="flex items-center justify-between text-xs sm:text-sm pt-1">
                    <label className="flex items-center gap-2 cursor-pointer select-none">
                      <input
                        type="checkbox"
                        checked={rememberMe}
                        onChange={(e) => setRememberMe(e.target.checked)}
                        className="w-3.5 h-3.5 rounded border-neutral-300 text-neutral-900 focus:ring-neutral-900 accent-neutral-900 cursor-pointer"
                      />
                      <span className="text-neutral-700">Remember me</span>
                    </label>

                    {!isSignUp && (
                      <button
                        type="button"
                        onClick={() => {
                          setIsForgotPassword(true);
                          setAlertMessage(null);
                        }}
                        className="text-[#0066cc] hover:underline font-normal text-xs sm:text-sm cursor-pointer"
                      >
                        Forgot password?
                      </button>
                    )}
                  </div>
                </form>

                <div className="relative flex items-center my-0.5">
                  <div className="flex-grow border-t border-neutral-200" />
                  <span className="px-3 text-xs text-neutral-400 bg-white">or</span>
                  <div className="flex-grow border-t border-neutral-200" />
                </div>

                {/* Google Sign-In Button */}
                <div ref={googleButton} />

                <div className="pt-2 text-center text-xs sm:text-sm text-neutral-600">
                  {isSignUp ? (
                    <span>
                      Already have an account?{' '}
                      <button
                        type="button"
                        onClick={() => {
                          setIsSignUp(false);
                          setAlertMessage(null);
                        }}
                        className="text-[#0066cc] hover:underline font-normal cursor-pointer"
                      >
                        Log In
                      </button>
                    </span>
                  ) : (
                    <span>
                      Don't have an account?{' '}
                      <button
                        type="button"
                        onClick={() => {
                          setIsSignUp(true);
                          setAlertMessage(null);
                        }}
                        className="text-[#0066cc] hover:underline font-normal cursor-pointer"
                      >
                        Sign up
                      </button>
                    </span>
                  )}
                </div>
              </>
            )}

            {/* ===================================================================
                VIEW B & C: DELEGATED TO PERSON 2 (OtpAuthModal)
                =================================================================== */}
            {isSignUp && isVerifyingSignup && (
              <OtpAuthModal
                mode="verify-signup"
                email={email}
                onSuccessSession={handleOtpSuccess}
                onCancel={() => {
                  setIsVerifyingSignup(false);
                  setAlertMessage(null);
                }}
                setAlertMessage={setAlertMessage}
                startCooldown={startCooldown}
                resendCooldown={resendCooldown}
              />
            )}

            {isForgotPassword && (
              <OtpAuthModal
                mode="forgot-password"
                email={email}
                onSuccessSession={handleOtpSuccess}
                onCancel={() => {
                  setIsForgotPassword(false);
                  setAlertMessage(null);
                }}
                setAlertMessage={setAlertMessage}
                startCooldown={startCooldown}
                resendCooldown={resendCooldown}
              />
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

