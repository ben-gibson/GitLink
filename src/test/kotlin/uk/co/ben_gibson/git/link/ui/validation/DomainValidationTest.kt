package uk.co.ben_gibson.git.link.ui.validation

import com.intellij.testFramework.junit5.TestApplication
import com.intellij.ui.layout.ValidationInfoBuilder
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import javax.swing.JTextField

@TestApplication
class DomainValidationTest {
    private val subject = ValidationInfoBuilder(JTextField())

    @ParameterizedTest
    @ValueSource(strings = ["srv", "git.example.com", "192.168.1.10"])
    fun `should accept a domain`(domain: String) {
        assertThat(subject.domain(domain)).isNull()
    }

    @ParameterizedTest
    @ValueSource(strings = ["srv:3000", "git.example.com:8443", "192.168.1.10:3000"])
    fun `should reject a domain with a port`(domain: String) {
        assertThat(subject.domain(domain)?.message).isEqualTo("Enter the domain without a port")
    }
}
