package com.gitinsight.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class GitHubService {

    private final RestTemplate restTemplate;
    private String githubToken;
    private boolean fileTreeTruncated;

    public GitHubService(@Value("${app.github.token:}") String githubToken) {
        this.restTemplate = new RestTemplate();
        this.githubToken = githubToken;
    }

    public boolean isTokenConfigured() {
        return StringUtils.hasText(githubToken);
    }

    public boolean wasFileTreeTruncated() {
        return fileTreeTruncated;
    }

    public static class RepoDetails {
        public String owner;
        public String name;
        public String description;
        public int stars;
        public int forks;
        public String primaryLanguage;
        public String topics;
        public LocalDateTime lastUpdated;
        public String defaultBranch;
    }

    public static class FileItem {
        public String path;
        public long size;
        public String sha;
    }

    // Helper to parse GitHub URL and return [owner, repo]
    public String[] parseRepoUrl(String url) {
        if (!StringUtils.hasText(url)) {
            throw new IllegalArgumentException("Repository URL cannot be empty");
        }
        
        // Clean URL
        String cleanedUrl = url.trim();
        if (cleanedUrl.endsWith(".git")) {
            cleanedUrl = cleanedUrl.substring(0, cleanedUrl.length() - 4);
        }
        if (cleanedUrl.endsWith("/")) {
            cleanedUrl = cleanedUrl.substring(0, cleanedUrl.length() - 1);
        }

        Pattern pattern = Pattern.compile("^https?://github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/.*)?/?$");
        Matcher matcher = pattern.matcher(cleanedUrl);
        if (matcher.find()) {
            return new String[]{matcher.group(1), matcher.group(2)};
        } else {
            throw new IllegalArgumentException("Invalid GitHub repository URL. Must be in the format: https://github.com/owner/repo");
        }
    }

    private HttpHeaders createHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Accept", "application/vnd.github.v3+json");
        headers.set("User-Agent", "GitInsightAI-Client");
        if (StringUtils.hasText(githubToken)) {
            headers.set("Authorization", "Bearer " + githubToken);
        }
        return headers;
    }

    public RepoDetails fetchRepoMetadata(String owner, String repo) {
        String url = String.format("https://api.github.com/repos/%s/%s", owner, repo);
        HttpEntity<String> entity = new HttpEntity<>(createHeaders());
        
        try {
            ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.GET, entity, Map.class);
            Map<String, Object> body = response.getBody();
            if (body == null) {
                throw new RuntimeException("Failed to fetch repository metadata. Empty response.");
            }

            RepoDetails details = new RepoDetails();
            details.owner = owner;
            details.name = repo;
            details.description = (String) body.get("description");
            details.stars = body.get("stargazers_count") != null ? (Integer) body.get("stargazers_count") : 0;
            details.forks = body.get("forks_count") != null ? (Integer) body.get("forks_count") : 0;
            details.primaryLanguage = (String) body.get("language");
            details.defaultBranch = body.get("default_branch") != null ? (String) body.get("default_branch") : "main";
            
            // Format updated_at
            String updatedAtStr = (String) body.get("updated_at");
            if (updatedAtStr != null) {
                details.lastUpdated = LocalDateTime.ofInstant(Instant.parse(updatedAtStr), ZoneId.systemDefault());
            } else {
                details.lastUpdated = LocalDateTime.now();
            }

            // Extract topics
            List<String> topicsList = (List<String>) body.get("topics");
            if (topicsList != null && !topicsList.isEmpty()) {
                details.topics = String.join(", ", topicsList);
            } else {
                details.topics = "";
            }

            return details;
        } catch (Exception e) {
            throw new RuntimeException("Error accessing GitHub repository", e);
        }
    }

    public List<FileItem> fetchFileTree(String owner, String repo, String branch) {
        fileTreeTruncated = false;
        String url = String.format("https://api.github.com/repos/%s/%s/git/trees/%s?recursive=true", owner, repo, branch);
        HttpEntity<String> entity = new HttpEntity<>(createHeaders());

        try {
            ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.GET, entity, Map.class);
            Map<String, Object> body = response.getBody();
            if (body == null || !body.containsKey("tree")) {
                return Collections.emptyList();
            }
            Object truncated = body.get("truncated");
            if (Boolean.TRUE.equals(truncated)) {
                fileTreeTruncated = true;
            }

            List<Map<String, Object>> treeList = (List<Map<String, Object>>) body.get("tree");
            List<FileItem> files = new ArrayList<>();

            for (Map<String, Object> item : treeList) {
                String type = (String) item.get("type");
                String path = (String) item.get("path");
                
                // We only care about file blobs, not trees (directories)
                if ("blob".equals(type) && path != null) {
                    if (isRelevantCodeFile(path)) {
                        FileItem fileItem = new FileItem();
                        fileItem.path = path;
                        fileItem.sha = (String) item.get("sha");
                        Object sizeObj = item.get("size");
                        fileItem.size = sizeObj instanceof Number ? ((Number) sizeObj).longValue() : 0L;
                        
                        // Limit individual file size to 250KB to avoid excessive memory usage
                        if (fileItem.size < 250000) {
                            files.add(fileItem);
                        }
                    }
                }
            }

            return files;
        } catch (Exception e) {
            throw new RuntimeException("Error fetching repository file tree", e);
        }
    }

    public String fetchFileContent(String owner, String repo, String branch, String filePath) {
        String url = String.format("https://raw.githubusercontent.com/%s/%s/%s/%s", owner, repo, branch, filePath);
        try {
            // Raw content doesn't need auth headers and has no rate limits, but we try standard exchange
            return restTemplate.getForObject(url, String.class);
        } catch (Exception e) {
            // Fallback: try using GitHub REST API content endpoint with credentials if raw fails
            try {
                String apiFallbackUrl = String.format("https://api.github.com/repos/%s/%s/contents/%s?ref=%s", owner, repo, filePath, branch);
                HttpEntity<String> entity = new HttpEntity<>(createHeaders());
                ResponseEntity<Map> response = restTemplate.exchange(apiFallbackUrl, HttpMethod.GET, entity, Map.class);
                Map<String, Object> body = response.getBody();
                if (body != null && body.containsKey("content")) {
                    String base64Content = (String) body.get("content");
                    base64Content = base64Content.replaceAll("\\s+", ""); // remove whitespace
                    return new String(Base64.getDecoder().decode(base64Content));
                }
            } catch (Exception ex) {
                // Return empty if we cannot fetch
            }
            return "";
        }
    }

    private boolean isRelevantCodeFile(String path) {
        String lowercasePath = path.toLowerCase();
        
        // Exclude standard noise directories
        if (lowercasePath.contains("node_modules/") ||
            lowercasePath.contains("target/") ||
            lowercasePath.contains("/.env") ||
            lowercasePath.equals(".env") ||
            lowercasePath.contains("/.npmrc") ||
            lowercasePath.equals(".npmrc") ||
            lowercasePath.contains("build/") ||
            lowercasePath.contains("dist/") ||
            lowercasePath.contains(".git/") ||
            lowercasePath.contains(".mvn/") ||
            lowercasePath.contains(".idea/") ||
            lowercasePath.contains(".vscode/") ||
            lowercasePath.endsWith(".pem") ||
            lowercasePath.endsWith(".key") ||
            lowercasePath.endsWith(".p12") ||
            lowercasePath.endsWith(".pfx") ||
            lowercasePath.endsWith(".jks") ||
            lowercasePath.contains("id_rsa") ||
            lowercasePath.contains("credentials") ||
            lowercasePath.contains("gradle/wrapper/") ||
            lowercasePath.contains("vendor/") ||
            lowercasePath.contains("bower_components/")) {
            return false;
        }

        // List of relevant extensions
        String[] allowedExtensions = {
            ".java", ".py", ".js", ".jsx", ".ts", ".tsx", ".go", ".rs", ".c", ".cpp", ".h", ".cs",
            ".html", ".css", ".json", ".yml", ".yaml", ".properties", ".xml", ".sh", ".md", "dockerfile"
        };

        for (String ext : allowedExtensions) {
            if (lowercasePath.endsWith(ext) || lowercasePath.contains("/dockerfile") || lowercasePath.equals("dockerfile")) {
                return true;
            }
        }
        return false;
    }
}
