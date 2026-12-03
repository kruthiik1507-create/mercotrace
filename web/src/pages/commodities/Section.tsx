import clsx from 'clsx';
import type { ReactNode } from 'react';

export type Tone = 'blue' | 'amber' | 'gray' | 'green' | 'slate' | 'purple' | 'orange' | 'sky' | 'rose' | 'plain';

/** Colours sampled from the reference screenshots. */
export const tones: Record<Tone, { box: string; label: string; dot: string; sub: string; note: string; input: string }> = {
  blue: {
    box: 'bg-[#f1f5ff] border-[#dbe5fd] dark:bg-blue-500/[0.07] dark:border-blue-400/20',
    label: 'text-[#3d63dd] dark:text-blue-300', dot: 'bg-[#4f7bf0]', sub: 'text-[#6b7bb5] dark:text-blue-200/70',
    note: 'bg-[#e3ebff] text-[#3d55a8] dark:bg-blue-500/10 dark:text-blue-200',
    input: 'border-[#d8e2fb] focus:border-[#7d9cf5] focus:ring-[#e1e9ff] dark:border-blue-400/25',
  },
  amber: {
    box: 'bg-gradient-to-r from-[#fffaf0] to-[#fff6ec] border-[#fbe3b4] dark:from-amber-500/[0.07] dark:to-amber-500/[0.05] dark:border-amber-400/20',
    label: 'text-[#b4610d] dark:text-amber-300', dot: 'bg-[#f0a12b]', sub: 'text-[#c08a3e] dark:text-amber-200/70',
    note: 'bg-[#fdf0cd] text-[#8a5a12] dark:bg-amber-500/10 dark:text-amber-200',
    input: 'border-[#f6dca8] focus:border-[#efb459] focus:ring-[#fdf0d5] dark:border-amber-400/25',
  },
  gray: {
    box: 'bg-[#f4f5f8] border-[#e8eaf0] dark:bg-white/[0.04] dark:border-panel-line',
    label: 'text-[#4b5068] dark:text-slate-300', dot: 'bg-[#6b7088]', sub: 'text-ink-muted',
    note: 'bg-white text-ink-soft dark:bg-white/5 dark:text-slate-300',
    input: 'border-slate-200 focus:border-brand-400 focus:ring-brand-100 dark:border-panel-line',
  },
  green: {
    box: 'bg-[#f2fbf5] border-[#d3f0dc] dark:bg-emerald-500/[0.07] dark:border-emerald-400/20',
    label: 'text-[#1f8a4c] dark:text-emerald-300', dot: 'bg-[#2fb36a]', sub: 'text-[#5aa77b] dark:text-emerald-200/70',
    note: 'bg-[#dff5e7] text-[#1f6b40] dark:bg-emerald-500/10 dark:text-emerald-200',
    input: 'border-[#cdebd7] focus:border-[#6ccf93] focus:ring-[#dcf5e5] dark:border-emerald-400/25',
  },
  slate: {
    box: 'bg-[#f8f9fb] border-[#eceef3] dark:bg-white/[0.03] dark:border-panel-line',
    label: 'text-[#3f4460] dark:text-slate-200', dot: 'bg-[#5d6280]', sub: 'text-ink-muted',
    note: 'bg-white text-ink-soft dark:bg-white/5 dark:text-slate-300',
    input: 'border-slate-200 focus:border-brand-400 focus:ring-brand-100 dark:border-panel-line',
  },
  purple: {
    box: 'bg-[#f8f5ff] border-[#ebe3fd] dark:bg-violet-500/[0.07] dark:border-violet-400/20',
    label: 'text-[#7a3fe0] dark:text-violet-300', dot: 'bg-[#8b5cf6]', sub: 'text-[#9b7fd8] dark:text-violet-200/70',
    note: 'bg-[#efe8ff] text-[#5b32a8] dark:bg-violet-500/10 dark:text-violet-200',
    input: 'border-[#e3d8fb] focus:border-[#a78bfa] focus:ring-[#efe8ff] dark:border-violet-400/25',
  },
  orange: {
    box: 'bg-gradient-to-r from-[#fff8ef] to-[#fff5ea] border-[#fbdcae] dark:from-orange-500/[0.07] dark:to-orange-500/[0.05] dark:border-orange-400/20',
    label: 'text-[#c2570c] dark:text-orange-300', dot: 'bg-[#f39a1f]', sub: 'text-[#c79052] dark:text-orange-200/70',
    note: 'bg-[#fdefd4] text-[#9a5a12] dark:bg-orange-500/10 dark:text-orange-200',
    input: 'border-[#f7d9a9] focus:border-[#f0b35d] focus:ring-[#fdeed6] dark:border-orange-400/25',
  },
  sky: {
    box: 'bg-[#f1f8fe] border-[#d6eafb] dark:bg-sky-500/[0.07] dark:border-sky-400/20',
    label: 'text-[#1e78c2] dark:text-sky-300', dot: 'bg-[#3d9be6]', sub: 'text-[#6a9cc8] dark:text-sky-200/70',
    note: 'bg-[#e2f0fc] text-[#2a6596] dark:bg-sky-500/10 dark:text-sky-200',
    input: 'border-[#d3e6f7] focus:border-[#7cbbef] focus:ring-[#dfeffc] dark:border-sky-400/25',
  },
  rose: {
    box: 'bg-[#fff4f6] border-[#fbd9e1] dark:bg-rose-500/[0.07] dark:border-rose-400/20',
    label: 'text-[#d03a62] dark:text-rose-300', dot: 'bg-[#ec5b82]', sub: 'text-[#d27f97] dark:text-rose-200/70',
    note: 'bg-[#fde3ea] text-[#9d2f4e] dark:bg-rose-500/10 dark:text-rose-200',
    input: 'border-[#f7d3dc] focus:border-[#f191ab] focus:ring-[#fde6ec] dark:border-rose-400/25',
  },
  plain: {
    box: 'border-transparent bg-transparent',
    label: 'text-[#4b5068] dark:text-slate-300', dot: 'bg-[#4f7bf0]', sub: 'text-ink-muted',
    note: 'bg-slate-50 text-ink-soft dark:bg-white/5',
    input: 'border-slate-200 focus:border-brand-400 focus:ring-brand-100 dark:border-panel-line',
  },
};

export function Section({
  tone,
  title,
  required,
  subtitle,
  action,
  children,
  className,
  id,
}: {
  tone: Tone;
  title?: ReactNode;
  required?: boolean;
  subtitle?: ReactNode;
  action?: ReactNode;
  children?: ReactNode;
  className?: string;
  id?: string;
}) {
  const t = tones[tone];
  return (
    <section
      id={id}
      className={clsx('rounded-2xl border', tone === 'plain' ? 'px-0 py-1' : 'px-3.5 py-4 sm:px-4', t.box, className)}
    >
      {(title || action) && (
        <div className="flex items-start gap-3">
          <div className="min-w-0 flex-1">
            {title && (
              <h3 className={clsx('flex items-center gap-2 text-[12.5px] font-bold uppercase tracking-wide', t.label)}>
                <span className={clsx('h-[7px] w-[7px] shrink-0 rounded-full', t.dot)} />
                <span>
                  {title}
                  {required && <span className="ml-1.5 text-rose-500">*</span>}
                </span>
              </h3>
            )}
            {subtitle && <p className={clsx('mt-1 text-[12px] leading-relaxed', t.sub)}>{subtitle}</p>}
          </div>
          {action}
        </div>
      )}
      {children && <div className={clsx(title && 'mt-3')}>{children}</div>}
    </section>
  );
}

export function SubLabel({ tone, children, htmlFor }: { tone: Tone; children: ReactNode; htmlFor?: string }) {
  return (
    <label htmlFor={htmlFor} className={clsx('mb-1 block text-[11.5px] font-medium', tones[tone].sub)}>
      {children}
    </label>
  );
}

export function FieldError({ children }: { children?: ReactNode }) {
  if (!children) return null;
  return (
    <p role="alert" className="mt-1.5 text-xs font-medium text-rose-600 dark:text-rose-400">
      {children}
    </p>
  );
}
