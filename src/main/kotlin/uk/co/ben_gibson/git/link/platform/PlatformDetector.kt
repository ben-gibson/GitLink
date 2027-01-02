package uk.co.ben_gibson.git.link.platform

import com.intellij.dvcs.repo.VcsRepositoryManager
import com.intellij.dvcs.repo.VcsRepositoryMappingListener
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import git4idea.repo.GitRepository
import git4idea.repo.GitRepositoryManager
import kotlinx.coroutines.CompletableDeferred
import uk.co.ben_gibson.git.link.git.domain
import uk.co.ben_gibson.git.link.git.locateRemote
import uk.co.ben_gibson.git.link.settings.ProjectSettings

@Service(Service.Level.PROJECT)
class PlatformDetector(val project: Project) {
    /**
     * The platform hosting the project's repository, or null if it isn't one we recognise. The IDE may still be
     * mapping repositories when a project opens, so this suspends until there is one.
     */
    suspend fun detect(): Platform? {
        val repository = awaitRepository() ?: return null
        val settings = project.service<ProjectSettings>()

        val remote = repository.locateRemote(settings.remote) ?: return null

        return remote.domain?.let { service<PlatformRepository>().getByDomain(it) }
    }

    private suspend fun awaitRepository(): GitRepository? {
        val projectDirectory = project.guessProjectDir() ?: return null
        val repositories = GitRepositoryManager.getInstance(project)

        val repository = CompletableDeferred<GitRepository>()
        val connection = project.messageBus.connect()

        try {
            // Subscribe before looking, so a repository mapped in between isn't missed.
            connection.subscribe(
                VcsRepositoryManager.VCS_REPOSITORY_MAPPING_UPDATED,
                VcsRepositoryMappingListener {
                    repositories.getRepositoryForFile(projectDirectory)?.let { repository.complete(it) }
                }
            )
            repositories.getRepositoryForFile(projectDirectory)?.let { repository.complete(it) }

            return repository.await()
        } finally {
            connection.disconnect()
        }
    }
}
