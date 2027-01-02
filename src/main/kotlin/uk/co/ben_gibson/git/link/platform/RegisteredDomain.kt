package uk.co.ben_gibson.git.link.platform

/**
 * A domain the user has registered against a platform, e.g. git.example.com as GitLab.
 */
data class RegisteredDomain(val domain: String, val platform: Platform)
