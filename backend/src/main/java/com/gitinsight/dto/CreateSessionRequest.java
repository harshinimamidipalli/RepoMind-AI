package com.gitinsight.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreateSessionRequest {
    @NotNull(message = "Repository ID is required")
    private Long repositoryId;
    
    private String title;
}
