import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth/AuthContext';
import { SessionProvider } from './auth/SessionContext';
import { Layout } from './components/Layout';
import { LogoMark } from './components/Logo';
import CommoditiesPage from './pages/commodities/CommoditiesPage';
import DashboardPage from './pages/DashboardPage';
import LoginPage from './pages/LoginPage';
import ProfileDetailPage from './pages/profiles/ProfileDetailPage';
import ProfilesPage from './pages/profiles/ProfilesPage';

function Splash() {
  return (
    <div className="flex min-h-[100dvh] items-center justify-center bg-sidebar-gradient">
      <div className="flex h-20 w-20 animate-pulse items-center justify-center rounded-3xl bg-white/20 ring-1 ring-white/30">
        <LogoMark className="w-10 text-white" />
      </div>
    </div>
  );
}

function RequireAuth() {
  const { status } = useAuth();
  const loc = useLocation();
  if (status === 'loading') return <Splash />;
  if (status === 'anon') return <Navigate to="/login" replace state={{ from: loc.pathname }} />;
  return (
    <SessionProvider>
      <Outlet />
    </SessionProvider>
  );
}

export default function App() {
  const { status } = useAuth();
  return (
    <Routes>
      <Route path="/login" element={status === 'loading' ? <Splash /> : <LoginPage />} />
      <Route element={<RequireAuth />}>
        <Route element={<Layout />}>
          <Route index element={<DashboardPage />} />
          <Route path="commodities" element={<CommoditiesPage />} />
          <Route path="profiles" element={<ProfilesPage />} />
          <Route path="profiles/:id" element={<ProfileDetailPage />} />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
