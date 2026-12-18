package dev.mlai.bucket.core

object CacheCommands {
    private const val MARKER = "CACHE"

    /**
     * Adds up each package's internal cache, code_cache, device-encrypted cache and
     * external cache. One root shell call for the whole list.
     */
    fun sizeScript(packages: List<String>, userId: Int = 0): String {
        require(userId >= 0)
        val valid = packages.filter { runCatching { PackageNames.requireValid(it) }.isSuccess }
        if (valid.isEmpty()) return "true"
        val list = valid.joinToString(" ")
        return "for p in $list; do " +
            "s=${'$'}(du -sk \"/data/user/$userId/${'$'}p/cache\" \"/data/user_de/$userId/${'$'}p/cache\" " +
            "\"/data/user/$userId/${'$'}p/code_cache\" \"/storage/emulated/0/Android/data/${'$'}p/cache\" " +
            "2>/dev/null | awk '{s+=${'$'}1} END{print s+0}'); " +
            "echo \"$MARKER ${'$'}p ${'$'}s\"; done"
    }

    /**
     * Clears cache only (never app data): tries `pm clear --cache-only` first
     * (Android 12+), falls back to removing the cache directories as root on older
     * Android releases where the flag is unsupported.
     */
    fun clearScript(packages: List<String>, userId: Int = 0): String {
        require(userId >= 0)
        val valid = packages.filter { runCatching { PackageNames.requireValid(it) }.isSuccess }
        if (valid.isEmpty()) return "true"
        val list = valid.joinToString(" ")
        return "for p in $list; do " +
            "if pm clear --cache-only --user $userId \"${'$'}p\" 2>/dev/null | grep -q Success; then " +
            "echo \"CLEARED ${'$'}p pm\"; " +
            "else rm -rf \"/data/user/$userId/${'$'}p/cache/\"* \"/data/user_de/$userId/${'$'}p/cache/\"* " +
            "\"/data/user/$userId/${'$'}p/code_cache/\"* \"/storage/emulated/0/Android/data/${'$'}p/cache/\"* 2>/dev/null; " +
            "echo \"CLEARED ${'$'}p rm\"; fi; done"
    }

    /** Parses `CACHE <package> <kilobytes>` lines into package -> bytes. */
    fun parseSizes(output: String): Map<String, Long> = buildMap {
        output.lineSequence().forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size == 3 && parts[0] == MARKER) {
                val kb = parts[2].toLongOrNull() ?: return@forEach
                if (kb >= 0) put(parts[1], kb * 1024L)
            }
        }
    }

    /** Parses `CLEARED <package> <method>` lines into the set of packages cleared. */
    fun parseCleared(output: String): Set<String> = buildSet {
        output.lineSequence().forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size == 3 && parts[0] == "CLEARED") add(parts[1])
        }
    }

    fun formatBytes(bytes: Long): String = when {
        bytes <= 0L -> "0 B"
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes + 1023L) / 1024L} KB"
        bytes < 1024L * 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}
