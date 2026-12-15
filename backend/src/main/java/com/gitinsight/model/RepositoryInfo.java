package com.gitinsight.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name = "repositories")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RepositoryInfo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 255)
    private String url;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 100)
    private String owner;

    @Column(columnDefinition = "TEXT")
    private String description;

    private Integer stars;
    private Integer forks;

    @Column(name = "primary_language", length = 50)
    private String primaryLanguage;

    @Column(columnDefinition = "TEXT")
    private String topics; // comma-separated values

    @Column(name = "last_updated")
    private LocalDateTime lastUpdated;

    @Column(name = "indexing_status", nullable = false, length = 20)
    @Builder.Default
    private String indexingStatus = "PENDING";

    @Column(name = "indexing_error", columnDefinition = "TEXT")
    @JsonIgnore
    private String indexingError;

    @Column(name = "embedding_model", length = 100)
    private String embeddingModel;

    @Column(name = "embedding_dimensions")
    private Integer embeddingDimensions;

    @Column(name = "active_index_collection", length = 100)
    private String activeIndexCollection;

    @Column(name = "analysis_generation")
    @Builder.Default
    private Long analysisGeneration = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
