package com.gitinsight.controller;

import com.gitinsight.dto.ChatMessageRequest;
import com.gitinsight.dto.CreateSessionRequest;
import com.gitinsight.model.ChatMessage;
import com.gitinsight.model.ChatSession;
import com.gitinsight.model.User;
import com.gitinsight.repository.ChatSessionRepository;
import com.gitinsight.repository.UserRepository;
import com.gitinsight.service.ChatService;
import com.gitinsight.service.ReindexRequiredException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final ChatSessionRepository chatSessionRepository;
    private final UserRepository userRepository;

    public ChatController(
            ChatService chatService,
            ChatSessionRepository chatSessionRepository,
            UserRepository userRepository) {
        this.chatService = chatService;
        this.chatSessionRepository = chatSessionRepository;
        this.userRepository = userRepository;
    }

    private User getAuthenticatedUser(Principal principal) {
        return userRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + principal.getName()));
    }

    @PostMapping("/sessions")
    public ResponseEntity<?> createSession(@Valid @RequestBody CreateSessionRequest request, Principal principal) {
        User user = getAuthenticatedUser(principal);
        try {
            ChatSession session = chatService.createSession(request.getRepositoryId(), request.getTitle(), user);
            return ResponseEntity.ok(session);
        } catch (ReindexRequiredException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("code", "REINDEX_REQUIRED", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Chat session could not be created"));
        }
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<ChatSession>> getSessions(
            @RequestParam(required = false) Long repositoryId,
            Principal principal) {
        User user = getAuthenticatedUser(principal);
        List<ChatSession> sessions = chatService.getUserSessions(user.getId(), repositoryId);
        return ResponseEntity.ok(sessions);
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public ResponseEntity<?> getMessages(@PathVariable Long sessionId, Principal principal) {
        User user = getAuthenticatedUser(principal);
        return chatSessionRepository.findById(sessionId)
                .map(session -> {
                    if (!session.getUser().getId().equals(user.getId())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied"));
                    }
                    List<ChatMessage> messages = chatService.getSessionMessages(sessionId);
                    return ResponseEntity.ok(messages);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/sessions/{sessionId}/messages")
    public ResponseEntity<?> sendMessage(
            @PathVariable Long sessionId,
            @Valid @RequestBody ChatMessageRequest request,
            Principal principal) {
        User user = getAuthenticatedUser(principal);
        return chatSessionRepository.findById(sessionId)
                .map(session -> {
                    if (!session.getUser().getId().equals(user.getId())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied"));
                    }
                    try {
                        ChatMessage responseMessage = chatService.sendMessage(sessionId, request.getMessageText());
                        return ResponseEntity.ok(responseMessage);
                    } catch (ReindexRequiredException e) {
                        return ResponseEntity.status(HttpStatus.CONFLICT)
                                .body(Map.of("code", "REINDEX_REQUIRED", "message", e.getMessage()));
                    } catch (Exception e) {
                        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                .body(Map.of("message", "The repository chat response could not be generated"));
                    }
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
