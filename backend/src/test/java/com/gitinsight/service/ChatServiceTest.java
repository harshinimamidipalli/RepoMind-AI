package com.gitinsight.service;

import com.gitinsight.model.*;
import com.gitinsight.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ChatServiceTest {

    private ChatSessionRepository chatSessionRepository;
    private ChatMessageRepository chatMessageRepository;
    private VectorStoreService vectorStoreService;
    private GeminiService geminiService;
    private ChatService chatService;
    private ChatSession session;

    @BeforeEach
    void setUp() {
        chatSessionRepository = mock(ChatSessionRepository.class);
        chatMessageRepository = mock(ChatMessageRepository.class);
        RepositoryInfoRepository repositoryInfoRepository = mock(RepositoryInfoRepository.class);
        vectorStoreService = mock(VectorStoreService.class);
        geminiService = mock(GeminiService.class);
        AnalysisReportRepository analysisReportRepository = mock(AnalysisReportRepository.class);
        chatService = new ChatService(
                chatSessionRepository,
                chatMessageRepository,
                repositoryInfoRepository,
                vectorStoreService,
                geminiService,
                analysisReportRepository);

        RepositoryInfo repositoryInfo = new RepositoryInfo();
        repositoryInfo.setName("sample");
        repositoryInfo.setOwner("owner");
        repositoryInfo.setDescription("sample project");
        session = new ChatSession();
        session.setId(10L);
        session.setRepository(repositoryInfo);
        when(chatSessionRepository.findById(10L)).thenReturn(Optional.of(session));
        when(vectorStoreService.querySimilarChunks(repositoryInfo, "question", 5))
                .thenReturn(List.of(CodeChunker.CodeChunk.builder()
                        .filePath("src/App.java")
                        .startLine(1)
                        .endLine(2)
                        .content("source")
                        .build()));
    }

    @Test
    void geminiFailurePersistsNeitherMessage() {
        when(geminiService.generateContent(any(), any(), eq(false)))
                .thenThrow(new IllegalStateException("Gemini unavailable"));

        assertThrows(IllegalStateException.class, () -> chatService.sendMessage(10L, "question"));

        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void successfulGenerationPersistsUserAndAiMessagesTogether() {
        when(geminiService.generateContent(any(), any(), eq(false))).thenReturn("answer");
        when(chatMessageRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ChatMessage result = chatService.sendMessage(10L, "question");

        ArgumentCaptor<Iterable<ChatMessage>> messagesCaptor = ArgumentCaptor.forClass(Iterable.class);
        verify(chatMessageRepository).saveAll(messagesCaptor.capture());
        List<ChatMessage> messages = toList(messagesCaptor.getValue());
        assertEquals(2, messages.size());
        assertEquals("USER", messages.get(0).getSender());
        assertEquals("question", messages.get(0).getMessageText());
        assertEquals("AI", messages.get(1).getSender());
        assertEquals("answer", messages.get(1).getMessageText());
        assertSame(messages.get(1), result);
    }

    @Test
    void persistenceFailureDoesNotReturnSuccessfulResponse() {
        when(geminiService.generateContent(any(), any(), eq(false))).thenReturn("answer");
        when(chatMessageRepository.saveAll(any())).thenThrow(new IllegalStateException("database unavailable"));

        assertThrows(IllegalStateException.class, () -> chatService.sendMessage(10L, "question"));

        verify(chatMessageRepository).saveAll(any());
    }

    @Test
    void sendMessageDoesNotWrapExternalCallsInLongTransaction() throws NoSuchMethodException {
        assertNull(ChatService.class.getMethod("sendMessage", Long.class, String.class)
                .getAnnotation(Transactional.class));
    }

    private List<ChatMessage> toList(Iterable<ChatMessage> values) {
        java.util.ArrayList<ChatMessage> messages = new java.util.ArrayList<>();
        values.forEach(messages::add);
        return messages;
    }
}
