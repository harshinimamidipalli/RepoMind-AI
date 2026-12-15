package com.gitinsight.controller;

import com.gitinsight.model.InterviewQuestion;
import com.gitinsight.model.User;
import com.gitinsight.repository.InterviewQuestionRepository;
import com.gitinsight.repository.UserRepository;
import com.gitinsight.repository.AnalysisReportRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private final InterviewQuestionRepository interviewQuestionRepository;
    private final UserRepository userRepository;
    private final AnalysisReportRepository analysisReportRepository;

    public QuestionController(InterviewQuestionRepository interviewQuestionRepository,
                              UserRepository userRepository,
                              AnalysisReportRepository analysisReportRepository) {
        this.interviewQuestionRepository = interviewQuestionRepository;
        this.userRepository = userRepository;
        this.analysisReportRepository = analysisReportRepository;
    }

    @GetMapping("/repository/{repositoryId}")
    public ResponseEntity<List<InterviewQuestion>> getQuestionsByRepository(
            @PathVariable Long repositoryId,
            Principal principal) {
        User user = userRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        if (analysisReportRepository.findFirstByRepositoryIdAndUserIdOrderByCreatedAtDesc(repositoryId, user.getId()).isEmpty()) {
            return ResponseEntity.status(403).build();
        }
        List<InterviewQuestion> questions = interviewQuestionRepository.findAllByRepositoryId(repositoryId);
        return ResponseEntity.ok(questions);
    }
}
