package dev.mlai.bucket.data

import dev.mlai.bucket.core.CacheCommands
import dev.mlai.bucket.core.RootException
import dev.mlai.bucket.core.RootShell
import dev.mlai.bucket.core.ShellRunner

data class CacheEntry(val packageName: String, val bytes: Long)

class CacheCleaner(private val shell: ShellRunner = RootShell()) {
    fun scan(packages: List<String>, userId: Int = 0): List<CacheEntry> {
        if (packages.isEmpty()) return emptyList()
        val result = shell.run(CacheCommands.sizeScript(packages, userId), 40)
        if (result.code != 0) throw failure("Cache scan failed", result.output)
        return CacheCommands.parseSizes(result.output)
            .map { (pkg, bytes) -> CacheEntry(pkg, bytes) }
            .sortedByDescending { it.bytes }
    }

    fun clear(packages: List<String>, userId: Int = 0): Set<String> {
        if (packages.isEmpty()) return emptySet()
        val result = shell.run(CacheCommands.clearScript(packages, userId), 120)
        if (result.code != 0) throw failure("Cache clear failed", result.output)
        return CacheCommands.parseCleared(result.output)
    }

    private fun failure(title: String, output: String): RootException =
        if (output.contains("denied", ignoreCase = true)) {
            RootException("Root access denied", "Allow Bucket in your root manager and retry. ${output.take(180)}".trim())
        } else {
            RootException(title, output.trim().take(220).ifEmpty { "The root command returned an error." })
        }
}
