package dev.mlai.bucket.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.mlai.bucket.core.BatteryState
import dev.mlai.bucket.core.CacheCommands
import dev.mlai.bucket.core.DeviceProfile
import dev.mlai.bucket.core.GuardProfile
import dev.mlai.bucket.data.AppEntry
import dev.mlai.bucket.ui.theme.Amber
import dev.mlai.bucket.ui.theme.BucketTheme
import dev.mlai.bucket.ui.theme.Coral
import dev.mlai.bucket.ui.theme.Ink
import dev.mlai.bucket.ui.theme.Lime
import dev.mlai.bucket.ui.theme.Line
import dev.mlai.bucket.ui.theme.Muted
import dev.mlai.bucket.ui.theme.MutedDark
import dev.mlai.bucket.ui.theme.Paper
import dev.mlai.bucket.ui.theme.PlexMono
import dev.mlai.bucket.ui.theme.Sky
import dev.mlai.bucket.ui.theme.Surface
import dev.mlai.bucket.ui.theme.SurfaceHigh
import dev.mlai.bucket.ui.theme.SurfaceLifted

private val Mono = TextStyleFactory.mono
private val MonoSmall = TextStyleFactory.monoSmall
private val MonoLabel = TextStyleFactory.monoLabel

private object TextStyleFactory {
    val mono = androidx.compose.ui.text.TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.7.sp)
    val monoSmall = androidx.compose.ui.text.TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Normal, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.3.sp)
    val monoLabel = androidx.compose.ui.text.TextStyle(fontFamily = PlexMono, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp)
}

internal val MonoLabelShared get() = TextStyleFactory.monoLabel
internal val MonoSmallShared get() = TextStyleFactory.monoSmall

@Composable
fun BucketApp(viewModel: BucketViewModel = viewModel(), onOpenDiagnostics: () -> Unit = {}) {
    BucketTheme {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(state.notice?.id) {
            val notice = state.notice ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(
                message = notice.message,
                duration = if (notice.kind == NoticeKind.SUCCESS) SnackbarDuration.Short else SnackbarDuration.Long
            )
            viewModel.dismissNotice(notice.id)
        }
        Scaffold(
            containerColor = Ink,
            snackbarHost = {
                SnackbarHost(snackbarHostState, modifier = Modifier.padding(horizontal = 12.dp)) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(18.dp),
                        containerColor = SurfaceLifted,
                        contentColor = Paper,
                        actionColor = Lime
                    )
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (state.phase) {
                    LoadPhase.CONNECTING -> LoadingState(
                        title = "Waiting for root",
                        detail = "Approve Bucket in your root manager if prompted. Magisk, KernelSU and APatch all work."
                    )
                    LoadPhase.LOADING -> LoadingState(
                        title = "Reading app states",
                        detail = "Checking standby buckets and background AppOps on ${state.profile?.rom ?: "your device"}."
                    )
                    LoadPhase.ERROR -> RootErrorState(
                        title = state.errorTitle,
                        message = state.error.orEmpty(),
                        onRetry = viewModel::refresh
                    )
                    LoadPhase.READY -> ReadyContent(state = state, viewModel = viewModel)
                }
                BulkDialogHost(
                    dialog = state.bulkDialog,
                    state = state,
                    onConfirm = viewModel::confirmBulk,
                    onClose = viewModel::closeBulkDialog
                )
                if (state.phase == LoadPhase.READY) {
                    TextButton(
                        onClick = onOpenDiagnostics,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                    ) {
                        Text("Compatibility diagnostics", color = Muted, style = MaterialTheme.typography.labelLarge)
                    }
                }
                state.undo?.let { undo ->
                    UndoBanner(
                        undo = undo,
                        onUndo = viewModel::undoBulk,
                        onDismiss = viewModel::dismissUndo,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadyContent(state: UiState, viewModel: BucketViewModel) {
    val filtered = state.filteredApps
    val counts = remember(state.apps) {
        mapOf(
            AppFilter.ALL to state.apps.size,
            AppFilter.RESTRICTED to state.apps.count { it.state.restricted },
            AppFilter.ACTIVE to state.apps.count { it.state.restored },
            AppFilter.REVIEW to state.apps.count { !it.state.restricted && !it.state.restored }
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val horizontalPadding = if (maxWidth >= 700.dp) 32.dp else 18.dp
        val columnModifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxHeight()
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .imePadding()
        LazyColumn(
            modifier = columnModifier,
            contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, top = 18.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Header(refreshing = state.refreshing, onRefresh = viewModel::refresh)
            }
            state.profile?.let { profile ->
                item(key = "device") { DeviceCard(profile) }
            }
            item(key = "stats") {
                StatsRow(
                    restricted = counts[AppFilter.RESTRICTED] ?: 0,
                    active = counts[AppFilter.ACTIVE] ?: 0,
                    protected = state.protectedUserApps.size
                )
            }
            state.refreshError?.let { message ->
                item(key = "refresh_error") {
                    RefreshErrorBanner(
                        message = message,
                        onRetry = viewModel::refresh,
                        onDismiss = viewModel::dismissRefreshError
                    )
                }
            }
            item(key = "bulk") {
                BulkPanel(state = state, onOpen = viewModel::openBulkDialog)
            }
            item(key = "reapply") {
                ReapplyPanel(
                    state = state,
                    onAutoReapply = viewModel::setAutoReapply,
                    onPaused = viewModel::setPaused,
                    onRestrictNew = viewModel::setRestrictNewApps,
                    onApplyAll = { viewModel.applyPending() },
                    onApplyOne = { viewModel.applyPending(it) },
                    onDismiss = viewModel::dismissPending
                )
            }
            item(key = "guard") {
                GuardPanel(
                    state = state,
                    onEnabled = viewModel::setGuardEnabled,
                    onProfile = viewModel::setGuardProfile
                )
            }
            item(key = "cache") {
                CachePanel(
                    state = state,
                    onScan = viewModel::scanCache,
                    onClear = viewModel::clearCache,
                    onClearAll = viewModel::clearAllCache
                )
            }
            item(key = "profiles") {
                ProfilesPanel(
                    state = state,
                    onNameDraft = viewModel::setProfileNameDraft,
                    onSave = viewModel::saveProfileFromCurrentState,
                    onApply = viewModel::applyProfile,
                    onDelete = viewModel::deleteProfile
                )
            }
            item(key = "controls") {
                Column {
                    SearchField(query = state.query, onQueryChange = viewModel::setQuery)
                    Spacer(Modifier.height(10.dp))
                    FilterRow(selected = state.filter, counts = counts, onSelect = viewModel::setFilter)
                }
            }
            item(key = "list_header") {
                ListHeader(
                    shown = filtered.size,
                    total = state.apps.size,
                    hasFilters = state.filter != AppFilter.ALL || state.query.isNotBlank(),
                    onClear = viewModel::clearFilters
                )
            }
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    EmptyState(state = state, onShowAll = viewModel::clearFilters, onRefresh = viewModel::refresh)
                }
            } else {
                items(filtered, key = { it.packageName }) { app ->
                    AppRow(
                        app = app,
                        rule = state.ruleFor(app.packageName),
                        busy = app.packageName in state.busyPackages,
                        enabled = state.canAct,
                        onToggle = { viewModel.toggleRestriction(app.packageName) },
                        onToggleRule = { viewModel.toggleRule(app.packageName) }
                    )
                }
            }
            item(key = "footer") {
                Footer(profile = state.profile)
            }
        }
    }
}

@Composable
private fun Header(refreshing: Boolean, onRefresh: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BrandMark(Modifier.size(44.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                "BUCKET",
                color = Paper,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.4.sp
                )
            )
            Text("ROOT BATTERY CONTROL", style = MonoLabel, color = MutedDark)
        }
        RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
    }
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(color = SurfaceHigh, cornerRadius = CornerRadius(w * 0.28f, w * 0.28f), size = size)
        drawRoundRect(
            color = Line,
            topLeft = Offset(0.5f, 0.5f),
            size = Size(w - 1f, h - 1f),
            cornerRadius = CornerRadius(w * 0.28f, w * 0.28f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4f)
        )
        drawRoundRect(
            color = Lime,
            topLeft = Offset(w * 0.18f, h * 0.32f),
            size = Size(w * 0.50f, h * 0.36f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
        )
        drawRoundRect(
            color = Lime,
            topLeft = Offset(w * 0.71f, h * 0.42f),
            size = Size(w * 0.08f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )
        drawRoundRect(
            color = Ink,
            topLeft = Offset(w * 0.32f, h * 0.40f),
            size = Size(w * 0.07f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
        )
        drawRoundRect(
            color = Ink,
            topLeft = Offset(w * 0.46f, h * 0.40f),
            size = Size(w * 0.07f, h * 0.20f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
        )
    }
}

@Composable
private fun RefreshButton(refreshing: Boolean, onRefresh: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "refresh")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "refresh_angle"
    )
    Surface(
        onClick = onRefresh,
        enabled = !refreshing,
        shape = CircleShape,
        color = Surface,
        contentColor = Paper,
        border = BorderStroke(1.dp, if (refreshing) Lime.copy(alpha = 0.45f) else Line),
        modifier = Modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = "Refresh app states",
                tint = if (refreshing) Lime else Paper,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (refreshing) angle else 0f }
            )
        }
    }
}

@Composable
private fun DeviceCard(profile: DeviceProfile) {
    Surface(
        color = Surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DEVICE PROFILE", style = MonoLabel, color = Lime)
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(7.dp).background(Lime, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("ROOT READY", style = MonoLabel, color = Muted)
            }
            Spacer(Modifier.height(12.dp))
            val romStyle = if (profile.rom.length > 15) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall
            Text(profile.rom.uppercase(), style = romStyle, color = Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = listOfNotNull(
                profile.version.takeIf { it.isNotBlank() },
                profile.android.takeIf { it.isNotBlank() }?.let { "Android $it" },
                profile.model.takeIf { it.isNotBlank() }
            ).joinToString("  ·  ")
            if (detail.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = Line)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProfileFact("ENGINE", "AOSP shell", Modifier.weight(1f))
                ProfileFact("TARGETS", "Bucket + AppOps", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = Lime, modifier = Modifier.size(14.dp).padding(top = 2.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Read-back verification is on. The same AOSP controls are used on Evolution X, AxionOS and DerpFest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
        }
    }
}

@Composable
private fun ProfileFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MonoLabel.copy(letterSpacing = 1.sp), color = MutedDark)
        Spacer(Modifier.height(3.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = Paper)
    }
}

@Composable
private fun StatsRow(restricted: Int, active: Int, protected: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("RESTRICTED", restricted, Lime, Modifier.weight(1f))
        StatCard("ACTIVE", active, Paper, Modifier.weight(1f))
        StatCard("PROTECTED", protected, Sky, Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(label: String, value: Int, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 13.dp)) {
            Text(
                label,
                style = MonoLabel.copy(fontSize = 9.sp, letterSpacing = 0.5.sp),
                color = accent,
                maxLines = 1
            )
            Spacer(Modifier.height(7.dp))
            Text(value.toString(), style = MaterialTheme.typography.headlineMedium, color = Paper)
        }
    }
}

@Composable
private fun BulkPanel(state: UiState, onOpen: () -> Unit) {
    val eligible = state.eligibleForBulk
    val protectedCount = state.protectedUserApps.size
    val alreadyRestricted = state.apps.count { !it.system && it.protectedReason == null && it.state.restricted }
    Surface(
        color = Color(0xFF141A12),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Lime.copy(alpha = 0.24f))
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("BULK PRESET", style = MonoLabel, color = Lime)
                Spacer(Modifier.weight(1f))
                Surface(
                    color = Lime.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Lime.copy(alpha = 0.22f))
                ) {
                    Text(
                        "SAFEGUARDED",
                        style = MonoLabel.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                        color = Lime,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Quiet the background.", style = MaterialTheme.typography.titleLarge, color = Paper)
            Spacer(Modifier.height(5.dp))
            Text(
                "Restrict every eligible user app in one pass. Dialer, SMS, alarm, launcher and other system-role apps stay protected.",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted
            )
            Spacer(Modifier.height(15.dp))
            Button(
                onClick = onOpen,
                enabled = state.canAct && eligible.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Lime,
                    contentColor = Ink,
                    disabledContainerColor = Lime.copy(alpha = 0.18f),
                    disabledContentColor = MutedDark
                ),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Text(
                    when {
                        eligible.isEmpty() && alreadyRestricted > 0 -> "All eligible apps restricted"
                        eligible.isEmpty() -> "No user apps to restrict"
                        else -> "Restrict ${eligible.size} ${if (eligible.size == 1) "app" else "apps"}"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "$protectedCount protected  ·  $alreadyRestricted already restricted",
                style = MonoSmall,
                color = MutedDark
            )
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = { Text("Search apps or packages", style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
        },
        trailingIcon = {
            AnimatedVisibility(visible = query.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search", tint = Muted, modifier = Modifier.size(18.dp))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Paper,
            unfocusedTextColor = Paper,
            cursorColor = Lime,
            focusedBorderColor = Lime,
            unfocusedBorderColor = Line,
            focusedContainerColor = Surface,
            unfocusedContainerColor = Surface,
            focusedPlaceholderColor = MutedDark,
            unfocusedPlaceholderColor = MutedDark,
            focusedLeadingIconColor = Lime,
            unfocusedLeadingIconColor = Muted,
            focusedTrailingIconColor = Muted,
            unfocusedTrailingIconColor = Muted
        )
    )
}

@Composable
private fun FilterRow(selected: AppFilter, counts: Map<AppFilter, Int>, onSelect: (AppFilter) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppFilter.entries.forEach { filter ->
            val active = filter == selected
            Surface(
                onClick = { onSelect(filter) },
                shape = RoundedCornerShape(50),
                color = if (active) Lime else Surface,
                contentColor = if (active) Ink else Paper,
                border = if (active) null else BorderStroke(1.dp, Line)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(filter.label, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        (counts[filter] ?: 0).toString(),
                        style = MonoSmall,
                        color = if (active) Ink.copy(alpha = 0.62f) else MutedDark
                    )
                }
            }
        }
    }
}

@Composable
private fun ListHeader(shown: Int, total: Int, hasFilters: Boolean, onClear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Text("APPS", style = MonoLabel, color = Lime)
        Spacer(Modifier.width(10.dp))
        Text(
            if (shown == total) "$shown listed" else "$shown of $total",
            style = MonoSmall,
            color = MutedDark
        )
        Spacer(Modifier.weight(1f))
        if (hasFilters) {
            TextButton(
                onClick = onClear,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Clear filters", style = MaterialTheme.typography.labelLarge, color = Lime)
            }
        }
    }
}

@Composable
private fun RefreshErrorBanner(message: String, onRetry: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        color = Coral.copy(alpha = 0.08f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Coral.copy(alpha = 0.32f))
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Coral, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("REFRESH FAILED", style = MonoLabel, color = Coral)
            }
            Spacer(Modifier.height(6.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = Paper)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Dismiss", color = Muted) }
                TextButton(onClick = onRetry) { Text("Retry", color = Lime) }
            }
        }
    }
}

private fun protectedLabel(state: BatteryState): String = "BUCKET ${state.bucket ?: "—"}  /  APPOP ${state.background?.uppercase() ?: "—"}"

@Composable
private fun ReapplyPanel(
    state: UiState,
    onAutoReapply: (Boolean) -> Unit,
    onPaused: (Boolean) -> Unit,
    onRestrictNew: (Boolean) -> Unit,
    onApplyAll: () -> Unit,
    onApplyOne: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    val rules = state.rules
    val pending = state.pending
    Surface(
        color = Surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("REAPPLY RULES", style = MonoLabel, color = Lime)
                Spacer(Modifier.weight(1f))
                val statusText = when {
                    rules.paused -> "PAUSED"
                    pending.isNotEmpty() -> "${pending.size} PENDING"
                    else -> "IN SYNC"
                }
                val statusColor = if (rules.paused || pending.isNotEmpty()) Amber else Lime
                Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(999.dp)) {
                    Text(
                        statusText,
                        style = MonoLabel.copy(fontSize = 9.5.sp),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    rules.paused -> "Automatic reapply is paused. Boot and app changes skip saved rules until you resume."
                    rules.lastReapplySummary != null -> "Last run: ${rules.lastReapplySummary}"
                    else -> "Saved rules are reapplied after reboot and app updates only when auto-reapply is on."
                },
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            Spacer(Modifier.height(12.dp))
            ToggleRow(
                title = "Auto-reapply on boot & updates",
                detail = "Runs a short foreground service after boot and app changes.",
                checked = rules.autoReapply,
                onCheckedChange = onAutoReapply
            )
            ToggleRow(
                title = "Restrict newly installed apps",
                detail = "Offers Restrict for new user apps; protected apps are skipped.",
                checked = rules.restrictNewApps,
                onCheckedChange = onRestrictNew
            )
            ToggleRow(
                title = "Pause automatic reapply",
                detail = "Keeps rules and pending items; nothing runs automatically.",
                checked = rules.paused,
                onCheckedChange = onPaused
            )
            if (pending.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = Line)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("PENDING REAPPLY", style = MonoLabel, color = Amber)
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onApplyAll,
                        enabled = state.canAct,
                        modifier = Modifier.height(36.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Lime,
                            contentColor = Ink,
                            disabledContainerColor = Lime.copy(alpha = 0.18f),
                            disabledContentColor = MutedDark
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text("Apply all", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(8.dp))
                pending.forEach { item ->
                    val app = state.apps.firstOrNull { it.packageName == item.packageName }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                app?.name ?: item.packageName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Paper,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${item.reason.label} · ${item.action.actionLabel}",
                                style = MonoSmall.copy(fontSize = 9.5.sp),
                                color = Muted
                            )
                        }
                        TextButton(
                            onClick = { onApplyOne(item.packageName) },
                            enabled = state.canAct && item.packageName !in state.busyPackages
                        ) {
                            Text(
                                if (item.packageName in state.busyPackages) "Working" else item.action.actionLabel,
                                color = if (state.canAct) Lime else MutedDark,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        IconButton(
                            onClick = { onDismiss(item.packageName) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss pending ${app?.name ?: item.packageName}", tint = MutedDark, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardPanel(
    state: UiState,
    onEnabled: (Boolean) -> Unit,
    onProfile: (GuardProfile) -> Unit
) {
    val rules = state.rules
    val guardedCount = state.guardedPackages.size
    val activeProfile = GuardProfile.fromName(rules.guardProfile.name)
    Surface(
        color = Surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GUARD WATCHDOG", style = MonoLabel, color = Lime)
                Spacer(Modifier.weight(1f))
                val statusText = when {
                    rules.paused -> "PAUSED"
                    rules.guardEnabled -> "ON"
                    else -> "OFF"
                }
                val statusColor = if (rules.guardEnabled && !rules.paused) Lime else Amber
                Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(999.dp)) {
                    Text(
                        statusText,
                        style = MonoLabel.copy(fontSize = 9.5.sp),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Continuously re-restricts apps that Android promotes back out of the restricted bucket (background alarms, jobs, pushes). The app on screen is never touched mid-use.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            Spacer(Modifier.height(12.dp))
            ToggleRow(
                title = "Enable Guard",
                detail = if (guardedCount == 0) {
                    "No apps to guard yet: add \"Keep restricted\" rules first."
                } else {
                    "Watching $guardedCount app${if (guardedCount == 1) "" else "s"} with \"Keep restricted\" rules."
                },
                checked = rules.guardEnabled,
                onCheckedChange = onEnabled
            )
            if (rules.guardEnabled) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = Line)
                Spacer(Modifier.height(12.dp))
                Text("GUARD PROFILE", style = MonoLabel.copy(fontSize = 9.5.sp), color = Muted)
                Spacer(Modifier.height(8.dp))
                GuardProfile.entries.forEach { profile ->
                    val selected = profile == activeProfile
                    Surface(
                        onClick = { onProfile(profile) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) Lime.copy(alpha = 0.12f) else Surface,
                        border = BorderStroke(1.dp, if (selected) Lime else Line),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(profile.label, style = MaterialTheme.typography.titleSmall, color = if (selected) Lime else Paper)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "every ${profile.pollIntervalSeconds}s",
                                    style = MonoSmall.copy(fontSize = 9.sp),
                                    color = Muted
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(profile.detail, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                }
                rules.guardLastSummary?.let { summary ->
                    Spacer(Modifier.height(10.dp))
                    Text("Last run: $summary", style = MonoSmall.copy(fontSize = 9.5.sp), color = Muted)
                }
            }
        }
    }
}

@Composable
private fun CachePanel(
    state: UiState,
    onScan: () -> Unit,
    onClear: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val cache = state.cache
    val canAct = state.canAct && !cache.busy
    val entries = cache.entries.filter { it.bytes > 0 }
    Surface(
        color = Surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("CACHE CLEANER", style = MonoLabel, color = Lime)
                Spacer(Modifier.weight(1f))
                if (cache.scanned) {
                    Text(CacheCommands.formatBytes(cache.totalBytes), style = MonoLabel.copy(fontSize = 9.5.sp), color = Muted)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Reads app cache sizes through root and clears only cached files (internal, code_cache, external) — never app data, logins or settings.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onScan,
                    enabled = canAct && state.apps.isNotEmpty(),
                    modifier = Modifier.height(36.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Lime,
                        contentColor = Ink,
                        disabledContainerColor = Lime.copy(alpha = 0.18f),
                        disabledContentColor = MutedDark
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Text(
                        when {
                            cache.scanning -> "Scanning…"
                            cache.scanned -> "Rescan"
                            else -> "Scan caches"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (cache.scanned && entries.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearAll,
                        enabled = canAct,
                        modifier = Modifier.height(36.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text(
                            if (cache.clearing) "Clearing…" else "Clear all",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (canAct) Lime else MutedDark
                        )
                    }
                }
            }
            cache.error?.let { message ->
                Spacer(Modifier.height(10.dp))
                Text(message, style = MaterialTheme.typography.bodySmall, color = Coral)
            }
            if (cache.scanned && entries.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("No app cache found.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            if (entries.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = Line)
                entries.forEach { entry ->
                    val appName = state.apps.firstOrNull { it.packageName == entry.packageName }?.name ?: entry.packageName
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                appName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Paper,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                entry.packageName,
                                style = MonoSmall.copy(fontSize = 9.sp),
                                color = Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            CacheCommands.formatBytes(entry.bytes),
                            style = MonoSmall.copy(fontSize = 9.5.sp),
                            color = Muted
                        )
                        TextButton(
                            onClick = { onClear(entry.packageName) },
                            enabled = canAct
                        ) {
                            Text("Clear", color = if (canAct) Lime else MutedDark)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfilesPanel(
    state: UiState,
    onNameDraft: (String) -> Unit,
    onSave: () -> Unit,
    onApply: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val profiles = state.rules.profiles
    val activeId = state.rules.activeProfileId
    Surface(
        color = Surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("PROFILES", style = MonoLabel, color = Lime)
                Spacer(Modifier.weight(1f))
                Text("${profiles.size} SAVED", style = MonoLabel.copy(fontSize = 9.5.sp), color = Muted)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Save the current restriction set under a name, then apply it later with one tap. Each profile can also allow restricted bulk actions for protected apps.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.profileNameDraft,
                    onValueChange = onNameDraft,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Paper),
                    placeholder = { Text("Travel, Work, Gaming…", style = MaterialTheme.typography.bodyMedium, color = MutedDark) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Lime,
                        unfocusedBorderColor = Line,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    )
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onSave,
                    enabled = state.canAct,
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Lime,
                        contentColor = Ink,
                        disabledContainerColor = Lime.copy(alpha = 0.18f),
                        disabledContentColor = MutedDark
                    )
                ) {
                    Text("Save", style = MaterialTheme.typography.labelLarge)
                }
            }
            if (profiles.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = Line)
                Spacer(Modifier.height(12.dp))
                profiles.forEach { profile ->
                    val isActive = profile.id == activeId
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                profile.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = Paper,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                buildString {
                                    append("${profile.restrict.size} restrict · ${profile.restore.size} restore")
                                    if (profile.overrides.isNotEmpty()) append(" · ${profile.overrides.size} protected override")
                                },
                                style = MonoSmall.copy(fontSize = 9.5.sp),
                                color = Muted
                            )
                        }
                        TextButton(onClick = { onDelete(profile.id) }, enabled = state.canAct) {
                            Text("Delete", color = if (state.canAct) Coral else MutedDark, style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = { onApply(profile.id) },
                            enabled = state.canAct && profile.id !in state.busyPackages,
                            modifier = Modifier.height(36.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isActive) Lime else SurfaceHigh,
                                contentColor = if (isActive) Ink else Lime,
                                disabledContainerColor = SurfaceHigh.copy(alpha = 0.4f),
                                disabledContentColor = MutedDark
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Text(
                                when {
                                    profile.id in state.busyPackages -> "Working"
                                    isActive -> "Active"
                                    else -> "Apply"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UndoBanner(undo: UndoWindow, onUndo: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = Amber.copy(alpha = 0.14f), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Amber.copy(alpha = 0.5f))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("BULK DONE", style = MonoLabel.copy(fontSize = 9.5.sp), color = Amber)
                Spacer(Modifier.height(2.dp))
                Text(undo.message, style = MaterialTheme.typography.bodySmall, color = Paper)
            }
            TextButton(onClick = onUndo) {
                Text("Undo", color = Amber, style = MaterialTheme.typography.labelLarge)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss undo", tint = MutedDark, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Paper)
            Spacer(Modifier.height(2.dp))
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MutedDark)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ink,
                checkedTrackColor = Lime,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = SurfaceHigh,
                uncheckedBorderColor = Line
            )
        )
    }
}

@Composable
private fun AppRow(
    app: AppEntry,
    rule: dev.mlai.bucket.core.RuleMode?,
    busy: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onToggleRule: () -> Unit
) {
    Surface(
        color = Surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (busy) Lime.copy(alpha = 0.45f) else Line)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                val bitmap = remember(app.icon) { app.icon.toBitmap(96, 96).asImageBitmap() }
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(SurfaceHigh)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        app.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Paper,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        app.packageName,
                        style = MonoSmall,
                        color = MutedDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (app.protectedReason != null) {
                        Spacer(Modifier.height(5.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = Sky, modifier = Modifier.size(11.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Protected · ${app.protectedReason}",
                                style = MonoSmall.copy(fontSize = 9.5.sp),
                                color = Sky,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    StatusBadge(app.state)
                    IconButton(
                        onClick = onToggleRule,
                        enabled = !busy,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = if (rule != null) "Stop keeping ${app.name}" else "Keep ${app.name} in its current state",
                            tint = if (rule != null) Lime else MutedDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(13.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(protectedLabel(app.state), style = MonoSmall, color = Muted)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "LEGACY ${app.state.legacyBackground?.uppercase() ?: "—"}",
                        style = MonoSmall.copy(fontSize = 9.sp),
                        color = MutedDark
                    )
                    if (rule != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "SAVED RULE · ${rule.actionLabel.uppercase()}",
                            style = MonoSmall.copy(fontSize = 9.sp),
                            color = Lime
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                when {
                    busy -> Surface(
                        color = SurfaceHigh,
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.dp, Lime.copy(alpha = 0.35f)),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = Lime,
                                strokeWidth = 2.dp,
                                trackColor = Line
                            )
                            Spacer(Modifier.width(7.dp))
                            Text("Working", style = MaterialTheme.typography.labelLarge, color = Lime)
                        }
                    }
                    app.state.restricted -> OutlinedButton(
                        onClick = onToggle,
                        enabled = enabled,
                        modifier = Modifier.height(40.dp).widthIn(min = 94.dp),
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.dp, Line),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Paper,
                            disabledContentColor = MutedDark
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text("Restore", style = MaterialTheme.typography.labelLarge)
                    }
                    else -> Button(
                        onClick = onToggle,
                        enabled = enabled,
                        modifier = Modifier.height(40.dp).widthIn(min = 94.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Lime,
                            contentColor = Ink,
                            disabledContainerColor = Lime.copy(alpha = 0.18f),
                            disabledContentColor = MutedDark
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text("Restrict", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(state: BatteryState) {
    val restricted = state.restricted
    val restored = state.restored
    val tint = when {
        restricted -> Lime
        restored -> Paper
        else -> Amber
    }
    val background = when {
        restricted -> Lime.copy(alpha = 0.11f)
        restored -> SurfaceLifted
        else -> Amber.copy(alpha = 0.09f)
    }
    val outline = when {
        restricted -> Lime.copy(alpha = 0.28f)
        restored -> Line
        else -> Amber.copy(alpha = 0.28f)
    }
    val text = when {
        restricted -> "RESTRICTED"
        restored -> "ACTIVE"
        else -> state.label.uppercase()
    }
    Surface(
        color = background,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(5.dp).background(tint, CircleShape))
            Spacer(Modifier.width(5.dp))
            Text(text, style = MonoLabel.copy(fontSize = 9.sp, letterSpacing = 0.4.sp), color = tint, maxLines = 1)
        }
    }
}

@Composable
private fun EmptyState(state: UiState, onShowAll: () -> Unit, onRefresh: () -> Unit) {
    val query = state.query.trim()
    val title: String
    val body: String
    when {
        query.isNotEmpty() -> {
            title = "No apps match \"$query\""
            body = "Try a shorter name or search by package instead."
        }
        state.filter == AppFilter.RESTRICTED -> {
            title = "Nothing restricted yet"
            body = "Pick an app from All apps, or run the safeguarded bulk preset above."
        }
        state.filter == AppFilter.ACTIVE -> {
            title = "No active apps"
            body = "Apps restored to Active will appear here."
        }
        state.filter == AppFilter.REVIEW -> {
            title = "Nothing needs review"
            body = "Every listed app is either Restricted or Active and verified."
        }
        else -> {
            title = "No apps found"
            body = "Bucket could not find installed user apps. Refresh to read the list again."
        }
    }
    Surface(
        color = Surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Line),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(48.dp).background(SurfaceHigh, CircleShape).border(1.dp, Line, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (state.filter == AppFilter.ALL && query.isEmpty()) Icons.Default.Info else Icons.Default.Search,
                    contentDescription = null,
                    tint = Muted,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Paper, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            if (state.apps.isEmpty()) {
                Button(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text("Refresh", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                OutlinedButton(
                    onClick = onShowAll,
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, Line),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Paper),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text("Show all apps", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun Footer(profile: DeviceProfile?) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        HorizontalDivider(color = Line)
        Spacer(Modifier.height(18.dp))
        Text("HOW IT WORKS", style = MonoLabel, color = Lime)
        Spacer(Modifier.height(7.dp))
        Text(
            "Bucket sends AOSP standby bucket and background AppOps commands through root, then reads each result back. It does not edit OEM settings databases, and nothing leaves your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "MAGISK  /  KERNELSU  /  APATCH   ·   BUCKET 1.0",
            style = MonoSmall.copy(fontSize = 9.sp),
            color = MutedDark
        )
    }
}

@Composable
private fun LoadingState(title: String, detail: String) {
    val transition = rememberInfiniteTransition(label = "loading")
    val scale by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "loading_scale"
    )
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(Modifier.size(78.dp).graphicsLayer { scaleX = scale; scaleY = scale })
            Spacer(Modifier.height(26.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Paper, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(26.dp))
            LinearProgressIndicator(
                modifier = Modifier.width(140.dp).height(3.dp).clip(CircleShape),
                color = Lime,
                trackColor = Line
            )
            Spacer(Modifier.height(13.dp))
            Text("AOSP SHELL ENGINE", style = MonoLabel, color = MutedDark)
        }
    }
}

@Composable
private fun RootErrorState(title: String, message: String, onRetry: () -> Unit) {
    val rootIssue = title.contains("Root", ignoreCase = true)
    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            Box(
                modifier = Modifier.size(58.dp).background(Coral.copy(alpha = 0.09f), CircleShape)
                    .border(1.dp, Coral.copy(alpha = 0.30f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (rootIssue) Icons.Default.Lock else Icons.Default.Warning,
                    contentDescription = null,
                    tint = Coral,
                    modifier = Modifier.size(25.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(if (rootIssue) "ROOT ACCESS" else "ANDROID STATE", style = MonoLabel, color = Coral)
            Spacer(Modifier.height(8.dp))
            Text(
                title,
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp, lineHeight = 36.sp),
                color = Paper
            )
            Spacer(Modifier.height(10.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge, color = Muted)
            Spacer(Modifier.height(20.dp))
            Surface(
                color = Surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, Line)
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (rootIssue) {
                        StepRow("01", "Confirm Magisk, KernelSU or APatch is installed and working.")
                        StepRow("02", "Open your root manager and grant superuser access to Bucket.")
                        StepRow("03", "Return here and retry. The first root prompt can take a few seconds.")
                    } else {
                        StepRow("01", "Retry once. Some ROMs need a moment after boot before shell commands respond.")
                        StepRow("02", "If it persists, update to a current Evolution X, AxionOS or DerpFest build.")
                        StepRow("03", "Bucket only sends AOSP shell commands; it never modifies system files.")
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
            ) {
                Text(if (rootIssue) "Retry root access" else "Retry reading state", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "No accounts. No network access. No system files touched.",
                style = MonoSmall,
                color = MutedDark,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun StepRow(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(number, style = Mono.copy(fontWeight = FontWeight.Medium), color = Lime)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Paper, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun BulkDialogHost(dialog: BulkDialog, state: UiState, onConfirm: () -> Unit, onClose: () -> Unit) {
    if (dialog == BulkDialog.Hidden) return
    Dialog(
        onDismissRequest = { if (dialog != BulkDialog.Applying) onClose() },
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dialog != BulkDialog.Applying,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 640.dp),
                color = SurfaceHigh,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, Line),
                shadowElevation = 24.dp
            ) {
                when (dialog) {
                    BulkDialog.Confirm -> BulkConfirm(state, onConfirm, onClose)
                    BulkDialog.Applying -> BulkApplying()
                    is BulkDialog.Result -> BulkResultView(dialog.value, onClose)
                    BulkDialog.Hidden -> Unit
                }
            }
        }
    }
}

@Composable
private fun BulkConfirm(state: UiState, onConfirm: () -> Unit, onClose: () -> Unit) {
    val eligible = state.eligibleForBulk
    val protected = state.protectedUserApps
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp)
    ) {
        Text("BULK PRESET", style = MonoLabel, color = Lime)
        Spacer(Modifier.height(8.dp))
        Text("Restrict ${eligible.size} ${if (eligible.size == 1) "app" else "apps"}?", style = MaterialTheme.typography.headlineMedium, color = Paper)
        Spacer(Modifier.height(8.dp))
        Text(
            "Each selected app moves to Android's Restricted standby bucket and has background activity ignored. You can restore any app individually later.",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted
        )
        Spacer(Modifier.height(16.dp))
        Surface(
            color = Lime.copy(alpha = 0.06f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, Lime.copy(alpha = 0.22f))
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = Lime, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("LEFT ALONE  ·  ${protected.size} PROTECTED", style = MonoLabel.copy(fontSize = 9.5.sp), color = Lime)
                }
                Spacer(Modifier.height(8.dp))
                if (protected.isEmpty()) {
                    Text("No protected user apps are installed.", style = MaterialTheme.typography.bodySmall, color = Muted)
                } else {
                    protected.take(5).forEach { app ->
                        Column(Modifier.padding(vertical = 3.dp)) {
                            Text(app.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.protectedReason.orEmpty(), style = MonoSmall.copy(fontSize = 9.sp), color = MutedDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (protected.size > 5) {
                        Spacer(Modifier.height(3.dp))
                        Text("+ ${protected.size - 5} more protected", style = MonoSmall, color = Muted)
                    }
                }
            }
        }
        Spacer(Modifier.height(15.dp))
        Text("WILL BE RESTRICTED", style = MonoLabel.copy(fontSize = 9.5.sp), color = MutedDark)
        Spacer(Modifier.height(6.dp))
        Text(
            eligible.take(6).joinToString(", ") { it.name } +
                if (eligible.size > 6) " and ${eligible.size - 6} more" else "",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Paper),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge)
            }
            Button(
                onClick = onConfirm,
                modifier = Modifier.weight(1.25f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Text("Restrict ${eligible.size}", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun BulkApplying() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(50.dp),
            color = Lime,
            strokeWidth = 3.dp,
            trackColor = Line
        )
        Spacer(Modifier.height(24.dp))
        Text("Applying and verifying…", style = MaterialTheme.typography.titleLarge, color = Paper, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Root is updating Android's standby buckets and AppOps, then reading each app back. Keep Bucket open.",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
            color = Lime,
            trackColor = Line
        )
    }
}

@Composable
private fun BulkResultView(result: BulkResult, onClose: () -> Unit) {
    val allVerified = result.failed.isEmpty()
    val accent = if (allVerified) Lime else Amber
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(58.dp).background(accent.copy(alpha = 0.12f), CircleShape)
                .border(1.dp, accent.copy(alpha = 0.32f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (allVerified) Icons.Default.Check else Icons.Default.Warning,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            if (allVerified) "${result.verified} ${if (result.verified == 1) "app" else "apps"} restricted."
            else "${result.verified} of ${result.requested} verified.",
            style = MaterialTheme.typography.headlineMedium,
            color = Paper,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (allVerified) "Every selected app now reports Restricted with background activity ignored."
            else "Android did not fully confirm every selected app.",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (result.protectedCount == 0) "No protected user apps were installed."
            else "${result.protectedCount} protected ${if (result.protectedCount == 1) "app was" else "apps were"} left untouched.",
            style = MonoSmall,
            color = MutedDark,
            textAlign = TextAlign.Center
        )
        if (!allVerified) {
            Spacer(Modifier.height(16.dp))
            Surface(
                color = Amber.copy(alpha = 0.07f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Amber.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("NOT VERIFIED", style = MonoLabel.copy(fontSize = 9.5.sp), color = Amber)
                    Spacer(Modifier.height(6.dp))
                    result.failed.take(6).forEach { pkg ->
                        Text(pkg, style = MonoSmall, color = Paper, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    if (result.failed.size > 6) {
                        Text("+ ${result.failed.size - 6} more", style = MonoSmall, color = Muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "These apps may be exempt or blocked by the ROM. Tap Refresh to check their current state.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
        ) {
            Text("Done", style = MaterialTheme.typography.labelLarge)
        }
    }
}
