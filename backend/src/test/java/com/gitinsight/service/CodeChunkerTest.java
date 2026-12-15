package com.gitinsight.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CodeChunkerTest {

    private final CodeChunker chunker = new CodeChunker();

    @Test
    void chunksFileWithLineMetadata() {
        String content = "line one\nline two\nline three";

        List<CodeChunker.CodeChunk> chunks = chunker.chunkFile("src/Test.java", content);

        assertFalse(chunks.isEmpty());
        assertEquals("src/Test.java", chunks.get(0).getFilePath());
        assertTrue(chunks.get(0).getStartLine() >= 1);
        assertTrue(chunks.get(0).getEndLine() >= chunks.get(0).getStartLine());
    }

    @Test
    void rejectsBlankFileContent() {
        assertTrue(chunker.chunkFile("src/Empty.java", "  ").isEmpty());
    }
}
