import React, { useState, useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import axios from 'axios';
import { 
  Cpu, GitFork, Star, BookOpen, AlertTriangle, ArrowRight, CheckCircle2,
  Terminal, Shield, Zap, Layers, HelpCircle, MessageSquareCode, ExternalLink, RefreshCw
} from 'lucide-react';

const RepositoryAnalysis = () => {
  const location = useLocation();
  const navigate = useNavigate();
  
  const [repoUrl, setRepoUrl] = useState('');
  const [loading, setLoading] = useState(false);
  const [loadingStep, setLoadingStep] = useState(0);
  const [error, setError] = useState('');
  
  const [report, setReport] = useState(null);
  const [parsedArchitecture, setParsedArchitecture] = useState(null);
  const [activeTab, setActiveTab] = useState('summary');

  const loadingSteps = [
    'Validating repository address and connecting to GitHub...',
    'Fetching directory maps and analyzing codebase tree structures...',
    'Performing file size filtering and semantic code chunking...',
    'Calculating embeddings and indexing Vector Databases (ChromaDB)...',
    'Invoking Google Gemini to audit and review architecture, code quality, and security layers...',
    'Finalizing reports and generating interview questions...'
  ];

  useEffect(() => {
    // Check if auto-triggered or loaded from history
    if (location.state?.autoStartUrl) {
      const url = location.state.autoStartUrl;
      setRepoUrl(url);
      triggerAnalysis(url);
    } else if (location.state?.loadedReportId) {
      loadReport(location.state.loadedReportId);
    }
  }, [location.state]);

  // Handle loading animations
  useEffect(() => {
    let interval;
    if (loading) {
      setLoadingStep(0);
      interval = setInterval(() => {
        setLoadingStep((prev) => {
          if (prev < loadingSteps.length - 1) {
            return prev + 1;
          }
          return prev;
        });
      }, 5000); // Shift description every 5s
    } else {
      clearInterval(interval);
    }
    return () => clearInterval(interval);
  }, [loading]);

  const loadReport = async (reportId) => {
    try {
      setLoading(true);
      setError('');
      const res = await axios.get(`/api/analysis/${reportId}`);
      setReport(res.data);
      parseArchitectureData(res.data.architectureJson);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load report');
    } finally {
      setLoading(false);
    }
  };

  const parseArchitectureData = (archJson) => {
    try {
      if (!archJson) return;
      const parsed = typeof archJson === 'string' ? JSON.parse(archJson) : archJson;
      setParsedArchitecture(parsed);
    } catch (e) {
      // If it fails to parse (e.g. LLM didn't return pure JSON), just render it as raw
      setParsedArchitecture({ insights: archJson });
    }
  };

  const triggerAnalysis = async (url) => {
    const targetUrl = url || repoUrl;
    if (!targetUrl.trim()) {
      setError('Please enter a valid GitHub URL');
      return;
    }

    setLoading(true);
    setError('');
    setReport(null);
    setParsedArchitecture(null);

    try {
      const res = await axios.post('/api/analysis', { repoUrl: targetUrl });
      setReport(res.data);
      parseArchitectureData(res.data.architectureJson);
    } catch (err) {
      setError(
        err.response?.data?.message || 
        err.response?.data || 
        'Analysis failed. Make sure the repository is public and your API keys are configured.'
      );
    } finally {
      setLoading(false);
    }
  };

  const handleStartChat = async () => {
    if (!report) return;
    try {
      // Create session
      const res = await axios.post('/api/chat/sessions', {
        repositoryId: report.repository.id,
        title: 'Chat: ' + report.repository.name
      });
      navigate('/assistant', { state: { activeSessionId: res.data.id } });
    } catch (e) {
      alert('Failed to start chat session');
    }
  };

  return (
    <div className="space-y-8 pb-10">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-4xl font-extrabold text-white tracking-tight">Repository Audit Scanner</h1>
          <p className="text-dark-400 mt-1 text-sm font-medium">Extract architecture layout and code health reviews</p>
        </div>
        {report && (
          <button 
            onClick={() => triggerAnalysis(report.repository.url)}
            className="px-4 py-2 bg-dark-900 border border-dark-800 hover:bg-dark-850 hover:border-dark-700 text-dark-200 hover:text-white rounded-xl text-sm font-semibold flex items-center space-x-2 transition-all"
          >
            <RefreshCw className="w-4 h-4" />
            <span>Re-Audit Codebase</span>
          </button>
        )}
      </div>

      {/* Lookup Bar */}
      {!loading && !report && (
        <div className="glass-panel border border-dark-800 rounded-2xl p-8 shadow-xl max-w-3xl">
          <h3 className="font-bold text-lg text-white mb-2">Configure Repository Analysis</h3>
          <p className="text-dark-400 text-sm mb-6">Enter any public repository URL below. Our engine will catalog the directory, calculate embeddings, and submit targeted files to Google Gemini.</p>
          
          {error && (
            <div className="mb-6 p-4 bg-red-500/10 border border-red-500/20 rounded-xl flex items-start space-x-3 text-red-400">
              <AlertTriangle className="w-5 h-5 flex-shrink-0 mt-0.5" />
              <span className="text-sm font-medium">{error}</span>
            </div>
          )}

          <div className="flex flex-col sm:flex-row gap-3">
            <input
              type="text"
              value={repoUrl}
              onChange={(e) => setRepoUrl(e.target.value)}
              placeholder="https://github.com/spring-projects/spring-boot"
              className="flex-1 px-4 py-3 bg-dark-900 border border-dark-800 rounded-xl text-white placeholder-dark-500 focus:outline-none focus:border-brand-500 transition-colors text-sm"
            />
            <button
              onClick={() => triggerAnalysis()}
              className="px-6 py-3 bg-brand-600 hover:bg-brand-500 text-white font-bold rounded-xl flex items-center justify-center space-x-2 shadow-lg shadow-brand-600/25 transition-all text-sm glow-btn"
            >
              <span>Scan Repository</span>
              <ArrowRight className="w-4 h-4" />
            </button>
          </div>
        </div>
      )}

      {/* Loading Screen */}
      {loading && (
        <div className="glass-panel border border-dark-800 rounded-2xl p-10 md:p-14 text-center max-w-3xl mx-auto shadow-2xl relative overflow-hidden">
          {/* Scanner Line Effect */}
          <div className="absolute inset-x-0 h-0.5 bg-gradient-to-r from-transparent via-brand-500 to-transparent scanner-line"></div>
          
          <div className="w-16 h-16 bg-brand-500/10 rounded-2xl border border-brand-500/25 flex items-center justify-center animate-pulse mx-auto mb-6">
            <Cpu className="w-8 h-8 text-brand-400 animate-spin" />
          </div>

          <h3 className="text-xl font-bold text-white mb-2">Analyzing Repository</h3>
          <p className="text-brand-400 text-sm font-semibold tracking-wider uppercase mb-6">Step {loadingStep + 1} of {loadingSteps.length}</p>
          
          <div className="w-full bg-dark-900 border border-dark-800 rounded-full h-2.5 overflow-hidden mb-6">
            <div 
              className="bg-gradient-to-r from-brand-600 to-indigo-600 h-full rounded-full transition-all duration-1000"
              style={{ width: `${((loadingStep + 1) / loadingSteps.length) * 100}%` }}
            ></div>
          </div>

          <div className="min-h-[4rem] flex items-center justify-center px-4">
            <p className="text-dark-300 text-sm leading-relaxed font-medium animate-fade-in">{loadingSteps[loadingStep]}</p>
          </div>
        </div>
      )}

      {/* Results View */}
      {report && (
        <div className="grid grid-cols-1 lg:grid-cols-4 gap-8">
          {/* Left Main Report Panel */}
          <div className="lg:col-span-3 space-y-6">
            
            {/* Repo Info Header Card */}
            <div className="p-6 rounded-2xl glass-panel border border-dark-800 flex flex-col md:flex-row md:items-center md:justify-between gap-6">
              <div className="space-y-1">
                <span className="px-2.5 py-0.5 bg-brand-500/10 border border-brand-500/20 rounded-full text-brand-400 text-xs font-semibold">
                  {report.repository.primaryLanguage || 'Multi-language'}
                </span>
                <h2 className="text-2xl font-bold text-white">{report.repository.owner} / {report.repository.name}</h2>
                <p className="text-dark-400 text-sm">{report.repository.description || 'No description provided'}</p>
              </div>

              <div className="flex items-center space-x-6">
                <div className="text-center">
                  <div className="flex items-center space-x-1.5 text-amber-500 justify-center">
                    <Star className="w-5 h-5 fill-amber-500/10" />
                    <span className="font-bold text-white">{report.repository.stars}</span>
                  </div>
                  <span className="text-dark-500 text-xs uppercase font-semibold tracking-wider">Stars</span>
                </div>
                <div className="text-center">
                  <div className="flex items-center space-x-1.5 text-blue-400 justify-center">
                    <GitFork className="w-5 h-5" />
                    <span className="font-bold text-white">{report.repository.forks}</span>
                  </div>
                  <span className="text-dark-500 text-xs uppercase font-semibold tracking-wider">Forks</span>
                </div>
              </div>
            </div>

            {/* Navigation Tabs */}
            <div className="flex border-b border-dark-850 space-x-6">
              {[
                { id: 'summary', name: 'Overview Summary', icon: BookOpen },
                { id: 'review', name: 'Code Review', icon: Cpu },
                { id: 'architecture', name: 'Architecture Intel', icon: Layers },
                { id: 'recommendations', name: 'Recommendations', icon: Shield }
              ].map((tab) => {
                const Icon = tab.icon;
                return (
                  <button
                    key={tab.id}
                    onClick={() => setActiveTab(tab.id)}
                    className={`
                      pb-4 flex items-center space-x-2 text-sm font-semibold border-b-2 transition-all
                      ${activeTab === tab.id 
                        ? 'border-brand-500 text-brand-300' 
                        : 'border-transparent text-dark-400 hover:text-white'}
                    `}
                  >
                    <Icon className="w-4 h-4" />
                    <span>{tab.name}</span>
                  </button>
                );
              })}
            </div>

            {/* Tab Contents */}
            <div className="glass-panel border border-dark-800 rounded-2xl p-6 md:p-8 shadow-xl min-h-[350px]">
              
              {/* SUMMARY TAB */}
              {activeTab === 'summary' && (
                <div className="prose prose-invert max-w-none text-dark-200 text-sm leading-relaxed space-y-4">
                  {report.summary ? (
                    report.summary.split('\n').map((para, i) => {
                      if (para.startsWith('# ')) return <h1 key={i} className="text-2xl font-bold text-white mt-6 mb-3">{para.replace('# ', '')}</h1>;
                      if (para.startsWith('## ')) return <h2 key={i} className="text-xl font-bold text-white mt-6 mb-2">{para.replace('## ', '')}</h2>;
                      if (para.startsWith('### ')) return <h3 key={i} className="text-lg font-bold text-white mt-4 mb-1">{para.replace('### ', '')}</h3>;
                      if (para.startsWith('* ') || para.startsWith('- ')) {
                        return <li key={i} className="ml-4 list-disc text-dark-300 pl-1">{para.substring(2)}</li>;
                      }
                      return <p key={i} className="mb-2">{para}</p>;
                    })
                  ) : (
                    <p className="text-dark-500">No summary generated.</p>
                  )}
                </div>
              )}

              {/* CODE REVIEW TAB */}
              {activeTab === 'review' && (
                <div className="prose prose-invert max-w-none text-dark-200 text-sm leading-relaxed space-y-4">
                  {report.codeReview ? (
                    report.codeReview.split('\n').map((para, i) => {
                      if (para.startsWith('# ')) return <h1 key={i} className="text-2xl font-bold text-white mt-6 mb-3">{para.replace('# ', '')}</h1>;
                      if (para.startsWith('## ')) return <h2 key={i} className="text-xl font-bold text-white mt-6 mb-2">{para.replace('## ', '')}</h2>;
                      if (para.startsWith('### ')) return <h3 key={i} className="text-lg font-bold text-white mt-4 mb-1">{para.replace('### ', '')}</h3>;
                      if (para.startsWith('* ') || para.startsWith('- ')) {
                        return <li key={i} className="ml-4 list-disc text-dark-300 pl-1">{para.substring(2)}</li>;
                      }
                      // Basic pre blocks detection
                      if (para.startsWith('```')) return null; // Simple filter for blocks
                      return <p key={i} className="mb-2">{para}</p>;
                    })
                  ) : (
                    <p className="text-dark-500">No code review generated.</p>
                  )}
                </div>
              )}

              {/* ARCHITECTURE INTEL TAB */}
              {activeTab === 'architecture' && parsedArchitecture && (
                <div className="space-y-6">
                  {/* ASCII Flowchart */}
                  {parsedArchitecture.flowchart && (
                    <div>
                      <h4 className="text-xs font-semibold uppercase tracking-wider text-dark-400 mb-2.5">Flowchart Overview</h4>
                      <pre className="p-4 bg-dark-950 rounded-xl border border-dark-850 text-brand-300 font-mono text-xs overflow-x-auto whitespace-pre">
                        {parsedArchitecture.flowchart}
                      </pre>
                    </div>
                  )}

                  {/* Architecture Details Grid */}
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-6 mt-6">
                    {[
                      { title: 'Frontend Layer', val: parsedArchitecture.frontend },
                      { title: 'Backend Layer', val: parsedArchitecture.backend },
                      { title: 'Database & ORM', val: parsedArchitecture.database },
                      { title: 'API Endpoints', val: parsedArchitecture.api },
                      { title: 'Security & Auth', val: parsedArchitecture.authentication },
                      { title: 'Deployment Config', val: parsedArchitecture.deployment }
                    ].map((layer, idx) => (
                      layer.val ? (
                        <div key={idx} className="p-4 rounded-xl bg-dark-900/40 border border-dark-850 space-y-1">
                          <h5 className="font-bold text-white text-sm">{layer.title}</h5>
                          <p className="text-dark-300 text-xs leading-relaxed">{layer.val}</p>
                        </div>
                      ) : null
                    ))}
                  </div>

                  {/* Narrative Insights */}
                  {parsedArchitecture.insights && (
                    <div className="pt-4 border-t border-dark-850">
                      <h4 className="text-xs font-semibold uppercase tracking-wider text-dark-400 mb-2">Architectural Insights</h4>
                      <p className="text-dark-200 text-sm leading-relaxed">{parsedArchitecture.insights}</p>
                    </div>
                  )}
                </div>
              )}

              {/* RECOMMENDATIONS TAB */}
              {activeTab === 'recommendations' && (
                <div className="prose prose-invert max-w-none text-dark-200 text-sm leading-relaxed space-y-4">
                  {report.recommendations ? (
                    report.recommendations.split('\n').map((para, i) => {
                      if (para.startsWith('# ')) return <h1 key={i} className="text-2xl font-bold text-white mt-6 mb-3">{para.replace('# ', '')}</h1>;
                      if (para.startsWith('## ')) return <h2 key={i} className="text-xl font-bold text-white mt-6 mb-2">{para.replace('## ', '')}</h2>;
                      if (para.startsWith('### ')) return <h3 key={i} className="text-lg font-bold text-white mt-4 mb-1">{para.replace('### ', '')}</h3>;
                      if (para.startsWith('* ') || para.startsWith('- ')) {
                        return <li key={i} className="ml-4 list-disc text-dark-300 pl-1">{para.substring(2)}</li>;
                      }
                      return <p key={i} className="mb-2">{para}</p>;
                    })
                  ) : (
                    <p className="text-dark-500">No recommendations generated.</p>
                  )}
                </div>
              )}
            </div>
          </div>

          {/* Right Action Sidebar Panel */}
          <div className="space-y-6">
            {/* Quick Actions */}
            <div className="p-6 rounded-2xl glass-panel border border-dark-800 space-y-4">
              <h3 className="font-bold text-lg text-white">Repository Actions</h3>
              
              <button
                onClick={handleStartChat}
                className="w-full py-3 bg-brand-600/10 hover:bg-brand-600/20 border border-brand-500/25 text-brand-300 hover:text-white rounded-xl font-semibold flex items-center justify-center space-x-2 transition-all text-sm"
              >
                <MessageSquareCode className="w-4 h-4" />
                <span>Codebase Chat</span>
              </button>

              <button
                onClick={() => navigate('/questions', { state: { repositoryId: report.repository.id } })}
                className="w-full py-3 bg-dark-900 hover:bg-dark-850 border border-dark-800 text-dark-200 hover:text-white rounded-xl font-semibold flex items-center justify-center space-x-2 transition-all text-sm"
              >
                <HelpCircle className="w-4 h-4" />
                <span>Interview Questions</span>
              </button>

              <a
                href={report.repository.url}
                target="_blank"
                rel="noreferrer"
                className="w-full py-3 bg-dark-900 hover:bg-dark-850 border border-dark-800 text-dark-200 hover:text-white rounded-xl font-semibold flex items-center justify-center space-x-2 transition-all text-sm"
              >
                <ExternalLink className="w-4 h-4" />
                <span>GitHub Repository</span>
              </a>
            </div>

            {/* Audit Status Meta */}
            <div className="p-6 rounded-2xl glass-panel border border-dark-800 space-y-4">
              <h4 className="font-bold text-sm text-white uppercase tracking-wider">Audit Metadata</h4>
              
              <div className="space-y-3 text-xs">
                <div className="flex justify-between">
                  <span className="text-dark-400">Auditor Status</span>
                  <span className="text-emerald-400 font-bold flex items-center space-x-1">
                    <CheckCircle2 className="w-3.5 h-3.5" />
                    <span>Completed</span>
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-dark-400">Indexed Chunks</span>
                  <span className="text-white font-medium">Auto cataloged</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-dark-400">Audit Date</span>
                  <span className="text-white font-medium">{new Date(report.createdAt).toLocaleDateString()}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-dark-400">Target Framework</span>
                  <span className="text-white font-medium truncate max-w-[120px]">{report.repository.primaryLanguage || 'Unknown'}</span>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default RepositoryAnalysis;
