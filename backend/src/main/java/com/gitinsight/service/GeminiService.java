package com.gitinsight.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Service
public class GeminiService {

    private final RestTemplate restTemplate;
    private final String apiKey;
    private final String apiUrl;
    private final String generationModel;
    private final String embeddingModel;
    private final int embeddingDimensions;

    public GeminiService(
            @Value("${app.gemini.api-key:}") String apiKey,
            @Value("${app.gemini.api-url:https://generativelanguage.googleapis.com/v1beta/models}") String apiUrl,
            @Value("${app.gemini.generation-model:gemini-4-neon}") String generationModel,
            @Value("${app.gemini.embedding-model:gemini-embedding-2}") String embeddingModel,
            @Value("${app.gemini.embedding-dimensions:768}") int embeddingDimensions) {
        this(new RestTemplate(), apiKey, apiUrl, generationModel, embeddingModel, embeddingDimensions);
    }

    GeminiService(RestTemplate restTemplate, String apiKey, String apiUrl,
                  String generationModel, String embeddingModel, int embeddingDimensions) {
        this.restTemplate = restTemplate;
        this.apiKey = apiKey;
        this.apiUrl = apiUrl;
        this.generationModel = generationModel;
        this.embeddingModel = embeddingModel;
        this.embeddingDimensions = embeddingDimensions;
    }

    public boolean isApiKeyConfigured() {
        return StringUtils.hasText(apiKey);
    }

    public String getEmbeddingModel() {
        return embeddingModel;
    }

    public int getEmbeddingDimensions() {
        return embeddingDimensions;
    }

    public String generateContent(String prompt, String model, boolean requestJson) {
        if (!isApiKeyConfigured()) {
            throw new IllegalStateException("Google Gemini API Key is not configured. Please set GEMINI_API_KEY or configure it in settings.");
        }

        String selectedModel = StringUtils.hasText(model) ? model : generationModel;
        String url = String.format("%s/%s:generateContent", apiUrl, selectedModel);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("x-goog-api-key", apiKey);

        // Build Payload:
        // {
        //   "contents": [{"parts": [{"text": "..."}]}],
        //   "generationConfig": { "temperature": 0.2 }
        // }
        Map<String, Object> part = new HashMap<>();
        part.put("text", prompt);

        Map<String, Object> contentObj = new HashMap<>();
        contentObj.put("parts", Collections.singletonList(part));

        Map<String, Object> payload = new HashMap<>();
        payload.put("contents", Collections.singletonList(contentObj));

        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("temperature", 0.2);
        if (requestJson) {
            generationConfig.put("responseMimeType", "application/json");
        }
        payload.put("generationConfig", generationConfig);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            return extractTextFromResponse(response.getBody());
        } catch (Exception e) {
            throw new RuntimeException("Gemini API call failed", e);
        }
    }

    public List<Double> generateDocumentEmbedding(String filePath, String text) {
        return requestEmbedding("title: " + filePath + " | text: " + text);
    }

    public List<Double> generateQueryEmbedding(String text) {
        return requestEmbedding("task: code retrieval | query: " + text);
    }

    private List<Double> requestEmbedding(String text) {
        if (!isApiKeyConfigured()) {
            throw new IllegalStateException("Google Gemini API Key is not configured. Embedding cannot be generated.");
        }

        String url = String.format("%s/%s:embedContent", apiUrl, embeddingModel);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("x-goog-api-key", apiKey);

        Map<String, Object> part = new HashMap<>();
        part.put("text", text);

        Map<String, Object> contentObj = new HashMap<>();
        contentObj.put("parts", Collections.singletonList(part));

        Map<String, Object> payload = new HashMap<>();
        payload.put("model", "models/" + embeddingModel);
        payload.put("content", contentObj);
        payload.put("output_dimensionality", embeddingDimensions);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            Map<String, Object> body = response.getBody();
            if (body != null) {
                Map<String, Object> embedding = (Map<String, Object>) body.get("embedding");
                if (embedding == null && body.containsKey("embeddings")) {
                    List<Map<String, Object>> embeddings = (List<Map<String, Object>>) body.get("embeddings");
                    if (!embeddings.isEmpty()) {
                        embedding = embeddings.get(0);
                    }
                }
                if (embedding != null && embedding.containsKey("values")) {
                    List<Number> values = (List<Number>) embedding.get("values");
                    List<Double> doubleValues = new ArrayList<>();
                    for (Number n : values) {
                        doubleValues.add(n.doubleValue());
                    }
                    if (doubleValues.size() != embeddingDimensions) {
                        throw new RuntimeException("Unexpected embedding dimension");
                    }
                    return doubleValues;
                }
            }
            throw new RuntimeException("Failed to parse embedding values from response.");
        } catch (Exception e) {
            throw new RuntimeException("Gemini Embedding API call failed", e);
        }
    }

    private String extractTextFromResponse(Map<String, Object> body) {
        if (body == null || !body.containsKey("candidates")) {
            throw new RuntimeException("Invalid response from Gemini API");
        }

        List<Map<String, Object>> candidates = (List<Map<String, Object>>) body.get("candidates");
        if (candidates.isEmpty()) {
            throw new RuntimeException("No candidates returned from Gemini API");
        }

        Map<String, Object> candidate = candidates.get(0);
        Map<String, Object> content = (Map<String, Object>) candidate.get("content");
        if (content == null || !content.containsKey("parts")) {
            throw new RuntimeException("No content or parts returned in Gemini candidate");
        }

        List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
        if (parts.isEmpty()) {
            throw new RuntimeException("Empty parts array returned in Gemini candidate");
        }

        return (String) parts.get(0).get("text");
    }
}
