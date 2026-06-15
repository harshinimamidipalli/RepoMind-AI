import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import axios from 'axios';
import { 
  History, Search, Trash2, ExternalLink, Star, GitFork, 
  ChevronRight, Calendar, BookOpen, Cpu
} from 'lucide-react';

const AnalysisHistory = () => {
  const navigate = useNavigate();
  const [history, setHistory] = useState([]);
  const [searchQuery, setSearchQuery] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    fetchHistory();
  }, []);

  const fetchHistory = async () => {
    try {
      setLoading(true);
      const res = await axios.get('/api/analysis/history');
      setHistory(res.data);
    } catch (e) {
      console.error('Failed to retrieve history logs', e);
    } finally {
      setLoading(false);
    }
  };

  const handleDelete = async (id, e) => {
    e.stopPropagation();
    if (confirm('Are you sure you want to delete this repository analysis report?')) {
      try {
        await axios.delete(`/api/analysis/${id}`);
        setHistory(prev => prev.filter(report => report.id !== id));
      } catch (err) {
        alert('Failed to delete report: ' + (err.response?.data?.message || err.message));
      }
    }
  };

  const handleRowClick = (reportId) => {
    navigate('/analyze', { state: { loadedReportId: reportId } });
  };

  // Filter history list
  const filteredHistory = history.filter(report => {
    const fullName = `${report.repository.owner}/${report.repository.name}`.toLowerCase();
    const desc = (report.repository.description || '').toLowerCase();
    const query = searchQuery.toLowerCase();
    return fullName.includes(query) || desc.includes(query);
  });

  return (
    <div className="space-y-8 pb-10">
      {/* Header */}
      <div>
        <h1 className="text-4xl font-extrabold text-white tracking-tight">Audit Log History</h1>
        <p className="text-dark-400 mt-1 text-sm font-medium">Reopen or delete previously generated repository analysis reports</p>
      </div>

      {/* Search Bar */}
      <div className="relative max-w-md">
        <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 w-5 h-5 text-dark-500" />
        <input
          type="text"
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          placeholder="Filter by owner, repo or description..."
          className="w-full pl-11 pr-4 py-3 bg-dark-900 border border-dark-800 rounded-xl text-white placeholder-dark-500 focus:outline-none focus:border-brand-500 transition-colors text-sm"
        />
      </div>

      {/* List / Table */}
      {loading ? (
        <div className="text-center py-12">
          <div className="w-8 h-8 border-2 border-brand-500 border-t-transparent rounded-full animate-spin mx-auto mb-4"></div>
          <p className="text-sm text-dark-400">Loading audit history...</p>
        </div>
      ) : filteredHistory.length === 0 ? (
        <div className="glass-panel border border-dark-800 rounded-2xl p-12 text-center max-w-lg mx-auto">
          <History className="w-10 h-10 text-dark-500 mx-auto mb-4" />
          <h3 className="text-white font-bold text-lg">No Audit Logs Found</h3>
          <p className="text-dark-400 text-xs mt-1">
            {searchQuery ? 'No reports match your filter query.' : 'You have not analyzed any repositories yet.'}
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          {filteredHistory.map((report) => (
            <div
              key={report.id}
              onClick={() => handleRowClick(report.id)}
              className="glass-panel border border-dark-800 hover:border-brand-500/30 p-6 rounded-2xl cursor-pointer transition-all hover:-translate-y-1 flex flex-col justify-between group shadow-lg"
            >
              <div className="space-y-4">
                {/* Heading details */}
                <div className="flex items-start justify-between">
                  <div>
                    <span className="px-2 py-0.5 rounded bg-brand-500/10 border border-brand-500/20 text-brand-400 text-[10px] font-bold uppercase tracking-wider">
                      {report.repository.primaryLanguage || 'Codebase'}
                    </span>
                    <h3 className="font-bold text-white text-lg mt-1.5 group-hover:text-brand-300 transition-colors truncate max-w-[280px]">
                      {report.repository.owner} / {report.repository.name}
                    </h3>
                  </div>
                  <div className="flex items-center space-x-1.5 text-xs text-dark-400">
                    <Calendar className="w-4 h-4 text-dark-500" />
                    <span>{new Date(report.createdAt).toLocaleDateString()}</span>
                  </div>
                </div>

                <p className="text-dark-400 text-xs line-clamp-2 leading-relaxed">
                  {report.repository.description || 'No description provided'}
                </p>
              </div>

              {/* Footer info & stats */}
              <div className="flex items-center justify-between pt-6 mt-6 border-t border-dark-900">
                <div className="flex items-center space-x-4 text-xs text-dark-400">
                  <span className="flex items-center space-x-1">
                    <Star className="w-4 h-4 text-amber-500 fill-amber-500/10" />
                    <span className="font-semibold text-white">{report.repository.stars}</span>
                  </span>
                  <span className="flex items-center space-x-1">
                    <GitFork className="w-4 h-4 text-blue-400" />
                    <span className="font-semibold text-white">{report.repository.forks}</span>
                  </span>
                </div>

                {/* Actions */}
                <div className="flex items-center space-x-2.5" onClick={(e) => e.stopPropagation()}>
                  <a
                    href={report.repository.url}
                    target="_blank"
                    rel="noreferrer"
                    className="p-2 bg-dark-900 border border-dark-850 hover:bg-dark-850 text-dark-300 hover:text-white rounded-lg transition-all"
                  >
                    <ExternalLink className="w-4.5 h-4.5" />
                  </a>
                  <button
                    onClick={(e) => handleDelete(report.id, e)}
                    className="p-2 bg-red-500/10 border border-red-500/20 hover:bg-red-500/25 text-red-400 rounded-lg transition-all"
                  >
                    <Trash2 className="w-4.5 h-4.5" />
                  </button>
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};

export default AnalysisHistory;
