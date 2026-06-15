import React, { useState, useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import axios from 'axios';
import { 
  HelpCircle, ChevronDown, ChevronUp, BookOpen, AlertCircle, 
  Sparkles, Award, Star, Zap, Info, Printer
} from 'lucide-react';

const InterviewQuestions = () => {
  const location = useLocation();
  const [repos, setRepos] = useState([]);
  const [selectedRepoId, setSelectedRepoId] = useState('');
  const [questions, setQuestions] = useState([]);
  const [loading, setLoading] = useState(false);
  const [expandedQuestionId, setExpandedQuestionId] = useState(null);

  useEffect(() => {
    fetchAuditedRepos();
  }, []);

  useEffect(() => {
    if (selectedRepoId) {
      fetchQuestions(selectedRepoId);
    }
  }, [selectedRepoId]);

  const fetchAuditedRepos = async () => {
    try {
      const res = await axios.get('/api/analysis/history');
      // Deduplicate repos
      const uniqueRepos = [];
      const map = new Map();
      for (const item of res.data) {
        if (!map.has(item.repository.id)) {
          map.set(item.repository.id, true);
          uniqueRepos.push(item.repository);
        }
      }
      setRepos(uniqueRepos);

      // Check if preselected repo passed in state
      const targetRepoId = location.state?.repositoryId;
      if (targetRepoId) {
        setSelectedRepoId(targetRepoId);
      } else if (uniqueRepos.length > 0) {
        setSelectedRepoId(uniqueRepos[0].id);
      }
    } catch (e) {
      console.error('Error fetching audited repositories', e);
    }
  };

  const fetchQuestions = async (repoId) => {
    try {
      setLoading(true);
      setQuestions([]);
      setExpandedQuestionId(null);
      const res = await axios.get(`/api/questions/repository/${repoId}`);
      setQuestions(res.data);
    } catch (e) {
      console.error('Error fetching questions', e);
    } finally {
      setLoading(false);
    }
  };

  const toggleAnswer = (id) => {
    setExpandedQuestionId(prev => (prev === id ? null : id));
  };

  // Helper to categorize questions
  const getQuestionsByCategory = (categoryName) => {
    return questions.filter(q => q.category.toUpperCase() === categoryName.toUpperCase());
  };

  const handlePrint = () => {
    window.print();
  };

  return (
    <div className="space-y-8 pb-10 print:bg-white print:text-black">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 print:hidden">
        <div>
          <h1 className="text-4xl font-extrabold text-white tracking-tight">Interview Q&A Generator</h1>
          <p className="text-dark-400 mt-1 text-sm font-medium">Repository-specific evaluation questions for tech screening</p>
        </div>
        {questions.length > 0 && (
          <button 
            onClick={handlePrint}
            className="px-4 py-2 bg-dark-900 border border-dark-800 hover:bg-dark-850 hover:border-dark-700 text-dark-200 hover:text-white rounded-xl text-sm font-semibold flex items-center space-x-2 transition-all"
          >
            <Printer className="w-4 h-4" />
            <span>Print Q&A Sheet</span>
          </button>
        )}
      </div>

      {/* Select Box */}
      <div className="glass-panel border border-dark-800 rounded-2xl p-6 max-w-xl shadow-xl print:hidden">
        <label className="block text-xs font-semibold uppercase tracking-wider text-dark-400 mb-2.5">Select Audited Codebase</label>
        {repos.length > 0 ? (
          <select
            value={selectedRepoId}
            onChange={(e) => setSelectedRepoId(e.target.value)}
            className="w-full px-4 py-3 bg-dark-900 border border-dark-800 rounded-xl text-white focus:outline-none focus:border-brand-500 text-sm"
          >
            {repos.map(r => (
              <option key={r.id} value={r.id}>{r.owner}/{r.name}</option>
            ))}
          </select>
        ) : (
          <div className="p-4 bg-dark-900/50 border border-dark-800 rounded-xl text-center text-xs text-dark-500 flex items-center justify-center space-x-2">
            <Info className="w-4 h-4" />
            <span>No repositories have been analyzed yet. Scan a repo to generate interview sheets!</span>
          </div>
        )}
      </div>

      {/* Loading State */}
      {loading && (
        <div className="text-center py-12">
          <div className="w-8 h-8 border-2 border-brand-500 border-t-transparent rounded-full animate-spin mx-auto mb-4"></div>
          <p className="text-sm text-dark-400">Loading interview Q&As...</p>
        </div>
      )}

      {/* Questions list by tiers */}
      {!loading && questions.length > 0 && (
        <div className="space-y-10">
          
          {/* Loop over tiers */}
          {[
            { name: 'Beginner Level', key: 'BEGINNER', icon: Star, color: 'text-amber-400', bg: 'bg-amber-400/5 border-amber-400/10' },
            { name: 'Intermediate Level', key: 'INTERMEDIATE', icon: Award, color: 'text-blue-400', bg: 'bg-blue-400/5 border-blue-400/10' },
            { name: 'Advanced Architecture', key: 'ADVANCED', icon: Zap, color: 'text-brand-400', bg: 'bg-brand-400/5 border-brand-400/10' }
          ].map((tier) => {
            const TierIcon = tier.icon;
            const tierQuestions = getQuestionsByCategory(tier.key);
            
            if (tierQuestions.length === 0) return null;

            return (
              <div key={tier.key} className="space-y-4 print:break-inside-avoid">
                {/* Section Header */}
                <div className={`px-4 py-2.5 rounded-xl border flex items-center space-x-2.5 ${tier.bg} w-fit`}>
                  <TierIcon className={`w-4.5 h-4.5 ${tier.color}`} />
                  <h3 className="font-bold text-sm text-white uppercase tracking-wider">{tier.name}</h3>
                </div>

                {/* Cards List */}
                <div className="grid grid-cols-1 gap-4">
                  {tierQuestions.map((q, idx) => {
                    const isExpanded = expandedQuestionId === q.id;
                    return (
                      <div 
                        key={q.id}
                        className="glass-panel border border-dark-800 rounded-2xl overflow-hidden hover:border-dark-750 transition-colors shadow-lg"
                      >
                        <button
                          onClick={() => toggleAnswer(q.id)}
                          className="w-full text-left p-5 flex items-start justify-between gap-4 focus:outline-none"
                        >
                          <div className="flex items-start space-x-3 text-xs leading-relaxed">
                            <span className="w-6 h-6 rounded-lg bg-dark-900 border border-dark-800 flex items-center justify-center font-bold text-dark-400 flex-shrink-0 mt-0.5">
                              {idx + 1}
                            </span>
                            <span className="font-semibold text-white text-sm">{q.questionText}</span>
                          </div>
                          <div className="text-dark-500 flex-shrink-0 mt-1 print:hidden">
                            {isExpanded ? <ChevronUp className="w-5 h-5" /> : <ChevronDown className="w-5 h-5" />}
                          </div>
                        </button>

                        {/* Expandable Model Answer */}
                        <div className={`
                          transition-all duration-300 ease-in-out
                          ${isExpanded ? 'max-h-[800px] border-t border-dark-850 p-6 bg-dark-900/30' : 'max-h-0 overflow-hidden'}
                          print:max-h-none print:border-t print:p-6 print:bg-gray-50
                        `}>
                          <div className="space-y-2 text-xs leading-relaxed text-dark-300 print:text-black">
                            <span className="text-[10px] font-bold uppercase tracking-wider text-brand-400 print:text-brand-700 block mb-1">Model Architecture Answer</span>
                            <p className="whitespace-pre-wrap">{q.answerText}</p>
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            );
          })}

        </div>
      )}

      {/* Empty State */}
      {!loading && questions.length === 0 && selectedRepoId && (
        <div className="glass-panel border border-dark-800 rounded-2xl p-12 text-center max-w-lg mx-auto">
          <HelpCircle className="w-10 h-10 text-dark-500 mx-auto mb-4" />
          <h3 className="text-white font-bold text-lg">No Questions Generated</h3>
          <p className="text-dark-400 text-xs mt-1">We couldn't find any questions associated with this repository. Check your connection or try analyzing the repository again.</p>
        </div>
      )}
    </div>
  );
};

export default InterviewQuestions;
