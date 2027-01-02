package uk.co.ben_gibson.git.link.ui.validation

import com.intellij.openapi.ui.ValidationInfo
import com.intellij.ui.layout.ValidationInfoBuilder
import uk.co.ben_gibson.git.link.GitLinkBundle.message
import uk.co.ben_gibson.git.link.git.Commit
import uk.co.ben_gibson.git.link.git.File
import uk.co.ben_gibson.git.link.git.LineSelection
import uk.co.ben_gibson.git.link.platform.RegisteredDomain
import uk.co.ben_gibson.git.link.url.*
import uk.co.ben_gibson.git.link.url.factory.TemplatedUrlFactory
import uk.co.ben_gibson.git.link.url.template.UrlTemplates
import uk.co.ben_gibson.url.Host
import uk.co.ben_gibson.url.URL
import java.lang.IllegalArgumentException

fun ValidationInfoBuilder.notBlank(value: String): ValidationInfo? = if (value.isEmpty()) error(message("validation.required")) else null

fun ValidationInfoBuilder.domain(value: String): ValidationInfo? {
    if (value.isEmpty()) {
        return null
    }

    // Ports are removed from a remote before its domain is matched, so a domain with one would never be detected.
    if (value.contains(":\\d+$".toRegex())) {
        return error(message("validation.domain-with-port"))
    }

    return try {
        Host(value)
        null
    } catch (e: IllegalArgumentException) {
        error(message("validation.invalid-domain"))
    }
}

fun ValidationInfoBuilder.alphaNumeric(value: String): ValidationInfo? {
    if (value.isEmpty()) {
        return null
    }

    return if (!value.matches("[\\w\\s]+".toRegex())) error(message("validation.alpha-numeric")) else null
}

fun ValidationInfoBuilder.available(domain: String, unavailable: Collection<RegisteredDomain>): ValidationInfo? = unavailable
    .firstOrNull { it.domain.equals(domain, ignoreCase = true) }
    ?.let { error(message("validation.domain-in-use", it.platform.name)) }

fun ValidationInfoBuilder.length(value: String, min: Int, max: Int): ValidationInfo? {
    if (value.isEmpty()) {
        return null
    }

    return when {
        value.length < min -> error(message("validation.min-length", min))
        value.length > max -> error(message("validation.max-length", max))
        else -> null
    }
}

fun ValidationInfoBuilder.fileAtCommitTemplate(value: String): ValidationInfo? {
    if (value.isEmpty()) {
        return null
    }

    val options = UrlOptions.FileAtCommit(
        File("foo.kt", false, "src/main", false),
        "main",
        Commit("734232a3c18f0625843bd161c3f5da272b9d53c1"),
        LineSelection(10, 20)
    )

    return urlTemplate(options, fileAtCommit = value)
}

fun ValidationInfoBuilder.fileAtBranchTemplate(value: String): ValidationInfo? {
    if (value.isEmpty()) {
        return null
    }

    val options = UrlOptions.FileAtBranch(
        File("foo.kt", false, "src/main", false),
        "master",
        LineSelection(10, 20)
    )

    return urlTemplate(options, fileAtBranch = value)
}

fun ValidationInfoBuilder.commitTemplate(value: String): ValidationInfo? {
    if (value.isEmpty()) {
        return null
    }

    val options = UrlOptions.Commit(Commit("734232a3c18f0625843bd161c3f5da272b9d53c1"), "main")

    return urlTemplate(options, commit = value)
}

private fun ValidationInfoBuilder.urlTemplate(
    options: UrlOptions,
    fileAtBranch: String = "",
    fileAtCommit: String = "",
    commit: String = ""
) : ValidationInfo? {
    val factory = TemplatedUrlFactory(UrlTemplates(fileAtBranch, fileAtCommit, commit))

    return try {
        factory.createUrl(URL.fromString("https://example.com"), options)
        null
    } catch (e: Exception) {
        when(e) {
            is IllegalArgumentException -> error(message("validation.invalid-url-template"))
            else -> throw e
        }
    }
}