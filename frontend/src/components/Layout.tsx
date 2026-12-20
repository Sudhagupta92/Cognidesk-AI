import { useEffect, useState, type ReactNode } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  BookOpen,
  Clock,
  FolderKanban,
  Headphones,
  LayoutDashboard,
  LogOut,
  Menu,
  PlusCircle,
  Settings,
  ShieldCheck,
  Sparkles,
  Ticket,
  Moon,
  Sun,
  UserCog,
  Users,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { api } from '../lib/apiClient';
import { getRoleLabel } from '../lib/formatters';
import type { Role } from '../types/api';
import { RoleBadge } from './StatusBadge';

interface NavItem {
  to: string;
  label: string;
  icon: ReactNode;
  end?: boolean;
}

function getNavItems(role: Role): NavItem[] {
  switch (role) {
    case 'ADMIN':
      return [
        { to: '/admin', label: 'Overview', icon: <LayoutDashboard className="h-4 w-4" />, end: true },
        { to: '/admin/tickets', label: 'All Tickets', icon: <Ticket className="h-4 w-4" /> },
        { to: '/admin/users', label: 'Users', icon: <Users className="h-4 w-4" /> },
        { to: '/admin/categories', label: 'Categories', icon: <FolderKanban className="h-4 w-4" /> },
        { to: '/admin/knowledge-base', label: 'Knowledge Base', icon: <BookOpen className="h-4 w-4" /> },
        { to: '/admin/sla-policies', label: 'SLA Policies', icon: <Clock className="h-4 w-4" /> },
        { to: '/admin/settings', label: 'Settings', icon: <Settings className="h-4 w-4" /> },
        { to: '/assistant', label: 'AI Assistant', icon: <Sparkles className="h-4 w-4" /> },
        { to: '/account', label: 'Account & Security', icon: <UserCog className="h-4 w-4" /> },
      ];
    case 'AGENT':
      return [
        { to: '/agent', label: 'Agent Workspace', icon: <Headphones className="h-4 w-4" />, end: true },
        { to: '/agent/tickets', label: 'Ticket Queue', icon: <Ticket className="h-4 w-4" /> },
        { to: '/assistant', label: 'AI Assistant', icon: <Sparkles className="h-4 w-4" /> },
        { to: '/account', label: 'Account & Security', icon: <UserCog className="h-4 w-4" /> },
      ];
    case 'CUSTOMER':
      return [
        { to: '/customer', label: 'Customer Portal', icon: <LayoutDashboard className="h-4 w-4" />, end: true },
        { to: '/assistant', label: 'AI Assistant', icon: <Sparkles className="h-4 w-4" /> },
        { to: '/customer/tickets', label: 'My Tickets', icon: <Ticket className="h-4 w-4" /> },
        { to: '/customer/tickets/new', label: 'Create Ticket', icon: <PlusCircle className="h-4 w-4" /> },
        { to: '/account', label: 'Account & Security', icon: <UserCog className="h-4 w-4" /> },
      ];
  }
}

export function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [signingOut, setSigningOut] = useState(false);
  const [darkMode, setDarkMode] = useState(() => localStorage.getItem('cognidesk-theme') === 'dark');

  useEffect(() => {
    document.documentElement.classList.toggle('dark', darkMode);
    localStorage.setItem('cognidesk-theme', darkMode ? 'dark' : 'light');
  }, [darkMode]);

  const healthQuery = useQuery({
    queryKey: ['actuator', 'health'],
    queryFn: api.actuator.health,
    refetchInterval: 30_000,
  });

  if (!user) {
    return null;
  }

  const navItems = getNavItems(user.role);

  const handleLogout = async () => {
    setSigningOut(true);
    try {
      await logout();
      navigate('/login', { replace: true });
    } finally {
      setSigningOut(false);
    }
  };

  const sidebarContent = (
    <div className="flex h-full flex-col justify-between bg-white px-4 py-5">
      <div>
        <div className="flex items-center gap-2.5 px-2">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-indigo-600 text-white shadow-xs">
            <ShieldCheck className="h-5 w-5" />
          </div>
          <div>
            <p className="text-sm font-bold tracking-tight text-slate-900">Cognidesk AI</p>
            <p className="text-xs text-slate-500">{getRoleLabel(user.role)}</p>
          </div>
        </div>

        <nav className="mt-6 space-y-1" aria-label="Main navigation">
          {navItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={() => setMobileOpen(false)}
              className={({ isActive }) =>
                `flex items-center gap-2.5 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
                  isActive
                    ? 'bg-indigo-50 text-indigo-700'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`
              }
            >
              {item.icon}
              <span>{item.label}</span>
            </NavLink>
          ))}
        </nav>
      </div>

      <div className="space-y-3 border-t border-slate-100 pt-4">
        <div className="rounded-xl bg-slate-50 px-3 py-2.5">
          <p className="truncate text-sm font-semibold text-slate-900">{user.fullName}</p>
          <p className="truncate text-xs text-slate-500">{user.email}</p>
          <div className="mt-2">
            <RoleBadge role={user.role} />
          </div>
        </div>
        <button
          type="button"
          onClick={() => void handleLogout()}
          disabled={signingOut}
          className="flex w-full items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:opacity-60"
        >
          <LogOut className="h-4 w-4" />
          <span>{signingOut ? 'Signing out...' : 'Sign out'}</span>
        </button>
      </div>
    </div>
  );

  return (
    <div className="min-h-screen bg-slate-50">
      {/* Desktop sidebar */}
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-64 border-r border-slate-200 bg-white lg:block">
        {sidebarContent}
      </aside>

      {/* Mobile drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-40 lg:hidden">
          <div className="fixed inset-0 bg-slate-900/40" onClick={() => setMobileOpen(false)} />
          <aside className="fixed inset-y-0 left-0 z-50 w-64 border-r border-slate-200 bg-white">
            <div className="flex justify-end px-4 pt-3">
              <button
                type="button"
                onClick={() => setMobileOpen(false)}
                aria-label="Close navigation"
                className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {sidebarContent}
          </aside>
        </div>
      )}

      {/* Main content */}
      <div className="lg:pl-64">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b border-slate-200 bg-white/90 px-4 backdrop-blur-xs sm:px-6 lg:px-8">
          <div className="flex items-center gap-3">
            <button type="button" onClick={() => setDarkMode((current) => !current)} aria-label={`Switch to ${darkMode ? 'light' : 'dark'} mode`} className="inline-flex items-center gap-2 rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50">
              {darkMode ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
              <span className="hidden sm:inline">{darkMode ? 'Light mode' : 'Dark mode'}</span>
            </button>
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              aria-label="Open navigation"
              className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <span className="text-sm font-medium text-slate-500">
              Signed in as <span className="font-semibold text-slate-900">{user.fullName}</span>
            </span>
          </div>

          <div className="flex items-center gap-3">
            <div className="inline-flex items-center gap-1.5 rounded-full border border-slate-200 bg-white px-3 py-1 text-xs font-medium text-slate-600">
              <span
                className={`h-2 w-2 rounded-full ${
                  healthQuery.data?.status === 'UP'
                    ? 'bg-emerald-500'
                    : healthQuery.isError
                      ? 'bg-rose-500'
                      : 'bg-amber-400'
                }`}
              />
              <span>
                API {healthQuery.data?.status === 'UP' ? 'Online' : healthQuery.isError ? 'Offline' : 'Checking'}
              </span>
            </div>
            <RoleBadge role={user.role} />
          </div>
        </header>

        <main className="mx-auto max-w-7xl px-4 py-6 sm:px-6 lg:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
