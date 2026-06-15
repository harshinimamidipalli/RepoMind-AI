import React, { useState } from 'react';
import { BrowserRouter as Router, Routes, Route, Link, useNavigate, useLocation, Navigate } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { 
  LayoutDashboard, Cpu, MessageSquareCode, HelpCircle, 
  History, Settings, LogOut, Menu, X, Terminal, Sparkles
} from 'lucide-react';

// Import Pages (to be created next)
import Login from './pages/Login';
import Register from './pages/Register';
import Dashboard from './pages/Dashboard';
import RepositoryAnalysis from './pages/RepositoryAnalysis';
import RepositoryAssistant from './pages/RepositoryAssistant';
import InterviewQuestions from './pages/InterviewQuestions';
import AnalysisHistory from './pages/AnalysisHistory';
import SettingsPage from './pages/Settings';

const ProtectedRoute = ({ children }) => {
  const { user, loading } = useAuth();
  if (loading) {
    return (
      <div className="min-h-screen bg-dark-950 flex flex-col justify-center items-center">
        <div className="w-12 h-12 border-4 border-brand-500 border-t-transparent rounded-full animate-spin"></div>
        <p className="mt-4 text-dark-400 font-medium">Securing session...</p>
      </div>
    );
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  return children;
};

const Layout = () => {
  const { user, logout } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const navigationItems = [
    { name: 'Dashboard', path: '/', icon: LayoutDashboard },
    { name: 'Repository Analysis', path: '/analyze', icon: Cpu },
    { name: 'Repository Assistant', path: '/assistant', icon: MessageSquareCode },
    { name: 'Interview Questions', path: '/questions', icon: HelpCircle },
    { name: 'Analysis History', path: '/history', icon: History },
    { name: 'Settings', path: '/settings', icon: Settings },
  ];

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <div className="min-h-screen bg-dark-950 text-dark-100 flex flex-col md:flex-row">
      {/* Mobile Top Bar */}
      <header className="md:hidden flex items-center justify-between px-6 py-4 bg-dark-900 border-b border-dark-800 z-50">
        <div className="flex items-center space-x-2">
          <Terminal className="w-6 h-6 text-brand-400" />
          <span className="font-bold text-lg tracking-wider text-brand-100 bg-clip-text text-transparent bg-gradient-to-r from-brand-300 to-indigo-400">GitInsight AI</span>
        </div>
        <button onClick={() => setMobileMenuOpen(!mobileMenuOpen)} className="text-dark-300 hover:text-white focus:outline-none">
          {mobileMenuOpen ? <X className="w-6 h-6" /> : <Menu className="w-6 h-6" />}
        </button>
      </header>

      {/* Sidebar Navigation */}
      <aside className={`
        fixed inset-y-0 left-0 transform ${mobileMenuOpen ? 'translate-x-0' : '-translate-x-full'}
        md:relative md:translate-x-0 transition-transform duration-300 ease-in-out
        w-64 bg-dark-950 border-r border-dark-800 flex flex-col justify-between z-40
        ${mobileMenuOpen ? 'top-16' : 'top-0'} md:top-0 h-[calc(100vh-4rem)] md:h-screen
      `}>
        <div className="px-6 py-8">
          {/* Logo */}
          <div className="hidden md:flex items-center space-x-2.5 mb-10">
            <div className="w-9 h-9 rounded-lg bg-gradient-to-tr from-brand-600 to-indigo-600 flex items-center justify-center shadow-lg shadow-brand-500/20">
              <Terminal className="w-5 h-5 text-white" />
            </div>
            <div>
              <span className="font-extrabold text-xl tracking-wider text-white">GitInsight</span>
              <span className="text-brand-400 text-xs block font-semibold tracking-widest -mt-1 uppercase">AI Platform</span>
            </div>
          </div>

          {/* User Status Card */}
          <div className="mb-6 p-4 rounded-xl glass-panel border border-dark-800">
            <div className="flex items-center space-x-3">
              <div className="w-9 h-9 rounded-full bg-brand-800 flex items-center justify-center font-bold text-brand-200">
                {user?.username?.substring(0, 2).toUpperCase()}
              </div>
              <div className="overflow-hidden">
                <p className="font-semibold text-sm text-white truncate">{user?.username}</p>
                <p className="text-xs text-brand-400 font-medium truncate">{user?.role === 'ROLE_USER' ? 'Developer' : 'Architect'}</p>
              </div>
            </div>
          </div>

          {/* Navigation Links */}
          <nav className="space-y-1.5">
            {navigationItems.map((item) => {
              const Icon = item.icon;
              const isActive = location.pathname === item.path;
              return (
                <Link
                  key={item.name}
                  to={item.path}
                  onClick={() => setMobileMenuOpen(false)}
                  className={`
                    flex items-center space-x-3 px-4 py-3 rounded-xl text-sm font-medium transition-all duration-200
                    ${isActive 
                      ? 'bg-brand-600/15 border-l-4 border-brand-500 text-brand-300 font-semibold' 
                      : 'text-dark-400 hover:bg-dark-900 hover:text-white'}
                  `}
                >
                  <Icon className={`w-5 h-5 ${isActive ? 'text-brand-400' : 'text-dark-400'}`} />
                  <span>{item.name}</span>
                </Link>
              );
            })}
          </nav>
        </div>

        {/* Footer Actions */}
        <div className="px-6 py-6 border-t border-dark-900">
          <button
            onClick={handleLogout}
            className="flex items-center space-x-3 w-full px-4 py-3 rounded-xl text-sm font-medium text-red-400 hover:bg-red-500/10 transition-colors duration-200"
          >
            <LogOut className="w-5 h-5 text-red-400" />
            <span>Sign Out</span>
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <main className="flex-1 overflow-y-auto px-6 py-8 md:px-10 max-h-screen">
        <Routes>
          <Route path="/" element={<ProtectedRoute><Dashboard /></ProtectedRoute>} />
          <Route path="/analyze" element={<ProtectedRoute><RepositoryAnalysis /></ProtectedRoute>} />
          <Route path="/assistant" element={<ProtectedRoute><RepositoryAssistant /></ProtectedRoute>} />
          <Route path="/questions" element={<ProtectedRoute><InterviewQuestions /></ProtectedRoute>} />
          <Route path="/history" element={<ProtectedRoute><AnalysisHistory /></ProtectedRoute>} />
          <Route path="/settings" element={<ProtectedRoute><SettingsPage /></ProtectedRoute>} />
        </Routes>
      </main>
    </div>
  );
};

const App = () => {
  return (
    <Router>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />
          <Route path="/*" element={<Layout />} />
        </Routes>
      </AuthProvider>
    </Router>
  );
};

export default App;
