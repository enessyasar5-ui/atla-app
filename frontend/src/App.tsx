import { lazy, Suspense } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Navigate, Route, BrowserRouter as Router, Routes } from 'react-router-dom';
import { AppShell } from './components/app-shell';
import { AuthPage } from './pages/auth-page';
import { EventDetailPage } from './pages/event-detail-page';
import { EventsPage } from './pages/events-page';
import { ProfilePage } from './pages/profile-page';
import { TransportPage } from './pages/transport-page';
import { useAppStore } from './store/app-store';
import { TripWatchPage } from './features/trip-safety/trip-safety';
import { LegalPage } from './features/privacy/privacy';

// Yalnızca yönetici açar; diğer kullanıcılar bu kodu indirmez
const AdminPage = lazy(() => import('./features/admin/admin-page'));

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

function ProtectedRoutes() {
  const token = useAppStore((state) => state.token);

  if (!token) {
    return <Navigate to="/auth" replace />;
  }

  return <AppShell />;
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <Router>
        <Routes>
          <Route path="/auth" element={<AuthPage />} />
          {/* Girişsiz yolculuk izleme linki (özellik: trip-safety) */}
          <Route path="/izle/:token" element={<TripWatchPage />} />
          {/* KVKK / koşullar (özellik: privacy) */}
          <Route path="/yasal/:doc" element={<LegalPage />} />
          <Route element={<ProtectedRoutes />}>
            <Route path="/" element={<Navigate to="/profile" replace />} />
            <Route path="/profile" element={<ProfilePage />} />
            <Route path="/transport" element={<TransportPage />} />
            <Route path="/events" element={<EventsPage />} />
            <Route path="/yonetim" element={<Suspense fallback={null}><AdminPage /></Suspense>} />
            <Route path="/events/:eventId" element={<EventDetailPage />} />
          </Route>
        </Routes>
      </Router>
    </QueryClientProvider>
  );
}
