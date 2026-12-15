package com.gitinsight.repository;

import com.gitinsight.model.RepositoryInfo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.util.Optional;

@Repository
public interface RepositoryInfoRepository extends JpaRepository<RepositoryInfo, Long> {
    Optional<RepositoryInfo> findByUrl(String url);

    @Modifying
    @Query(value = """
            insert into repositories (url, name, owner, indexing_status, analysis_generation, created_at)
            values (:url, :name, :owner, 'INDEXING', 0, current_timestamp)
            on conflict (url) do nothing
            """, nativeQuery = true)
    void insertIfMissing(
            @Param("url") String url,
            @Param("name") String name,
            @Param("owner") String owner);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select repository from RepositoryInfo repository where repository.url = :url")
    Optional<RepositoryInfo> findByUrlForUpdate(@Param("url") String url);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select repository from RepositoryInfo repository where repository.id = :id")
    Optional<RepositoryInfo> findByIdForUpdate(@Param("id") Long id);
}
