package dev.mlai.bucket.core

data class DeviceProfile(val rom: String, val version: String, val android: String, val model: String)

object RomDetector {
    fun detect(output: String): DeviceProfile {
        val props = output.lineSequence().mapNotNull {
            Regex("^\\[([^]]+)]: \\[(.*)]$").matchEntire(it.trim())?.let { m ->
                m.groupValues[1] to m.groupValues[2]
            }
        }.toMap()
        val signals = props.filterKeys {
            it.startsWith("ro.") && (it.contains("version") || it.contains("build") || it.contains("rom"))
        }.entries.joinToString(" ") { "${it.key} ${it.value}" }.lowercase()
        val rom = when {
            signals.contains("evolution") || signals.contains("evox") -> "Evolution X"
            signals.contains("axion") -> "AxionOS"
            signals.contains("derpfest") -> "DerpFest"
            else -> "AOSP / custom ROM"
        }
        val versionKeys = when (rom) {
            "Evolution X" -> listOf("ro.evolution.version", "ro.evolution.build.version", "ro.evolutionx.version", "ro.evox.version")
            "AxionOS" -> listOf("ro.axion.version", "ro.axion.build.version", "ro.build.version.axion")
            "DerpFest" -> listOf("ro.derpfest.version", "ro.derpfest.build.version", "ro.derp.version", "ro.build.version.derpfest")
            else -> emptyList()
        }
        return DeviceProfile(
            rom,
            versionKeys.firstNotNullOfOrNull { props[it]?.takeIf(String::isNotBlank) }
                ?: props["ro.build.display.id"].orEmpty(),
            props["ro.build.version.release"].orEmpty(),
            props["ro.product.model"].orEmpty()
        )
    }
}
