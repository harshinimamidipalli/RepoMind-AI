import React, { useState, useEffect } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import axios from 'axios';
import { 
  GitBranch, Sparkles, BookOpen, Clock, Trash2, 
  MessageSquareCode, HelpCircle, ArrowRight, Star, ExternalLink
} from 'lucide-react';

const Dashboard = () => {
  const navigate = useNavigate();
  const [repoUrl, setRepoUrl] = useState('');
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(true);
  const [stats, setStats] = useState({
    reposAnalyzed: 0,
    chatSessions: 0,
    questionsGenerated: 0
  });

  useEffect(() => {
    fetchDashboardData();
  }, []);

  const fetchDashboardData = async () => {
    try {
      setLoading(true);
      // Fetch analysis history
      const historyRes = await axios.get('/api/analysis/history');
      setHistory(historyRes.data);

      // Fetch chat sessions
      const chatRes = await axios.get('/api/chat/sessions');

      // Compute statistics based on fetched histories
      const distinctRepos = new Set(historyRes.data.map(item => item.repository.id));
      
      setStats({
        reposAnalyzed: distinctRepos.size,
        chatSessions: chatRes.data.length,
        questionsGenerated: distinctRepos.size * 9 // each repo has 9 questions
      });
    } catch (error) {
      console.error('Error fetching dashboard statistics', error);
    } finally {
      setLoading(false);
    }
  };

  const handleQuickAnalyze = (e) => {
    e.preventDefault();
    if (repoUrl.trim()) {
      navigate('/analyze', { state: { autoStartUrl: repoUrl.trim() } });
    }
  };

  const handleDeleteReport = async (reportId, e) => {
    e.stopPropagation();
    e.preventDefault();
    if (confirm('Are you sure you want to delete this analysis report?')) {
      try {
        await axios.delete(`/api/analysis/${reportId}`);
        // Refresh
        fetchDashboardData();
      } catch (error) {
        alert('Failed to delete report: ' + (error.response?.data?.message || error.message));
      }
    }
  };

  return (
    <div className="space-y-8 pb-10">
      {/* Title Header */}
      <div>
        <h1 className="text-4xl font-extrabold text-white tracking-tight">System Dashboard</h1>
        <p className="text-dark-400 mt-1 text-sm font-medium">Overview of your codebase audit operations</p>
      </div>

      {/* Main Analysis Banner */}
      <div className="relative rounded-2xl overflow-hidden bg-gradient-to-r from-brand-900/40 via-indigo-950/40 to-dark-900 border border-brand-500/20 p-8 md:p-10 shadow-2xl">
        {/* Decorative subtle glows */}
        <div className="absolute right-0 top-0 w-80 h-80 bg-brand-500/10 rounded-full blur-3xl -z-10"></div>
        
        <div className="max-w-2xl space-y-6">
          <div className="inline-flex items-center space-x-2 px-3 py-1 bg-brand-500/10 border border-brand-500/30 rounded-full text-brand-300 text-xs font-bold uppercase tracking-wider">
            <Sparkles className="w-3.5 h-3.5" />
            <span>AI Code Auditor Ready</span>
          </div>
          
          <h2 className="text-2xl md:text-3xl font-bold text-white leading-tight">
            Analyze any public GitHub Repository. Get instant architectural layouts & review feedback.
          </h2>
          
          <form onSubmit={handleQuickAnalyze} className="flex flex-col sm:flex-row gap-3">
            <input
              type="text"
              value={repoUrl}
              onChange={(e) => setRepoUrl(e.target.value)}
              placeholder="https://github.com/spring-projects/spring-boot"
              className="flex-1 px-4 py-3.5 bg-dark-950/80 border border-dark-700 rounded-xl text-white placeholder-dark-500 focus:outline-none focus:border-brand-500 transition-colors"
            />
            <button
              type="submit"
              className="px-6 py-3.5 bg-brand-600 hover:bg-brand-500 text-white font-bold rounded-xl flex items-center justify-center space-x-2 transition-all shadow-lg shadow-brand-600/25 glow-btn text-sm"
            >
              <span>Audit Code</span>
              <ArrowRight className="w-4 h-4" />
            </button>
          </form>
        </div>
      </div>

      {/* Analytics Summary Row */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-6">
        <div className="p-6 rounded-2xl glass-panel border border-dark-800 flex items-center space-x-5">
          <div className="w-12 h-12 rounded-xl bg-brand-500/10 border border-brand-500/20 flex items-center justify-center">
            <GitBranch className="w-6 h-6 text-brand-400" />
          </div>
          <div>
            <p className="text-dark-400 text-xs font-semibold uppercase tracking-wider">Repositories Audited</p>
            <p className="text-2xl font-bold text-white mt-0.5">{stats.reposAnalyzed}</p>
          </div>
        </div>

        <div className="p-6 rounded-2xl glass-panel border border-dark-800 flex items-center space-x-5">
          <div className="w-12 h-12 rounded-xl bg-blue-500/10 border border-blue-500/20 flex items-center justify-center">
            <MessageSquareCode className="w-6 h-6 text-blue-400" />
          </div>
          <div>
            <p className="text-dark-400 text-xs font-semibold uppercase tracking-wider">RAG Chat Sessions</p>
            <p className="text-2xl font-bold text-white mt-0.5">{stats.chatSessions}</p>
          </div>
        </div>

        <div className="p-6 rounded-2xl glass-panel border border-dark-800 flex items-center space-x-5">
          <div className="w-12 h-12 rounded-xl bg-emerald-500/10 border border-emerald-500/20 flex items-center justify-center">
            <HelpCircle className="w-6 h-6 text-emerald-400" />
          </div>
          <div>
            <p className="text-dark-400 text-xs font-semibold uppercase tracking-wider">Interview Questions</p>
            <p className="text-2xl font-bold text-white mt-0.5">{stats.questionsGenerated}</p>
          </div>
        </div>
      </div>

      {/* Recent History Table */}
      <div className="glass-panel border border-dark-800 rounded-2xl overflow-hidden shadow-xl">
        <div className="px-6 py-5 border-b border-dark-850 flex items-center justify-between">
          <div className="flex items-center space-x-2">
            <Clock className="w-5 h-5 text-brand-400" />
            <h3 className="font-bold text-lg text-white">Recent Analyses</h3>
          </div>
          <Link to="/history" className="text-brand-400 hover:text-brand-300 text-sm font-semibold flex items-center space-x-1">
            <span>View All</span>
            <ArrowRight className="w-4 h-4" />
          </Link>
        </div>

        {loading ? (
          <div className="p-12 text-center text-dark-400">
            <div className="w-8 h-8 border-2 border-brand-500 border-t-transparent rounded-full animate-spin mx-auto mb-4"></div>
            <p className="text-sm">Fetching reports...</p>
          </div>
        ) : history.length === 0 ? (
          <div className="p-12 text-center text-dark-500">
            <p className="text-sm">No audited repositories found. Enter a GitHub URL above to get started!</p>
          </div>
        ) : (
          <div className="divide-y divide-dark-900 overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="bg-dark-900/50 text-dark-400 text-xs font-semibold uppercase tracking-wider border-b border-dark-850">
                  <th className="px-6 py-4">Repository</th>
                  <th className="px-6 py-4">Primary Language</th>
                  <th className="px-6 py-4">GitHub Stats</th>
                  <th className="px-6 py-4">Audited On</th>
                  <th className="px-6 py-4 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-dark-850">
                {history.slice(0, 5).map((report) => (
                  <tr 
                    key={report.id} 
                    onClick={() => navigate('/analyze', { state: { loadedReportId: report.id } })}
                    className="hover:bg-dark-900/30 cursor-pointer transition-colors group"
                  >
                    <td className="px-6 py-4">
                      <div>
                        <div className="font-bold text-white group-hover:text-brand-300 transition-colors flex items-center space-x-1.5">
                          <span>{report.repository.owner}/{report.repository.name}</span>
                        </div>
                        <p className="text-xs text-dark-400 line-clamp-1 mt-0.5 max-w-sm">{report.repository.description || 'No description provided'}</p>
                      </div>
                    </td>
                    <td className="px-6 py-4">
                      <span className="px-2.5 py-1 rounded-full text-xs font-medium bg-dark-900 border border-dark-800 text-dark-300">
                        {report.repository.primaryLanguage || 'Unknown'}
                      </span>
                    </td>
                    <td className="px-6 py-4">
                      <div className="flex items-center space-x-3 text-xs text-dark-400">
                        <span className="flex items-center space-x-1">
                          <Star className="w-3.5 h-3.5 text-amber-500 fill-amber-500/10" />
                          <span>{report.repository.stars}</span>
                        </span>
                        <span className="flex items-center space-x-1">
                          <GitBranch className="w-3.5 h-3.5 text-blue-400" />
                          <span>{report.repository.forks}</span>
                        </span>
                      </div>
                    </td>
                    <td className="px-6 py-4 text-xs text-dark-400">
                      {new Date(report.createdAt).toLocaleDateString()}
                    </td>
                    <td className="px-6 py-4 text-right" onClick={(e) => e.stopPropagation()}>
                      <div className="flex items-center justify-end space-x-3">
                        <a 
                          href={report.repository.url} 
                          target="_blank" 
                          rel="noreferrer"
                          className="p-1.5 rounded-lg bg-dark-900 hover:bg-dark-850 border border-dark-800 text-dark-300 hover:text-white transition-colors"
                        >
                          <ExternalLink className="w-4 h-4" />
                        </a>
                        <button
                          onClick={(e) => handleDeleteReport(report.id, e)}
                          className="p-1.5 rounded-lg bg-red-500/10 hover:bg-red-500/20 border border-red-500/20 text-red-400 transition-colors"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};

export default Dashboard;
