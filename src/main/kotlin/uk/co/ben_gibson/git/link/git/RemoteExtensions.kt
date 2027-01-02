package uk.co.ben_gibson.git.link.git

import git4idea.GitLocalBranch
import git4idea.commands.Git
import git4idea.commands.GitCommand
import git4idea.commands.GitCommandResult
import git4idea.commands.GitLineHandler
import git4idea.repo.GitRemote
import git4idea.repo.GitRepository
import uk.co.ben_gibson.url.Host
import uk.co.ben_gibson.url.Path
import uk.co.ben_gibson.url.URL

val GitRemote.domain: Host?
    get() = httpUrl?.host

val GitRemote.httpUrl: URL?
    get() {
        var url = firstUrl ?: return null
        url = url.trim()

        // Azure supports a .git suffix on the repo name, so don't remove it.
        if (!url.contains("dev.azure")) {
            url = url.removeSuffix(".git")
        }

        // Do not try to remove the port if the URL uses the SSH protocol in the SCP syntax e.g.
        // 'git@github.com:foo.git' as it does not support port definitions. Attempting to remove the port
        // will result in an invalid URL when the repository name is made up of digits.
        // See https://github.com/ben-gibson/GitLink/issues/94
        if (!url.startsWith("git@")) {
            url = url.replace(":\\d{1,5}".toRegex(), "") // remove the port
        }

        if (!url.startsWith("http")) {
            url = url
                .replace("git@", "")
                .replace(Regex("^[^:]+://"), "")
                .replace(":", "/")

            url = "http://$url"
        }

        return runCatching { URL.fromString(url) }.getOrNull()?.withWebHost()
    }

// Some platforms serve SSH from a host that can't be opened in the browser e.g. ssh.bitbucket.org, so swap it
// for the web host.
private fun URL.withWebHost(): URL = when (host.toString()) {
    "ssh.bitbucket.org" -> withHost(Host("bitbucket.org"))
    // vs-ssh.visualstudio.com is the older Azure DevOps SSH host, which existing remotes may still use.
    "ssh.dev.azure.com", "vs-ssh.visualstudio.com" -> withHost(Host("dev.azure.com"))
        .withPath(Path(path.toString().removePrefix("v3/")))
    else -> this
}

fun GitRemote.contains(repository: GitRepository, branch: GitLocalBranch): Boolean {
    val result = Git.getInstance().lsRemote(
        repository.project,
        repository.root,
        this,
        this.firstUrl,
        branch.fullName,
        "--heads"
    )

    if (result.success()) {
        return result.output.size == 1
    }

    return branch.findTrackedBranch(repository) != null
}

fun GitRemote.contains(repository: GitRepository, commit: Commit): Boolean {
    val command = GitLineHandler(repository.project, repository.root, GitCommand.BRANCH)
    command.addParameters("-r", "--contains", commit.toString())

    val result: GitCommandResult = Git.getInstance().runCommand(command)

    if (!result.success()) {
        return false
    }

    return result.output.any { it.trim().startsWith(name) }
}
