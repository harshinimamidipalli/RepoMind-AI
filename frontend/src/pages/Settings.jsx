import React, { useState, useEffect } from 'react';
import axios from 'axios';
import { 
  Settings, Key, Github, Sparkles, CheckCircle2, 
  XCircle, AlertCircle, Save, HelpCircle
} from 'lucide-react';

const SettingsPage = () => {
  const [geminiKey, setGeminiKey] = useState('');
  const [githubToken, setGithubToken] = useState('');
  const [status, setStatus] = useState({
    geminiConfigured: false,
    githubConfigured: false
  });
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState({ type: '', text: '' });

  useEffect(() => {
    fetchSettingsStatus();
  }, []);

  const fetchSettingsStatus = async () => {
    try {
      setLoading(true);
      const res = await axios.get('/api/settings');
      setStatus(res.data);
    } catch (e) {
      console.error('Failed to retrieve settings status', e);
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSubmitting(true);
    setMessage({ type: '', text: '' });

    try {
      const payload = {};
      if (geminiKey.trim()) payload.geminiApiKey = geminiKey.trim();
      if (githubToken.trim()) payload.githubToken = githubToken.trim();

      if (Object.keys(payload).length === 0) {
        setMessage({ type: 'error', text: 'Please fill in at least one field to update.' });
        setSubmitting(false);
        return;
      }

      const res = await axios.post('/api/settings', payload);
      setMessage({ type: 'success', text: res.data.message || 'Credentials updated successfully!' });
      
      setGeminiKey('');
      setGithubToken('');
      
      // Refresh status indicators
      fetchSettingsStatus();
    } catch (error) {
      setMessage({ 
        type: 'error', 
        text: error.response?.data?.message || 'Failed to update credentials.' 
      });
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-8 pb-10 max-w-3xl">
      {/* Header */}
      <div>
        <h1 className="text-4xl font-extrabold text-white tracking-tight">System Settings</h1>
        <p className="text-dark-400 mt-1 text-sm font-medium">Configure Gemini AI models and GitHub API tokens</p>
      </div>

      {/* Main Grid */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
        
        {/* Status Indicators side cards */}
        <div className="md:col-span-1 space-y-4">
          <div className="p-5 rounded-2xl glass-panel border border-dark-800 space-y-3.5 shadow-lg">
            <h3 className="font-bold text-white text-sm">Service Connection</h3>
            
            {loading ? (
              <div className="w-5 h-5 border-2 border-brand-500 border-t-transparent rounded-full animate-spin"></div>
            ) : (
              <div className="space-y-3">
                {/* Gemini Status */}
                <div className="flex items-center justify-between border-b border-dark-900 pb-3">
                  <div className="flex items-center space-x-2">
                    <Sparkles className="w-4 h-4 text-brand-400" />
                    <span className="text-xs text-dark-300">Gemini LLM</span>
                  </div>
                  {status.geminiConfigured ? (
                    <span className="px-2 py-0.5 rounded-full bg-emerald-500/10 text-emerald-400 border border-emerald-500/20 text-[9px] font-bold uppercase tracking-wider flex items-center space-x-1">
                      <CheckCircle2 className="w-3 h-3" />
                      <span>Online</span>
                    </span>
                  ) : (
                    <span className="px-2 py-0.5 rounded-full bg-red-500/10 text-red-400 border border-red-500/20 text-[9px] font-bold uppercase tracking-wider flex items-center space-x-1">
                      <XCircle className="w-3 h-3" />
                      <span>Missing</span>
                    </span>
                  )}
                </div>

                {/* GitHub Status */}
                <div className="flex items-center justify-between">
                  <div className="flex items-center space-x-2">
                    <Github className="w-4 h-4 text-dark-300" />
                    <span className="text-xs text-dark-300">GitHub API</span>
                  </div>
                  {status.githubConfigured ? (
                    <span className="px-2 py-0.5 rounded-full bg-emerald-500/10 text-emerald-400 border border-emerald-500/20 text-[9px] font-bold uppercase tracking-wider flex items-center space-x-1">
                      <CheckCircle2 className="w-3 h-3" />
                      <span>Active</span>
                    </span>
                  ) : (
                    <span className="px-2 py-0.5 rounded-full bg-amber-500/10 text-amber-400 border border-amber-500/20 text-[9px] font-bold uppercase tracking-wider flex items-center space-x-1">
                      <Info className="w-3 h-3" />
                      <span>Rate Limited</span>
                    </span>
                  )}
                </div>
              </div>
            )}
          </div>

          {/* Configuration Note */}
          <div className="p-5 rounded-2xl bg-dark-900/40 border border-dark-850 space-y-2 text-xs text-dark-400 leading-relaxed">
            <h4 className="font-bold text-white flex items-center space-x-1.5">
              <Key className="w-3.5 h-3.5 text-brand-400" />
              <span>Session Overrides</span>
            </h4>
            <p>API keys provided here override default environment variables (`GEMINI_API_KEY`, `GITHUB_TOKEN`) for the active server instance. Setting keys helps if local config file was not modified.</p>
          </div>
        </div>

        {/* Input Form Panel */}
        <div className="md:col-span-2 glass-panel border border-dark-800 rounded-2xl p-6 md:p-8 shadow-xl">
          {message.text && (
            <div className={`mb-6 p-4 rounded-xl flex items-start space-x-3 text-sm font-medium border
              ${message.type === 'success' 
                ? 'bg-emerald-500/10 border-emerald-500/20 text-emerald-400' 
                : 'bg-red-500/10 border-red-500/20 text-red-400'}
            `}>
              <AlertCircle className="w-5 h-5 flex-shrink-0 mt-0.5" />
              <span>{message.text}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-6">
            {/* Gemini Key */}
            <div className="space-y-2">
              <label className="block text-xs font-semibold uppercase tracking-wider text-dark-300">Google Gemini API Key</label>
              <div className="relative">
                <Sparkles className="absolute left-3.5 top-1/2 -translate-y-1/2 w-5 h-5 text-dark-500" />
                <input
                  type="password"
                  value={geminiKey}
                  onChange={(e) => setGeminiKey(e.target.value)}
                  placeholder={status.geminiConfigured ? "••••••••••••••••••••••••••••••••" : "AIzaSy..."}
                  className="w-full pl-11 pr-4 py-3 bg-dark-900 border border-dark-800 rounded-xl text-white placeholder-dark-500 focus:outline-none focus:border-brand-500 focus:ring-1 focus:ring-brand-500 transition-colors text-sm"
                  disabled={submitting}
                />
              </div>
              <p className="text-[11px] text-dark-500">Obtain an API key from Google AI Studio. Used for code reviews and architecture intelligence.</p>
            </div>

            {/* GitHub Token */}
            <div className="space-y-2">
              <label className="block text-xs font-semibold uppercase tracking-wider text-dark-300">GitHub Personal Access Token (PAT)</label>
              <div className="relative">
                <Github className="absolute left-3.5 top-1/2 -translate-y-1/2 w-5 h-5 text-dark-500" />
                <input
                  type="password"
                  value={githubToken}
                  onChange={(e) => setGithubToken(e.target.value)}
                  placeholder={status.githubConfigured ? "••••••••••••••••••••••••••••••••" : "github_pat_..."}
                  className="w-full pl-11 pr-4 py-3 bg-dark-900 border border-dark-800 rounded-xl text-white placeholder-dark-500 focus:outline-none focus:border-brand-500 focus:ring-1 focus:ring-brand-500 transition-colors text-sm"
                  disabled={submitting}
                />
              </div>
              <p className="text-[11px] text-dark-500">A Personal Access Token allows higher rate limits when walking codebase directory trees.</p>
            </div>

            {/* Actions */}
            <div className="pt-2">
              <button
                type="submit"
                disabled={submitting}
                className="px-5 py-3 bg-brand-600 hover:bg-brand-500 text-white font-bold rounded-xl shadow-lg shadow-brand-500/20 flex items-center justify-center space-x-2 text-sm disabled:opacity-50 transition-all glow-btn"
              >
                {submitting ? (
                  <div className="w-5 h-5 border-2 border-white border-t-transparent rounded-full animate-spin"></div>
                ) : (
                  <>
                    <Save className="w-4 h-4" />
                    <span>Apply Credentials</span>
                  </>
                )}
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>
  );
};

export default SettingsPage;
