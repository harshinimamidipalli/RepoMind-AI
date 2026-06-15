package com.gitinsight.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AnalysisRequest {
    @NotBlank(message = "Repository URL is required")
    private String repoUrl;
}
