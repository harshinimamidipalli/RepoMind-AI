package com.gitinsight.controller;

import com.gitinsight.service.GeminiService;
import com.gitinsight.service.GitHubService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SettingsControllerTest {

    @Test
    void statusDoesNotExposeCredentials() {
        GeminiService gemini = mock(GeminiService.class);
        GitHubService github = mock(GitHubService.class);
        when(gemini.isApiKeyConfigured()).thenReturn(true);
        when(github.isTokenConfigured()).thenReturn(false);

        SettingsController controller = new SettingsController(gemini, github);
        ResponseEntity<?> response = controller.getSettingsStatus();
        Map<?, ?> body = (Map<?, ?>) response.getBody();

        assertEquals(true, body.get("geminiConfigured"));
        assertEquals(false, body.get("githubConfigured"));
        assertFalse(body.toString().contains("test-key"));
        verify(gemini).isApiKeyConfigured();
        verify(github).isTokenConfigured();
    }
}
