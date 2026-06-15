package com.gitinsight.controller;

import com.gitinsight.model.InterviewQuestion;
import com.gitinsight.repository.InterviewQuestionRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private final InterviewQuestionRepository interviewQuestionRepository;

    public QuestionController(InterviewQuestionRepository interviewQuestionRepository) {
        this.interviewQuestionRepository = interviewQuestionRepository;
    }

    @GetMapping("/repository/{repositoryId}")
    public ResponseEntity<List<InterviewQuestion>> getQuestionsByRepository(@PathVariable Long repositoryId) {
        List<InterviewQuestion> questions = interviewQuestionRepository.findAllByRepositoryId(repositoryId);
        return ResponseEntity.ok(questions);
    }
}
