import { useEffect } from 'react';

const SECONDS = 7;

/** Sürücüye kısa mesaj: panelin ve haritanın üstünde görünür, birkaç saniye sonra kendiliğinden gider. */
export function DriverMessage({ text, onGone }: {
  text: string;
  /** Her çizimde değişmemeli, yoksa süre baştan başlar */
  onGone: () => void;
}) {
  useEffect(() => {
    const timer = window.setTimeout(onGone, SECONDS * 1000);
    return () => window.clearTimeout(timer);
  }, [text, onGone]);

  return (
    <button
      type="button"
      role="status"
      onClick={onGone}
      className="fixed left-1/2 top-[104px] z-40 w-[calc(100%-32px)] max-w-[448px] -translate-x-1/2 rounded-[14px] border border-[var(--ana)]/40 bg-[var(--kart)] px-4 py-3 text-left text-sm font-semibold text-[var(--baslik)] shadow-lg"
    >
      {text}
    </button>
  );
}
