package uk.co.ben_gibson.git.link.platform

import com.intellij.dvcs.repo.VcsRepositoryManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.junit5.TestApplication
import com.intellij.testFramework.junit5.fixture.disposableFixture
import com.intellij.testFramework.junit5.fixture.projectFixture
import com.intellij.testFramework.replaceService
import git4idea.repo.GitRemote
import git4idea.repo.GitRepository
import git4idea.repo.GitRepositoryManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.seconds

@TestApplication
class PlatformDetectorTest {

    private val projectFixture = projectFixture()
    private val disposableFixture = disposableFixture()
    private val project get() = projectFixture.get()
    private val repositories = mockk<GitRepositoryManager>(relaxed = true)
    private val subject get() = PlatformDetector(project)

    @BeforeEach
    fun setUp() {
        mapRepository(null)
        project.replaceService(GitRepositoryManager::class.java, repositories, disposableFixture.get())
    }

    @Test
    fun `should detect the platform from the remote`() {
        mapRepository(repository("origin" to "git@github.com:user/repo.git"))

        assertThat(detect()).isEqualTo(GitHub())
    }

    @Test
    fun `should not detect a platform from an unknown domain`() {
        mapRepository(repository("origin" to "git@git.unknown.com:user/repo.git"))

        assertThat(detect()).isNull()
    }

    @Test
    fun `should not detect a platform when the configured remote is missing`() {
        mapRepository(repository("upstream" to "git@github.com:user/repo.git"))

        assertThat(detect()).isNull()
    }

    @Test
    fun `should wait until a repository is mapped`() {
        runBlocking {
            withTimeout(10.seconds) {
                // Undispatched, so it has subscribed and suspended by the time a mapping is published
                val platform = async(start = CoroutineStart.UNDISPATCHED) { subject.detect() }

                // An update that doesn't map the project's repository shouldn't end the wait
                publishMappingUpdate()
                yield()
                assertThat(platform.isCompleted).isFalse()

                mapRepository(repository("origin" to "git@github.com:user/repo.git"))
                publishMappingUpdate()
                assertThat(platform.await()).isEqualTo(GitHub())
            }
        }
    }

    @Test
    fun `should ignore repository with no remotes`() {
        runBlocking {
            withTimeout(10.seconds) {
                // Undispatched, so it has subscribed and suspended by the time a mapping is published
                val platform = async(start = CoroutineStart.UNDISPATCHED) { subject.detect() }

                mapRepository(repository())
                publishMappingUpdate()
                yield()
                assertThat(platform.isCompleted).isFalse()

                mapRepository(repository("origin" to "git@github.com:user/repo.git"))
                publishMappingUpdate()
                assertThat(platform.await()).isEqualTo(GitHub())
            }
        }
    }

    private fun detect() = runBlocking { withTimeout(10.seconds) { subject.detect() } }

    private fun mapRepository(repository: GitRepository?) {
        every { repositories.getRepositoryForFile(any<VirtualFile>()) } returns repository
    }

    private fun publishMappingUpdate() = project.messageBus
        .syncPublisher(VcsRepositoryManager.VCS_REPOSITORY_MAPPING_UPDATED)
        .mappingChanged()

    private fun repository(vararg remotes: Pair<String, String>) = mockk<GitRepository> {
        every { this@mockk.remotes } returns remotes.map { (name, url) ->
            GitRemote(name, listOf(url), emptyList(), emptyList(), emptyList())
        }
    }
}
