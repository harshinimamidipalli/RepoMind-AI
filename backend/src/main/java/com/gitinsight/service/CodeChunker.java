package com.gitinsight.service;

import lombok.Builder;
import lombok.Data;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;

@Service
public class CodeChunker {

    @Data
    @Builder
    public static class CodeChunk {
        private String filePath;
        private String content;
        private int startLine;
        private int endLine;
    }

    public List<CodeChunk> chunkFile(String filePath, String content) {
        List<CodeChunk> chunks = new ArrayList<>();
        if (content == null || content.trim().isEmpty()) {
            return chunks;
        }

        String[] lines = content.split("\n");
        int targetSize = 1500; // Approximate character length target
        
        StringBuilder currentChunk = new StringBuilder();
        int startLine = 1;
        int lineCount = 0;

        for (int i = 0; i < lines.length; i++) {
            currentChunk.append(lines[i]).append("\n");
            lineCount++;

            if (currentChunk.length() >= targetSize || i == lines.length - 1) {
                chunks.add(CodeChunk.builder()
                        .filePath(filePath)
                        .content(currentChunk.toString())
                        .startLine(startLine)
                        .endLine(startLine + lineCount - 1)
                        .build());

                // Set up overlap: backtrack 5 lines for context overlap if we are not at the end
                int overlapLines = Math.min(5, lineCount - 1);
                if (overlapLines > 0 && i < lines.length - 1) {
                    currentChunk = new StringBuilder();
                    for (int j = i - overlapLines + 1; j <= i; j++) {
                        currentChunk.append(lines[j]).append("\n");
                    }
                    startLine = i - overlapLines + 2;
                    lineCount = overlapLines;
                } else {
                    currentChunk = new StringBuilder();
                    startLine = i + 2;
                    lineCount = 0;
                }
            }
        }

        return chunks;
    }
}
