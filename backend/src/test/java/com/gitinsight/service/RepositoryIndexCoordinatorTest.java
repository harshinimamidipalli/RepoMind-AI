package com.gitinsight.service;

import com.gitinsight.model.RepositoryInfo;
import com.gitinsight.repository.RepositoryInfoRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Lock;

import java.lang.reflect.Method;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RepositoryIndexCoordinatorTest {

    private RepositoryInfoRepository repository;
    private RepositoryIndexCoordinator coordinator;
    private RepositoryInfo repositoryInfo;

    @BeforeEach
    void setUp() {
        repository = mock(RepositoryInfoRepository.class);
        coordinator = new RepositoryIndexCoordinator(repository);
        repositoryInfo = new RepositoryInfo();
        repositoryInfo.setId(42L);
        repositoryInfo.setAnalysisGeneration(0L);
        repositoryInfo.setActiveIndexCollection("old-collection");
        repositoryInfo.setEmbeddingModel("old-model");
        repositoryInfo.setEmbeddingDimensions(768);
        repositoryInfo.setIndexingStatus("READY");
        when(repository.findByIdForUpdate(42L)).thenReturn(Optional.of(repositoryInfo));
        when(repository.findByUrlForUpdate("https://github.com/owner/repo"))
                .thenReturn(Optional.of(repositoryInfo));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void generationsIncreaseAndOutOfOrderActivationCannotReplaceNewerIndex() {
        RepositoryIndexCoordinator.AnalysisStart first = coordinator.beginAnalysis(
                "https://github.com/owner/repo", "repo", "owner");
        RepositoryIndexCoordinator.AnalysisStart second = coordinator.beginAnalysis(
                "https://github.com/owner/repo", "repo", "owner");
        long firstGeneration = first.generation();
        long secondGeneration = second.generation();

        assertEquals(42L, first.repositoryId());
        assertEquals(1L, firstGeneration);
        assertEquals(2L, secondGeneration);
        assertEquals("old-collection", coordinator.activateIfCurrent(
                42L, secondGeneration, "generation-2-collection", "new-model", 768));

        assertThrows(StaleAnalysisGenerationException.class, () -> coordinator.activateIfCurrent(
                42L, firstGeneration, "generation-1-collection", "old-model", 768));

        assertEquals("generation-2-collection", repositoryInfo.getActiveIndexCollection());
        assertEquals(2L, repositoryInfo.getAnalysisGeneration());
        assertEquals("READY", repositoryInfo.getIndexingStatus());
        verify(repository, times(2)).insertIfMissing("https://github.com/owner/repo", "repo", "owner");
    }

    @Test
    void concurrentActivationUsesDatabasePessimisticWriteLock() throws ReflectiveOperationException {
        Method lockMethod = RepositoryInfoRepository.class.getMethod("findByIdForUpdate", Long.class);

        assertEquals(LockModeType.PESSIMISTIC_WRITE, lockMethod.getAnnotation(Lock.class).value());
    }

    @Test
    void staleFailureCannotReplaceLatestAnalysisStatus() {
        long firstGeneration = coordinator.beginAnalysis(42L);
        long secondGeneration = coordinator.beginAnalysis(42L);

        coordinator.markFailedIfCurrent(42L, firstGeneration, "old failure");

        assertEquals(secondGeneration, repositoryInfo.getAnalysisGeneration());
        assertEquals("INDEXING", repositoryInfo.getIndexingStatus());
        assertNull(repositoryInfo.getIndexingError());
    }
}
