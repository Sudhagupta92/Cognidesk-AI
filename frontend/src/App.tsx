import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { Layout } from './components/Layout';
import { ProtectedRoute } from './components/ProtectedRoute';
import { AuthProvider, useAuth } from './context/AuthContext';
import { getRoleHomePath } from './lib/formatters';
import { AccountPage } from './pages/AccountPage';
import { AgentDashboardPage } from './pages/AgentDashboardPage';
import { AiAssistantPage } from './pages/AiAssistantPage';
import { CustomerDashboardPage } from './pages/CustomerDashboardPage';
import { LoginPage } from './pages/LoginPage';
import { SignupPage } from './pages/SignupPage';
import { ForgotPasswordPage } from './pages/ForgotPasswordPage';
import { AdminCategoriesPage } from './pages/admin/AdminCategoriesPage';
import { AdminKnowledgeBasePage } from './pages/admin/AdminKnowledgeBasePage';
import { AdminOverviewPage } from './pages/admin/AdminOverviewPage';
import { AdminSettingsPage } from './pages/admin/AdminSettingsPage';
import { AdminSlaPoliciesPage } from './pages/admin/AdminSlaPoliciesPage';
import { AdminUsersPage } from './pages/admin/AdminUsersPage';
import { CreateTicketPage } from './pages/tickets/CreateTicketPage';
import { MyTicketsPage } from './pages/tickets/MyTicketsPage';
import { TicketDetailPage } from './pages/tickets/TicketDetailPage';
import { TicketsQueuePage } from './pages/tickets/TicketsQueuePage';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

function HomeRedirect() {
  const { isAuthenticated, isInitializing, user } = useAuth();
  if (isInitializing) {
    return null;
  }
  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace />;
  }
  return <Navigate to={getRoleHomePath(user.role)} replace />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<HomeRedirect />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/signup" element={<SignupPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />

      {/* Shared authenticated routes (any role) */}
      <Route element={<ProtectedRoute />}>
        <Route element={<Layout />}>
          <Route path="/assistant" element={<AiAssistantPage />} />
          <Route path="/account" element={<AccountPage />} />
        </Route>
      </Route>

      {/* Customer routes */}
      <Route element={<ProtectedRoute allowedRoles={['CUSTOMER']} />}>
        <Route element={<Layout />}>
          <Route path="/customer" element={<CustomerDashboardPage />} />
          <Route path="/customer/tickets" element={<MyTicketsPage />} />
          <Route path="/customer/tickets/new" element={<CreateTicketPage />} />
          <Route path="/customer/tickets/:id" element={<TicketDetailPage backTo="/customer/tickets" />} />
        </Route>
      </Route>

      {/* Agent routes */}
      <Route element={<ProtectedRoute allowedRoles={['AGENT']} />}>
        <Route element={<Layout />}>
          <Route path="/agent" element={<AgentDashboardPage />} />
          <Route path="/agent/tickets" element={<TicketsQueuePage basePath="/agent/tickets" />} />
          <Route path="/agent/tickets/:id" element={<TicketDetailPage backTo="/agent/tickets" />} />
        </Route>
      </Route>

      {/* Admin routes */}
      <Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>
        <Route element={<Layout />}>
          <Route path="/admin" element={<AdminOverviewPage />} />
          <Route path="/admin/tickets" element={<TicketsQueuePage basePath="/admin/tickets" />} />
          <Route path="/admin/tickets/:id" element={<TicketDetailPage backTo="/admin/tickets" />} />
          <Route path="/admin/users" element={<AdminUsersPage />} />
          <Route path="/admin/categories" element={<AdminCategoriesPage />} />
          <Route path="/admin/knowledge-base" element={<AdminKnowledgeBasePage />} />
          <Route path="/admin/sla-policies" element={<AdminSlaPoliciesPage />} />
          <Route path="/admin/settings" element={<AdminSettingsPage />} />
        </Route>
      </Route>

      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  );
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <AppRoutes />
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}
