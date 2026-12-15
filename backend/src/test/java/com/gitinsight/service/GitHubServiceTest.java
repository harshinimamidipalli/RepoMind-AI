package com.gitinsight.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GitHubServiceTest {

    private final GitHubService service = new GitHubService("");

    @Test
    void parsesGitHubUrlAndRemovesGitSuffix() {
        assertArrayEquals(
                new String[]{"harshinimamidipalli", "RepoMind-AI"},
                service.parseRepoUrl("https://github.com/harshinimamidipalli/RepoMind-AI.git")
        );
    }

    @Test
    void rejectsNonGitHubUrls() {
        assertThrows(IllegalArgumentException.class,
                () -> service.parseRepoUrl("https://example.com/owner/repo"));
    }

    @Test
    void rejectsBlankUrls() {
        assertThrows(IllegalArgumentException.class, () -> service.parseRepoUrl(" "));
    }
}
