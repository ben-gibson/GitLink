package uk.co.ben_gibson.git.link.platform

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.junit5.TestApplication
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import uk.co.ben_gibson.git.link.settings.ApplicationSettings
import uk.co.ben_gibson.url.Host
import java.util.UUID
import java.util.stream.Stream

@TestApplication
class PlatformRepositoryTest {

    companion object {
        private val PLATFORM_DOMAINS = listOf(
            "github.com" to GitHub(),
            "gitlab.com" to GitLab(),
            "bitbucket.org" to BitbucketCloud(),
            "bitbucket.example.com" to BitbucketServer(),
            "gitee.com" to Gitee(),
            "gitea.com" to Gitea(),
            "gitea.example.com" to Gitea(),
            "gogs.io" to Gogs(),
            "gogs.example.com" to Gogs(),
            "git.sr.ht" to Srht(),
            "dev.azure.com" to Azure(),
            "azure.example.com" to Azure(),
            "gerrit.example.com" to Gerrit(),
            "codeberg.org" to Codeberg(),
            "code.forgejo.org" to Forgejo()
        )

        @JvmStatic
        fun platformDomains(): Stream<Arguments> = PLATFORM_DOMAINS
            .map { (domain, platform) -> Arguments.of(domain, platform) }
            .stream()
    }

    private val settings get() = service<ApplicationSettings>()
    private val subject = PlatformRepository()

    private val customPlatform = CustomPlatform(
        UUID.fromString("0d0a2f7e-1c9a-4e46-9b4e-4f6a12c4a111"),
        "My Platform",
        Domain.of("git.example.com"),
        GitHub().templates
    )

    @BeforeEach
    fun reset() {
        subject.saveCustomPlatforms(listOf())
        settings.registeredDomains = mapOf()
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("platformDomains")
    fun `should match the domains a platform is served from`(domain: String, expected: Platform) {
        assertThat(subject.getByDomain(Host(domain))).isEqualTo(expected)
    }

    @Test
    fun `should expect a domain for every platform`() {
        assertThat(PLATFORM_DOMAINS.map { it.second }).containsAll(subject.getAll())
    }

    // Two platforms claim bitbucket.org: Bitbucket Cloud owns it outright, while Bitbucket Server takes any
    // host containing 'bitbucket' to cover self hosted installs. The exact match has to win, or links to
    // Bitbucket Cloud would be built from the Bitbucket Server templates.
    @Test
    fun `should prefer an exact match over a wildcard`() {
        assertThat(subject.getByDomain(Host("bitbucket.org"))).isEqualTo(BitbucketCloud())
    }

    @Test
    fun `should match a domain owned by a custom platform`() {
        subject.saveCustomPlatforms(listOf(customPlatform))

        assertThat(subject.getByDomain(Host("git.example.com")))
            .isEqualTo(subject.getById(customPlatform.id))
    }

    // See https://github.com/ben-gibson/GitLink/issues/369, where a self-hosted Gerrit was picked up by the
    // built-in wildcard instead of the custom platform the user had registered it against.
    @Test
    fun `should prefer a user registered domain over a wildcard`() {
        subject.saveCustomPlatforms(listOf(customPlatform))
        settings.registeredDomains = mapOf(customPlatform.id.toString() to setOf("gerrit.example.com"))

        assertThat(subject.getByDomain(Host("gerrit.example.com")))
            .isEqualTo(subject.getById(customPlatform.id))
    }

    @Test
    fun `should prefer a user registered domain over an exact match`() {
        settings.registeredDomains = mapOf(GitLab().id.toString() to setOf("github.com"))

        assertThat(subject.getByDomain(Host("github.com"))).isEqualTo(GitLab())
    }

    @Test
    fun `should not match an unknown domain`() {
        assertThat(subject.getByDomain(Host("git.unknown.com"))).isNull()
    }

    @Test
    fun `should ignore a user registered domain for a platform that no longer exists`() {
        settings.registeredDomains = mapOf(UUID.randomUUID().toString() to setOf("github.com"))

        assertThat(subject.getByDomain(Host("github.com"))).isEqualTo(GitHub())
    }

    @Test
    fun `should save a custom platform`() {
        subject.saveCustomPlatforms(listOf(customPlatform))

        assertThat(subject.getCustomPlatforms()).containsExactly(customPlatform)
    }

    @Test
    fun `should build a platform from a custom platform`() {
        subject.saveCustomPlatforms(listOf(customPlatform))

        assertThat(subject.getById(customPlatform.id))
            .isInstanceOfSatisfying(Custom::class.java) {
              assertThat(it.templates).isEqualTo(customPlatform.templates)
            }
    }

    @Test
    fun `should notify listeners when the custom platforms change`() {
        assertThat(countChanges { subject.saveCustomPlatforms(listOf(customPlatform)) }).isEqualTo(1)
    }

    @Test
    fun `should not notify listeners when the custom platforms are unchanged`() {
        subject.saveCustomPlatforms(listOf(customPlatform))

        assertThat(countChanges { subject.saveCustomPlatforms(listOf(customPlatform)) }).isZero()
    }

    private fun countChanges(block: () -> Unit): Int {
        val disposable = Disposer.newDisposable()

        return try {
            var changes = 0

            ApplicationManager.getApplication()
                .messageBus
                .connect(disposable)
                .subscribe(PlatformRepository.ChangeListener.TOPIC, PlatformRepository.ChangeListener { changes++ })

            block()

            changes
        } finally {
            Disposer.dispose(disposable)
        }
    }

    @Test
    fun `should list registered domains with their platform`() {
        settings.registeredDomains = mapOf(
            GitLab().id.toString() to setOf("git.example.com", "code.example.com"),
            Gitea().id.toString() to setOf("tea.example.com")
        )

        assertThat(subject.getRegisteredDomains()).containsExactlyInAnyOrder(
            RegisteredDomain("git.example.com", GitLab()),
            RegisteredDomain("code.example.com", GitLab()),
            RegisteredDomain("tea.example.com", Gitea())
        )
    }

    @Test
    fun `should not list a registered domain whose platform no longer exists`() {
        settings.registeredDomains = mapOf(
            customPlatform.id.toString() to setOf("removed.example.com"),
            GitLab().id.toString() to setOf("git.example.com")
        )

        assertThat(subject.getRegisteredDomains()).containsExactly(RegisteredDomain("git.example.com", GitLab()))
    }

    @Test
    fun `should save registered domains against their platform`() {
        subject.saveRegisteredDomains(
            setOf(
                RegisteredDomain("git.example.com", GitLab()),
                RegisteredDomain("tea.example.com", Gitea()),
                RegisteredDomain("code.example.com", GitLab())
            )
        )

        assertThat(settings.registeredDomains).isEqualTo(
            mapOf(
                GitLab().id.toString() to setOf("git.example.com", "code.example.com"),
                Gitea().id.toString() to setOf("tea.example.com")
            )
        )
    }
}
