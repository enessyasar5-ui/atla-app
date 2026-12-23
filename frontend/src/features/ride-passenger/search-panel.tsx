import { useT } from '../../lib/i18n';
import type { DriverCommuteDirection, DriverCommuteTarget } from '../commute';

// Ayarlanabilir yürüme-mesafesi eşiği seçenekleri (sanal durak yarıçapı yumuşatma)
const WALK_OPTIONS = [
  { meters: 300, label: '300m' },
  { meters: 600, label: '600m' },
  { meters: 1000, label: '1km' },
] as const;

/** Arama: ev/iş kısayolu + yürüme eşiği + sürücü bul. */
export function SearchPanel({ firstName, walkRadius, searching, message, onDirection, onEditPlace, onWalkRadius, onSearch }: {
  firstName: string;
  walkRadius: number;
  searching: boolean;
  message: string | null;
  onDirection: (direction: DriverCommuteDirection) => void;
  onEditPlace: (target: DriverCommuteTarget) => void;
  onWalkRadius: (meters: number) => void;
  onSearch: () => void;
}) {
  const t = useT();
  return (
    <section>
      <p className="mb-2 text-base font-semibold text-[var(--baslik)]">
        {firstName ? t('Nereye gidiyorsun, {name}?', { name: firstName }) : t('Nereye gidiyorsun?')}
      </p>
      <div className="grid grid-cols-2 gap-2.5">
        <button
          type="button"
          onClick={() => onDirection('toWork')}
          className="rounded-[16px] bg-[var(--ana)] py-4 text-base font-bold text-[var(--ana-yazi)] active:scale-[0.98]"
        >
          {t('İşe')}
        </button>
        <button
          type="button"
          onClick={() => onDirection('toHome')}
          className="rounded-[16px] bg-[var(--ikincil)] py-4 text-base font-bold text-white active:scale-[0.98]"
        >
          {t('Eve')}
        </button>
      </div>
      <div className="mt-2 grid grid-cols-2 gap-2">
        {/* Sıra üstteki butonlarla aynı: İşe → İş konumu, Eve → Ev konumu */}
        {(['work', 'home'] as DriverCommuteTarget[]).map((target) => (
          <button
            key={target}
            type="button"
            onClick={() => onEditPlace(target)}
            className="rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] py-2 text-[11px] font-semibold text-[var(--ana-metin)]"
          >
            {target === 'home' ? t('Ev konumunu düzenle') : t('İş konumunu düzenle')}
          </button>
        ))}
      </div>

      {/* Yürüme-mesafesi eşiği */}
      <p className="mt-4 mb-2 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--altmetin)]">{t('Yürüme mesafesi')}</p>
      <div className="flex rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] p-1">
        {WALK_OPTIONS.map((opt) => (
          <button
            key={opt.meters}
            type="button"
            onClick={() => onWalkRadius(opt.meters)}
            className={`flex-1 rounded-[11px] py-2 text-sm font-semibold ${walkRadius === opt.meters ? 'bg-[var(--baslik)] text-[var(--kart)]' : 'text-[var(--altmetin)]'}`}
          >
            {opt.label}
          </button>
        ))}
      </div>

      <button
        type="button"
        onClick={onSearch}
        disabled={searching}
        className="mt-4 w-full rounded-[16px] bg-[var(--ana)] py-4 text-sm font-bold text-[var(--ana-yazi)] disabled:opacity-60"
      >
        {searching ? t('Sürücüler ölçülüyor…') : t('Sürücüleri bul')}
      </button>

      {message && (
        <p className="mt-2 rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] px-3 py-2 text-xs text-[var(--altmetin)]">{message}</p>
      )}
    </section>
  );
}
