package com.gitinsight.controller;

import com.gitinsight.dto.ChatMessageRequest;
import com.gitinsight.model.ChatSession;
import com.gitinsight.model.User;
import com.gitinsight.repository.ChatSessionRepository;
import com.gitinsight.repository.UserRepository;
import com.gitinsight.service.ChatService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ChatControllerAuthorizationTest {

    @Test
    void rejectsMessageRequestsForAnotherUsersSession() {
        ChatService chatService = mock(ChatService.class);
        ChatSessionRepository sessions = mock(ChatSessionRepository.class);
        UserRepository users = mock(UserRepository.class);
        User owner = new User();
        owner.setId(1L);
        User requester = new User();
        requester.setId(2L);
        ChatSession session = new ChatSession();
        session.setUser(owner);

        when(users.findByUsername("requester")).thenReturn(Optional.of(requester));
        when(sessions.findById(10L)).thenReturn(Optional.of(session));

        ChatMessageRequest request = new ChatMessageRequest();
        request.setMessageText("question");
        ChatController controller = new ChatController(chatService, sessions, users);

        ResponseEntity<?> response = controller.sendMessage(10L, request, () -> "requester");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verifyNoInteractions(chatService);
    }
}
