import React, { useState, useEffect } from 'react';
import axios from 'axios';
import { 
  Key, Github, Sparkles, CheckCircle2,
  XCircle, AlertCircle, Info
} from 'lucide-react';

const SettingsPage = () => {
  const [status, setStatus] = useState({
    geminiConfigured: false,
    githubConfigured: false
  });
  const [loading, setLoading] = useState(true);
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
              <span>Environment Configuration</span>
            </h4>
            <p>Credentials are read only from server environment variables (`GEMINI_API_KEY`, `GITHUB_TOKEN`). Restart the backend or rebuild Docker Compose after changing them.</p>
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

          <div className="space-y-5">
            <div>
              <h3 className="text-white font-bold text-sm">Environment-managed credentials</h3>
              <p className="text-dark-400 text-xs mt-2 leading-relaxed">
                Credentials are configured only in the backend environment. There is no browser or in-memory credential override.
              </p>
            </div>
            <div className="space-y-2 text-xs">
              <code className="block rounded-lg bg-dark-900 border border-dark-800 px-3 py-2 text-brand-300">GEMINI_API_KEY</code>
              <code className="block rounded-lg bg-dark-900 border border-dark-800 px-3 py-2 text-brand-300">GITHUB_TOKEN</code>
              <code className="block rounded-lg bg-dark-900 border border-dark-800 px-3 py-2 text-brand-300">GEMINI_GENERATION_MODEL</code>
              <code className="block rounded-lg bg-dark-900 border border-dark-800 px-3 py-2 text-brand-300">GEMINI_EMBEDDING_MODEL</code>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default SettingsPage;
