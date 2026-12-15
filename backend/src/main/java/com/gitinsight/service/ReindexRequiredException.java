package com.gitinsight.service;

public class ReindexRequiredException extends IllegalStateException {
    public ReindexRequiredException(String message) {
        super(message);
    }
}
