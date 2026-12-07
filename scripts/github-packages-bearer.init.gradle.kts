/*
 * Gradle init script: authenticate to GitHub Packages with an `Authorization: Bearer` header.
 *
 * Some classic personal access tokens (for example the one `gh auth login` stores) are rejected
 * by GitHub Packages when sent with basic auth but accepted as a bearer token. This script
 * replaces the "GitHubPackages (Bitwarden)" repository declared in settings.gradle.kts with an
 * equivalent one that sends the token as a bearer header.
 *
 * Usage:
 *   ./gradlew --init-script scripts/github-packages-bearer.init.gradle.kts assembleStandardDebug
 *
 * The token is read at build time from `gh auth token`, falling back to the GITHUB_TOKEN
 * environment variable. It is never written to disk or printed: only the source is logged.
 */

val githubPackagesToken: String? = run {
    val fromGh = try {
        val process = ProcessBuilder("gh", "auth", "token")
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText().trim() }
        if (process.waitFor() == 0) output.takeIf { it.isNotEmpty() } else null
    } catch (_: java.io.IOException) {
        null
    }
    if (fromGh != null) {
        logger.lifecycle("GitHub Packages: using a bearer token from `gh auth token`.")
        fromGh
    } else {
        System.getenv("GITHUB_TOKEN")?.takeIf { it.isNotBlank() }?.also {
            logger.lifecycle("GitHub Packages: using a bearer token from GITHUB_TOKEN.")
        }
    }
}

if (githubPackagesToken == null) {
    logger.warn(
        "GitHub Packages: no token from `gh auth token` or GITHUB_TOKEN; " +
            "leaving the repository configuration unchanged.",
    )
} else {
    settingsEvaluated {
        val repos = dependencyResolutionManagement.repositories
        val original = repos.withType<MavenArtifactRepository>()
            .firstOrNull { it.name == "GitHubPackages (Bitwarden)" }
        if (original != null) {
            val repoUrl = original.url
            repos.remove(original)
            repos.maven {
                name = "GitHubPackages (Bitwarden, bearer)"
                url = repoUrl
                credentials(HttpHeaderCredentials::class) {
                    name = "Authorization"
                    value = "Bearer $githubPackagesToken"
                }
                authentication { create<HttpHeaderAuthentication>("header") }
            }
        }
    }
}
