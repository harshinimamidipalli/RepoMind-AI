package com.gitinsight.service;

public class StaleAnalysisGenerationException extends IllegalStateException {
    public StaleAnalysisGenerationException() {
        super("A newer repository analysis has already started");
    }
}
