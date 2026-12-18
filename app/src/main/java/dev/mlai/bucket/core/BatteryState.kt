package dev.mlai.bucket.core

object BucketValues {
    const val EXEMPT = 5
    const val ACTIVE = 10
    const val WORKING_SET = 20
    const val FREQUENT = 30
    const val RARE = 40
    const val RESTRICTED = 45
    const val NEVER = 50
}

data class BatteryState(
    val bucket: Int? = null,
    val background: String? = null,
    val legacyBackground: String? = null
) {
    val restricted: Boolean get() = bucket == BucketValues.RESTRICTED && background == "ignore"
    val restored: Boolean get() = bucket == BucketValues.ACTIVE && background == "allow"
    val partiallyRestricted: Boolean get() = !restricted && (bucket == BucketValues.RESTRICTED || background == "ignore")
    val label: String get() = when {
        restricted -> "Restricted"
        partiallyRestricted -> "Partial"
        bucket == null -> "Unknown"
        else -> when (bucket) {
            BucketValues.EXEMPT -> "Exempt"
            BucketValues.ACTIVE -> "Active"
            BucketValues.WORKING_SET -> "Working set"
            BucketValues.FREQUENT -> "Frequent"
            BucketValues.RARE -> "Rare"
            BucketValues.RESTRICTED -> "Restricted"
            BucketValues.NEVER -> "Never"
            else -> "Bucket $bucket"
        }
    }
}

object PackageNames {
    private val valid = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+")
    fun requireValid(value: String): String {
        require(value.length <= 255 && valid.matches(value)) { "Invalid package name" }
        return value
    }
}

object StateParser {
    fun buckets(output: String): Map<String, Int> = output.lineSequence().mapNotNull { line ->
        val match = Regex("^([A-Za-z][A-Za-z0-9_.]*):\\s*(\\d+)\\s*$").matchEntire(line.trim())
        match?.let { it.groupValues[1] to it.groupValues[2].toInt() }
    }.toMap()

    fun appOp(output: String, op: String): String? {
        val mode = Regex("\\b${Regex.escape(op)}:\\s*(allow|ignore|deny|default|foreground)\\b")
            .find(output)?.groupValues?.get(1)
        if (mode != null) return mode
        return if (output.contains("No operations.", ignoreCase = true)) "default" else null
    }

    fun states(output: String): Map<String, BatteryState> {
        val sections = output.split("__BUCKET_APP__:").drop(1)
        return sections.mapNotNull { section ->
            val pkg = section.substringBefore('\n').trim()
            if (runCatching { PackageNames.requireValid(pkg) }.isFailure) return@mapNotNull null
            val bucket = section.substringAfter("__BUCKET_VALUE__\n", "")
                .substringBefore('\n').trim().toIntOrNull()
            val any = section.substringAfter("__BUCKET_ANY__\n", "").substringBefore("__BUCKET_LEGACY__")
            val legacy = section.substringAfter("__BUCKET_LEGACY__\n", "")
            pkg to BatteryState(bucket, appOp(any, "RUN_ANY_IN_BACKGROUND"), appOp(legacy, "RUN_IN_BACKGROUND"))
        }.toMap()
    }
}
