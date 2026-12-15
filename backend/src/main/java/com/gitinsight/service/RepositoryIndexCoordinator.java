package com.gitinsight.service;

import com.gitinsight.model.RepositoryInfo;
import com.gitinsight.repository.RepositoryInfoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RepositoryIndexCoordinator {
    private final RepositoryInfoRepository repositoryInfoRepository;

    public RepositoryIndexCoordinator(RepositoryInfoRepository repositoryInfoRepository) {
        this.repositoryInfoRepository = repositoryInfoRepository;
    }

    @Transactional
    public AnalysisStart beginAnalysis(String repositoryUrl, String name, String owner) {
        repositoryInfoRepository.insertIfMissing(repositoryUrl, name, owner);
        RepositoryInfo repository = repositoryInfoRepository.findByUrlForUpdate(repositoryUrl)
                .orElseThrow(() -> new IllegalArgumentException("Repository not found"));
        return startLockedAnalysis(repository);
    }

    @Transactional
    public long beginAnalysis(Long repositoryId) {
        return startLockedAnalysis(findForUpdate(repositoryId)).generation();
    }

    private AnalysisStart startLockedAnalysis(RepositoryInfo repository) {
        long generation = repository.getAnalysisGeneration() == null ? 0L : repository.getAnalysisGeneration();
        generation++;
        repository.setAnalysisGeneration(generation);
        repository.setIndexingStatus("INDEXING");
        repository.setIndexingError(null);
        repositoryInfoRepository.save(repository);
        return new AnalysisStart(repository.getId(), generation);
    }

    @Transactional
    public void updateMetadataIfCurrent(
            Long repositoryId,
            long generation,
            String name,
            String owner,
            String description,
            Integer stars,
            Integer forks,
            String primaryLanguage,
            String topics,
            java.time.LocalDateTime lastUpdated) {
        RepositoryInfo repository = findCurrent(repositoryId, generation);
        repository.setName(name);
        repository.setOwner(owner);
        repository.setDescription(description);
        repository.setStars(stars);
        repository.setForks(forks);
        repository.setPrimaryLanguage(primaryLanguage);
        repository.setTopics(topics);
        repository.setLastUpdated(lastUpdated);
        repositoryInfoRepository.save(repository);
    }

    @Transactional
    public String activateIfCurrent(
            Long repositoryId,
            long generation,
            String collectionName,
            String embeddingModel,
            int embeddingDimensions) {
        RepositoryInfo repository = findCurrent(repositoryId, generation);
        String oldCollection = repository.getActiveIndexCollection();
        repository.setActiveIndexCollection(collectionName);
        repository.setEmbeddingModel(embeddingModel);
        repository.setEmbeddingDimensions(embeddingDimensions);
        repository.setIndexingStatus("READY");
        repository.setIndexingError(null);
        repositoryInfoRepository.save(repository);
        return oldCollection;
    }

    @Transactional
    public void markFailedIfCurrent(Long repositoryId, long generation, String message) {
        RepositoryInfo repository = findForUpdate(repositoryId);
        if (repository.getAnalysisGeneration() == null || repository.getAnalysisGeneration() != generation) {
            return;
        }
        repository.setIndexingStatus("FAILED");
        repository.setIndexingError(message);
        repositoryInfoRepository.save(repository);
    }

    @Transactional
    public void markReindexRequired(Long repositoryId, long expectedGeneration, String message) {
        RepositoryInfo repository = findForUpdate(repositoryId);
        if (repository.getAnalysisGeneration() != null
                && repository.getAnalysisGeneration() == expectedGeneration
                && !"REINDEX_REQUIRED".equals(repository.getIndexingStatus())) {
            repository.setIndexingStatus("REINDEX_REQUIRED");
            repository.setIndexingError(message);
            repositoryInfoRepository.save(repository);
        }
    }

    @Transactional(readOnly = true)
    public boolean isActiveCollection(Long repositoryId, String collectionName) {
        return repositoryInfoRepository.findById(repositoryId)
                .map(repository -> collectionName.equals(repository.getActiveIndexCollection()))
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public RepositoryInfo getLatestRepositoryIndex(Long repositoryId) {
        return repositoryInfoRepository.findById(repositoryId)
                .orElseThrow(() -> new IllegalArgumentException("Repository not found"));
    }

    private RepositoryInfo findCurrent(Long repositoryId, long generation) {
        RepositoryInfo repository = findForUpdate(repositoryId);
        if (repository.getAnalysisGeneration() == null || repository.getAnalysisGeneration() != generation) {
            throw new StaleAnalysisGenerationException();
        }
        return repository;
    }

    private RepositoryInfo findForUpdate(Long repositoryId) {
        return repositoryInfoRepository.findByIdForUpdate(repositoryId)
                .orElseThrow(() -> new IllegalArgumentException("Repository not found"));
    }

    public record AnalysisStart(Long repositoryId, long generation) {}
}
