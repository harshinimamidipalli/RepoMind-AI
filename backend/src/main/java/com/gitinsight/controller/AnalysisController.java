package com.gitinsight.controller;

import com.gitinsight.dto.AnalysisRequest;
import com.gitinsight.model.AnalysisReport;
import com.gitinsight.model.User;
import com.gitinsight.repository.AnalysisReportRepository;
import com.gitinsight.repository.UserRepository;
import com.gitinsight.service.AnalysisService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analysis")
public class AnalysisController {

    private final AnalysisService analysisService;
    private final AnalysisReportRepository analysisReportRepository;
    private final UserRepository userRepository;

    public AnalysisController(
            AnalysisService analysisService,
            AnalysisReportRepository analysisReportRepository,
            UserRepository userRepository) {
        this.analysisService = analysisService;
        this.analysisReportRepository = analysisReportRepository;
        this.userRepository = userRepository;
    }

    private User getAuthenticatedUser(Principal principal) {
        return userRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + principal.getName()));
    }

    @PostMapping
    public ResponseEntity<?> analyzeRepository(@Valid @RequestBody AnalysisRequest request, Principal principal) {
        User user = getAuthenticatedUser(principal);
        try {
            AnalysisReport report = analysisService.analyzeRepository(request.getRepoUrl(), user);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Repository analysis could not be completed"));
        }
    }

    @GetMapping("/history")
    public ResponseEntity<List<AnalysisReport>> getAnalysisHistory(Principal principal) {
        User user = getAuthenticatedUser(principal);
        List<AnalysisReport> reports = analysisReportRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId());
        return ResponseEntity.ok(reports);
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getReportDetails(@PathVariable Long id, Principal principal) {
        User user = getAuthenticatedUser(principal);
        return analysisReportRepository.findById(id)
                .map(report -> {
                    if (!report.getUser().getId().equals(user.getId())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied"));
                    }
                    return ResponseEntity.ok(report);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteReport(@PathVariable Long id, Principal principal) {
        User user = getAuthenticatedUser(principal);
        return analysisReportRepository.findById(id)
                .map(report -> {
                    if (!report.getUser().getId().equals(user.getId())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Access denied"));
                    }
                    analysisReportRepository.delete(report);
                    return ResponseEntity.ok(Map.of("message", "Report deleted successfully"));
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
