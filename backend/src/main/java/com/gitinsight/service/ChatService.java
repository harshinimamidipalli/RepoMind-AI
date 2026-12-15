package com.gitinsight.service;

import com.gitinsight.model.*;
import com.gitinsight.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class ChatService {

    private final ChatSessionRepository chatSessionRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final RepositoryInfoRepository repositoryInfoRepository;
    private final VectorStoreService vectorStoreService;
    private final GeminiService geminiService;
    private final AnalysisReportRepository analysisReportRepository;

    public ChatService(
            ChatSessionRepository chatSessionRepository,
            ChatMessageRepository chatMessageRepository,
            RepositoryInfoRepository repositoryInfoRepository,
            VectorStoreService vectorStoreService,
            GeminiService geminiService,
            AnalysisReportRepository analysisReportRepository) {
        this.chatSessionRepository = chatSessionRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.repositoryInfoRepository = repositoryInfoRepository;
        this.vectorStoreService = vectorStoreService;
        this.geminiService = geminiService;
        this.analysisReportRepository = analysisReportRepository;
    }

    @Transactional
    public ChatSession createSession(Long repositoryId, String title, User user) {
        RepositoryInfo repository = repositoryInfoRepository.findById(repositoryId)
                .orElseThrow(() -> new IllegalArgumentException("Repository not found"));
        if (analysisReportRepository.findFirstByRepositoryIdAndUserIdOrderByCreatedAtDesc(repositoryId, user.getId()).isEmpty()) {
            throw new IllegalArgumentException("Repository has not been analyzed by this user");
        }
        if (!"READY".equals(repository.getIndexingStatus())) {
            throw new IllegalStateException("Repository indexing is " +
                    repository.getIndexingStatus() + ". Chat is unavailable until indexing completes successfully.");
        }

        ChatSession session = ChatSession.builder()
                .repository(repository)
                .user(user)
                .title(title != null ? title : "Chat about " + repository.getName())
                .build();

        return chatSessionRepository.save(session);
    }

    public List<ChatSession> getUserSessions(Long userId, Long repositoryId) {
        if (repositoryId != null) {
            return chatSessionRepository.findAllByUserIdAndRepositoryIdOrderByCreatedAtDesc(userId, repositoryId);
        }
        return chatSessionRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
    }

    public List<ChatMessage> getSessionMessages(Long sessionId) {
        return chatMessageRepository.findAllBySessionIdOrderByCreatedAtAsc(sessionId);
    }

    @Transactional
    public ChatMessage sendMessage(Long sessionId, String messageText) {
        ChatSession session = chatSessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Chat session not found"));

        // Save User Message
        ChatMessage userMessage = ChatMessage.builder()
                .session(session)
                .sender("USER")
                .messageText(messageText)
                .build();
        chatMessageRepository.save(userMessage);

        // 1. RAG: Query similar chunks from Vector Store
        List<CodeChunker.CodeChunk> relevantChunks = vectorStoreService.querySimilarChunks(
                session.getRepository().getId(),
                messageText,
                5 // Retrieve top 5 matches
        );

        // 2. Build LLM Grounded Prompt
        StringBuilder promptBuilder = new StringBuilder();
        promptBuilder.append("You are an expert developer assistant. Answer the user's question about the repository: '")
                .append(session.getRepository().getOwner()).append("/").append(session.getRepository().getName())
                .append("'.\n\n");
        
        promptBuilder.append("Here is the relevant code context fetched from the repository:\n");
        if (relevantChunks.isEmpty()) {
            promptBuilder.append("[No specific matching code files were found in the index. Use general knowledge if appropriate but warn the user.]\n");
        } else {
            for (CodeChunker.CodeChunk chunk : relevantChunks) {
                promptBuilder.append("--- File: ").append(chunk.getFilePath())
                        .append(" (Lines ").append(chunk.getStartLine()).append("-").append(chunk.getEndLine()).append(") ---\n")
                        .append(chunk.getContent()).append("\n\n");
            }
        }

        promptBuilder.append("User's Question: ").append(messageText).append("\n\n");
        promptBuilder.append("Instructions:\n")
                .append("1. Answer the question accurately, citing specific file names and line numbers from the provided context.\n")
                .append("2. Ground your response in the provided code snippet context. Do not make up facts or components that are not mentioned.\n")
                .append("3. If the answer is not present in the provided snippets, look at the project's meta description: '")
                .append(session.getRepository().getDescription()).append("'. If you still cannot answer, state that you don't have enough context to answer accurately.\n")
                .append("4. Format your output with neat markdown headings, list points, and code blocks for readability.\n");

        // 3. Call Gemini
        String aiResponseText;
        try {
            aiResponseText = geminiService.generateContent(promptBuilder.toString(), "gemini-2.5-flash", false);
        } catch (Exception e) {
            throw new IllegalStateException("Gemini API request failed. Please verify the configured API key.", e);
        }

        // Save AI Message
        ChatMessage aiMessage = ChatMessage.builder()
                .session(session)
                .sender("AI")
                .messageText(aiResponseText)
                .build();
        
        return chatMessageRepository.save(aiMessage);
    }
}
