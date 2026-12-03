import clsx from 'clsx';
import { ArrowRight, Eye, EyeOff, Loader2, Lock, Moon, Sun, TriangleAlert, UserRound } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { APP_NAME, APP_VERSION, LogoMark } from '../components/Logo';
import { useTheme } from '../hooks/useTheme';
import { ApiError } from '../lib/api';

/*
 * Background: drop a photo at web/public/login-bg.jpg (e.g. your mandi photo) and it is used
 * automatically under the purple overlay. Without it, the gradient below is shown.
 */
const BG = [
  'linear-gradient(115deg, rgba(64,58,170,0.80) 0%, rgba(98,90,214,0.62) 45%, rgba(126,74,200,0.78) 100%)',
  "url('/login-bg.jpg')",
  'radial-gradient(1200px 600px at 15% 85%, #8b6fe8 0%, transparent 60%)',
  'radial-gradient(900px 500px at 85% 15%, #6f8ff0 0%, transparent 60%)',
  'linear-gradient(135deg, #3b3a96 0%, #5a55c8 50%, #6a3fb0 100%)',
].join(',');

export default function LoginPage() {
  const { status, login } = useAuth();
  const loc = useLocation();
  const { dark, toggle } = useTheme();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [show, setShow] = useState(false);
  const [touched, setTouched] = useState({ u: false, p: false });
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  if (status === 'authed') {
    const to = (loc.state as { from?: string } | null)?.from ?? '/';
    return <Navigate to={to} replace />;
  }

  const uErr = !username.trim() ? 'Username is required' : null;
  const pErr = !password ? 'Password is required' : null;

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setTouched({ u: true, p: true });
    setError(null);
    if (uErr || pErr) return;
    setLoading(true);
    try {
      await login(username.trim(), password);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.');
      setPassword('');
    } finally {
      setLoading(false);
    }
  };

  const fieldBox =
    'flex h-[52px] items-center gap-3 rounded-xl bg-white/90 px-4 ring-1 transition focus-within:bg-white focus-within:ring-4 dark:bg-white/85';

  return (
    <div
      className="relative min-h-[100dvh] w-full overflow-hidden bg-cover bg-center text-white"
      style={{ backgroundImage: BG }}
    >
      <div className="absolute right-4 top-4 flex items-center gap-2 sm:right-6 sm:top-5">
        <span className="rounded-full border border-white/40 bg-white/10 px-2.5 py-0.5 text-[11px] font-semibold backdrop-blur">
          v{APP_VERSION}
        </span>
        <button
          onClick={toggle}
          aria-label={dark ? 'Switch to light mode' : 'Switch to dark mode'}
          className="flex h-10 w-10 items-center justify-center rounded-full bg-white/15 ring-1 ring-white/30 backdrop-blur transition hover:bg-white/25"
        >
          {dark ? <Sun className="h-[18px] w-[18px]" /> : <Moon className="h-[18px] w-[18px]" />}
        </button>
      </div>

      <div className="mx-auto flex min-h-[100dvh] max-w-[1400px] flex-col-reverse lg:flex-row lg:items-stretch">
        {/* Brand block (bottom-left on desktop, below the form on mobile) */}
        <div className="flex flex-1 flex-col justify-end px-6 pb-10 pt-6 sm:px-10 lg:pb-14">
          <div className="flex items-center gap-3">
            <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-white/15 ring-1 ring-white/30 backdrop-blur">
              <LogoMark className="w-7 text-white" />
            </div>
            <span className="text-[26px] font-bold tracking-tight">{APP_NAME}</span>
          </div>
          <h2 className="mt-5 max-w-md text-[28px] font-bold leading-[1.2] sm:text-[34px]">
            Smart Commodity
            <br />
            Trading Platform
          </h2>
          <p className="mt-3 max-w-md text-[15px] leading-relaxed text-white/75 sm:text-[17px]">
            Digitize your mandi operations — arrivals, auctions, billing &amp; settlements in one place.
          </p>
        </div>

        {/* Sign-in card */}
        <div className="flex flex-1 items-center justify-center px-5 pb-4 pt-20 sm:px-8 lg:justify-end lg:pr-[12%] lg:pt-0">
          <form onSubmit={submit} noValidate className="w-full max-w-[370px]">
            <div className="mx-auto flex h-[88px] w-[88px] items-center justify-center rounded-[22px] bg-white/15 shadow-xl ring-1 ring-white/35 backdrop-blur-md">
              <LogoMark className="w-11 text-white" />
            </div>
            <h1 className="mt-6 text-center text-[28px] font-bold">Welcome Back</h1>
            <p className="mt-1 text-center text-[15px] text-white/75">Sign in to your {APP_NAME} account</p>

            {error && (
              <div role="alert" className="mt-6 flex items-start gap-2 rounded-xl bg-rose-500/20 px-3.5 py-3 text-sm font-medium ring-1 ring-rose-200/40">
                <TriangleAlert className="mt-0.5 h-4 w-4 shrink-0" />
                {error}
              </div>
            )}

            <div className="mt-6 space-y-4">
              <div>
                <label htmlFor="username" className="sr-only">Username</label>
                <div className={clsx(fieldBox, touched.u && uErr ? 'ring-rose-300 focus-within:ring-rose-300/50' : 'ring-white/40 focus-within:ring-white/40')}>
                  <UserRound className="h-[18px] w-[18px] text-brand-400" aria-hidden />
                  <input
                    id="username"
                    autoComplete="username"
                    autoCapitalize="none"
                    spellCheck={false}
                    placeholder="Username"
                    value={username}
                    maxLength={40}
                    onChange={(e) => setUsername(e.target.value)}
                    onBlur={() => setTouched((t) => ({ ...t, u: true }))}
                    aria-invalid={!!(touched.u && uErr)}
                    aria-describedby="username-err"
                    className="h-full flex-1 bg-transparent text-[15px] text-ink placeholder:text-brand-300 focus:outline-none"
                  />
                </div>
                {touched.u && uErr && <p id="username-err" className="mt-1.5 text-xs text-white/85">{uErr}</p>}
              </div>

              <div>
                <label htmlFor="password" className="sr-only">Password</label>
                <div className={clsx(fieldBox, touched.p && pErr ? 'ring-rose-300 focus-within:ring-rose-300/50' : 'ring-white/40 focus-within:ring-white/40')}>
                  <Lock className="h-[18px] w-[18px] text-brand-400" aria-hidden />
                  <input
                    id="password"
                    type={show ? 'text' : 'password'}
                    autoComplete="current-password"
                    placeholder="Password"
                    value={password}
                    maxLength={128}
                    onChange={(e) => setPassword(e.target.value)}
                    onBlur={() => setTouched((t) => ({ ...t, p: true }))}
                    aria-invalid={!!(touched.p && pErr)}
                    aria-describedby="password-err"
                    className="h-full flex-1 bg-transparent text-[15px] text-ink placeholder:text-brand-300 focus:outline-none"
                  />
                  <button
                    type="button"
                    onClick={() => setShow((s) => !s)}
                    aria-label={show ? 'Hide password' : 'Show password'}
                    aria-pressed={show}
                    className="rounded-lg p-1 text-brand-400 transition hover:text-brand-600"
                  >
                    {show ? <EyeOff className="h-[18px] w-[18px]" /> : <Eye className="h-[18px] w-[18px]" />}
                  </button>
                </div>
                {touched.p && pErr && <p id="password-err" className="mt-1.5 text-xs text-white/85">{pErr}</p>}
              </div>
            </div>

            <button
              type="submit"
              disabled={loading}
              className="mt-6 flex h-[54px] w-full items-center justify-center gap-2 rounded-xl bg-white/85 text-[17px] font-semibold text-brand-600 shadow-lg ring-1 ring-white/50 transition hover:bg-white disabled:cursor-wait disabled:opacity-80"
            >
              {loading ? (
                <>
                  <Loader2 className="h-5 w-5 animate-spin" /> Signing in…
                </>
              ) : (
                <>
                  Sign In <ArrowRight className="h-[18px] w-[18px]" />
                </>
              )}
            </button>
            <p className="mt-5 text-center text-xs text-white/65">
              Accounts are created by your administrator.
            </p>
          </form>
        </div>
      </div>
    </div>
  );
}
