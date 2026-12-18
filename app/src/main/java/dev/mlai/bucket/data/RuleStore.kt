package dev.mlai.bucket.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.mlai.bucket.core.AppProfile
import dev.mlai.bucket.core.AppSnapshot
import dev.mlai.bucket.core.GuardProfile
import dev.mlai.bucket.core.PendingReason
import dev.mlai.bucket.core.PendingRule
import dev.mlai.bucket.core.RuleCodec
import dev.mlai.bucket.core.RuleEvaluator
import dev.mlai.bucket.core.RuleMode
import dev.mlai.bucket.core.SavedRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.rulesDataStore: DataStore<Preferences> by preferencesDataStore(name = "bucket_rules")

class RuleStore(context: Context) {
    private val data = context.applicationContext.rulesDataStore

    private object Keys {
        val RULES = stringSetPreferencesKey("rules")
        val PENDING = stringSetPreferencesKey("pending")
        val VERSIONS = stringSetPreferencesKey("known_versions")
        val RESTRICT_NEW = booleanPreferencesKey("restrict_new_apps")
        val AUTO_REAPPLY = booleanPreferencesKey("auto_reapply")
        val PAUSED = booleanPreferencesKey("paused")
        val LAST_AT = longPreferencesKey("last_reapply_at")
        val LAST_SUMMARY = stringPreferencesKey("last_reapply_summary")
        val PROFILES = stringSetPreferencesKey("profiles")
        val ACTIVE_PROFILE = stringPreferencesKey("active_profile")
        val GUARD_ENABLED = booleanPreferencesKey("guard_enabled")
        val GUARD_PROFILE = stringPreferencesKey("guard_profile")
        val GUARD_LAST_AT = longPreferencesKey("guard_last_at")
        val GUARD_LAST_SUMMARY = stringPreferencesKey("guard_last_summary")
    }

    val rules: Flow<SavedRules> = data.data.map(::parse)

    suspend fun current(): SavedRules = data.data.first().let(::parse)

    suspend fun setRule(packageName: String, mode: RuleMode) {
        data.edit { prefs ->
            val rules = decodeRules(prefs)
            prefs[Keys.RULES] = encodeRules(rules + (packageName to mode))
            prefs[Keys.PENDING] = encodePending(decodePending(prefs).filterNot { it.packageName == packageName })
        }
    }

    suspend fun clearRule(packageName: String) {
        data.edit { prefs ->
            val rules = decodeRules(prefs) - packageName
            prefs[Keys.RULES] = encodeRules(rules)
            prefs[Keys.PENDING] = encodePending(decodePending(prefs).filterNot { it.packageName == packageName })
        }
    }

    suspend fun setRestrictNewApps(enabled: Boolean) {
        data.edit { it[Keys.RESTRICT_NEW] = enabled }
    }

    suspend fun setAutoReapply(enabled: Boolean) {
        data.edit { it[Keys.AUTO_REAPPLY] = enabled }
    }

    suspend fun setPaused(paused: Boolean) {
        data.edit { it[Keys.PAUSED] = paused }
    }

    suspend fun saveProfile(profile: AppProfile) {
        data.edit { prefs ->
            val profiles = decodeProfiles(prefs).filterNot { it.id == profile.id || it.name == profile.name }
            prefs[Keys.PROFILES] = (profiles + profile).map(RuleCodec::encodeProfile).toSet()
        }
    }

    suspend fun deleteProfile(id: String) {
        data.edit { prefs ->
            val profiles = decodeProfiles(prefs).filterNot { it.id == id }
            prefs[Keys.PROFILES] = profiles.map(RuleCodec::encodeProfile).toSet()
            if (prefs[Keys.ACTIVE_PROFILE] == id) prefs.remove(Keys.ACTIVE_PROFILE)
        }
    }

    suspend fun setActiveProfile(id: String?) {
        data.edit { prefs ->
            if (id == null) prefs.remove(Keys.ACTIVE_PROFILE) else prefs[Keys.ACTIVE_PROFILE] = id
        }
    }

    private fun decodeProfiles(prefs: Preferences): List<AppProfile> =
        (prefs[Keys.PROFILES] ?: emptySet()).mapNotNull(RuleCodec::decodeProfile)

    suspend fun removePending(packages: Set<String>) {
        if (packages.isEmpty()) return
        data.edit { prefs ->
            val remaining = decodePending(prefs).filterNot { it.packageName in packages }
            prefs[Keys.PENDING] = encodePending(remaining)
        }
    }

    suspend fun recordReapply(at: Long, summary: String) {
        data.edit { prefs ->
            prefs[Keys.LAST_AT] = at
            prefs[Keys.LAST_SUMMARY] = summary
        }
    }

    suspend fun setGuardEnabled(enabled: Boolean) {
        data.edit { it[Keys.GUARD_ENABLED] = enabled }
    }

    suspend fun setGuardProfile(profile: GuardProfile) {
        data.edit { it[Keys.GUARD_PROFILE] = profile.name }
    }

    suspend fun recordGuardRun(at: Long, summary: String) {
        data.edit { prefs ->
            prefs[Keys.GUARD_LAST_AT] = at
            prefs[Keys.GUARD_LAST_SUMMARY] = summary
        }
    }

    suspend fun reconcile(snapshots: List<AppSnapshot>): List<PendingRule> {
        var detected: List<PendingRule> = emptyList()
        data.edit { prefs ->
            val saved = parse(prefs)
            val versions = snapshots.associate { it.packageName to it.versionCode }
            val known = saved.knownVersions
            if (known.isNotEmpty()) {
                val present = snapshots.map { it.packageName }.toSet()
                val kept = saved.persistedPending.filter { it.packageName in present }
                detected = RuleEvaluator.detectChanges(known, snapshots, saved.rules, saved.restrictNewApps)
                val merged = (detected + kept)
                    .associateBy { it.packageName }
                    .values
                    .sortedBy { it.packageName }
                prefs[Keys.PENDING] = encodePending(merged)
            }
            prefs[Keys.VERSIONS] = versions.map { RuleCodec.encodeVersion(it.key, it.value) }.toSet()
        }
        return detected
    }

    suspend fun recordPackageChange(packageName: String, versionCode: Long, snapshot: AppSnapshot?) {
        data.edit { prefs ->
            val saved = parse(prefs)
            val known = saved.knownVersions
            val reason = when {
                known.isEmpty() || snapshot == null -> null
                known[packageName] == null -> PendingReason.NEW_APP
                known[packageName] != versionCode -> PendingReason.UPDATED_APP
                else -> null
            }
            val action = when {
                reason == null || snapshot == null -> null
                saved.rules[packageName] != null -> saved.rules[packageName]
                saved.restrictNewApps && !snapshot.system && snapshot.protectedReason == null -> RuleMode.RESTRICT
                else -> null
            }
            if (reason != null && action != null) {
                val merged = (saved.persistedPending.filterNot { it.packageName == packageName } +
                    PendingRule(packageName, action, reason))
                    .sortedBy { it.packageName }
                prefs[Keys.PENDING] = encodePending(merged)
            }
            prefs[Keys.VERSIONS] = (known + (packageName to versionCode))
                .map { RuleCodec.encodeVersion(it.key, it.value) }
                .toSet()
        }
    }

    private fun parse(prefs: Preferences): SavedRules = SavedRules(
        rules = decodeRules(prefs),
        restrictNewApps = prefs[Keys.RESTRICT_NEW] ?: false,
        autoReapply = prefs[Keys.AUTO_REAPPLY] ?: false,
        paused = prefs[Keys.PAUSED] ?: false,
        knownVersions = (prefs[Keys.VERSIONS] ?: emptySet()).mapNotNull(RuleCodec::decodeVersion).toMap(),
        persistedPending = decodePending(prefs),
        lastReapplyAt = prefs[Keys.LAST_AT],
        lastReapplySummary = prefs[Keys.LAST_SUMMARY],
        profiles = (prefs[Keys.PROFILES] ?: emptySet()).mapNotNull(RuleCodec::decodeProfile).sortedBy { it.name },
        activeProfileId = prefs[Keys.ACTIVE_PROFILE],
        guardEnabled = prefs[Keys.GUARD_ENABLED] ?: false,
        guardProfile = GuardProfile.fromName(prefs[Keys.GUARD_PROFILE]),
        guardLastAt = prefs[Keys.GUARD_LAST_AT],
        guardLastSummary = prefs[Keys.GUARD_LAST_SUMMARY]
    )

    private fun decodeRules(prefs: Preferences): Map<String, RuleMode> =
        (prefs[Keys.RULES] ?: emptySet()).mapNotNull(RuleCodec::decodeRule).toMap()

    private fun encodeRules(rules: Map<String, RuleMode>): Set<String> =
        rules.map { RuleCodec.encodeRule(it.key to it.value) }.toSet()

    private fun decodePending(prefs: Preferences): List<PendingRule> =
        (prefs[Keys.PENDING] ?: emptySet()).mapNotNull(RuleCodec::decodePending).sortedBy { it.packageName }

    private fun encodePending(pending: List<PendingRule>): Set<String> =
        pending.map(RuleCodec::encodePending).toSet()
}
