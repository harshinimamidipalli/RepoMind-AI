package com.gitinsight.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gitinsight.model.*;
import com.gitinsight.repository.AnalysisReportRepository;
import com.gitinsight.repository.InterviewQuestionRepository;
import com.gitinsight.repository.RepositoryInfoRepository;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class AnalysisService {

    private final GitHubService githubService;
    private final GeminiService geminiService;
    private final VectorStoreService vectorStoreService;
    private final CodeChunker codeChunker;
    private final RepositoryInfoRepository repositoryInfoRepository;
    private final RepositoryIndexCoordinator repositoryIndexCoordinator;
    private final AnalysisReportRepository analysisReportRepository;
    private final InterviewQuestionRepository interviewQuestionRepository;
    private final ObjectMapper objectMapper;

    public AnalysisService(
            GitHubService githubService,
            GeminiService geminiService,
            VectorStoreService vectorStoreService,
            CodeChunker codeChunker,
            RepositoryInfoRepository repositoryInfoRepository,
            RepositoryIndexCoordinator repositoryIndexCoordinator,
            AnalysisReportRepository analysisReportRepository,
            InterviewQuestionRepository interviewQuestionRepository) {
        this.githubService = githubService;
        this.geminiService = geminiService;
        this.vectorStoreService = vectorStoreService;
        this.codeChunker = codeChunker;
        this.repositoryInfoRepository = repositoryInfoRepository;
        this.repositoryIndexCoordinator = repositoryIndexCoordinator;
        this.analysisReportRepository = analysisReportRepository;
        this.interviewQuestionRepository = interviewQuestionRepository;
        this.objectMapper = new ObjectMapper();
    }

    public AnalysisReport analyzeRepository(String repoUrl, User user) {
        // 1. Parse URL & Get Metadata
        String[] parsed = githubService.parseRepoUrl(repoUrl);
        String owner = parsed[0];
        String repo = parsed[1];

        RepositoryIndexCoordinator.AnalysisStart analysisStart =
                repositoryIndexCoordinator.beginAnalysis(repoUrl, repo, owner);
        Long repositoryId = analysisStart.repositoryId();
        long generation = analysisStart.generation();

        GitHubService.RepoDetails meta;
        try {
            meta = githubService.fetchRepoMetadata(owner, repo);
        } catch (Exception e) {
            repositoryIndexCoordinator.markFailedIfCurrent(
                    repositoryId, generation, "GitHub repository metadata retrieval failed");
            throw new IllegalStateException("GitHub repository metadata retrieval failed", e);
        }

        repositoryIndexCoordinator.updateMetadataIfCurrent(
                repositoryId,
                generation,
                meta.name,
                meta.owner,
                meta.description,
                meta.stars,
                meta.forks,
                meta.primaryLanguage,
                meta.topics,
                meta.lastUpdated);
        RepositoryInfo repoInfo = repositoryInfoRepository.findById(repositoryId)
                .orElseThrow(() -> new IllegalArgumentException("Repository not found"));

        // 3. Fetch File Tree and Filter Files
        List<GitHubService.FileItem> tree;
        try {
            tree = githubService.fetchFileTree(owner, repo, meta.defaultBranch);
        } catch (Exception e) {
            repositoryIndexCoordinator.markFailedIfCurrent(
                    repoInfo.getId(), generation, "GitHub file-tree retrieval failed");
            throw new IllegalStateException("GitHub file-tree retrieval failed", e);
        }
        if (githubService.wasFileTreeTruncated()) {
            repositoryIndexCoordinator.markFailedIfCurrent(
                    repoInfo.getId(), generation, "GitHub returned a truncated file tree");
            throw new IllegalStateException("Repository file tree was truncated and could not be indexed completely");
        }
        
        // 4. Download files for analysis & chunking
        // To avoid excessive API calls and tokens, we select the top files for direct context.
        // But we chunk ALL files for RAG.
        List<CodeChunker.CodeChunk> allChunks = new ArrayList<>();
        List<Map<String, String>> contextFiles = new ArrayList<>();
        
        // We prioritize these files for direct LLM review context
        List<GitHubService.FileItem> sortedTree = new ArrayList<>(tree);
        sortedTree.sort((a, b) -> {
            // Prioritize configurations, readmes, and package roots
            int aScore = getFilePriorityScore(a.path);
            int bScore = getFilePriorityScore(b.path);
            return Integer.compare(bScore, aScore); // high score first
        });

        int contextFileCount = 0;
        try {
            for (GitHubService.FileItem item : sortedTree) {
                String content = githubService.fetchFileContent(owner, repo, meta.defaultBranch, item.path);
                if (content != null && !content.trim().isEmpty() && !containsCredentialMaterial(content)) {
                    // Generate chunks for RAG
                    List<CodeChunker.CodeChunk> chunks = codeChunker.chunkFile(item.path, content);
                    allChunks.addAll(chunks);

                    // Add to LLM direct review context (limit to ~10 files to stay within reasoning budgets)
                    if (contextFileCount < 12 && isHighPriorityContextFile(item.path)) {
                        Map<String, String> fileContext = new HashMap<>();
                        fileContext.put("path", item.path);
                        // Truncate file content if too long for prompt context
                        fileContext.put("content", content.length() > 5000 ? content.substring(0, 5000) + "\n...[TRUNCATED]" : content);
                        contextFiles.add(fileContext);
                        contextFileCount++;
                    }
                }
            }
        } catch (RuntimeException e) {
            repositoryIndexCoordinator.markFailedIfCurrent(
                    repoInfo.getId(), generation, "GitHub source retrieval failed");
            throw new IllegalStateException("GitHub source retrieval failed", e);
        }

        // 5. Index chunks into the persistent vector store before the report is usable
        final List<CodeChunker.CodeChunk> finalChunks = allChunks;
        try {
            VectorStoreService.PreparedIndex preparedIndex =
                    vectorStoreService.prepareRepositoryIndex(repoInfo.getId(), generation, finalChunks);
            vectorStoreService.activatePreparedIndex(repoInfo.getId(), generation, preparedIndex);
        } catch (Exception e) {
            repositoryIndexCoordinator.markFailedIfCurrent(
                    repoInfo.getId(), generation, "Embedding or vector indexing failed");
            throw new IllegalStateException("Repository indexing failed", e);
        }

        // 6. Build the prompt context
        StringBuilder contextBuilder = new StringBuilder();
        contextBuilder.append("Repository Name: ").append(repoInfo.getName()).append("\n");
        contextBuilder.append("Owner: ").append(repoInfo.getOwner()).append("\n");
        contextBuilder.append("Description: ").append(repoInfo.getDescription()).append("\n");
        contextBuilder.append("Primary Language: ").append(repoInfo.getPrimaryLanguage()).append("\n");
        contextBuilder.append("Topics: ").append(repoInfo.getTopics()).append("\n\n");
        contextBuilder.append("Here is the structure and content of key files in the repository:\n");
        
        for (Map<String, String> file : contextFiles) {
            contextBuilder.append("--- File: ").append(file.get("path")).append(" ---\n");
            contextBuilder.append(file.get("content")).append("\n\n");
        }

        String projectContext = contextBuilder.toString();

        // 7. Call Gemini for each insight report
        String summary = generateProjectSummary(projectContext);
        String codeReview = generateCodeReview(projectContext);
        String architectureJson = generateArchitectureIntelligence(projectContext);
        String recommendations = generateRecommendations(projectContext);

        // 8. Generate and save Interview Questions
        generateAndSaveQuestions(repoInfo, projectContext);

        // 9. Save and Return the Report
        AnalysisReport report = AnalysisReport.builder()
                .repository(repoInfo)
                .user(user)
                .summary(summary)
                .codeReview(codeReview)
                .architectureJson(architectureJson)
                .recommendations(recommendations)
                .build();

        return analysisReportRepository.save(report);
    }

    private int getFilePriorityScore(String path) {
        String lower = path.toLowerCase();
        if (lower.equals("readme.md")) return 100;
        if (lower.endsWith("pom.xml") || lower.endsWith("package.json") || lower.endsWith("build.gradle")) return 90;
        if (lower.contains("dockerfile") || lower.endsWith("docker-compose.yml")) return 80;
        if (lower.contains("config") || lower.contains("security") || lower.contains("properties") || lower.contains("yaml") || lower.contains("yml")) return 70;
        if (lower.contains("controller") || lower.contains("routes") || lower.contains("api")) return 60;
        if (lower.contains("service") || lower.contains("repository") || lower.contains("model")) return 50;
        return 10;
    }

    private boolean isHighPriorityContextFile(String path) {
        String lower = path.toLowerCase();
        return lower.endsWith(".md") || lower.endsWith(".xml") || lower.endsWith(".json") || 
               lower.endsWith(".gradle") || lower.contains("config") || lower.contains("controller") || 
               lower.contains("service") || lower.contains("route") || lower.contains("auth") ||
               lower.contains("application") || lower.contains("main");
    }

    private boolean containsCredentialMaterial(String content) {
        if (content == null) {
            return false;
        }
        String lower = content.toLowerCase(Locale.ROOT);
        return lower.contains("AIza".toLowerCase(Locale.ROOT))
                || lower.matches("(?s).*gh[pousr]_[a-z0-9]{20,}.*")
                || lower.matches("(?s).*-----begin [a-z ]*private key-----.*")
                || lower.matches("(?s).*([a-z0-9_.-]*(api[_.-]?key|token|password|secret)[a-z0-9_.-]*\\s*[:=]\\s*[\"']?[a-z0-9_./+=-]{8,}).*");
    }

    private String generateProjectSummary(String context) {
        String prompt = "You are an expert software architect. Based on the following repository details and files, " +
                "provide a detailed, premium project summary. It must include:\n" +
                "1. A high-level overview of the project.\n" +
                "2. The core purpose of the application.\n" +
                "3. List of major features implemented.\n" +
                "4. High-level architecture overview.\n" +
                "5. Explanation of the technology stack used.\n" +
                "Format the response using clear, beautiful Markdown with headers and bullet points.\n\n" +
                "Context:\n" + context;

        return geminiService.generateContent(prompt, null, false);
    }

    private String generateCodeReview(String context) {
        String prompt = "You are a staff-level code reviewer. Analyze the provided repository context and files " +
                "and generate a detailed, comprehensive code review. Address the following points:\n" +
                "1. Code quality observations (cleanliness, formatting, formatting conventions).\n" +
                "2. Maintainability and design pattern feedback.\n" +
                "3. Readability and documentation feedback.\n" +
                "4. Best practice suggestions (security, error handling, performance).\n" +
                "5. Concrete refactoring suggestions with examples where applicable.\n" +
                "Format the response using clean, beautiful Markdown with headers and code blocks where necessary.\n\n" +
                "Context:\n" + context;

        return geminiService.generateContent(prompt, null, false);
    }

    private String generateArchitectureIntelligence(String context) {
        String prompt = "You are a principal software architect. Analyze the provided repository context and files " +
                "and identify the structural architecture details. You must respond with a JSON object containing the following structure:\n" +
                "{\n" +
                "  \"frontend\": \"Description of frontend layer, libraries, framework, structure\",\n" +
                "  \"backend\": \"Description of backend framework, language, structure\",\n" +
                "  \"database\": \"Database used, schema design, ORM layers\",\n" +
                "  \"api\": \"API layer protocols, routing layout\",\n" +
                "  \"authentication\": \"How authentication and authorization is handled\",\n" +
                "  \"deployment\": \"How this project is built and deployed (Docker, Cloud, etc.)\",\n" +
                "  \"flowchart\": \"An ASCII text flowchart representing structural components (e.g. Client -> Controller -> Service -> DB)\",\n" +
                "  \"insights\": \"Overall architectural summary and reviews in natural language\"\n" +
                "}\n" +
                "Provide ONLY this valid JSON string. Do not include markdown code blocks (such as ```json) or any preamble.\n\n" +
                "Context:\n" + context;

        return geminiService.generateContent(prompt, null, true);
    }

    private String generateRecommendations(String context) {
        String prompt = "You are a Senior Systems Architect. Analyze the provided repository context and files " +
                "and identify architectural improvements. Focus on these 5 categories:\n" +
                "1. Performance optimizations.\n" +
                "2. Security hardening.\n" +
                "3. Scalability upgrades.\n" +
                "4. Code Quality improvements.\n" +
                "5. User Experience suggestions.\n" +
                "Provide specific, actionable recommendations for this codebase in each category. " +
                "Format using clean, beautiful Markdown with bullet points.\n\n" +
                "Context:\n" + context;

        return geminiService.generateContent(prompt, null, false);
    }

    private void generateAndSaveQuestions(RepositoryInfo repository, String context) {
        String prompt = "You are a tech interviewer. Based on the provided repository context, generate exactly 9 interview questions " +
                "a developer candidate could be asked about this specific project (3 for each category: BEGINNER, INTERMEDIATE, ADVANCED).\n" +
                "Questions should focus on: Architecture, Database design, APIs, Security, Scalability, and Design Decisions.\n" +
                "You must respond with a JSON array in this exact schema, containing no other text:\n" +
                "[\n" +
                "  {\n" +
                "    \"category\": \"BEGINNER\",\n" +
                "    \"question\": \"Question text here\",\n" +
                "    \"answer\": \"Detailed model answer here\"\n" +
                "  }\n" +
                "]\n" +
                "Do not include markdown code blocks (such as ```json) or any preamble. Return only the raw JSON.\n\n" +
                "Context:\n" + context;

        try {
            String jsonResponse = geminiService.generateContent(prompt, null, true);
            
            // Clean JSON string if LLM output still wrapped it in ```json
            if (jsonResponse.startsWith("```")) {
                jsonResponse = jsonResponse.substring(jsonResponse.indexOf("["));
                jsonResponse = jsonResponse.substring(0, jsonResponse.lastIndexOf("]") + 1);
            }

            List<Map<String, String>> questionsData = objectMapper.readValue(jsonResponse, new TypeReference<List<Map<String, String>>>() {});
            
            // Clear existing questions for this repository
            interviewQuestionRepository.deleteAllByRepositoryId(repository.getId());

            for (Map<String, String> data : questionsData) {
                InterviewQuestion question = InterviewQuestion.builder()
                        .repository(repository)
                        .category(data.get("category").toUpperCase())
                        .questionText(data.get("question"))
                        .answerText(data.get("answer"))
                        .build();
                interviewQuestionRepository.save(question);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Interview question generation failed", e);
        }
    }
}
