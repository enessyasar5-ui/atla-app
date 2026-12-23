import { type ReactNode } from 'react';

export const PHONE = 'fixed top-0 bottom-[52px] left-1/2 -translate-x-1/2 w-full max-w-[480px] overflow-hidden';

export const SHEET = 'absolute bottom-0 left-0 right-0 z-30 rounded-t-[24px] border-t border-[var(--kenar)] bg-[var(--kart)] shadow-[0_-10px_36px_rgba(0,0,0,0.16)]';

// ── ortak küçük bileşenler ─────────────────────────────────────────────────

export function MapBackdrop({ mapSlot }: { mapSlot?: ReactNode }) {
  return (
    <div className="absolute inset-0" style={{ zIndex: 0 }}>
      {mapSlot ?? <div className="h-full w-full bg-[var(--kart)]" />}
    </div>
  );
}

export function SectionTitle({ children, count, tone = 'default' }: { children: ReactNode; count?: number; tone?: 'default' | 'accent' | 'sage' }) {
  const color = tone === 'accent' ? 'text-[var(--ana-metin)]' : tone === 'sage' ? 'text-[var(--ikincil)]' : 'text-[var(--altmetin)]';
  return (
    <div className="flex items-center gap-2">
      <p className={`text-[11px] font-semibold uppercase tracking-[0.16em] ${color}`}>{children}</p>
      {count !== undefined && count > 0 && (
        <span className="rounded-full bg-[var(--vurgu)] px-2 py-0.5 text-[10px] font-bold text-[var(--vurgu-yazi)]">{count}</span>
      )}
    </div>
  );
}

export function SeatStepper({
  value, min = 1, max = 8, disabled, onChange,
}: { value: number; min?: number; max?: number; disabled?: boolean; onChange: (n: number) => void }) {
  const btn = 'flex h-9 w-9 items-center justify-center rounded-full border border-[var(--kenar)] bg-[var(--zemin)] text-lg font-semibold text-[var(--baslik)] disabled:opacity-35';
  return (
    <div className="flex items-center gap-3">
      <button type="button" className={btn} disabled={disabled || value <= min} onClick={() => onChange(Math.max(min, value - 1))}>−</button>
      <span className="w-6 text-center text-lg font-bold text-[var(--baslik)]">{value}</span>
      <button type="button" className={btn} disabled={disabled || value >= max} onClick={() => onChange(Math.min(max, value + 1))}>+</button>
    </div>
  );
}
