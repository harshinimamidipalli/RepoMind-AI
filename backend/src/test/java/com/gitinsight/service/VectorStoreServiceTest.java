package com.gitinsight.service;

import com.gitinsight.model.RepositoryInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class VectorStoreServiceTest {

    private RestTemplate restTemplate;
    private MockRestServiceServer server;
    private VectorStoreService service;
    private GeminiService gemini;
    private RepositoryIndexCoordinator repositoryIndexCoordinator;

    @BeforeEach
    void setUp() {
        gemini = Mockito.mock(GeminiService.class);
        repositoryIndexCoordinator = Mockito.mock(RepositoryIndexCoordinator.class);
        restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        service = new VectorStoreService(gemini, repositoryIndexCoordinator);
        ReflectionTestUtils.setField(service, "restTemplate", restTemplate);
        ReflectionTestUtils.setField(service, "chromaUrl", "http://localhost:8000");
        ReflectionTestUtils.setField(service, "fallbackToInMemory", false);
        ReflectionTestUtils.setField(service, "embeddingModel", "gemini-embedding-2");
        ReflectionTestUtils.setField(service, "embeddingDimensions", 768);
    }

    @Test
    void successfulReplacementActivatesVerifiedVersionBeforeRemovingOldCollection() {
        RepositoryInfo repository = activeRepository("old-collection", "gemini-embedding-001", 768);
        stubSuccessfulCandidateCreation();
        when(repositoryIndexCoordinator.activateIfCurrent(eq(42L), eq(2L), any(), eq("gemini-embedding-2"), eq(768)))
                .thenReturn("old-collection");
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());

        VectorStoreService.PreparedIndex prepared = service.prepareRepositoryIndex(42L, 2L, chunks());
        assertTrue(prepared.collectionName().matches("repo_collection_42_g_2_v_[a-f0-9]{32}"));
        assertEquals("old-collection", repository.getActiveIndexCollection());
        assertEquals("gemini-embedding-001", repository.getEmbeddingModel());

        service.activatePreparedIndex(42L, 2L, prepared);

        verify(repositoryIndexCoordinator).activateIfCurrent(
                42L, 2L, prepared.collectionName(), "gemini-embedding-2", 768);
        server.verify();
    }

    @Test
    void failedReplacementRetainsOldIndexAndMetadata() {
        RepositoryInfo repository = activeRepository("old-collection", "gemini-embedding-001", 1536);
        when(gemini.generateDocumentEmbedding("src/App.java", "source"))
                .thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.name").value(org.hamcrest.Matchers.matchesPattern(
                        "repo_collection_42_g_2_v_[a-f0-9]{32}")))
                .andRespond(withSuccess("{\"id\":\"candidate-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/candidate-id/add"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError());
        server.expect(once(), requestTo(org.hamcrest.Matchers.matchesPattern(
                        "http://localhost:8000/api/v1/collections/repo_collection_42_g_2_v_[a-f0-9]{32}")))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());

        assertThrows(IllegalStateException.class, () -> service.prepareRepositoryIndex(42L, 2L, chunks()));

        assertEquals("old-collection", repository.getActiveIndexCollection());
        assertEquals("gemini-embedding-001", repository.getEmbeddingModel());
        assertEquals(1536, repository.getEmbeddingDimensions());
        server.verify();
    }

    @Test
    void failedMetadataActivationRetainsOldIndexAndCleansCandidate() {
        RepositoryInfo repository = activeRepository("old-collection", "gemini-embedding-001", 768);
        stubSuccessfulCandidateCreation();
        when(repositoryIndexCoordinator.activateIfCurrent(
                eq(42L), eq(2L), any(), eq("gemini-embedding-2"), eq(768)))
                .thenThrow(new IllegalStateException("database unavailable"));
        server.expect(once(), requestTo(org.hamcrest.Matchers.matchesPattern(
                        "http://localhost:8000/api/v1/collections/repo_collection_42_g_2_v_[a-f0-9]{32}")))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());

        VectorStoreService.PreparedIndex prepared = service.prepareRepositoryIndex(42L, 2L, chunks());

        assertThrows(IllegalStateException.class, () -> service.activatePreparedIndex(42L, 2L, prepared));

        assertEquals("old-collection", repository.getActiveIndexCollection());
        assertEquals("gemini-embedding-001", repository.getEmbeddingModel());
        assertEquals(768, repository.getEmbeddingDimensions());
        assertEquals("READY", repository.getIndexingStatus());
        server.verify();
    }

    @Test
    void failedActivationCleansCandidateButNeverDeletesOldCollection() {
        stubSuccessfulCandidateCreation();
        when(repositoryIndexCoordinator.activateIfCurrent(
                eq(42L), eq(2L), any(), eq("gemini-embedding-2"), eq(768)))
                .thenThrow(new IllegalStateException("rollback save failed"));
        server.expect(once(), requestTo(org.hamcrest.Matchers.matchesPattern(
                        "http://localhost:8000/api/v1/collections/repo_collection_42_g_2_v_[a-f0-9]{32}")))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());

        VectorStoreService.PreparedIndex prepared = service.prepareRepositoryIndex(42L, 2L, chunks());
        assertThrows(IllegalStateException.class, () -> service.activatePreparedIndex(42L, 2L, prepared));

        server.verify();
        verify(repositoryIndexCoordinator).activateIfCurrent(
                42L, 2L, prepared.collectionName(), "gemini-embedding-2", 768);
    }

    @Test
    void failedCandidateIndexingLeavesPreviousCollectionQueryable() {
        when(gemini.generateDocumentEmbedding("src/App.java", "source")).thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections"))
                .andRespond(withSuccess("{\"id\":\"candidate-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/candidate-id/add"))
                .andRespond(withServerError());
        server.expect(once(), requestTo(org.hamcrest.Matchers.matchesPattern(
                        "http://localhost:8000/api/v1/collections/repo_collection_42_g_2_v_[a-f0-9]{32}")))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withSuccess("{\"id\":\"old-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withSuccess("{\"id\":\"old-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-id/query"))
                .andRespond(withSuccess("{\"documents\":[[\"previous code\"]],\"metadatas\":[[{\"file_path\":\"src/Old.java\",\"start_line\":1,\"end_line\":2}]]}",
                        MediaType.APPLICATION_JSON));

        assertThrows(IllegalStateException.class, () -> service.prepareRepositoryIndex(42L, 2L, chunks()));

        RepositoryInfo previousIndex = activeRepository("old-collection", "gemini-embedding-2", 768);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());

        List<CodeChunker.CodeChunk> results = service.querySimilarChunks(previousIndex, "query", 5);

        assertEquals(1, results.size());
        assertEquals("previous code", results.get(0).getContent());
        server.verify();
    }

    @Test
    void invalidEmbeddingDimensionIsRejectedBeforeCollectionCreation() {
        when(gemini.generateDocumentEmbedding("src/App.java", "source")).thenReturn(List.of(0.1, 0.2));

        assertThrows(IllegalStateException.class, () -> service.prepareRepositoryIndex(42L, 2L, chunks()));

        server.verify();
    }

    @Test
    void candidateCleanupFailureDoesNotReportPreparedIndexSuccess() {
        when(gemini.generateDocumentEmbedding("src/App.java", "source")).thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections"))
                .andRespond(withSuccess("{\"id\":\"candidate-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/candidate-id/add"))
                .andRespond(withServerError());
        server.expect(once(), requestTo(org.hamcrest.Matchers.matchesPattern(
                        "http://localhost:8000/api/v1/collections/repo_collection_42_g_2_v_[a-f0-9]{32}")))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withServerError());

        assertThrows(IllegalStateException.class, () -> service.prepareRepositoryIndex(42L, 2L, chunks()));

        server.verify();
    }

    @Test
    void oldCollectionCleanupFailureDoesNotReportSuccessfulReplacement() {
        stubSuccessfulCandidateCreation();
        when(repositoryIndexCoordinator.activateIfCurrent(
                eq(42L), eq(2L), any(), eq("gemini-embedding-2"), eq(768)))
                .thenReturn("old-collection");
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withServerError());

        VectorStoreService.PreparedIndex prepared = service.prepareRepositoryIndex(42L, 2L, chunks());

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.activatePreparedIndex(42L, 2L, prepared));

        assertTrue(failure.getMessage().contains("previous collection could not be removed"));
        verify(repositoryIndexCoordinator).activateIfCurrent(
                42L, 2L, prepared.collectionName(), "gemini-embedding-2", 768);
        server.verify();
    }

    @Test
    void modelMismatchRequiresReindex() {
        RepositoryInfo repository = activeRepository("active", "gemini-embedding-001", 768);

        ReindexRequiredException error =
                assertThrows(ReindexRequiredException.class, () -> service.assertActiveIndexCompatible(repository));

        assertTrue(error.getMessage().contains("different embedding model"));
        assertEquals("REINDEX_REQUIRED", repository.getIndexingStatus());
        server.verify();
    }

    @Test
    void dimensionMismatchRequiresReindex() {
        RepositoryInfo repository = activeRepository("active", "gemini-embedding-2", 1536);

        ReindexRequiredException error =
                assertThrows(ReindexRequiredException.class, () -> service.assertActiveIndexCompatible(repository));

        assertTrue(error.getMessage().contains("different embedding dimension"));
        assertEquals("REINDEX_REQUIRED", repository.getIndexingStatus());
    }

    @Test
    void missingIndexRequiresReindex() {
        RepositoryInfo repository = activeRepository(null, null, null);

        ReindexRequiredException error =
                assertThrows(ReindexRequiredException.class, () -> service.assertActiveIndexCompatible(repository));

        assertTrue(error.getMessage().contains("index is missing"));
        assertEquals("REINDEX_REQUIRED", repository.getIndexingStatus());
    }

    @Test
    void missingChromaCollectionRequiresReindexInsteadOfReturningEmptyResults() {
        RepositoryInfo repository = activeRepository("missing-collection", "gemini-embedding-2", 768);
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/missing-collection"))
                .andRespond(withResourceNotFound());

        ReindexRequiredException error =
                assertThrows(ReindexRequiredException.class, () -> service.assertActiveIndexCompatible(repository));

        assertTrue(error.getMessage().contains("collection is missing"));
        assertEquals("REINDEX_REQUIRED", repository.getIndexingStatus());
        server.verify();
    }

    @Test
    void successfulRetrievalChecksCompatibilityAndReturnsReferencedChunk() {
        RepositoryInfo repository = activeRepository("active-collection", "gemini-embedding-2", 768);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-collection"))
                .andRespond(withSuccess("{\"id\":\"active-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-collection"))
                .andRespond(withSuccess("{\"id\":\"active-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-id/query"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.query_embeddings[0].length()").value(768))
                .andRespond(withSuccess("{\"documents\":[[\"code\"]],\"metadatas\":[[{\"file_path\":\"src/App.java\",\"start_line\":2,\"end_line\":4}]]}",
                        MediaType.APPLICATION_JSON));

        List<CodeChunker.CodeChunk> results = service.querySimilarChunks(repository, "query", 5);

        assertEquals(1, results.size());
        assertEquals("src/App.java", results.get(0).getFilePath());
        server.verify();
    }

    @Test
    void retriesOnceAgainstNewActiveCollectionWhenOldCollectionDisappears() {
        RepositoryInfo repository = activeRepository("old-collection", "gemini-embedding-2", 768);
        RepositoryInfo latestRepository = activeRepository("new-collection", "gemini-embedding-2", 768);
        latestRepository.setAnalysisGeneration(3L);
        when(repositoryIndexCoordinator.getLatestRepositoryIndex(42L)).thenReturn(latestRepository);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());

        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withSuccess("{\"id\":\"old-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withResourceNotFound());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-collection"))
                .andRespond(withSuccess("{\"id\":\"new-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-collection"))
                .andRespond(withSuccess("{\"id\":\"new-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-id/query"))
                .andRespond(withSuccess("{\"documents\":[[\"latest code\"]],\"metadatas\":[[{\"file_path\":\"src/New.java\",\"start_line\":1,\"end_line\":2}]]}",
                        MediaType.APPLICATION_JSON));

        List<CodeChunker.CodeChunk> results = service.querySimilarChunks(repository, "query", 5);

        assertEquals(1, results.size());
        assertEquals("latest code", results.get(0).getContent());
        verify(repositoryIndexCoordinator).getLatestRepositoryIndex(42L);
        verify(repositoryIndexCoordinator, never()).activateIfCurrent(
                eq(42L), anyLong(), any(), any(), any(Integer.class));
        server.verify();
    }

    @Test
    void retriesWhenOldCollectionDisappearsDuringCompatibilityCheck() {
        RepositoryInfo repository = activeRepository("old-collection", "gemini-embedding-2", 768);
        RepositoryInfo latestRepository = activeRepository("new-collection", "gemini-embedding-2", 768);
        latestRepository.setAnalysisGeneration(3L);
        when(repositoryIndexCoordinator.getLatestRepositoryIndex(42L)).thenReturn(latestRepository);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());

        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withResourceNotFound());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-collection"))
                .andRespond(withSuccess("{\"id\":\"new-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-collection"))
                .andRespond(withSuccess("{\"id\":\"new-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-id/query"))
                .andRespond(withSuccess("{\"documents\":[[\"latest code\"]],\"metadatas\":[[{\"file_path\":\"src/New.java\",\"start_line\":1,\"end_line\":2}]]}",
                        MediaType.APPLICATION_JSON));

        List<CodeChunker.CodeChunk> results = service.querySimilarChunks(repository, "query", 5);

        assertEquals(1, results.size());
        assertEquals("latest code", results.get(0).getContent());
        verify(repositoryIndexCoordinator).getLatestRepositoryIndex(42L);
        server.verify();
    }

    @Test
    void doesNotRetryMissingCollectionUnlessNewGenerationIsActive() {
        RepositoryInfo repository = activeRepository("missing-collection", "gemini-embedding-2", 768);
        when(repositoryIndexCoordinator.getLatestRepositoryIndex(42L)).thenReturn(repository);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/missing-collection"))
                .andRespond(withSuccess("{\"id\":\"collection-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/collection-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/missing-collection"))
                .andRespond(withResourceNotFound());

        assertThrows(ReindexRequiredException.class,
                () -> service.querySimilarChunks(repository, "query", 5));

        verify(repositoryIndexCoordinator).getLatestRepositoryIndex(42L);
        verify(repositoryIndexCoordinator).markReindexRequired(
                42L, 2L, "Repository index collection is missing. Re-analyze this repository.");
        server.verify();
    }

    @Test
    void doesNotRetryChromaAuthenticationErrors() {
        RepositoryInfo repository = activeRepository("active-collection", "gemini-embedding-2", 768);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-collection"))
                .andRespond(withSuccess("{\"id\":\"active-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-collection"))
                .andRespond(withSuccess("{\"id\":\"active-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-id/query"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.FORBIDDEN));

        assertThrows(IllegalStateException.class, () -> service.querySimilarChunks(repository, "query", 5));

        verify(repositoryIndexCoordinator, never()).getLatestRepositoryIndex(42L);
        server.verify();
    }

    @Test
    void doesNotRetryInvalidChromaRequests() {
        RepositoryInfo repository = activeRepository("active-collection", "gemini-embedding-2", 768);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-collection"))
                .andRespond(withSuccess("{\"id\":\"active-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-collection"))
                .andRespond(withSuccess("{\"id\":\"active-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-id/query"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.BAD_REQUEST));

        assertThrows(IllegalStateException.class, () -> service.querySimilarChunks(repository, "query", 5));

        verify(repositoryIndexCoordinator, never()).getLatestRepositoryIndex(42L);
        server.verify();
    }

    @Test
    void doesNotRetryEmbeddingFailures() {
        RepositoryInfo repository = activeRepository("active-collection", "gemini-embedding-2", 768);
        when(gemini.generateQueryEmbedding("query")).thenThrow(new IllegalStateException("embedding failed"));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-collection"))
                .andRespond(withSuccess("{\"id\":\"active-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/active-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));

        assertThrows(IllegalStateException.class, () -> service.querySimilarChunks(repository, "query", 5));

        verify(repositoryIndexCoordinator, never()).getLatestRepositoryIndex(42L);
        server.verify();
    }

    @Test
    void replacementRetryStillRejectsIncompatibleLatestIndex() {
        RepositoryInfo repository = activeRepository("old-collection", "gemini-embedding-2", 768);
        RepositoryInfo incompatibleLatest = activeRepository("new-collection", "old-model", 768);
        incompatibleLatest.setAnalysisGeneration(3L);
        when(repositoryIndexCoordinator.getLatestRepositoryIndex(42L)).thenReturn(incompatibleLatest);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withSuccess("{\"id\":\"old-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withResourceNotFound());

        ReindexRequiredException error = assertThrows(
                ReindexRequiredException.class, () -> service.querySimilarChunks(repository, "query", 5));

        assertTrue(error.getMessage().contains("different embedding model"));
        verify(repositoryIndexCoordinator).markReindexRequired(
                42L, 3L, "Repository index uses a different embedding model. Re-analyze this repository.");
        server.verify();
    }

    @Test
    void retrievalRetryIsBoundedToOneNewCollection() {
        RepositoryInfo repository = activeRepository("old-collection", "gemini-embedding-2", 768);
        RepositoryInfo latestRepository = activeRepository("new-collection", "gemini-embedding-2", 768);
        latestRepository.setAnalysisGeneration(3L);
        when(repositoryIndexCoordinator.getLatestRepositoryIndex(42L)).thenReturn(latestRepository);
        when(gemini.generateQueryEmbedding("query")).thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withSuccess("{\"id\":\"old-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/old-collection"))
                .andRespond(withResourceNotFound());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-collection"))
                .andRespond(withSuccess("{\"id\":\"new-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/new-collection"))
                .andRespond(withResourceNotFound());

        IllegalStateException error = assertThrows(
                IllegalStateException.class, () -> service.querySimilarChunks(repository, "query", 5));

        assertTrue(error.getMessage().contains("changed during retrieval"));
        verify(repositoryIndexCoordinator, times(1)).getLatestRepositoryIndex(42L);
        server.verify();
    }

    private void stubSuccessfulCandidateCreation() {
        when(gemini.generateDocumentEmbedding("src/App.java", "source"))
                .thenReturn(embedding());
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.name").value(org.hamcrest.Matchers.matchesPattern(
                        "repo_collection_42_g_2_v_[a-f0-9]{32}")))
                .andExpect(jsonPath("$.metadata.repository_id").value("42"))
                .andExpect(jsonPath("$.metadata.analysis_generation").value("2"))
                .andExpect(jsonPath("$.metadata.embedding_model").value("gemini-embedding-2"))
                .andExpect(jsonPath("$.metadata.embedding_dimensions").value("768"))
                .andRespond(withSuccess("{\"id\":\"candidate-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/candidate-id/add"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(org.hamcrest.Matchers.matchesPattern(
                        "http://localhost:8000/api/v1/collections/repo_collection_42_g_2_v_[a-f0-9]{32}")))
                .andRespond(withSuccess("{\"id\":\"candidate-id\"}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("http://localhost:8000/api/v1/collections/candidate-id/count"))
                .andRespond(withSuccess("1", MediaType.APPLICATION_JSON));
    }

    private RepositoryInfo activeRepository(String collection, String model, Integer dimensions) {
        RepositoryInfo repository = new RepositoryInfo();
        repository.setId(42L);
        repository.setIndexingStatus("READY");
        repository.setActiveIndexCollection(collection);
        repository.setEmbeddingModel(model);
        repository.setEmbeddingDimensions(dimensions);
        repository.setAnalysisGeneration(2L);
        return repository;
    }

    private List<CodeChunker.CodeChunk> chunks() {
        return List.of(CodeChunker.CodeChunk.builder()
                .filePath("src/App.java").startLine(1).endLine(3).content("source").build());
    }

    private List<Double> embedding() {
        return IntStream.range(0, 768).mapToObj(i -> 0.1).toList();
    }
}
