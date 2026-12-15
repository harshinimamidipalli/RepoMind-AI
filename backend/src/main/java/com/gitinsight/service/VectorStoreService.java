package com.gitinsight.service;

import lombok.Data;
import com.gitinsight.model.RepositoryInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.UUID;
import com.gitinsight.repository.RepositoryInfoRepository;

@Service
public class VectorStoreService {
    private static final Logger logger = LoggerFactory.getLogger(VectorStoreService.class);

    private final GeminiService geminiService;
    private final RestTemplate restTemplate;
    private final RepositoryIndexCoordinator repositoryIndexCoordinator;

    @Value("${app.chroma.url:http://localhost:8000}")
    private String chromaUrl;

    @Value("${app.chroma.fallback-to-in-memory:false}")
    private boolean fallbackToInMemory;

    @Value("${app.gemini.embedding-model:gemini-embedding-2}")
    private String embeddingModel;

    @Value("${app.gemini.embedding-dimensions:768}")
    private int embeddingDimensions;

    // In-memory database fallback cache
    private final Map<String, List<EmbeddedChunk>> inMemoryStore = new ConcurrentHashMap<>();
    
    // Tracks whether ChromaDB is currently reachable
    private Boolean isChromaAvailable = null;

    @Data
    public static class EmbeddedChunk {
        private CodeChunker.CodeChunk chunk;
        private List<Double> embedding;
    }

    public record PreparedIndex(
            String collectionName, String embeddingModel, int dimensions, int chunkCount, long generation) {}

    public VectorStoreService(GeminiService geminiService, RepositoryIndexCoordinator repositoryIndexCoordinator) {
        this.geminiService = geminiService;
        this.repositoryIndexCoordinator = repositoryIndexCoordinator;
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

    public PreparedIndex prepareRepositoryIndex(
            Long repositoryId, long generation, List<CodeChunker.CodeChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            throw new IllegalStateException("No source chunks were available to index");
        }

        // Generate embeddings in batch/loop using Gemini
        List<EmbeddedChunk> embeddedChunks = new ArrayList<>();
        for (CodeChunker.CodeChunk chunk : chunks) {
            try {
                List<Double> embedding = geminiService.generateDocumentEmbedding(
                        chunk.getFilePath(), chunk.getContent());
                if (embedding.size() != embeddingDimensions) {
                    throw new IllegalStateException("Generated embedding dimension does not match configuration");
                }
                EmbeddedChunk ec = new EmbeddedChunk();
                ec.setChunk(chunk);
                ec.setEmbedding(embedding);
                embeddedChunks.add(ec);
            } catch (Exception e) {
                throw new IllegalStateException("Embedding generation failed", e);
            }
        }

        String collectionName = getVersionedCollectionName(repositoryId, generation);
        if (checkChromaAvailability()) {
            try {
                storeInChroma(collectionName, repositoryId, generation, embeddedChunks);
                int indexedCount = getCollectionCount(collectionName);
                if (indexedCount != embeddedChunks.size()) {
                    throw new IllegalStateException("ChromaDB indexed chunk count did not match expected count");
                }
                return new PreparedIndex(collectionName, embeddingModel, embeddingDimensions, indexedCount, generation);
            } catch (Exception e) {
                cleanupCandidate(collectionName);
                throw new IllegalStateException("ChromaDB replacement index could not be verified", e);
            }
        }

        if (fallbackToInMemory) {
            inMemoryStore.put(collectionName, embeddedChunks);
            return new PreparedIndex(collectionName, embeddingModel, embeddingDimensions, embeddedChunks.size(), generation);
        }
        throw new IllegalStateException("ChromaDB is unavailable");
    }

    public void activatePreparedIndex(Long repositoryId, long generation, PreparedIndex preparedIndex) {
        if (preparedIndex.generation() != generation) {
            cleanupCandidate(preparedIndex.collectionName());
            throw new StaleAnalysisGenerationException();
        }
        String oldCollection;
        try {
            oldCollection = repositoryIndexCoordinator.activateIfCurrent(
                    repositoryId,
                    generation,
                    preparedIndex.collectionName(),
                    preparedIndex.embeddingModel(),
                    preparedIndex.dimensions());
        } catch (RuntimeException e) {
            try {
                if (!repositoryIndexCoordinator.isActiveCollection(repositoryId, preparedIndex.collectionName())) {
                    cleanupCandidate(preparedIndex.collectionName());
                }
            } catch (RuntimeException verificationFailure) {
                logger.warn("Unable to determine whether failed activation made collection {} active; preserving it",
                        preparedIndex.collectionName(), verificationFailure);
            }
            throw e;
        }

        if (oldCollection != null && !oldCollection.equals(preparedIndex.collectionName())) {
            try {
                deleteCollection(oldCollection);
            } catch (RuntimeException cleanupFailure) {
                logger.warn("Unable to remove replaced ChromaDB collection after activation", cleanupFailure);
                throw new IllegalStateException(
                        "Replacement index is active, but the previous collection could not be removed",
                        cleanupFailure);
            }
        }
    }

    public void assertActiveIndexCompatible(RepositoryInfo repository) {
        if (repository.getEmbeddingModel() == null || repository.getEmbeddingDimensions() == null
                || repository.getActiveIndexCollection() == null
                || repository.getActiveIndexCollection().isBlank()) {
            throw requireReindex(repository, "Repository index is missing. Re-analyze this repository.");
        }
        if (!embeddingModel.equals(repository.getEmbeddingModel())) {
            throw requireReindex(repository, "Repository index uses a different embedding model. Re-analyze this repository.");
        }
        if (!Objects.equals(embeddingDimensions, repository.getEmbeddingDimensions())) {
            throw requireReindex(repository, "Repository index uses a different embedding dimension. Re-analyze this repository.");
        }
        if (fallbackToInMemory && inMemoryStore.containsKey(repository.getActiveIndexCollection())) {
            List<EmbeddedChunk> chunks = inMemoryStore.get(repository.getActiveIndexCollection());
            if (chunks == null || chunks.isEmpty()) {
                throw requireReindex(repository, "Repository index is missing. Re-analyze this repository.");
            }
            return;
        }
        if (fallbackToInMemory && !checkChromaAvailability()) {
            throw requireReindex(repository, "Repository index is unavailable. Re-analyze this repository.");
        }
        try {
            int count = getCollectionCount(repository.getActiveIndexCollection());
            if (count < 1) {
                throw requireReindex(repository, "Repository index is empty or missing. Re-analyze this repository.");
            }
        } catch (ReindexRequiredException e) {
            throw requireReindex(repository, e.getMessage());
        }
    }

    private ReindexRequiredException requireReindex(RepositoryInfo repository, String message) {
        if (!"REINDEX_REQUIRED".equals(repository.getIndexingStatus())) {
            repository.setIndexingStatus("REINDEX_REQUIRED");
            repository.setIndexingError(message);
            long generation = repository.getAnalysisGeneration() == null ? 0L : repository.getAnalysisGeneration();
            repositoryIndexCoordinator.markReindexRequired(repository.getId(), generation, message);
        }
        return new ReindexRequiredException(message);
    }

    private String getVersionedCollectionName(Long repositoryId, long generation) {
        return "repo_collection_" + repositoryId + "_g_" + generation + "_v_"
                + UUID.randomUUID().toString().replace("-", "");
    }

    private void storeInChroma(
            String collectionName, Long repositoryId, long generation, List<EmbeddedChunk> embeddedChunks) {
        
        // 1. Create Collection (or get if exists)
        // POST /api/v1/collections
        Map<String, Object> createPayload = new HashMap<>();
        createPayload.put("name", collectionName);
        Map<String, String> metadata = new HashMap<>();
        metadata.put("hnsw:space", "cosine");
        metadata.put("repository_id", repositoryId.toString());
        metadata.put("analysis_generation", Long.toString(generation));
        metadata.put("embedding_model", embeddingModel);
        metadata.put("embedding_dimensions", Integer.toString(embeddingDimensions));
        createPayload.put("metadata", metadata);
        createPayload.put("get_or_create", false);

        Map<String, Object> collectionInfo;
        try {
            collectionInfo = restTemplate.postForObject(chromaUrl + "/api/v1/collections", createPayload, Map.class);
        } catch (Exception e) {
            throw new RuntimeException("ChromaDB create collection failed", e);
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
            throw new RuntimeException("ChromaDB add documents failed", e);
        }
    }

    public List<CodeChunker.CodeChunk> querySimilarChunks(
            RepositoryInfo repository, String queryText, int limit) {
        RepositoryInfo retrievalRepository = repository;
        boolean retriedForReplacement = false;
        try {
            assertActiveIndexCompatible(retrievalRepository);
        } catch (ReindexRequiredException compatibilityFailure) {
            RepositoryInfo latestRepository =
                    repositoryIndexCoordinator.getLatestRepositoryIndex(retrievalRepository.getId());
            if (!isNewerReplacement(retrievalRepository, latestRepository)) {
                throw compatibilityFailure;
            }
            assertActiveIndexCompatible(latestRepository);
            retrievalRepository = latestRepository;
            retriedForReplacement = true;
        }

        List<Double> queryEmbedding = geminiService.generateQueryEmbedding(queryText);
        if (queryEmbedding.size() != embeddingDimensions) {
            throw new IllegalStateException("Query embedding dimension does not match active repository index");
        }

        if (checkChromaAvailability()) {
            try {
                return queryFromChroma(retrievalRepository.getActiveIndexCollection(), queryEmbedding, limit);
            } catch (IndexCollectionMissingException e) {
                if (retriedForReplacement) {
                    throw new IllegalStateException(
                            "Repository index changed during retrieval. Please retry the request.", e);
                }
                RepositoryInfo latestRepository =
                        repositoryIndexCoordinator.getLatestRepositoryIndex(retrievalRepository.getId());
                if (!isNewerReplacement(retrievalRepository, latestRepository)) {
                    throw requireReindex(
                            latestRepository, "Repository index collection is missing. Re-analyze this repository.");
                }

                assertActiveIndexCompatible(latestRepository);
                try {
                    return queryFromChroma(latestRepository.getActiveIndexCollection(), queryEmbedding, limit);
                } catch (IndexCollectionMissingException retryFailure) {
                    throw new IllegalStateException(
                            "Repository index changed during retrieval. Please retry the request.", retryFailure);
                } catch (Exception retryFailure) {
                    throw new IllegalStateException("ChromaDB retrieval failed", retryFailure);
                }
            } catch (ReindexRequiredException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("ChromaDB retrieval failed", e);
            }
        }

        if (fallbackToInMemory) {
            List<EmbeddedChunk> repoChunks = inMemoryStore.get(repository.getActiveIndexCollection());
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

    private boolean isNewerReplacement(RepositoryInfo previousIndex, RepositoryInfo latest) {
        return latest.getAnalysisGeneration() != null
                && previousIndex.getAnalysisGeneration() != null
                && latest.getAnalysisGeneration() > previousIndex.getAnalysisGeneration()
                && !Objects.equals(latest.getActiveIndexCollection(), previousIndex.getActiveIndexCollection());
    }

    private List<CodeChunker.CodeChunk> queryFromChroma(String collectionName, List<Double> queryEmbedding, int limit) {
        // Get collection ID
        Map<String, Object> collectionInfo;
        try {
            collectionInfo = restTemplate.getForObject(
                    chromaUrl + "/api/v1/collections/" + collectionName, Map.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new IndexCollectionMissingException();
        }
        if (collectionInfo == null || !collectionInfo.containsKey("id")) {
            throw new IndexCollectionMissingException();
        }
        String collectionId = (String) collectionInfo.get("id");

        // Query collection
        // POST /api/v1/collections/{id}/query
        Map<String, Object> queryPayload = new HashMap<>();
        queryPayload.put("query_embeddings", Collections.singletonList(queryEmbedding));
        queryPayload.put("n_results", limit);

        Map response;
        try {
            response = restTemplate.postForObject(
                    chromaUrl + "/api/v1/collections/" + collectionId + "/query", queryPayload, Map.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new IndexCollectionMissingException();
        }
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

    public void deleteCollection(String collectionName) {
        if (collectionName == null || collectionName.isBlank()) {
            return;
        }

        boolean removedFromMemory = inMemoryStore.remove(collectionName) != null;
        if (removedFromMemory) {
            return;
        }
        try {
            restTemplate.delete(chromaUrl + "/api/v1/collections/" + collectionName);
        } catch (HttpClientErrorException.NotFound ignored) {
            // Collection was already removed.
        }
    }

    private void cleanupCandidate(String collectionName) {
        try {
            deleteCollection(collectionName);
        } catch (RuntimeException cleanupFailure) {
            logger.warn("Unable to clean up ChromaDB collection {}", collectionName, cleanupFailure);
        }
    }

    private int getCollectionCount(String collectionName) {
        try {
            Map<String, Object> collection = restTemplate.getForObject(
                    chromaUrl + "/api/v1/collections/" + collectionName, Map.class);
            if (collection == null || collection.get("id") == null) {
                throw new ReindexRequiredException("Repository index collection is missing. Re-analyze this repository.");
            }
            Object count = restTemplate.getForObject(
                    chromaUrl + "/api/v1/collections/" + collection.get("id") + "/count", Object.class);
            if (count instanceof Number number) {
                return number.intValue();
            }
            throw new IllegalStateException("ChromaDB returned an invalid collection count");
        } catch (HttpClientErrorException.NotFound e) {
            throw new ReindexRequiredException("Repository index collection is missing. Re-analyze this repository.");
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

    private static final class IndexCollectionMissingException extends RuntimeException {}
}
