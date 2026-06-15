package com.gitinsight.repository;

import com.gitinsight.model.ChatSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ChatSessionRepository extends JpaRepository<ChatSession, Long> {
    List<ChatSession> findAllByUserIdAndRepositoryIdOrderByCreatedAtDesc(Long userId, Long repositoryId);
    List<ChatSession> findAllByUserIdOrderByCreatedAtDesc(Long userId);
}
