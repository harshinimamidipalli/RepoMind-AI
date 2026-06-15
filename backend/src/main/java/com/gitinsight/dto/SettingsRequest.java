package com.gitinsight.dto;

import lombok.Data;

@Data
public class SettingsRequest {
    private String geminiApiKey;
    private String githubToken;
}
