package com.gitinsight.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiServiceTest {

    private RestTemplate restTemplate;
    private MockRestServiceServer server;
    private GeminiService service;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        service = new GeminiService(restTemplate, "test-key",
                "https://generativelanguage.googleapis.com/v1beta/models",
                "gemini-4-neon", "gemini-embedding-2", 768);
    }

    @Test
    void generatesContentWithConfiguredModel() {
        server.expect(once(), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-4-neon:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andRespond(withSuccess("""
                        {"candidates":[{"content":{"parts":[{"text":"Repository answer"}]}}]}
                        """, MediaType.APPLICATION_JSON));

        assertEquals("Repository answer", service.generateContent("Question", null, false));
        server.verify();
    }

    @Test
    void sendsEmbedding2DocumentFormatAndParses768Dimensions() {
        List<Double> values = java.util.stream.IntStream.range(0, 768)
                .mapToObj(i -> 0.1).toList();

        server.expect(once(), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-embedding-2:embedContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.model").value("models/gemini-embedding-2"))
                .andExpect(jsonPath("$.output_dimensionality").value(768))
                .andExpect(jsonPath("$.content.parts[0].text").value("title: src/Main.java | text: source code"))
                .andRespond(withSuccess("{\"embedding\":{\"values\":" +
                        values.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",", "[", "]")) +
                        "}}", MediaType.APPLICATION_JSON));

        List<Double> result = service.generateDocumentEmbedding("src/Main.java", "source code");
        assertEquals(768, result.size());
        server.verify();
    }

    @Test
    void sendsDocumentedCodeRetrievalQueryFormat() {
        List<Double> values = java.util.stream.IntStream.range(0, 768)
                .mapToObj(i -> 0.1).toList();
        server.expect(once(), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-embedding-2:embedContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.content.parts[0].text").value("task: code retrieval | query: Where is authentication configured?"))
                .andRespond(withSuccess("{\"embedding\":{\"values\":" +
                        values.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",", "[", "]")) +
                        "}}", MediaType.APPLICATION_JSON));

        assertEquals(768, service.generateQueryEmbedding("Where is authentication configured?").size());
        server.verify();
    }

    @Test
    void rejectsUnexpectedEmbeddingDimensions() {
        server.expect(once(), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-embedding-2:embedContent"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"embedding\":{\"values\":[0.1,0.2]}}", MediaType.APPLICATION_JSON));

        assertThrows(RuntimeException.class, () -> service.generateDocumentEmbedding("src/Main.java", "source code"));
        server.verify();
    }
}
