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
    
    @Value("${app.gemini.api-key:}")
    private String apiKey;

    @Value("${app.gemini.api-url:https://generativelanguage.googleapis.com/v1beta/models}")
    private String apiUrl;

    public GeminiService() {
        this.restTemplate = new RestTemplate();
    }

    // Dynamic setter to allow configuring key via frontend/settings
    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public boolean isApiKeyConfigured() {
        return StringUtils.hasText(apiKey);
    }

    public String generateContent(String prompt, String model, boolean requestJson) {
        if (!isApiKeyConfigured()) {
            throw new IllegalStateException("Google Gemini API Key is not configured. Please set GEMINI_API_KEY or configure it in settings.");
        }

        // Default model to gemini-2.5-flash or gemini-1.5-flash if empty
        String selectedModel = StringUtils.hasText(model) ? model : "gemini-2.5-flash";
        String url = String.format("%s/%s:generateContent?key=%s", apiUrl, selectedModel, apiKey);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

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
            // If 2.5-flash fails, retry with 1.5-flash as a fallback
            if ("gemini-2.5-flash".equals(selectedModel)) {
                try {
                    String fallbackUrl = String.format("%s/%s:generateContent?key=%s", apiUrl, "gemini-1.5-flash", apiKey);
                    ResponseEntity<Map> response = restTemplate.postForEntity(fallbackUrl, entity, Map.class);
                    return extractTextFromResponse(response.getBody());
                } catch (Exception ex) {
                    throw new RuntimeException("Gemini API call failed: " + ex.getMessage(), ex);
                }
            }
            throw new RuntimeException("Gemini API call failed: " + e.getMessage(), e);
        }
    }

    public List<Double> generateEmbedding(String text) {
        if (!isApiKeyConfigured()) {
            throw new IllegalStateException("Google Gemini API Key is not configured. Embedding cannot be generated.");
        }

        String url = String.format("%s/text-embedding-004:embedContent?key=%s", apiUrl, apiKey);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        // Build payload:
        // {
        //   "model": "models/text-embedding-004",
        //   "content": {
        //     "parts": [{ "text": "..." }]
        //   }
        // }
        Map<String, Object> part = new HashMap<>();
        part.put("text", text);

        Map<String, Object> contentObj = new HashMap<>();
        contentObj.put("parts", Collections.singletonList(part));

        Map<String, Object> payload = new HashMap<>();
        payload.put("model", "models/text-embedding-004");
        payload.put("content", contentObj);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            Map<String, Object> body = response.getBody();
            if (body != null && body.containsKey("embedding")) {
                Map<String, Object> embedding = (Map<String, Object>) body.get("embedding");
                if (embedding.containsKey("values")) {
                    List<Number> values = (List<Number>) embedding.get("values");
                    List<Double> doubleValues = new ArrayList<>();
                    for (Number n : values) {
                        doubleValues.add(n.doubleValue());
                    }
                    return doubleValues;
                }
            }
            throw new RuntimeException("Failed to parse embedding values from response.");
        } catch (Exception e) {
            throw new RuntimeException("Gemini Embedding API call failed: " + e.getMessage(), e);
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
