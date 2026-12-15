package com.gitinsight.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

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

    @Test
    void detectsTruncatedFileTrees() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        ReflectionTestUtils.setField(service, "restTemplate", restTemplate);
        server.expect(org.springframework.test.web.client.ExpectedCount.once(),
                        requestTo("https://api.github.com/repos/acme/widget/git/trees/main?recursive=true"))
                .andRespond(withSuccess("{\"truncated\":true,\"tree\":[]}", MediaType.APPLICATION_JSON));

        service.fetchFileTree("acme", "widget", "main");

        assertTrue(service.wasFileTreeTruncated());
        server.verify();
    }
}
