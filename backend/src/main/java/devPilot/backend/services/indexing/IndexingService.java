package devPilot.backend.services.indexing;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import devPilot.backend.entity.IndexStatus;
import devPilot.backend.entity.Repository;
import devPilot.backend.entity.User;
import devPilot.backend.repository.RepositoryRepository;
import devPilot.backend.services.RepoService;
import devPilot.backend.services.UserService;
import devPilot.backend.services.github.GitHubRateLimiter;
import devPilot.backend.services.github.GithubApiClient;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class IndexingService {

    private static final int MAX_FILE_SIZE_BYTES = 500_000;
    private static final int MAX_CHUNK_CHARS = 6_000;
    private static final int CHUNK_OVERLAP_CHARS = 500;
    private static final int MAX_FILES_PER_REPOSITORY = 2_000;

    private final RepoService repoService;
    private final RepositoryRepository repositoryRepository;
    private final UserService userService;
    private final GithubApiClient githubApiClient;
    private final GitHubRateLimiter rateLimiter;
    private final VectorStore vectorStore;

    public Repository startIndexing(UUID repositoryId, UUID userId) {
        Repository repository = repoService.requireOwned(repositoryId, userId);
        if (repository.getIndexStatus() == IndexStatus.INDEXING) {
            return repository;
        }

        repository.setIndexStatus(IndexStatus.INDEXING);
        repository.setFilesTotal(0);
        repository.setFilesProcessed(0);
        repository.setChunkCount(0);
        repository.setIndexedAt(null);
        repository.setErrorMessage(null);
        return repositoryRepository.save(repository);
    }

    @Async
    public void indexAsync(UUID repositoryId, UUID userId) {
        try {
            Repository repository = repoService.requireOwned(repositoryId, userId);
            User user = userService.requiredById(userId);
            String accessToken = userService.decryptAccessToken(user);

            rateLimiter.pause();
            Map<String, Object> treeResponse = githubApiClient.getRepoTree(
                    accessToken, repository.getOwner(), repository.getName(), repository.getDefaultBranch());
            List<Map<String, Object>> files = getIndexableFiles(treeResponse);
            if (files.size() > MAX_FILES_PER_REPOSITORY) {
                throw new IllegalStateException("Repository has too many files to index in one run.");
            }

            repository.setFilesTotal(files.size());
            repository.setFilesProcessed(0);
            repository.setChunkCount(0);
            repositoryRepository.save(repository);

            vectorStore.delete(new FilterExpressionBuilder()
                    .eq("repositoryId", repositoryId.toString())
                    .build());

            int processed = 0;
            int chunkCount = 0;
            for (Map<String, Object> file : files) {
                String path = String.valueOf(file.get("path"));
                rateLimiter.pause();
                String content = githubApiClient.getFileContent(
                        accessToken, repository.getOwner(), repository.getName(), path);
                if (content != null && !content.isBlank()) {
                    List<Document> documents = createDocuments(repository, path, content);
                    if (!documents.isEmpty()) {
                        vectorStore.add(documents);
                        chunkCount += documents.size();
                    }
                }

                processed++;
                repository.setFilesProcessed(processed);
                repository.setChunkCount(chunkCount);
                repositoryRepository.save(repository);
            }

            repository.setIndexStatus(IndexStatus.READY);
            repository.setIndexedAt(Instant.now());
            repository.setErrorMessage(null);
            repositoryRepository.save(repository);
        } catch (Exception exception) {
            markFailed(repositoryId, userId, exception);
        }
    }

    private List<Map<String, Object>> getIndexableFiles(Map<String, Object> treeResponse) {
        if (treeResponse == null || !(treeResponse.get("tree") instanceof List<?> tree)) {
            throw new IllegalStateException("GitHub did not return a repository file tree.");
        }
        if (Boolean.TRUE.equals(treeResponse.get("truncated"))) {
            throw new IllegalStateException("GitHub returned a truncated file tree; this repository is too large to index.");
        }

        List<Map<String, Object>> files = new ArrayList<>();
        for (Object entry : tree) {
            if (!(entry instanceof Map<?, ?> map)
                    || !"blob".equals(String.valueOf(map.get("type")))) {
                continue;
            }

            String path = String.valueOf(map.get("path"));
            long size = map.get("size") instanceof Number number ? number.longValue() : 0;
            if (size <= 0 || size > MAX_FILE_SIZE_BYTES || isBinaryPath(path)) {
                continue;
            }

            Map<String, Object> file = new HashMap<>();
            file.put("path", path);
            files.add(file);
        }
        return files;
    }

    private boolean isBinaryPath(String path) {
        String lower = path.toLowerCase();
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".ico")
                || lower.endsWith(".pdf") || lower.endsWith(".zip") || lower.endsWith(".jar")
                || lower.endsWith(".war") || lower.endsWith(".class") || lower.endsWith(".exe")
                || lower.endsWith(".dll") || lower.endsWith(".mp3") || lower.endsWith(".mp4")
                || lower.endsWith(".woff") || lower.endsWith(".woff2") || lower.endsWith(".ttf");
    }

    private List<Document> createDocuments(Repository repository, String path, String content) {
        List<Document> documents = new ArrayList<>();
        int start = 0;
        int chunkNumber = 0;
        while (start < content.length()) {
            int end = Math.min(start + MAX_CHUNK_CHARS, content.length());
            String chunk = content.substring(start, end).trim();
            if (!chunk.isEmpty()) {
                int startLine = 1 + countNewlines(content, 0, start);
                int endLine = startLine + countNewlines(content, start, end);
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("repositoryId", repository.getId().toString());
                metadata.put("githubRepoId", repository.getGithubRepoId());
                metadata.put("repository", repository.getFullName());
                metadata.put("filePath", path);
                metadata.put("startLine", startLine);
                metadata.put("endLine", endLine);

                String documentId = UUID.nameUUIDFromBytes(
                        (repository.getId() + ":" + path + ":" + chunkNumber++)
                                .getBytes(StandardCharsets.UTF_8))
                        .toString();
                documents.add(new Document(documentId, chunk, metadata));
            }

            if (end == content.length()) {
                break;
            }
            start = Math.max(start + 1, end - CHUNK_OVERLAP_CHARS);
        }
        return documents;
    }

    private int countNewlines(String content, int start, int end) {
        int count = 0;
        for (int i = start; i < end; i++) {
            if (content.charAt(i) == '\n') {
                count++;
            }
        }
        return count;
    }

    private void markFailed(UUID repositoryId, UUID userId, Exception exception) {
        repositoryRepository.findByIdAndUserId(repositoryId, userId).ifPresent(repository -> {
            repository.setIndexStatus(IndexStatus.FAILED);
            repository.setErrorMessage(errorMessage(exception));
            repositoryRepository.save(repository);
        });
    }

    private String errorMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            message = "Repository indexing failed.";
        }
        message = message.replaceAll("(?i)bearer\\s+[a-z0-9._~-]+", "Bearer [redacted]");
        return message.length() <= 1_000 ? message : message.substring(0, 1_000);
    }
}
