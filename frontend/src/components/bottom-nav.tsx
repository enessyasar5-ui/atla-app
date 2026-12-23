import { NavLink } from 'react-router-dom';
import { useAppStore } from '../store/app-store';
import { useT } from '../lib/i18n';

const tabs = [
  { to: '/profile', label: 'Profil' },
  { to: '/transport', label: 'Ulaşım' },
  { to: '/events', label: 'Etkinlik' },
];

export function BottomNav() {
  const t = useT();
  const mode = useAppStore((state) => state.mode);
  const theme = useAppStore((state) => state.theme);

  return (
    <nav
      className={`fixed bottom-0 left-1/2 z-20 flex h-[52px] w-full max-w-[480px] -translate-x-1/2 items-center border-t border-[var(--kenar)] px-2 ${
        mode === 'corporate' && theme === 'dark' ? 'bg-[var(--corp-accent)]' : 'bg-[var(--kart)]'
      }`}
    >
      {tabs.map((tab) => (
        <NavLink
          key={tab.to}
          to={tab.to}
          className={({ isActive }) =>
            `flex h-full flex-1 items-center justify-center text-sm font-medium ${
              isActive ? 'text-[var(--ana-metin)]' : 'text-[var(--altmetin)]'
            }`
          }
        >
          {t(tab.label)}
        </NavLink>
      ))}
    </nav>
  );
}
