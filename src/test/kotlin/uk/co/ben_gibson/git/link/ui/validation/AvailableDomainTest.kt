package uk.co.ben_gibson.git.link.ui.validation

import com.intellij.testFramework.junit5.TestApplication
import com.intellij.ui.layout.ValidationInfoBuilder
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import uk.co.ben_gibson.git.link.platform.GitLab
import uk.co.ben_gibson.git.link.platform.RegisteredDomain
import javax.swing.JTextField

@TestApplication
class AvailableDomainTest {
    private val subject = ValidationInfoBuilder(JTextField())
    private val unavailable = setOf(RegisteredDomain("git.example.com", GitLab()))

    @ParameterizedTest
    @ValueSource(strings = ["git.example.com", "Git.Example.com"])
    fun `should name the platform already using a domain`(domain: String) {
        assertThat(subject.available(domain, unavailable)?.message).isEqualTo("Already used by GitLab")
    }

    @Test
    fun `should accept a domain that is not in use`() {
        assertThat(subject.available("code.example.com", unavailable)).isNull()
    }
}
