package com.gitinsight.repository;

import com.gitinsight.model.InterviewQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, Long> {
    List<InterviewQuestion> findAllByRepositoryId(Long repositoryId);
    void deleteAllByRepositoryId(Long repositoryId);
}
