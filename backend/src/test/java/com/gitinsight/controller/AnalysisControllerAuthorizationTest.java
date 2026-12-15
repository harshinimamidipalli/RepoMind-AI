package com.gitinsight.controller;

import com.gitinsight.model.AnalysisReport;
import com.gitinsight.model.RepositoryInfo;
import com.gitinsight.model.User;
import com.gitinsight.repository.AnalysisReportRepository;
import com.gitinsight.repository.UserRepository;
import com.gitinsight.service.AnalysisService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.security.Principal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnalysisControllerAuthorizationTest {

    @Test
    void deniesAccessToAnotherUsersReport() {
        AnalysisService analysis = mock(AnalysisService.class);
        AnalysisReportRepository reports = mock(AnalysisReportRepository.class);
        UserRepository users = mock(UserRepository.class);

        User owner = new User();
        owner.setId(1L);
        owner.setUsername("owner");
        User requester = new User();
        requester.setId(2L);
        requester.setUsername("requester");

        AnalysisReport report = new AnalysisReport();
        report.setId(10L);
        report.setRepository(new RepositoryInfo());
        report.setUser(owner);

        when(users.findByUsername("requester")).thenReturn(Optional.of(requester));
        when(reports.findById(10L)).thenReturn(Optional.of(report));

        AnalysisController controller = new AnalysisController(analysis, reports, users);
        ResponseEntity<?> response = controller.getReportDetails(10L, () -> "requester");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }
}
