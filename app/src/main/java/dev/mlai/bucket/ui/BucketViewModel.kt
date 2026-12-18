package dev.mlai.bucket.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.mlai.bucket.core.BatteryController
import dev.mlai.bucket.core.CacheCommands
import dev.mlai.bucket.core.BatteryState
import dev.mlai.bucket.core.AppSnapshot
import dev.mlai.bucket.core.DeviceProfile
import dev.mlai.bucket.core.AppProfile
import dev.mlai.bucket.core.GuardEvaluator
import dev.mlai.bucket.core.GuardProfile
import dev.mlai.bucket.core.PendingReason
import dev.mlai.bucket.core.PendingRule
import dev.mlai.bucket.core.ProfileEvaluator
import dev.mlai.bucket.core.RootException
import dev.mlai.bucket.core.RootShell
import dev.mlai.bucket.core.RuleEvaluator
import dev.mlai.bucket.core.RuleMode
import dev.mlai.bucket.core.SavedRules
import dev.mlai.bucket.data.AppEntry
import dev.mlai.bucket.data.CacheCleaner
import dev.mlai.bucket.data.CacheEntry
import dev.mlai.bucket.data.GuardCoordinator
import dev.mlai.bucket.data.InstalledAppsRepository
import dev.mlai.bucket.data.ReapplyCoordinator
import dev.mlai.bucket.data.RuleStore
import dev.mlai.bucket.service.GuardService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LoadPhase { CONNECTING, LOADING, READY, ERROR }
enum class AppFilter(val label: String) { ALL("All"), RESTRICTED("Restricted"), ACTIVE("Active"), REVIEW("Review") }
enum class NoticeKind { SUCCESS, WARNING, ERROR }

data class Notice(val id: Long, val message: String, val kind: NoticeKind)
data class BulkResult(val requested: Int, val verified: Int, val failed: List<String>, val protectedCount: Int)

sealed class BulkDialog {
    data object Hidden : BulkDialog()
    data object Confirm : BulkDialog()
    data object Applying : BulkDialog()
    data class Result(val value: BulkResult) : BulkDialog()
}

data class UndoWindow(val changes: Map<String, RuleMode>, val message: String, val expiresAt: Long)

data class CacheState(
    val scanning: Boolean = false,
    val clearing: Boolean = false,
    val scanned: Boolean = false,
    val entries: List<CacheEntry> = emptyList(),
    val error: String? = null
) {
    val totalBytes: Long get() = entries.sumOf { it.bytes }
    val busy: Boolean get() = scanning || clearing
}

data class UiState(
    val phase: LoadPhase = LoadPhase.CONNECTING,
    val profile: DeviceProfile? = null,
    val apps: List<AppEntry> = emptyList(),
    val query: String = "",
    val filter: AppFilter = AppFilter.ALL,
    val refreshing: Boolean = false,
    val busyPackages: Set<String> = emptySet(),
    val bulkDialog: BulkDialog = BulkDialog.Hidden,
    val notice: Notice? = null,
    val errorTitle: String = "",
    val error: String? = null,
    val refreshError: String? = null,
    val rules: SavedRules = SavedRules(),
    val undo: UndoWindow? = null,
    val profileNameDraft: String = "",
    val cache: CacheState = CacheState()
) {
    val pending: List<PendingRule>
        get() = RuleEvaluator.pending(
            apps.map { AppSnapshot(it.packageName, it.versionCode, it.state, it.system, it.protectedReason) },
            rules.persistedPending,
            rules.rules
        )
    fun ruleFor(packageName: String): RuleMode? = rules.rules[packageName]
    val filteredApps: List<AppEntry>
        get() = apps.filter { app ->
            val matchesQuery = query.isBlank() || app.name.contains(query.trim(), true) ||
                app.packageName.contains(query.trim(), true)
            val matchesFilter = when (filter) {
                AppFilter.ALL -> true
                AppFilter.RESTRICTED -> app.state.restricted
                AppFilter.ACTIVE -> app.state.restored
                AppFilter.REVIEW -> !app.state.restricted && !app.state.restored
            }
            matchesQuery && matchesFilter
        }
    val eligibleForBulk: List<AppEntry>
        get() {
            val overrides = activeProfile?.overrides ?: emptySet()
            return apps.filter { app ->
                (!app.system && app.protectedReason == null || app.packageName in overrides) &&
                    !app.state.restricted
            }
        }
    val restrictedByBucket: List<AppEntry>
        get() = apps.filter { !it.system && !it.state.restored }
    val activeProfile: AppProfile?
        get() = rules.profiles.firstOrNull { it.id == rules.activeProfileId }
    val guardedPackages: List<String>
        get() = GuardEvaluator.guardedPackages(rules.rules, activeProfile?.overrides ?: emptySet())
    val protectedUserApps: List<AppEntry>
        get() = apps.filter { !it.system && it.protectedReason != null }
    val canAct: Boolean
        get() = phase == LoadPhase.READY && !refreshing && busyPackages.isEmpty() && bulkDialog == BulkDialog.Hidden
}

private data class LoadedData(val profile: DeviceProfile, val apps: List<AppEntry>)

class BucketViewModel(application: Application) : AndroidViewModel(application) {
    private val controller = BatteryController(RootShell(), userId = 0)
    private val repository = InstalledAppsRepository(application)
    private val ruleStore = RuleStore(application)
    private val coordinator = ReapplyCoordinator(application)
    private val cacheCleaner = CacheCleaner()
    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()
    private var noticeId = 0L

    init {
        viewModelScope.launch {
            ruleStore.rules.collect { saved -> _uiState.update { it.copy(rules = saved) } }
        }
        refresh()
    }

    fun refresh() {
        val current = _uiState.value
        if (current.refreshing || current.bulkDialog == BulkDialog.Applying) return
        val firstLoad = current.apps.isEmpty()
        _uiState.update {
            if (firstLoad) it.copy(phase = LoadPhase.CONNECTING, refreshing = true, error = null, refreshError = null)
            else it.copy(refreshing = true, refreshError = null)
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { loadData() } }
            outcome.onSuccess { data ->
                _uiState.update {
                    it.copy(phase = LoadPhase.READY, profile = data.profile, apps = data.apps,
                        refreshing = false, error = null, refreshError = null)
                }
            }.onFailure { failure ->
                val (title, message) = failure.describe()
                _uiState.update {
                    if (firstLoad) it.copy(phase = LoadPhase.ERROR, refreshing = false, errorTitle = title, error = message)
                    else it.copy(refreshing = false, refreshError = message)
                }
            }
        }
    }

    fun dismissRefreshError() = _uiState.update { it.copy(refreshError = null) }
    fun setQuery(value: String) = _uiState.update { it.copy(query = value) }
    fun setFilter(value: AppFilter) = _uiState.update { it.copy(filter = value) }
    fun clearFilters() = _uiState.update { it.copy(query = "", filter = AppFilter.ALL) }
    fun dismissNotice(id: Long) = _uiState.update { if (it.notice?.id == id) it.copy(notice = null) else it }

    fun toggleRule(packageName: String) {
        val state = _uiState.value
        val app = state.apps.firstOrNull { it.packageName == packageName } ?: return
        val existing = state.ruleFor(packageName)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (existing != null) ruleStore.clearRule(packageName)
                else ruleStore.setRule(packageName, if (app.state.restricted) RuleMode.RESTRICT else RuleMode.RESTORE)
            }
            _uiState.update {
                it.copy(
                    notice = nextNotice(
                        if (existing != null) "${app.name} is no longer kept."
                        else if (app.state.restricted) "${app.name} kept restricted. Reapplied after boot and updates."
                        else "${app.name} kept active. Reapplied after boot and updates.",
                        NoticeKind.SUCCESS
                    )
                )
            }
        }
    }

    fun setAutoReapply(enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.setAutoReapply(enabled) }
            _uiState.update {
                it.copy(
                    notice = nextNotice(
                        if (enabled) "Auto-reapply enabled. Saved rules and pending updates are applied after boot and app changes."
                        else "Auto-reapply disabled. Saved rules stay; apply pending changes yourself.",
                        NoticeKind.SUCCESS
                    )
                )
            }
        }
    }

    fun setPaused(paused: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.setPaused(paused) }
            _uiState.update {
                it.copy(
                    notice = nextNotice(
                        if (paused) "Reapply paused. Boot and app updates will skip rules until resumed."
                        else "Reapply resumed.",
                        NoticeKind.SUCCESS
                    )
                )
            }
        }
    }

    fun setRestrictNewApps(enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.setRestrictNewApps(enabled) }
        }
    }

    fun applyPending(packageName: String? = null) {
        val state = _uiState.value
        if (!state.canAct) return
        val targets = state.pending.filter { packageName == null || it.packageName == packageName }
        if (targets.isEmpty()) return
        val packages = targets.map { it.packageName }.toSet()
        _uiState.update { it.copy(busyPackages = it.busyPackages + packages) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { coordinator.applyPending(targets) } }
            outcome.onSuccess { summary ->
                _uiState.update {
                    it.copy(
                        busyPackages = it.busyPackages - packages,
                        notice = nextNotice(summary.message, if (summary.failed == 0) NoticeKind.SUCCESS else NoticeKind.WARNING)
                    )
                }
                refresh()
            }.onFailure { failure ->
                val (_, message) = failure.describe()
                _uiState.update {
                    it.copy(busyPackages = it.busyPackages - packages, notice = nextNotice(message, NoticeKind.ERROR))
                }
                refresh()
            }
        }
    }

    fun dismissPending(packageName: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.removePending(setOf(packageName)) }
        }
    }

    fun toggleRestriction(packageName: String) {
        val state = _uiState.value
        if (!state.canAct || packageName in state.busyPackages) return
        val app = state.apps.firstOrNull { it.packageName == packageName } ?: return
        val restrict = !app.state.restricted
        _uiState.update { it.copy(busyPackages = it.busyPackages + packageName) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val buckets = controller.buckets()
                    val entries = repository.load(buckets)
                    val actual = entries.firstOrNull { it.packageName == packageName } ?: app
                    actual to controller.change(listOf(packageName), restrict).first()
                }
            }
            outcome.onSuccess { (actual, result) ->
                _uiState.update { current ->
                    val merged = actual.copy(state = result.state)
                    current.copy(
                        apps = current.apps.map { if (it.packageName == packageName) merged else it },
                        busyPackages = current.busyPackages - packageName,
                        notice = nextNotice(
                            if (result.verified) {
                                if (restrict) "${actual.name} restricted. Verified by Android." else "${actual.name} restored. Verified by Android."
                            } else {
                                "${actual.name}: ${result.detail}"
                            },
                            if (result.verified) NoticeKind.SUCCESS else NoticeKind.WARNING
                        )
                    )
                }
            }.onFailure { failure ->
                val (_, message) = failure.describe()
                _uiState.update {
                    it.copy(busyPackages = it.busyPackages - packageName, notice = nextNotice(message, NoticeKind.ERROR))
                }
                refresh()
            }
        }
    }

    fun openBulkDialog() {
        val state = _uiState.value
        if (!state.canAct) return
        if (state.eligibleForBulk.isEmpty()) {
            _uiState.update {
                it.copy(notice = nextNotice("Every eligible user app is already restricted.", NoticeKind.SUCCESS))
            }
        } else {
            _uiState.update { it.copy(bulkDialog = BulkDialog.Confirm) }
        }
    }

    fun closeBulkDialog() {
        if (_uiState.value.bulkDialog == BulkDialog.Applying) return
        _uiState.update { it.copy(bulkDialog = BulkDialog.Hidden) }
    }

    fun confirmBulk() {
        val state = _uiState.value
        if (state.bulkDialog != BulkDialog.Confirm || state.refreshing || state.busyPackages.isNotEmpty()) return
        val candidates = state.eligibleForBulk
        if (candidates.isEmpty()) {
            closeBulkDialog()
            return
        }
        val protectedCount = state.protectedUserApps.size
        val prior = candidates.associate { it.packageName to ProfileEvaluator.priorStateOf(it.state) }
        _uiState.update { it.copy(bulkDialog = BulkDialog.Applying) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val results = controller.change(candidates.map { it.packageName }, restrict = true)
                    val byPackage = results.associateBy { it.packageName }
                    val refreshedBuckets = controller.buckets()
                    val actualApps = repository.load(refreshedBuckets)
                    MergeResult(actualApps, byPackage)
                }
            }
            outcome.onSuccess { merged ->
                val results = candidates.mapNotNull { merged.results[it.packageName] }
                val verified = results.count { it.verified }
                val verifiedNames = results.filter { it.verified }.map { it.packageName }.toSet()
                val failed = results.filterNot { it.verified }.map { it.packageName }
                val result = BulkResult(candidates.size, verified, failed, protectedCount)
                val undo = if (verifiedNames.isEmpty()) null else UndoWindow(
                    changes = prior.filterKeys { it in verifiedNames },
                    message = "Restricted ${verifiedNames.size} app${if (verifiedNames.size == 1) "" else "s"}. Undo restores how each was before.",
                    expiresAt = System.currentTimeMillis() + UNDO_WINDOW_MS
                )
                _uiState.update { current ->
                    current.copy(
                        bulkDialog = BulkDialog.Result(result),
                        undo = undo ?: current.undo,
                        apps = current.apps.map { app ->
                            val actual = merged.apps.firstOrNull { it.packageName == app.packageName }
                            val changed = merged.results[app.packageName]
                            when {
                                changed != null -> app.copy(state = changed.state)
                                actual != null -> app.copy(state = actual.state)
                                else -> app
                            }
                        }
                    )
                }
            }.onFailure { failure ->
                val (_, message) = failure.describe()
                _uiState.update {
                    it.copy(bulkDialog = BulkDialog.Hidden, notice = nextNotice(message, NoticeKind.ERROR))
                }
                refresh()
            }
        }
    }

    fun undoBulk() {
        val state = _uiState.value
        val undo = state.undo ?: return
        val packages = undo.changes.keys
        if (!state.canAct || packages.isEmpty()) return
        _uiState.update { it.copy(busyPackages = state.busyPackages + packages, undo = null) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    undo.changes.mapNotNull { (pkg, mode) -> pkg to mode }.groupBy({ it.second }, { it.first }).map { (mode, pkgs) ->
                        mode to controller.change(pkgs, restrict = mode == RuleMode.RESTRICT)
                    }
                }
            }
            outcome.onSuccess { groups ->
                val total = groups.sumOf { (_, results) -> results.count { it.verified } }
                _uiState.update {
                    it.copy(
                        busyPackages = it.busyPackages - packages,
                        notice = nextNotice("Undone for $total app${if (total == 1) "" else "s"}.", NoticeKind.SUCCESS)
                    )
                }
                refresh()
            }.onFailure { failure ->
                val (_, message) = failure.describe()
                _uiState.update {
                    it.copy(busyPackages = it.busyPackages - packages, notice = nextNotice(message, NoticeKind.ERROR))
                }
                refresh()
            }
        }
    }

    fun dismissUndo() {
        _uiState.update { it.copy(undo = null) }
    }

    fun setProfileNameDraft(value: String) {
        _uiState.update { it.copy(profileNameDraft = value) }
    }

    fun saveProfileFromCurrentState() {
        val state = _uiState.value
        val name = state.profileNameDraft.trim()
        if (name.isEmpty()) {
            _uiState.update { it.copy(notice = nextNotice("Name the profile first.", NoticeKind.WARNING)) }
            return
        }
        val restrict = state.apps.filter { it.state.restricted }.map { it.packageName }.toSet()
        val restore = state.apps.filter { !it.state.restored }.map { it.packageName }.toSet()
        val profile = AppProfile(
            id = "p-${System.currentTimeMillis()}",
            name = name,
            restrict = restrict,
            restore = restore,
            overrides = state.protectedUserApps.map { it.packageName }.toSet()
        )
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.saveProfile(profile) }
            _uiState.update {
                it.copy(
                    profileNameDraft = "",
                    notice = nextNotice("Saved \"$name\" from the current state.", NoticeKind.SUCCESS)
                )
            }
        }
    }

    fun applyProfile(id: String) {
        val state = _uiState.value
        if (!state.canAct || state.busyPackages.isNotEmpty()) return
        val profile = state.rules.profiles.firstOrNull { it.id == id } ?: return
        val snapshots = state.apps.map { AppSnapshot(it.packageName, it.versionCode, it.state, it.system, it.protectedReason) }
        val targets = ProfileEvaluator.targets(profile, state.rules.rules, snapshots)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.setActiveProfile(id) }
            if (targets.isEmpty()) {
                _uiState.update {
                    it.copy(notice = nextNotice("\"${profile.name}\" already matches Android's state.", NoticeKind.SUCCESS))
                }
                return@launch
            }
            _uiState.update { it.copy(busyPackages = it.busyPackages + targets.map { t -> t.packageName }.toSet()) }
            val outcome = withContext(Dispatchers.IO) { runCatching { coordinator.applyPending(targets) } }
            outcome.onSuccess { summary ->
                _uiState.update {
                    it.copy(
                        busyPackages = emptySet(),
                        notice = nextNotice("\"${profile.name}\": ${summary.message}", if (summary.failed == 0) NoticeKind.SUCCESS else NoticeKind.WARNING)
                    )
                }
                refresh()
            }.onFailure { failure ->
                val (_, message) = failure.describe()
                _uiState.update {
                    it.copy(busyPackages = emptySet(), notice = nextNotice(message, NoticeKind.ERROR))
                }
                refresh()
            }
        }
    }

    fun deleteProfile(id: String) {
        val state = _uiState.value
        val name = state.rules.profiles.firstOrNull { it.id == id }?.name ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.deleteProfile(id) }
            _uiState.update { it.copy(notice = nextNotice("Deleted \"$name\".", NoticeKind.SUCCESS)) }
        }
    }

    fun setGuardEnabled(enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.setGuardEnabled(enabled) }
            if (enabled) GuardService.start(getApplication())
            else GuardService.stop(getApplication())
            _uiState.update {
                it.copy(
                    notice = nextNotice(
                        if (enabled) "Guard on: restricted apps stay restricted." else "Guard off.",
                        NoticeKind.SUCCESS
                    )
                )
            }
        }
    }

    fun setGuardProfile(profile: GuardProfile) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ruleStore.setGuardProfile(profile) }
            _uiState.update {
                it.copy(notice = nextNotice("Guard profile: ${profile.label}. ${profile.detail}", NoticeKind.SUCCESS))
            }
        }
    }

    fun scanCache() {
        val state = _uiState.value
        if (state.cache.busy) return
        val packages = state.apps.map { it.packageName }
        if (packages.isEmpty()) return
        _uiState.update { it.copy(cache = it.cache.copy(scanning = true, error = null)) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { cacheCleaner.scan(packages) } }
            outcome.onSuccess { entries ->
                _uiState.update {
                    it.copy(cache = it.cache.copy(scanning = false, scanned = true, entries = entries, error = null))
                }
            }.onFailure { failure ->
                val (_, message) = failure.describe()
                _uiState.update {
                    it.copy(cache = it.cache.copy(scanning = false, error = message))
                }
            }
        }
    }

    fun clearCache(packageName: String) {
        val state = _uiState.value
        if (state.cache.busy) return
        val label = state.apps.firstOrNull { it.packageName == packageName }?.name ?: packageName
        val before = state.cache.entries.firstOrNull { it.packageName == packageName }?.bytes ?: 0L
        val packages = state.apps.map { it.packageName }
        _uiState.update { it.copy(cache = it.cache.copy(clearing = true, error = null)) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    cacheCleaner.clear(listOf(packageName))
                    val fresh = cacheCleaner.scan(packages)
                    val after = fresh.firstOrNull { it.packageName == packageName }?.bytes ?: 0L
                    fresh to maxOf(0L, before - after)
                }
            }
            outcome.onSuccess { (fresh, freed) ->
                _uiState.update {
                    it.copy(
                        cache = it.cache.copy(clearing = false, scanned = true, entries = fresh, error = null),
                        notice = nextNotice(
                            if (freed > 0) "Cleared ${CacheCommands.formatBytes(freed)} from $label." else "Cache cleared for $label.",
                            NoticeKind.SUCCESS
                        )
                    )
                }
            }.onFailure { failure ->
                val (_, message) = failure.describe()
                _uiState.update {
                    it.copy(cache = it.cache.copy(clearing = false, error = message), notice = nextNotice(message, NoticeKind.ERROR))
                }
            }
        }
    }

    fun clearAllCache() {
        val state = _uiState.value
        if (state.cache.busy || state.cache.entries.isEmpty()) return
        val before = state.cache.totalBytes
        val targets = state.cache.entries.map { it.packageName }
        val packages = state.apps.map { it.packageName }
        _uiState.update { it.copy(cache = it.cache.copy(clearing = true, error = null)) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    cacheCleaner.clear(targets)
                    val fresh = cacheCleaner.scan(packages)
                    fresh to maxOf(0L, before - fresh.sumOf { it.bytes })
                }
            }
            outcome.onSuccess { (fresh, freed) ->
                _uiState.update {
                    it.copy(
                        cache = it.cache.copy(clearing = false, scanned = true, entries = fresh, error = null),
                        notice = nextNotice(
                            if (freed > 0) "Cleared ${CacheCommands.formatBytes(freed)} of app cache." else "App caches are already empty.",
                            NoticeKind.SUCCESS
                        )
                    )
                }
            }.onFailure { failure ->
                val (_, message) = failure.describe()
                _uiState.update {
                    it.copy(cache = it.cache.copy(clearing = false, error = message), notice = nextNotice(message, NoticeKind.ERROR))
                }
            }
        }
    }

    private data class MergeResult(val apps: List<AppEntry>, val results: Map<String, dev.mlai.bucket.core.ChangeResult>)

    private suspend fun loadData(): LoadedData {
        val profile = controller.connect()
        val buckets = controller.buckets()
        val apps = repository.load(buckets)
        val states = controller.inspect(apps.map { it.packageName })
        val resolved = apps.map { it.copy(state = states[it.packageName] ?: BatteryState(bucket = buckets[it.packageName])) }
        ruleStore.reconcile(resolved.map { AppSnapshot(it.packageName, it.versionCode, it.state, it.system, it.protectedReason) })
        return LoadedData(profile, resolved)
    }

    private fun Throwable.describe(): Pair<String, String> = when (this) {
        is RootException -> title to (message ?: "Try again.")
        else -> "Something went wrong" to (message?.takeIf { it.isNotBlank() } ?: "Bucket could not finish that request.")
    }

    private fun nextNotice(message: String, kind: NoticeKind) = Notice(++noticeId, message, kind)

    private companion object {
        const val UNDO_WINDOW_MS = 15_000L
    }
}
