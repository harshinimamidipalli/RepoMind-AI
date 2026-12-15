package com.gitinsight.service;

import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class VectorStoreService {

    private final GeminiService geminiService;
    private final RestTemplate restTemplate;

    @Value("${app.chroma.url:http://localhost:8000}")
    private String chromaUrl;

    @Value("${app.chroma.fallback-to-in-memory:false}")
    private boolean fallbackToInMemory;

    // In-memory database fallback cache
    private final Map<Long, List<EmbeddedChunk>> inMemoryStore = new ConcurrentHashMap<>();
    
    // Tracks whether ChromaDB is currently reachable
    private Boolean isChromaAvailable = null;

    @Data
    public static class EmbeddedChunk {
        private CodeChunker.CodeChunk chunk;
        private List<Double> embedding;
    }

    public VectorStoreService(GeminiService geminiService) {
        this.geminiService = geminiService;
        this.restTemplate = new RestTemplate();
    }

    private boolean checkChromaAvailability() {
        if (!fallbackToInMemory) {
            return true; // Force Chroma usage, will throw error if not available
        }
        try {
            // Heartbeat endpoint for ChromaDB is GET /api/v1/heartbeat
            restTemplate.getForObject(chromaUrl + "/api/v1/heartbeat", Map.class);
            isChromaAvailable = true;
        } catch (Exception e) {
            isChromaAvailable = false;
        }
        return isChromaAvailable;
    }

    private String getCollectionName(Long repositoryId) {
        return "repo_collection_" + repositoryId;
    }

    public void storeChunks(Long repositoryId, List<CodeChunker.CodeChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            throw new IllegalStateException("No source chunks were available to index");
        }

        // Generate embeddings in batch/loop using Gemini
        List<EmbeddedChunk> embeddedChunks = new ArrayList<>();
        for (CodeChunker.CodeChunk chunk : chunks) {
            try {
                List<Double> embedding = geminiService.generateEmbedding(chunk.getContent());
                EmbeddedChunk ec = new EmbeddedChunk();
                ec.setChunk(chunk);
                ec.setEmbedding(embedding);
                embeddedChunks.add(ec);
            } catch (Exception e) {
                throw new IllegalStateException("Embedding generation failed", e);
            }
        }

        if (checkChromaAvailability()) {
            try {
                storeInChroma(repositoryId, embeddedChunks);
                return;
            } catch (Exception e) {
                isChromaAvailable = false;
                throw new IllegalStateException("ChromaDB indexing failed: " + e.getMessage(), e);
            }
        }

        if (fallbackToInMemory) {
            inMemoryStore.put(repositoryId, embeddedChunks);
            return;
        }
        throw new IllegalStateException("ChromaDB is unavailable");
    }

    private void storeInChroma(Long repositoryId, List<EmbeddedChunk> embeddedChunks) {
        String collectionName = getCollectionName(repositoryId);
        
        // 1. Create Collection (or get if exists)
        // POST /api/v1/collections
        Map<String, Object> createPayload = new HashMap<>();
        createPayload.put("name", collectionName);
        Map<String, String> metadata = new HashMap<>();
        metadata.put("hnsw:space", "cosine");
        createPayload.put("metadata", metadata);
        createPayload.put("get_or_create", true);

        Map<String, Object> collectionInfo;
        try {
            collectionInfo = restTemplate.postForObject(chromaUrl + "/api/v1/collections", createPayload, Map.class);
        } catch (Exception e) {
            throw new RuntimeException("ChromaDB create collection failed: " + e.getMessage(), e);
        }

        if (collectionInfo == null || !collectionInfo.containsKey("id")) {
            throw new RuntimeException("Could not create/retrieve collection ID from ChromaDB");
        }
        String collectionId = (String) collectionInfo.get("id");

        // 2. Add embeddings to collection
        // POST /api/v1/collections/{id}/add
        List<String> ids = new ArrayList<>();
        List<List<Double>> embeddings = new ArrayList<>();
        List<String> documents = new ArrayList<>();
        List<Map<String, Object>> metadatas = new ArrayList<>();

        for (int i = 0; i < embeddedChunks.size(); i++) {
            EmbeddedChunk ec = embeddedChunks.get(i);
            ids.add("chunk_" + repositoryId + "_" + i);
            embeddings.add(ec.getEmbedding());
            documents.add(ec.getChunk().getContent());

            Map<String, Object> meta = new HashMap<>();
            meta.put("file_path", ec.getChunk().getFilePath());
            meta.put("start_line", ec.getChunk().getStartLine());
            meta.put("end_line", ec.getChunk().getEndLine());
            metadatas.add(meta);
        }

        Map<String, Object> addPayload = new HashMap<>();
        addPayload.put("ids", ids);
        addPayload.put("embeddings", embeddings);
        addPayload.put("documents", documents);
        addPayload.put("metadatas", metadatas);

        try {
            restTemplate.postForObject(chromaUrl + "/api/v1/collections/" + collectionId + "/add", addPayload, Map.class);
        } catch (Exception e) {
            throw new RuntimeException("ChromaDB add documents failed: " + e.getMessage(), e);
        }
    }

    public List<CodeChunker.CodeChunk> querySimilarChunks(Long repositoryId, String queryText, int limit) {
        List<Double> queryEmbedding = geminiService.generateEmbedding(queryText);

        if (checkChromaAvailability()) {
            try {
                return queryFromChroma(repositoryId, queryEmbedding, limit);
            } catch (Exception e) {
                isChromaAvailable = false;
                throw new IllegalStateException("ChromaDB retrieval failed: " + e.getMessage(), e);
            }
        }

        if (fallbackToInMemory) {
            List<EmbeddedChunk> repoChunks = inMemoryStore.get(repositoryId);
            if (repoChunks == null || repoChunks.isEmpty()) {
                return Collections.emptyList();
            }

            return repoChunks.stream()
                    .map(chunk -> {
                        double similarity = cosineSimilarity(queryEmbedding, chunk.getEmbedding());
                        return new AbstractMap.SimpleEntry<>(chunk.getChunk(), similarity);
                    })
                    .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                    .limit(limit)
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toList());
        }
        throw new IllegalStateException("ChromaDB is unavailable");
    }

    private List<CodeChunker.CodeChunk> queryFromChroma(Long repositoryId, List<Double> queryEmbedding, int limit) {
        String collectionName = getCollectionName(repositoryId);

        // Get collection ID
        Map<String, Object> collectionInfo = restTemplate.getForObject(chromaUrl + "/api/v1/collections/" + collectionName, Map.class);
        if (collectionInfo == null || !collectionInfo.containsKey("id")) {
            return Collections.emptyList();
        }
        String collectionId = (String) collectionInfo.get("id");

        // Query collection
        // POST /api/v1/collections/{id}/query
        Map<String, Object> queryPayload = new HashMap<>();
        queryPayload.put("query_embeddings", Collections.singletonList(queryEmbedding));
        queryPayload.put("n_results", limit);

        Map response = restTemplate.postForObject(chromaUrl + "/api/v1/collections/" + collectionId + "/query", queryPayload, Map.class);
        if (response == null || !response.containsKey("documents")) {
            return Collections.emptyList();
        }

        List<List<String>> documentsList = (List<List<String>>) response.get("documents");
        List<List<Map<String, Object>>> metadatasList = (List<List<Map<String, Object>>>) response.get("metadatas");

        if (documentsList.isEmpty() || documentsList.get(0).isEmpty()) {
            return Collections.emptyList();
        }

        List<CodeChunker.CodeChunk> results = new ArrayList<>();
        List<String> docs = documentsList.get(0);
        List<Map<String, Object>> metas = metadatasList.get(0);

        for (int i = 0; i < docs.size(); i++) {
            String content = docs.get(i);
            Map<String, Object> meta = metas.get(i);
            
            int startLine = meta.get("start_line") instanceof Number ? ((Number) meta.get("start_line")).intValue() : 1;
            int endLine = meta.get("end_line") instanceof Number ? ((Number) meta.get("end_line")).intValue() : 1;

            results.add(CodeChunker.CodeChunk.builder()
                    .content(content)
                    .filePath((String) meta.get("file_path"))
                    .startLine(startLine)
                    .endLine(endLine)
                    .build());
        }

        return results;
    }

    public void deleteRepositoryIndex(Long repositoryId) {
        inMemoryStore.remove(repositoryId);

        if (checkChromaAvailability()) {
            try {
                String collectionName = getCollectionName(repositoryId);
                restTemplate.delete(chromaUrl + "/api/v1/collections/" + collectionName);
            } catch (Exception e) {
                // Ignore failure on delete
            }
        }
    }

    private double cosineSimilarity(List<Double> vectorA, List<Double> vectorB) {
        if (vectorA.size() != vectorB.size()) {
            return 0.0;
        }
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < vectorA.size(); i++) {
            double a = vectorA.get(i);
            double b = vectorB.get(i);
            dotProduct += a * b;
            normA += a * a;
            normB += b * b;
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
