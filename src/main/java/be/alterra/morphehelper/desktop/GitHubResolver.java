package be.alterra.morphehelper.desktop;

import java.io.IOException;
import java.util.List;

/** GitHub/GitLab/Gitea release asset source. */
final class GitHubResolver {

    private final DownloadOrchestrator orchestrator;
    private final HelperRequest request;
    private final Http http;

    GitHubResolver(DownloadOrchestrator orchestrator, HelperRequest request, Http http) {
        this.orchestrator = orchestrator;
        this.request = request;
        this.http = http;
    }

    DownloadOrchestrator.Staged resolve() throws IOException {
        if (request.versionName == null || request.versionName.trim().isEmpty()) {
            throw new IOException("No version supplied for automatic GitHub search");
        }
        boolean allowPlain = !request.prefersSplitArchive();
        HelperSettings settings = orchestrator.settings();
        List<GitHubReleaseResolver.Candidate> candidates =
                GitHubReleaseResolver.search(
                        request.appName, request.packageName, request.versionName,
                        request.fileType, request.supportedAbis, allowPlain,
                        settings == null ? null : settings.githubToken,
                        settings == null ? null : settings.githubPinnedRepos);
        if (candidates.isEmpty()) {
            throw new IOException("No matching GitHub release asset");
        }
        IOException last = null;
        int tries = 0;
        for (GitHubReleaseResolver.Candidate candidate : candidates) {
            if (++tries > 4) {
                break;
            }
            try {
                HelperFiles.log("Trying GitHub asset " + candidate.repo + " "
                        + candidate.tag + " " + candidate.assetName);
                return orchestrator.stageFromUrl(candidate.assetUrl, null, "GitHub");
            } catch (IOException error) {
                last = error;
                HelperFiles.log("GitHub asset failed: " + candidate.assetName, error);
            }
        }
        throw last == null ? new IOException("No matching GitHub release asset") : last;
    }

    /** Resolves releases for a repository URL or owner/repo supplied by Morphe. */
    DownloadOrchestrator.Staged resolveRepo(ReleaseRepo repo) throws IOException {
        if (repo == null) {
            throw new IOException("Invalid repository");
        }
        boolean allowPlain = !request.prefersSplitArchive();
        HelperSettings settings = orchestrator.settings();
        List<GitHubReleaseResolver.Candidate> candidates =
                GitHubReleaseResolver.findInRepo(repo.canonical,
                        request.versionName, request.fileType,
                        request.supportedAbis, "", allowPlain,
                        settings == null ? null : settings.githubToken);
        if (candidates.isEmpty()) {
            throw new IOException("No matching release asset in " + repo.displayName());
        }
        IOException last = null;
        int tries = 0;
        for (GitHubReleaseResolver.Candidate candidate : candidates) {
            if (++tries > 4) {
                break;
            }
            try {
                return orchestrator.stageFromUrl(candidate.assetUrl, null, "GitHub");
            } catch (IOException error) {
                last = error;
            }
        }
        throw last == null ? new IOException("No matching release asset") : last;
    }
}
