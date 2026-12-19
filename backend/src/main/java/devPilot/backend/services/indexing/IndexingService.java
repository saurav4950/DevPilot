package devPilot.backend.services.indexing;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import devPilot.backend.entity.IndexStatus;
import devPilot.backend.entity.Repository;
import devPilot.backend.entity.User;
import devPilot.backend.repository.RepositoryRepository;
import devPilot.backend.services.RepoService;
import devPilot.backend.services.UserService;
import devPilot.backend.services.ai.RagSettings;
import devPilot.backend.services.github.GitHubRateLimiter;
import devPilot.backend.services.github.GithubApiClient;
import lombok.RequiredArgsConstructor;

@Service
@ConditionalOnProperty(name = "spring.ai.vectorstore.type", havingValue = "pgvector")
@RequiredArgsConstructor
public class IndexingService {

    private static final int MAX_FILE_SIZE_BYTES = 500_000;
    private static final int MAX_FILES_PER_REPOSITORY = 2_000;

    private final RepoService repoService;
    private final RepositoryRepository repositoryRepository;
    private final UserService userService;
    private final GithubApiClient githubApiClient;
    private final GitHubRateLimiter rateLimiter;
    private final CodeFileFilter codeFileFilter;
    private final CodeChunker codeChunker;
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

    @Async("indexingExecutor")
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
                    .eq(RagSettings.METADATA_REPO_ID, repositoryId.toString())
                    .build());

            int processed = 0;
            int chunkCount = 0;
            for (Map<String, Object> file : files) {
                String path = String.valueOf(file.get("path"));
                rateLimiter.pause();
                String content = githubApiClient.getFileContent(
                        accessToken, repository.getOwner(), repository.getName(), path);
                if (content != null && !content.isBlank()) {
                    List<Document> documents = codeChunker.chunkFile(repositoryId.toString(), path, content);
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
            if (!codeFileFilter.isEligible(path, size, MAX_FILE_SIZE_BYTES)) {
                continue;
            }

            Map<String, Object> file = new HashMap<>();
            file.put("path", path);
            files.add(file);
        }
        return files;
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
