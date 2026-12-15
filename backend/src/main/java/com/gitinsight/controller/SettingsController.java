package com.gitinsight.controller;

import com.gitinsight.service.GeminiService;
import com.gitinsight.service.GitHubService;
import org.springframework.http.ResponseEntity;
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
                "githubConfigured", githubService.isTokenConfigured()
        ));
    }
}
