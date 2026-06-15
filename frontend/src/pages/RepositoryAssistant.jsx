import React, { useState, useEffect, useRef } from 'react';
import { useLocation } from 'react-router-dom';
import axios from 'axios';
import { 
  MessageSquareCode, Send, Sparkles, Terminal, ChevronRight,
  PlusCircle, BookOpen, AlertCircle, RefreshCw, Info
} from 'lucide-react';

const RepositoryAssistant = () => {
  const location = useLocation();
  const [sessions, setSessions] = useState([]);
  const [activeSession, setActiveSession] = useState(null);
  const [messages, setMessages] = useState([]);
  
  const [inputText, setInputText] = useState('');
  const [sending, setSending] = useState(false);
  const [sessionsLoading, setSessionsLoading] = useState(true);
  const [messagesLoading, setMessagesLoading] = useState(false);

  // New session config states
  const [repos, setRepos] = useState([]);
  const [selectedRepoId, setSelectedRepoId] = useState('');
  const [newChatTitle, setNewChatTitle] = useState('');

  const messagesEndRef = useRef(null);

  useEffect(() => {
    fetchSessions();
    fetchAuditedRepos();
  }, []);

  useEffect(() => {
    if (activeSession) {
      fetchMessages(activeSession.id);
    }
  }, [activeSession]);

  useEffect(() => {
    scrollToBottom();
  }, [messages, sending]);

  const scrollToBottom = () => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  };

  const fetchSessions = async () => {
    try {
      setSessionsLoading(true);
      const res = await axios.get('/api/chat/sessions');
      setSessions(res.data);
      
      // Auto select session if navigated from analysis page or pick first
      const targetSessionId = location.state?.activeSessionId;
      if (targetSessionId) {
        const target = res.data.find(s => s.id === targetSessionId);
        if (target) setActiveSession(target);
      } else if (res.data.length > 0) {
        setActiveSession(res.data[0]);
      }
    } catch (e) {
      console.error('Error fetching chat sessions', e);
    } finally {
      setSessionsLoading(false);
    }
  };

  const fetchAuditedRepos = async () => {
    try {
      const res = await axios.get('/api/analysis/history');
      // Deduplicate repositories
      const uniqueRepos = [];
      const map = new Map();
      for (const item of res.data) {
        if (!map.has(item.repository.id)) {
          map.set(item.repository.id, true);
          uniqueRepos.push(item.repository);
        }
      }
      setRepos(uniqueRepos);
      if (uniqueRepos.length > 0) {
        setSelectedRepoId(uniqueRepos[0].id);
      }
    } catch (e) {
      console.error('Error fetching audited repositories', e);
    }
  };

  const fetchMessages = async (sessionId) => {
    try {
      setMessagesLoading(true);
      const res = await axios.get(`/api/chat/sessions/${sessionId}/messages`);
      setMessages(res.data);
    } catch (e) {
      console.error('Error fetching messages', e);
    } finally {
      setMessagesLoading(false);
    }
  };

  const handleSendMessage = async (e) => {
    e.preventDefault();
    if (!inputText.trim() || !activeSession || sending) return;

    const userText = inputText;
    setInputText('');
    setSending(true);

    // Optimistic update
    setMessages(prev => [...prev, { sender: 'USER', messageText: userText, createdAt: new Date().toISOString() }]);

    try {
      const res = await axios.post(`/api/chat/sessions/${activeSession.id}/messages`, {
        messageText: userText
      });
      // Replace last elements with server synced response
      setMessages(prev => [...prev, res.data]);
    } catch (error) {
      setMessages(prev => [...prev, { 
        sender: 'AI', 
        messageText: 'Error generating response. Make sure your Gemini API key is configured correctly in Settings.', 
        createdAt: new Date().toISOString() 
      }]);
    } finally {
      setSending(false);
    }
  };

  const handleCreateSession = async (e) => {
    e.preventDefault();
    if (!selectedRepoId) return;
    
    try {
      const repo = repos.find(r => r.id === Number(selectedRepoId));
      const title = newChatTitle.trim() || `Chat about ${repo.name}`;
      
      const res = await axios.post('/api/chat/sessions', {
        repositoryId: selectedRepoId,
        title: title
      });

      setSessions(prev => [res.data, ...prev]);
      setActiveSession(res.data);
      setNewChatTitle('');
    } catch (error) {
      alert('Failed to start chat session');
    }
  };

  // Helper to format timestamps
  const formatTime = (timeStr) => {
    if (!timeStr) return '';
    const date = new Date(timeStr);
    return date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  };

  return (
    <div className="space-y-6 pb-4 h-[calc(100vh-6rem)] flex flex-col">
      {/* Header */}
      <div>
        <h1 className="text-4xl font-extrabold text-white tracking-tight">Repository Assistant</h1>
        <p className="text-dark-400 mt-1 text-sm font-medium">Converse with repository codebases utilizing AI and RAG groundings</p>
      </div>

      {/* Main chat panels grid */}
      <div className="grid grid-cols-1 lg:grid-cols-4 gap-6 flex-1 min-h-0">
        
        {/* Left Side Session Logs Panel */}
        <div className="lg:col-span-1 glass-panel border border-dark-800 rounded-2xl p-4 flex flex-col space-y-4 min-h-0">
          
          {/* New Chat Form */}
          {repos.length > 0 ? (
            <form onSubmit={handleCreateSession} className="space-y-3 pb-4 border-b border-dark-850">
              <span className="text-xs font-semibold uppercase tracking-wider text-dark-400">Start New Chat</span>
              
              <select
                value={selectedRepoId}
                onChange={(e) => setSelectedRepoId(e.target.value)}
                className="w-full px-3 py-2 bg-dark-900 border border-dark-800 rounded-xl text-white focus:outline-none focus:border-brand-500 text-xs"
              >
                {repos.map(r => (
                  <option key={r.id} value={r.id}>{r.owner}/{r.name}</option>
                ))}
              </select>

              <input
                type="text"
                value={newChatTitle}
                onChange={(e) => setNewChatTitle(e.target.value)}
                placeholder="Session title (Optional)"
                className="w-full px-3 py-2 bg-dark-900 border border-dark-800 rounded-xl text-white placeholder-dark-600 focus:outline-none focus:border-brand-500 text-xs"
              />

              <button
                type="submit"
                className="w-full py-2 bg-brand-600 hover:bg-brand-500 text-white font-bold rounded-xl flex items-center justify-center space-x-1 shadow-md text-xs transition-all glow-btn"
              >
                <PlusCircle className="w-3.5 h-3.5" />
                <span>Create Session</span>
              </button>
            </form>
          ) : (
            <div className="pb-4 border-b border-dark-850 text-center text-xs text-dark-500">
              <Info className="w-4 h-4 mx-auto mb-1 text-dark-500" />
              <span>Audit a repository first to begin chatting!</span>
            </div>
          )}

          {/* Sessions List Scroll */}
          <div className="flex-1 overflow-y-auto space-y-2 pr-1">
            <span className="text-xs font-semibold uppercase tracking-wider text-dark-400 block mb-2">Active Conversations</span>
            {sessionsLoading ? (
              <div className="text-center py-6">
                <div className="w-6 h-6 border-2 border-brand-500 border-t-transparent rounded-full animate-spin mx-auto mb-2"></div>
                <p className="text-xs text-dark-500">Loading threads...</p>
              </div>
            ) : sessions.length === 0 ? (
              <p className="text-xs text-dark-500 italic text-center py-4">No active conversations</p>
            ) : (
              sessions.map((s) => (
                <button
                  key={s.id}
                  onClick={() => setActiveSession(s)}
                  className={`
                    w-full text-left px-3.5 py-3 rounded-xl text-xs font-medium flex items-center justify-between transition-all border
                    ${activeSession?.id === s.id 
                      ? 'bg-brand-600/10 border-brand-500/30 text-brand-300' 
                      : 'bg-dark-900/40 border-transparent text-dark-400 hover:bg-dark-900 hover:text-white'}
                  `}
                >
                  <div className="truncate pr-2 space-y-0.5">
                    <p className="font-semibold text-white truncate">{s.title}</p>
                    <p className="text-dark-500 text-[10px] truncate">{s.repository.owner}/{s.repository.name}</p>
                  </div>
                  <ChevronRight className="w-4 h-4 text-dark-500 flex-shrink-0" />
                </button>
              ))
            )}
          </div>
        </div>

        {/* Right Chat Messaging Panel */}
        <div className="lg:col-span-3 glass-panel border border-dark-800 rounded-2xl flex flex-col min-h-0 shadow-xl">
          
          {activeSession ? (
            <>
              {/* Chat Session Details Header */}
              <div className="px-6 py-4 border-b border-dark-850 bg-dark-900/30 flex items-center justify-between">
                <div>
                  <h3 className="font-bold text-white text-sm">{activeSession.title}</h3>
                  <p className="text-xs text-dark-400 mt-0.5">Context scope: <a href={activeSession.repository.url} target="_blank" rel="noreferrer" className="underline hover:text-brand-300 inline-flex items-center space-x-0.5"><span>{activeSession.repository.owner}/{activeSession.repository.name}</span></a></p>
                </div>
                <div className="flex items-center space-x-2">
                  <span className="px-2.5 py-0.5 rounded-full bg-emerald-500/10 border border-emerald-500/20 text-emerald-400 text-[10px] font-bold uppercase tracking-wider">
                    RAG Grounded
                  </span>
                </div>
              </div>

              {/* Chat Conversation Scroll Area */}
              <div className="flex-1 overflow-y-auto px-6 py-6 space-y-6">
                {messagesLoading ? (
                  <div className="h-full flex flex-col justify-center items-center text-dark-400">
                    <div className="w-8 h-8 border-2 border-brand-500 border-t-transparent rounded-full animate-spin mb-4"></div>
                    <p className="text-sm">Retrieving message log...</p>
                  </div>
                ) : messages.length === 0 ? (
                  <div className="h-full flex flex-col justify-center items-center text-center max-w-md mx-auto space-y-3">
                    <div className="w-12 h-12 rounded-xl bg-brand-500/10 border border-brand-500/20 flex items-center justify-center text-brand-400">
                      <Terminal className="w-6 h-6" />
                    </div>
                    <h4 className="text-white font-bold text-base">Start the Consultation</h4>
                    <p className="text-dark-400 text-xs leading-relaxed">Ask anything about the codebase. Our RAG engine will fetch matching modules to ground the response. Example questions:</p>
                    <div className="grid grid-cols-1 gap-2 w-full pt-2">
                      {[
                        'How does the application flow work?',
                        'Which file handles database connections?',
                        'Explain the API schema structures.',
                        'Where is authentication configured?'
                      ].map((q, idx) => (
                        <button
                          key={idx}
                          onClick={() => setInputText(q)}
                          className="px-3.5 py-2.5 bg-dark-900 border border-dark-800 hover:border-dark-700 text-left text-xs text-dark-300 hover:text-white rounded-xl transition-all"
                        >
                          {q}
                        </button>
                      ))}
                    </div>
                  </div>
                ) : (
                  messages.map((m, idx) => {
                    const isAi = m.sender === 'AI';
                    return (
                      <div key={idx} className={`flex items-start space-x-4 ${!isAi ? 'flex-row-reverse space-x-reverse' : ''}`}>
                        {/* Avatar */}
                        <div className={`w-9 h-9 rounded-xl flex items-center justify-center font-bold text-xs flex-shrink-0
                          ${isAi ? 'bg-gradient-to-tr from-brand-600 to-indigo-600 text-white' : 'bg-dark-800 text-dark-200'}
                        `}>
                          {isAi ? <Sparkles className="w-4.5 h-4.5" /> : 'ME'}
                        </div>
                        {/* Message bubble */}
                        <div className="max-w-[75%] space-y-1">
                          <div className={`p-4 rounded-2xl text-xs leading-relaxed border
                            ${isAi 
                              ? 'bg-dark-900/60 border-dark-850 text-dark-200 prose prose-invert' 
                              : 'bg-brand-600 border-brand-500 text-white'}
                          `}>
                            {isAi ? (
                              <div className="space-y-3 whitespace-pre-wrap">
                                {m.messageText}
                              </div>
                            ) : (
                              <p className="whitespace-pre-wrap">{m.messageText}</p>
                            )}
                          </div>
                          <p className={`text-[10px] text-dark-500 px-1 ${!isAi ? 'text-right' : ''}`}>
                            {formatTime(m.createdAt)}
                          </p>
                        </div>
                      </div>
                    );
                  })
                )}

                {/* AI Loading indicator */}
                {sending && (
                  <div className="flex items-start space-x-4">
                    <div className="w-9 h-9 rounded-xl bg-gradient-to-tr from-brand-600 to-indigo-600 flex items-center justify-center text-white flex-shrink-0 animate-pulse">
                      <Sparkles className="w-4.5 h-4.5" />
                    </div>
                    <div className="max-w-[70%] space-y-1">
                      <div className="p-4 rounded-2xl bg-dark-900/60 border border-dark-850 flex items-center space-x-2">
                        <div className="w-2 h-2 bg-brand-400 rounded-full animate-bounce"></div>
                        <div className="w-2 h-2 bg-brand-400 rounded-full animate-bounce [animation-delay:0.2s]"></div>
                        <div className="w-2 h-2 bg-brand-400 rounded-full animate-bounce [animation-delay:0.4s]"></div>
                      </div>
                      <p className="text-[10px] text-brand-400 italic px-1">Searching code indexes & running inference...</p>
                    </div>
                  </div>
                )}
                
                <div ref={messagesEndRef} />
              </div>

              {/* Chat Input form */}
              <form onSubmit={handleSendMessage} className="p-4 border-t border-dark-850 bg-dark-900/20 flex items-center space-x-3">
                <input
                  type="text"
                  value={inputText}
                  onChange={(e) => setInputText(e.target.value)}
                  placeholder="Ask a question about this repository codebase..."
                  className="flex-1 px-4 py-3 bg-dark-900 border border-dark-800 rounded-xl text-white placeholder-dark-500 focus:outline-none focus:border-brand-500 text-xs"
                  disabled={sending}
                />
                <button
                  type="submit"
                  disabled={!inputText.trim() || sending}
                  className="p-3 bg-brand-600 hover:bg-brand-500 disabled:opacity-40 text-white rounded-xl shadow-lg transition-all flex-shrink-0"
                >
                  <Send className="w-4.5 h-4.5" />
                </button>
              </form>
            </>
          ) : (
            <div className="h-full flex flex-col justify-center items-center text-center max-w-sm mx-auto space-y-3 p-12">
              <div className="w-14 h-14 rounded-2xl bg-dark-900 border border-dark-800 flex items-center justify-center text-dark-500">
                <MessageSquareCode className="w-7 h-7" />
              </div>
              <h3 className="text-white font-bold text-lg">No Active Conversation</h3>
              <p className="text-dark-400 text-xs leading-relaxed">Select an active conversation on the left panel or configure a new one using the dropdown selectors.</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

export default RepositoryAssistant;
