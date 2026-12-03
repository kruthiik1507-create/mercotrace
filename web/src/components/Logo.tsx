import clsx from 'clsx';

/** Twin-peak mark used across the app (stroke uses currentColor). */
export function LogoMark({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 48 32" fill="none" className={clsx('h-auto', className)} aria-hidden>
      <path
        d="M3 28 L17 8 L25 19 L31 11 L45 28 Z M11 28 L17 20 L23 28"
        stroke="currentColor"
        strokeWidth="3.4"
        strokeLinejoin="round"
        strokeLinecap="round"
      />
    </svg>
  );
}

export const APP_NAME = (import.meta.env.VITE_APP_NAME as string | undefined) || 'Mercotrace';
export const APP_VERSION = '1.0.0';
