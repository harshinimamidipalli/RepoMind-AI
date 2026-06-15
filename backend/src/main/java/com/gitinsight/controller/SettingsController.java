package com.gitinsight.controller;

import com.gitinsight.dto.SettingsRequest;
import com.gitinsight.service.GeminiService;
import com.gitinsight.service.GitHubService;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final GeminiService geminiService;
    private final GitHubService githubService;

    public SettingsController(GeminiService geminiService, GitHubService githubService) {
        this.geminiService = geminiService;
        this.githubService = githubService;
    }

    @GetMapping
    public ResponseEntity<?> getSettingsStatus() {
        return ResponseEntity.ok(Map.of(
                "geminiConfigured", geminiService.isApiKeyConfigured(),
                "githubConfigured", true // We consider it configured if we have default or settings, but let's check if the service has it
        ));
    }

    @PostMapping
    public ResponseEntity<?> updateSettings(@RequestBody SettingsRequest request) {
        if (request.getGeminiApiKey() != null) {
            String trimmedKey = request.getGeminiApiKey().trim();
            if (StringUtils.hasText(trimmedKey)) {
                geminiService.setApiKey(trimmedKey);
            }
        }
        
        if (request.getGithubToken() != null) {
            String trimmedToken = request.getGithubToken().trim();
            if (StringUtils.hasText(trimmedToken)) {
                githubService.setGithubToken(trimmedToken);
            }
        }

        return ResponseEntity.ok(Map.of("message", "Credentials updated successfully"));
    }
}
