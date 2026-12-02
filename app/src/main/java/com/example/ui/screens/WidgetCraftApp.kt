package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.BuildConfig
import com.example.R
import com.example.data.AiPreferencesRepository
import com.example.data.AiWidgetService
import com.example.data.ApkDownloadState
import com.example.data.ApkUpdateDownloader
import com.example.data.GitHubReleaseInfo
import com.example.data.GitHubUpdateChecker
import com.example.data.ThemePreferences
import com.example.data.UpdatePreferences
import com.example.data.UpdatePreferencesRepository
import com.example.data.WidgetArchiveExporter
import com.example.data.WidgetRepository
import com.example.data.WidgetStateStore
import com.example.data.local.AppDatabase
import com.example.model.AiApiFormat
import com.example.model.AiPreset
import com.example.model.AiProviderConfig
import com.example.model.WidgetProject
import com.example.model.WidgetSizePreset
import com.example.ui.components.ReleaseNotesMarkdown
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MaterialYouPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveEffectivePalette
import com.example.ui.theme.resolveWidgetCraftColorScheme
import com.example.ui.viewmodel.AiTestUiState
import com.example.ui.viewmodel.AppUpdateUiState
import com.example.ui.viewmodel.WidgetStudioViewModel
import com.example.ui.webview.HtmlWidgetDocumentBuilder
import com.example.ui.webview.WidgetAspectStage
import com.example.widget.HeadlessWidgetRuntimePool
import com.example.widget.HtmlWidgetSnapshotRenderer
import com.example.widget.PinWidgetResult
import com.example.widget.WidgetBackgroundUpdateScheduler
import com.example.widget.WidgetBindingStore
import com.example.widget.WidgetCraftAppWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class AppDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    WIDGETS("Виджеты", Icons.Rounded.Widgets, Icons.Outlined.Widgets),
    STUDIO("Студия", Icons.Rounded.Code, Icons.Outlined.Code),
    TEMPLATES("Шаблоны", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome)
}

private data class FullscreenWidgetData(
    val title: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String,
    val phpCode: String = "",
    val sizePreset: WidgetSizePreset,
    val useMaterialTokens: Boolean,
    val paletteOverride: String = "",
    val backgroundAlpha: Float = 1.0f,
    val backgroundColorHex: String = "",
    val shadowElevationDp: Float = 0.0f,
    val phpAutoescape: Boolean = true,
    val localWidgetId: Long = 0L,
    val project: WidgetProject? = null
)

private data class PendingArchiveExport(
    val title: String,
    val description: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String,
    val phpCode: String = "",
    val sizePreset: WidgetSizePreset,
    val useMaterialTokens: Boolean,
    val refreshIntervalMillis: Long,
    val createdAtMillis: Long,
    val paletteOverride: String = "",
    val backgroundAlpha: Float = 1.0f,
    val backgroundColorHex: String = "",
    val shadowElevationDp: Float = 0.0f,
    val phpAutoescape: Boolean = true
)

@Composable
fun WidgetCraftRoot(
    themePrefs: ThemePreferences,
    editWidgetIdRequest: Long? = null,
    openScreenRequest: String? = null,
    onConsumeEditWidgetRequest: () -> Unit = {},
    onConsumeOpenScreenRequest: () -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (MaterialYouPalette) -> Unit
) {
    val viewModel: WidgetStudioViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = AppDatabase.getInstance(app)
                WidgetStudioViewModel(
                    repository = WidgetRepository(db.widgetDao()),
                    aiPreferencesRepository = AiPreferencesRepository(app),
                    aiWidgetService = AiWidgetService(),
                    updatePreferencesRepository = UpdatePreferencesRepository(app)
                )
            }
        }
    )

    WidgetCraftMainShell(
        viewModel = viewModel,
        themePrefs = themePrefs,
        editWidgetIdRequest = editWidgetIdRequest,
        openScreenRequest = openScreenRequest,
        onConsumeEditWidgetRequest = onConsumeEditWidgetRequest,
        onConsumeOpenScreenRequest = onConsumeOpenScreenRequest,
        onThemeModeChange = onThemeModeChange,
        onPaletteChange = onPaletteChange
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WidgetCraftMainShell(
    viewModel: WidgetStudioViewModel,
    themePrefs: ThemePreferences,
    editWidgetIdRequest: Long?,
    openScreenRequest: String?,
    onConsumeEditWidgetRequest: () -> Unit,
    onConsumeOpenScreenRequest: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (MaterialYouPalette) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colorScheme = MaterialTheme.colorScheme

    val widgetsState by viewModel.widgetsState.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val aiGenerationState by viewModel.aiGenerationState.collectAsStateWithLifecycle()
    val aiTestState by viewModel.aiTestState.collectAsStateWithLifecycle()
    val updatePrefs by viewModel.updatePrefs.collectAsStateWithLifecycle()
    val updateStatus by viewModel.updateStatus.collectAsStateWithLifecycle()
    val pendingUpdatePopup by viewModel.showUpdatePopup.collectAsStateWithLifecycle()
    val apkDownloadState by viewModel.apkDownloadState.collectAsStateWithLifecycle()

    var currentDestination by remember { mutableStateOf(AppDestination.WIDGETS) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showAiSettingsSheet by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }
    var showGplDialog by remember { mutableStateOf(false) }
    var showLauncherHelpDialog by remember { mutableStateOf<String?>(null) }
    var fullscreenWidget by remember { mutableStateOf<FullscreenWidgetData?>(null) }
    var pendingArchiveExport by remember { mutableStateOf<PendingArchiveExport?>(null) }
    var pendingCollectionExport by remember { mutableStateOf<List<WidgetProject>?>(null) }
    var fabMenuExpanded by remember { mutableStateOf(false) }
    var pendingInstallPathAfterPermission by remember { mutableStateOf<String?>(null) }
    var autoLaunchedApkPath by remember { mutableStateOf<String?>(null) }
    var canInstallPackages by remember { mutableStateOf(ApkUpdateDownloader.canRequestPackageInstalls(context)) }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = ApkUpdateDownloader.canRequestPackageInstalls(context)
        canInstallPackages = granted
        val targetPath = pendingInstallPathAfterPermission
        pendingInstallPathAfterPermission = null
        if (granted && targetPath != null) {
            ApkUpdateDownloader.launchApkInstaller(context, targetPath).onFailure {
                scope.launch {
                    snackbarHostState.showSnackbar("Не удалось открыть установщик APK")
                }
            }
        } else if (!granted && targetPath != null) {
            scope.launch {
                snackbarHostState.showSnackbar("Разрешите установку приложений из WidgetCraft для обновления")
            }
        }
    }

    fun triggerApkInstall(apkFilePath: String) {
        val allowed = ApkUpdateDownloader.canRequestPackageInstalls(context)
        canInstallPackages = allowed
        if (allowed) {
            ApkUpdateDownloader.launchApkInstaller(context, apkFilePath).onFailure {
                scope.launch {
                    snackbarHostState.showSnackbar("Не удалось открыть установщик APK")
                }
            }
        } else {
            pendingInstallPathAfterPermission = apkFilePath
            runCatching {
                installPermissionLauncher.launch(
                    ApkUpdateDownloader.createUnknownSourcesSettingsIntent(context)
                )
            }.onFailure {
                pendingInstallPathAfterPermission = null
                scope.launch {
                    snackbarHostState.showSnackbar("Откройте настройки безопасности и разрешите установку APK")
                }
            }
        }
    }

    LaunchedEffect(apkDownloadState, pendingUpdatePopup) {
        val ready = apkDownloadState as? ApkDownloadState.ReadyToInstall ?: return@LaunchedEffect
        val popup = pendingUpdatePopup ?: return@LaunchedEffect
        if (ready.tagName == popup.tagName && autoLaunchedApkPath != ready.apkFilePath) {
            autoLaunchedApkPath = ready.apkFilePath
            val allowed = ApkUpdateDownloader.canRequestPackageInstalls(context)
            canInstallPackages = allowed
            if (allowed) {
                ApkUpdateDownloader.launchApkInstaller(context, ready.apkFilePath).onFailure {
                    snackbarHostState.showSnackbar("Не удалось открыть установщик APK")
                }
            }
        }
    }

    fun navigateByScreenRoute(screen: String) {
        currentDestination = when (screen.trim().lowercase()) {
            "studio" -> AppDestination.STUDIO
            "templates" -> AppDestination.TEMPLATES
            else -> AppDestination.WIDGETS
        }
    }

    LaunchedEffect(Unit) {
        viewModel.maybeAutoCheckUpdatesOnLaunch()
    }

    LaunchedEffect(editWidgetIdRequest) {
        if (editWidgetIdRequest != null && editWidgetIdRequest > 0L) {
            val found = viewModel.getWidgetById(editWidgetIdRequest)
            if (found != null) {
                viewModel.openWidgetInStudio(found)
                currentDestination = AppDestination.STUDIO
            }
            onConsumeEditWidgetRequest()
        }
    }

    LaunchedEffect(openScreenRequest) {
        if (!openScreenRequest.isNullOrBlank()) {
            navigateByScreenRoute(openScreenRequest)
            onConsumeOpenScreenRequest()
        }
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    val fallbackTitle = resolveArchiveTitleFallback(context, uri)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        WidgetArchiveExporter.readWcrArchiveOrCollection(stream, fallbackTitle)
                    } ?: Result.failure(IllegalStateException("Не удалось открыть файл"))
                }
                parsed.fold(
                    onSuccess = { collection ->
                        val warningSuffix = collection.warningMessage?.let { " ($it)" }.orEmpty()
                        if (collection.widgets.size > 1) {
                            viewModel.importWidgetsFromCollection(collection.widgets) { res ->
                                scope.launch {
                                    res.fold(
                                        onSuccess = { saved ->
                                            currentDestination = AppDestination.WIDGETS
                                            snackbarHostState.showSnackbar(
                                                "Импортировано виджетов: ${saved.size}$warningSuffix"
                                            )
                                        },
                                        onFailure = { err ->
                                            snackbarHostState.showSnackbar(
                                                "Ошибка сохранения коллекции: ${err.localizedMessage ?: "неизвестная ошибка"}"
                                            )
                                        }
                                    )
                                }
                            }
                        } else {
                            val singleArchive = collection.widgets.firstOrNull()
                            if (singleArchive == null) {
                                snackbarHostState.showSnackbar("В архиве .wcr нет виджетов")
                            } else {
                                viewModel.importWidgetFromArchive(singleArchive) { saveResult ->
                                    scope.launch {
                                        saveResult.fold(
                                            onSuccess = { saved ->
                                                currentDestination = AppDestination.STUDIO
                                                snackbarHostState.showSnackbar(
                                                    "Виджет «${saved.title}» импортирован$warningSuffix"
                                                )
                                            },
                                            onFailure = { err ->
                                                snackbarHostState.showSnackbar(
                                                    "Ошибка сохранения: ${err.localizedMessage ?: "неизвестная ошибка"}"
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    },
                    onFailure = { err ->
                        snackbarHostState.showSnackbar(
                            "Не удалось импортировать .wcr: ${err.localizedMessage ?: "неверный формат"}"
                        )
                    }
                )
            }
        }
    }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val pending = pendingArchiveExport
        pendingArchiveExport = null
        if (uri != null && pending != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    WidgetArchiveExporter.writeWcrZip(
                        outputStream = stream,
                        title = pending.title,
                        description = pending.description,
                        htmlCode = pending.htmlCode,
                        cssCode = pending.cssCode,
                        jsCode = pending.jsCode,
                        phpCode = pending.phpCode,
                        sizePreset = pending.sizePreset,
                        useMaterialTokens = pending.useMaterialTokens,
                        createdAtMillis = pending.createdAtMillis,
                        refreshIntervalMillis = pending.refreshIntervalMillis,
                        paletteOverride = pending.paletteOverride,
                        backgroundAlpha = pending.backgroundAlpha,
                        backgroundColorHex = pending.backgroundColorHex,
                        shadowElevationDp = pending.shadowElevationDp,
                        phpAutoescape = pending.phpAutoescape
                    )
                } ?: error("Не удалось открыть файл для записи")
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Архив виджета (.wcr) сохранён") }
            }.onFailure { err ->
                scope.launch { snackbarHostState.showSnackbar("Ошибка экспорта: ${err.localizedMessage}") }
            }
        }
    }

    val exportCollectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val pendingList = pendingCollectionExport
        pendingCollectionExport = null
        if (uri != null && !pendingList.isNullOrEmpty()) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            WidgetArchiveExporter.writeCollectionWcrZip(stream, pendingList)
                        } ?: error("Не удалось открыть файл для записи")
                    }
                }
                res.onSuccess {
                    snackbarHostState.showSnackbar("Коллекция (${pendingList.size} шт.) экспортирована в .wcr")
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Ошибка экспорта коллекции: ${err.localizedMessage}")
                }
            }
        }
    }

    fun launchExportWcr(
        title: String,
        description: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        phpCode: String,
        sizePreset: WidgetSizePreset,
        useMaterialTokens: Boolean,
        refreshIntervalMillis: Long,
        createdAtMillis: Long,
        paletteOverride: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true
    ) {
        val resolvedCreatedAt = createdAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        pendingArchiveExport = PendingArchiveExport(
            title = title,
            description = description,
            htmlCode = htmlCode,
            cssCode = cssCode,
            jsCode = jsCode,
            phpCode = phpCode,
            sizePreset = sizePreset,
            useMaterialTokens = useMaterialTokens,
            refreshIntervalMillis = refreshIntervalMillis,
            createdAtMillis = resolvedCreatedAt,
            paletteOverride = paletteOverride,
            backgroundAlpha = backgroundAlpha,
            backgroundColorHex = backgroundColorHex,
            shadowElevationDp = shadowElevationDp,
            phpAutoescape = phpAutoescape
        )
        val safeName = title.lowercase().replace(Regex("[^a-zа-я0-9]+"), "_").trim('_').ifBlank { "widget" }
        exportDocumentLauncher.launch("$safeName.wcr")
    }

    fun launchShare(
        title: String,
        description: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        phpCode: String,
        sizePreset: WidgetSizePreset,
        useMaterialTokens: Boolean,
        refreshIntervalMillis: Long,
        createdAtMillis: Long,
        paletteOverride: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true
    ) {
        val manifestJson = WidgetArchiveExporter.buildManifestJson(
            title = title,
            description = description,
            sizePreset = sizePreset,
            useMaterialTokens = useMaterialTokens,
            createdAtMillis = createdAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
            refreshIntervalMillis = refreshIntervalMillis,
            includePhp = phpCode.isNotBlank(),
            paletteOverride = paletteOverride,
            backgroundAlpha = backgroundAlpha,
            backgroundColorHex = backgroundColorHex,
            shadowElevationDp = shadowElevationDp,
            phpAutoescape = phpAutoescape
        )
        val shareText = buildString {
            appendLine("=== manifest.json ===")
            appendLine(manifestJson)
            if (phpCode.isNotBlank()) {
                appendLine()
                appendLine("=== index.php ===")
                appendLine(phpCode)
            }
            appendLine()
            appendLine("=== index.html ===")
            appendLine(htmlCode)
            appendLine()
            appendLine("=== style.css ===")
            appendLine(cssCode)
            appendLine()
            appendLine("=== script.js ===")
            appendLine(jsCode)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$title — WidgetCraft")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Поделиться кодом виджета"))
    }

    fun pinSavedWidgetToHome(
        widgetId: Long,
        title: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        phpCode: String,
        sizePreset: WidgetSizePreset,
        useMaterialTokens: Boolean,
        paletteOverride: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true
    ) {
        scope.launch {
            val effectivePalette = resolveEffectivePalette(themePrefs.palette, paletteOverride)
            val resolvedColorScheme = resolveWidgetCraftColorScheme(
                context = context,
                themeMode = themePrefs.themeMode,
                palette = effectivePalette
            )
            val isDarkNow = when (themePrefs.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
            val renderResult = HtmlWidgetSnapshotRenderer.renderAndSaveSnapshot(
                context = context,
                localWidgetId = widgetId,
                htmlCode = htmlCode,
                cssCode = cssCode,
                jsCode = jsCode,
                sizePreset = sizePreset,
                useMaterialTokens = useMaterialTokens,
                colorScheme = resolvedColorScheme,
                phpCode = phpCode,
                widgetTitle = title,
                backgroundAlpha = backgroundAlpha,
                backgroundColorHex = backgroundColorHex,
                shadowElevationDp = shadowElevationDp,
                phpAutoescape = phpAutoescape,
                paletteName = effectivePalette.name.lowercase(),
                isDarkTheme = isDarkNow
            )
            if (renderResult.isFailure) {
                snackbarHostState.showSnackbar("Не удалось подготовить виджет к закреплению")
                return@launch
            }
            HeadlessWidgetRuntimePool.invalidateForLocalWidget(context, widgetId)
            WidgetCraftAppWidgetProvider.updateAllForLocalWidget(context, widgetId, forceRerender = true)

            when (val res = HtmlWidgetSnapshotRenderer.requestPinToHomeScreen(context, widgetId, sizePreset)) {
                PinWidgetResult.PinnedRequested -> {
                    snackbarHostState.showSnackbar("Подтвердите добавление «$title» на главный экран")
                }
                PinWidgetResult.UnsupportedLauncher -> {
                    showLauncherHelpDialog = title
                }
                is PinWidgetResult.Failed -> {
                    snackbarHostState.showSnackbar(res.message)
                }
            }
        }
    }

    if (currentDestination != AppDestination.WIDGETS) {
        BackHandler {
            currentDestination = AppDestination.WIDGETS
        }
    }

    if (showThemeSheet) {
        MaterialThemeCustomizerSheet(
            themePrefs = themePrefs,
            onThemeModeChange = onThemeModeChange,
            onPaletteChange = onPaletteChange,
            onDismiss = { showThemeSheet = false }
        )
    }

    if (showAiSettingsSheet) {
        AiSettingsBottomSheet(
            currentConfig = aiConfig,
            testState = aiTestState,
            onTestConnection = viewModel::testAiConnection,
            onSaveConfig = { updated ->
                viewModel.saveAiConfig(updated) {
                    showAiSettingsSheet = false
                    scope.launch { snackbarHostState.showSnackbar("Настройки ИИ сохранены") }
                }
            },
            onDismiss = {
                viewModel.resetAiStates()
                showAiSettingsSheet = false
            }
        )
    }

    if (showGplDialog) {
        GplV3LicenseDialog(onDismiss = { showGplDialog = false })
    }

    if (showUpdateSheet) {
        GitHubUpdatesBottomSheet(
            updatePrefs = updatePrefs,
            updateStatus = updateStatus,
            onCheckNow = { autoCheck ->
                viewModel.saveUpdatePreferences(autoCheck)
                viewModel.checkForUpdatesNow()
            },
            onSaveSettings = viewModel::saveUpdatePreferences,
            onOpenUpdatePopup = { release ->
                showUpdateSheet = false
                viewModel.openUpdatePopup(release)
            },
            onDismiss = { showUpdateSheet = false }
        )
    }

    if (pendingUpdatePopup != null) {
        val release = pendingUpdatePopup!!
        UpdateAvailableDialog(
            release = release,
            currentVersion = BuildConfig.VERSION_NAME,
            downloadState = apkDownloadState,
            canInstallPackages = canInstallPackages,
            onDownload = {
                if (release.apkDownloadUrl != null) {
                    viewModel.startApkDownload(context, release)
                } else if (!openSafeGitHubUrl(context, release.htmlUrl)) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Не удалось открыть ссылку на релиз")
                    }
                }
            },
            onCancelDownload = viewModel::cancelApkDownload,
            onInstallApk = { apkPath -> triggerApkInstall(apkPath) },
            onOpenUrl = { url ->
                if (!openSafeGitHubUrl(context, url)) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Небезопасная или недоступная ссылка")
                    }
                }
            },
            onOpenReleasePage = {
                if (!openSafeGitHubUrl(context, release.htmlUrl)) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Не удалось открыть страницу релиза")
                    }
                }
            },
            onSkipVersion = {
                viewModel.skipUpdateVersion(release.tagName)
                scope.launch {
                    snackbarHostState.showSnackbar("Версия ${release.tagName} пропущена")
                }
            },
            onDismiss = viewModel::dismissUpdatePopup
        )
    }

    if (showLauncherHelpDialog != null) {
        val widgetTitle = showLauncherHelpDialog!!
        AlertDialog(
            onDismissRequest = { showLauncherHelpDialog = null },
            icon = { Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null) },
            title = { Text("Добавление вручную") },
            text = {
                Text(
                    "Ваш лаунчер не поддерживает автоматический запрос закрепления. Зажмите пустое место на главном экране → «Виджеты» → «WidgetCraft» и выберите «$widgetTitle»."
                )
            },
            confirmButton = {
                TextButton(onClick = { showLauncherHelpDialog = null }) {
                    Text("Понятно")
                }
            }
        )
    }

    if (fullscreenWidget != null) {
        val preview = fullscreenWidget!!
        FullscreenWidgetPreviewDialog(
            data = preview,
            appThemePrefs = themePrefs,
            onOpenAppScreen = { screen ->
                fullscreenWidget = null
                navigateByScreenRoute(screen)
            },
            onBridgeMessage = { key, value ->
                scope.launch {
                    snackbarHostState.showSnackbar("Виджет сохранил $key = $value")
                }
            },
            onEditInStudio = preview.project?.let { project ->
                {
                    fullscreenWidget = null
                    viewModel.openWidgetInStudio(project)
                    currentDestination = AppDestination.STUDIO
                }
            },
            onDismiss = { fullscreenWidget = null }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp
        val isImeVisible = WindowInsets.isImeVisible

        LaunchedEffect(currentDestination, isImeVisible) {
            if (currentDestination != AppDestination.WIDGETS || isImeVisible) {
                fabMenuExpanded = false
            }
        }

        BackHandler(enabled = fabMenuExpanded && currentDestination == AppDestination.WIDGETS) {
            fabMenuExpanded = false
        }

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "WidgetCraft",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = { showThemeSheet = true },
                            modifier = Modifier.testTag("theme_customizer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = "Настроить палитру Material You"
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showUpdateSheet = true },
                            modifier = Modifier.testTag("topbar_updates_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (updateStatus is AppUpdateUiState.Available) {
                                        Badge()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = "Обновления GitHub"
                                )
                            }
                        }
                        IconButton(
                            onClick = { showAiSettingsSheet = true },
                            modifier = Modifier.testTag("topbar_ai_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SmartToy,
                                contentDescription = "Настройки ИИ"
                            )
                        }
                        IconButton(
                            onClick = { showGplDialog = true },
                            modifier = Modifier.testTag("topbar_gpl_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "О программе и лицензия GPLv3"
                            )
                        }
                    }
                )
            },
            floatingActionButton = {
                if (currentDestination == AppDestination.WIDGETS && !isImeVisible) {
                    val fabRotation by animateFloatAsState(
                        targetValue = if (fabMenuExpanded) 45f else 0f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "fab_rotation"
                    )
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AnimatedVisibility(
                            visible = fabMenuExpanded,
                            enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                initialScale = 0.88f
                            ),
                            exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) + scaleOut(
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                targetScale = 0.88f
                            )
                        ) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ExtendedFloatingActionButton(
                                    onClick = {
                                        fabMenuExpanded = false
                                        importDocumentLauncher.launch(arrayOf("*/*"))
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.FileOpen,
                                            contentDescription = null
                                        )
                                    },
                                    text = { Text("Импорт из .wcr") },
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.testTag("fab_import_wcr")
                                )
                                ExtendedFloatingActionButton(
                                    onClick = {
                                        fabMenuExpanded = false
                                        viewModel.startNewWidget()
                                        currentDestination = AppDestination.STUDIO
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Code,
                                            contentDescription = null
                                        )
                                    },
                                    text = { Text("Создать виджет") },
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.testTag("fab_create_blank_widget")
                                )
                            }
                        }

                        FloatingActionButton(
                            onClick = { fabMenuExpanded = !fabMenuExpanded },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("fab_new_widget")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = if (fabMenuExpanded) {
                                    "Закрыть меню"
                                } else {
                                    "Создать или импортировать виджет"
                                },
                                modifier = Modifier.graphicsLayer { rotationZ = fabRotation }
                            )
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail && !isImeVisible) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            ) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentDestination) {
                        AppDestination.WIDGETS -> {
                            WidgetsScreen(
                                widgetsState = widgetsState,
                                searchQuery = searchQuery,
                                activeFilter = activeFilter,
                                onSearchChange = viewModel::setSearchQuery,
                                onFilterChange = viewModel::setDashboardFilter,
                                onCreateNew = {
                                    viewModel.startNewWidget()
                                    currentDestination = AppDestination.STUDIO
                                },
                                onOpenTemplates = {
                                    currentDestination = AppDestination.TEMPLATES
                                },
                                onOpenInStudio = { widget ->
                                    viewModel.openWidgetInStudio(widget)
                                    currentDestination = AppDestination.STUDIO
                                },
                                onFullscreenPreview = { widget ->
                                    fullscreenWidget = FullscreenWidgetData(
                                        title = widget.title,
                                        htmlCode = widget.htmlCode,
                                        cssCode = widget.cssCode,
                                        jsCode = widget.jsCode,
                                        phpCode = widget.phpCode,
                                        sizePreset = widget.resolvedSizePreset(),
                                        useMaterialTokens = widget.useMaterialTokens,
                                        paletteOverride = widget.paletteOverride,
                                        backgroundAlpha = widget.backgroundAlpha,
                                        backgroundColorHex = widget.backgroundColorHex,
                                        shadowElevationDp = widget.shadowElevationDp,
                                        phpAutoescape = widget.phpAutoescape,
                                        localWidgetId = widget.id,
                                        project = widget
                                    )
                                },
                                onToggleFavorite = { widget ->
                                    viewModel.toggleFavorite(widget) { err ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Ошибка: ${err.localizedMessage}")
                                        }
                                    }
                                },
                                onDuplicate = { widget ->
                                    viewModel.duplicateWidget(widget) { res ->
                                        scope.launch {
                                            res.onSuccess {
                                                snackbarHostState.showSnackbar("Копия виджета создана")
                                            }.onFailure { err ->
                                                snackbarHostState.showSnackbar("Ошибка: ${err.localizedMessage}")
                                            }
                                        }
                                    }
                                },
                                onDuplicateWithSize = { widget, targetPreset, adaptCss ->
                                    viewModel.duplicateWidgetWithSize(widget, targetPreset, adaptCss) { res ->
                                        scope.launch {
                                            res.onSuccess {
                                                snackbarHostState.showSnackbar("Создана копия ${targetPreset.label}")
                                            }.onFailure { err ->
                                                snackbarHostState.showSnackbar("Ошибка: ${err.localizedMessage}")
                                            }
                                        }
                                    }
                                },
                                onExportCollectionWcr = { widgets ->
                                    if (widgets.isNotEmpty()) {
                                        pendingCollectionExport = widgets
                                        exportCollectionLauncher.launch("widgetcraft_collection.wcr")
                                    }
                                },
                                appThemePrefs = themePrefs,
                                onExportWcr = { widget ->
                                    launchExportWcr(
                                        title = widget.title,
                                        description = widget.description,
                                        htmlCode = widget.htmlCode,
                                        cssCode = widget.cssCode,
                                        jsCode = widget.jsCode,
                                        phpCode = widget.phpCode,
                                        sizePreset = widget.resolvedSizePreset(),
                                        useMaterialTokens = widget.useMaterialTokens,
                                        refreshIntervalMillis = widget.resolvedRefreshIntervalMillis(),
                                        createdAtMillis = widget.createdAtMillis,
                                        paletteOverride = widget.paletteOverride,
                                        backgroundAlpha = widget.backgroundAlpha,
                                        backgroundColorHex = widget.backgroundColorHex,
                                        shadowElevationDp = widget.shadowElevationDp,
                                        phpAutoescape = widget.phpAutoescape
                                    )
                                },
                                onPinToHomeScreen = { widget ->
                                    pinSavedWidgetToHome(
                                        widgetId = widget.id,
                                        title = widget.title,
                                        htmlCode = widget.htmlCode,
                                        cssCode = widget.cssCode,
                                        jsCode = widget.jsCode,
                                        phpCode = widget.phpCode,
                                        sizePreset = widget.resolvedSizePreset(),
                                        useMaterialTokens = widget.useMaterialTokens,
                                        paletteOverride = widget.paletteOverride,
                                        backgroundAlpha = widget.backgroundAlpha,
                                        backgroundColorHex = widget.backgroundColorHex,
                                        shadowElevationDp = widget.shadowElevationDp,
                                        phpAutoescape = widget.phpAutoescape
                                    )
                                },
                                onDelete = { widget ->
                                    viewModel.deleteWidget(widget.id) { res ->
                                        scope.launch {
                                            res.onSuccess {
                                                WidgetStateStore.clearState(context, widget.id)
                                                WidgetBackgroundUpdateScheduler.syncScheduleAsync(context)
                                                snackbarHostState.showSnackbar("Виджет удалён")
                                            }.onFailure { err ->
                                                snackbarHostState.showSnackbar("Ошибка удаления: ${err.localizedMessage}")
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        AppDestination.STUDIO -> {
                            StudioScreen(
                                editorState = editorState,
                                aiConfig = aiConfig,
                                aiGenerationState = aiGenerationState,
                                onTitleChange = viewModel::updateTitle,
                                onDescriptionChange = viewModel::updateDescription,
                                onHtmlChange = viewModel::updateHtmlCode,
                                onCssChange = viewModel::updateCssCode,
                                onJsChange = viewModel::updateJsCode,
                                onPhpChange = viewModel::updatePhpCode,
                                onSizePresetChange = viewModel::updateSizePreset,
                                onRefreshIntervalMillisChange = viewModel::updateRefreshIntervalMillis,
                                onMaterialTokensChange = viewModel::updateUseMaterialTokens,
                                onFavoriteChange = viewModel::updateEditorFavorite,
                                onTabSelected = viewModel::selectCodeTab,
                                onToggleAutoRun = viewModel::toggleAutoRun,
                                onManualRun = viewModel::triggerManualRun,
                                onConsoleMessage = viewModel::appendConsoleLog,
                                onClearConsole = viewModel::clearConsole,
                                onInsertSnippet = viewModel::appendSnippetToActiveTab,
                                appThemePrefs = themePrefs,
                                onPaletteOverrideChange = viewModel::updatePaletteOverride,
                                onBackgroundAlphaChange = viewModel::updateBackgroundAlpha,
                                onBackgroundColorHexChange = viewModel::updateBackgroundColorHex,
                                onShadowElevationDpChange = viewModel::updateShadowElevationDp,
                                onPhpAutoescapeChange = viewModel::updatePhpAutoescape,
                                onUndo = viewModel::undo,
                                onRedo = viewModel::redo,
                                onSaveVersionSnapshot = viewModel::saveVersionSnapshot,
                                onRestoreVersionSnapshot = viewModel::restoreVersionSnapshot,
                                onOpenAppScreen = ::navigateByScreenRoute,
                                onBridgeMessage = { key, value ->
                                    viewModel.appendConsoleLog(
                                        com.example.model.ConsoleLevel.LOG,
                                        "[Bridge] $key = $value",
                                        0
                                    )
                                },
                                onFullHtmlCopiedFeedback = {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Полный HTML-документ скопирован")
                                    }
                                },
                                onSave = {
                                    viewModel.saveCurrentWidgetWithId { res ->
                                        scope.launch {
                                            res.onSuccess { savedId ->
                                                if (WidgetBindingStore.hasBindingsForWidget(context, savedId)) {
                                                    val effectivePalette = resolveEffectivePalette(
                                                        themePrefs.palette,
                                                        editorState.paletteOverride
                                                    )
                                                    val widgetColorScheme = resolveWidgetCraftColorScheme(
                                                        context = context,
                                                        themeMode = themePrefs.themeMode,
                                                        palette = effectivePalette
                                                    )
                                                    val isDarkNow = when (themePrefs.themeMode) {
                                                        ThemeMode.DARK -> true
                                                        ThemeMode.LIGHT -> false
                                                        ThemeMode.SYSTEM ->
                                                            (context.resources.configuration.uiMode and
                                                                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                                                                android.content.res.Configuration.UI_MODE_NIGHT_YES
                                                    }
                                                    HeadlessWidgetRuntimePool.invalidateForLocalWidget(context, savedId)
                                                    HtmlWidgetSnapshotRenderer.renderAndSaveSnapshot(
                                                        context = context,
                                                        localWidgetId = savedId,
                                                        htmlCode = editorState.htmlCode,
                                                        cssCode = editorState.cssCode,
                                                        jsCode = editorState.jsCode,
                                                        sizePreset = editorState.sizePreset,
                                                        useMaterialTokens = editorState.useMaterialTokens,
                                                        colorScheme = widgetColorScheme,
                                                        phpCode = editorState.phpCode,
                                                        widgetTitle = editorState.title,
                                                        backgroundAlpha = editorState.backgroundAlpha,
                                                        backgroundColorHex = editorState.backgroundColorHex,
                                                        shadowElevationDp = editorState.shadowElevationDp,
                                                        phpAutoescape = editorState.phpAutoescape,
                                                        paletteName = effectivePalette.name.lowercase(),
                                                        isDarkTheme = isDarkNow
                                                    )
                                                    WidgetCraftAppWidgetProvider.updateAllForLocalWidget(
                                                        context = context,
                                                        localWidgetId = savedId,
                                                        forceRerender = true
                                                    )
                                                }
                                                WidgetBackgroundUpdateScheduler.syncScheduleAsync(context)
                                                snackbarHostState.showSnackbar("Виджет сохранён на устройстве")
                                            }.onFailure { err ->
                                                snackbarHostState.showSnackbar(err.localizedMessage ?: "Ошибка сохранения")
                                            }
                                        }
                                    }
                                },
                                onExportWcr = {
                                    launchExportWcr(
                                        title = editorState.title,
                                        description = editorState.description,
                                        htmlCode = editorState.htmlCode,
                                        cssCode = editorState.cssCode,
                                        jsCode = editorState.jsCode,
                                        phpCode = editorState.phpCode,
                                        sizePreset = editorState.sizePreset,
                                        useMaterialTokens = editorState.useMaterialTokens,
                                        refreshIntervalMillis = editorState.refreshIntervalMillis,
                                        createdAtMillis = editorState.createdAtMillis,
                                        paletteOverride = editorState.paletteOverride,
                                        backgroundAlpha = editorState.backgroundAlpha,
                                        backgroundColorHex = editorState.backgroundColorHex,
                                        shadowElevationDp = editorState.shadowElevationDp,
                                        phpAutoescape = editorState.phpAutoescape
                                    )
                                },
                                onShareCode = {
                                    launchShare(
                                        title = editorState.title,
                                        description = editorState.description,
                                        htmlCode = editorState.htmlCode,
                                        cssCode = editorState.cssCode,
                                        jsCode = editorState.jsCode,
                                        phpCode = editorState.phpCode,
                                        sizePreset = editorState.sizePreset,
                                        useMaterialTokens = editorState.useMaterialTokens,
                                        refreshIntervalMillis = editorState.refreshIntervalMillis,
                                        createdAtMillis = editorState.createdAtMillis,
                                        paletteOverride = editorState.paletteOverride,
                                        backgroundAlpha = editorState.backgroundAlpha,
                                        backgroundColorHex = editorState.backgroundColorHex,
                                        shadowElevationDp = editorState.shadowElevationDp,
                                        phpAutoescape = editorState.phpAutoescape
                                    )
                                },
                                onPinToHomeScreen = {
                                    val needsSave = editorState.editingWidgetId == null || editorState.isDirty
                                    if (needsSave) {
                                        viewModel.saveCurrentWidgetWithId { res ->
                                            res.onSuccess { savedId ->
                                                pinSavedWidgetToHome(
                                                    widgetId = savedId,
                                                    title = editorState.title,
                                                    htmlCode = editorState.htmlCode,
                                                    cssCode = editorState.cssCode,
                                                    jsCode = editorState.jsCode,
                                                    phpCode = editorState.phpCode,
                                                    sizePreset = editorState.sizePreset,
                                                    useMaterialTokens = editorState.useMaterialTokens,
                                                    paletteOverride = editorState.paletteOverride,
                                                    backgroundAlpha = editorState.backgroundAlpha,
                                                    backgroundColorHex = editorState.backgroundColorHex,
                                                    shadowElevationDp = editorState.shadowElevationDp,
                                                    phpAutoescape = editorState.phpAutoescape
                                                )
                                            }.onFailure { err ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Сначала заполните название")
                                                }
                                            }
                                        }
                                    } else {
                                        val existingId = editorState.editingWidgetId ?: return@StudioScreen
                                        pinSavedWidgetToHome(
                                            widgetId = existingId,
                                            title = editorState.title,
                                            htmlCode = editorState.htmlCode,
                                            cssCode = editorState.cssCode,
                                            jsCode = editorState.jsCode,
                                            phpCode = editorState.phpCode,
                                            sizePreset = editorState.sizePreset,
                                            useMaterialTokens = editorState.useMaterialTokens,
                                            paletteOverride = editorState.paletteOverride,
                                            backgroundAlpha = editorState.backgroundAlpha,
                                            backgroundColorHex = editorState.backgroundColorHex,
                                            shadowElevationDp = editorState.shadowElevationDp,
                                            phpAutoescape = editorState.phpAutoescape
                                        )
                                    }
                                },
                                onFullscreenPreview = {
                                    fullscreenWidget = FullscreenWidgetData(
                                        title = editorState.title,
                                        htmlCode = editorState.htmlCode,
                                        cssCode = editorState.cssCode,
                                        jsCode = editorState.jsCode,
                                        phpCode = editorState.phpCode,
                                        sizePreset = editorState.sizePreset,
                                        useMaterialTokens = editorState.useMaterialTokens,
                                        paletteOverride = editorState.paletteOverride,
                                        backgroundAlpha = editorState.backgroundAlpha,
                                        backgroundColorHex = editorState.backgroundColorHex,
                                        shadowElevationDp = editorState.shadowElevationDp,
                                        phpAutoescape = editorState.phpAutoescape,
                                        localWidgetId = editorState.editingWidgetId ?: 0L
                                    )
                                },
                                onTokenCopiedFeedback = { token ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Токен $token скопирован")
                                    }
                                },
                                onGenerateWithAi = { prompt, modifyExisting, onSuccess ->
                                    viewModel.generateWidgetWithAi(prompt, modifyExisting) { title ->
                                        onSuccess()
                                        scope.launch {
                                            snackbarHostState.showSnackbar("ИИ обновил виджет «$title»")
                                        }
                                    }
                                },
                                onOpenAiSettings = {
                                    showAiSettingsSheet = true
                                },
                                onResetAiState = viewModel::resetAiStates
                            )
                        }

                        AppDestination.TEMPLATES -> {
                            TemplatesScreen(
                                onOpenTemplateInStudio = { template ->
                                    viewModel.openTemplateInStudio(template)
                                    currentDestination = AppDestination.STUDIO
                                },
                                onCloneTemplateToCloud = { template ->
                                    viewModel.cloneTemplateLocally(template) { res ->
                                        scope.launch {
                                            res.onSuccess {
                                                snackbarHostState.showSnackbar("Шаблон «${template.title}» добавлен в виджеты")
                                            }.onFailure { err ->
                                                snackbarHostState.showSnackbar("Ошибка: ${err.localizedMessage}")
                                            }
                                        }
                                    }
                                },
                                onPinTemplateToHomeScreen = { template ->
                                    viewModel.cloneTemplateLocally(template) { res ->
                                        res.onSuccess { newId ->
                                            pinSavedWidgetToHome(
                                                widgetId = newId,
                                                title = template.title,
                                                htmlCode = template.htmlCode,
                                                cssCode = template.cssCode,
                                                jsCode = template.jsCode,
                                                phpCode = template.phpCode,
                                                sizePreset = template.sizePreset,
                                                useMaterialTokens = true
                                            )
                                        }.onFailure { err ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Ошибка: ${err.localizedMessage}")
                                            }
                                        }
                                    }
                                },
                                onFullscreenTemplate = { template ->
                                    fullscreenWidget = FullscreenWidgetData(
                                        title = template.title,
                                        htmlCode = template.htmlCode,
                                        cssCode = template.cssCode,
                                        jsCode = template.jsCode,
                                        phpCode = template.phpCode,
                                        sizePreset = template.sizePreset,
                                        useMaterialTokens = true
                                    )
                                }
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = fabMenuExpanded && currentDestination == AppDestination.WIDGETS && !isImeVisible,
                enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(spring(stiffness = Spring.StiffnessMedium))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.24f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { fabMenuExpanded = false }
                        )
                )
            }
            }
        }
    }
}

private fun resolveArchiveTitleFallback(context: Context, uri: Uri): String {
    val displayName = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull() ?: uri.lastPathSegment
    return displayName
        ?.substringAfterLast('/')
        ?.replace(Regex("\\.(wcr|zip)$", RegexOption.IGNORE_CASE), "")
        ?.trim()
        .orEmpty()
        .ifBlank { "Импортированный виджет" }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiSettingsBottomSheet(
    currentConfig: AiProviderConfig,
    testState: AiTestUiState,
    onTestConnection: (AiProviderConfig) -> Unit,
    onSaveConfig: (AiProviderConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedPreset by remember(currentConfig) { mutableStateOf(currentConfig.preset) }
    var selectedFormat by remember(currentConfig) { mutableStateOf(currentConfig.apiFormat) }
    var baseUrl by remember(currentConfig) { mutableStateOf(currentConfig.baseUrl) }
    var model by remember(currentConfig) { mutableStateOf(currentConfig.model) }
    var apiKey by remember(currentConfig) { mutableStateOf(currentConfig.apiKey) }
    var showApiKey by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Подключение любой ИИ", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Выберите пресет или задайте любой OpenAI-совместимый URL, Gemini или Claude",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            Text("Быстрый пресет", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AiPreset.entries) { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = {
                            selectedPreset = preset
                            selectedFormat = preset.apiFormat
                            baseUrl = preset.defaultBaseUrl
                            model = preset.defaultModel
                        },
                        label = { Text(preset.displayName) },
                        modifier = Modifier.testTag("ai_preset_${preset.name.lowercase()}")
                    )
                }
            }

            Text("Протокол API", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val formats = AiApiFormat.entries
                formats.forEachIndexed { idx, format ->
                    SegmentedButton(
                        selected = selectedFormat == format,
                        onClick = { selectedFormat = format },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = formats.size)
                    ) {
                        Text(
                            text = when (format) {
                                AiApiFormat.OPENAI_COMPATIBLE -> "OpenAI API"
                                AiApiFormat.GEMINI -> "Gemini"
                                AiApiFormat.ANTHROPIC -> "Claude"
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                placeholder = { Text("https://api.openai.com/v1") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_base_url_input")
            )

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Модель") },
                placeholder = { Text("gpt-4o-mini / qwen2.5-coder / gemini-2.5-flash") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_model_input")
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = {
                    Text(if (selectedPreset.requiresApiKey) "API-ключ" else "API-ключ (необязательно)")
                },
                placeholder = { Text("sk-... или ключ провайдера") },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showApiKey = !showApiKey }) {
                        Icon(
                            imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showApiKey) "Скрыть ключ" else "Показать ключ"
                        )
                    }
                },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_key_input")
            )

            when (testState) {
                is AiTestUiState.Success -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = testState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                is AiTestUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = testState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                else -> Unit
            }

            val draftConfig = AiProviderConfig(
                preset = selectedPreset,
                apiFormat = selectedFormat,
                baseUrl = baseUrl,
                model = model,
                apiKey = apiKey
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { onTestConnection(draftConfig) },
                    enabled = testState !is AiTestUiState.Testing,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (testState is AiTestUiState.Testing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Проверить")
                    }
                }
                Button(
                    onClick = { onSaveConfig(draftConfig) },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_settings_save_button")
                ) {
                    Text("Сохранить")
                }
            }
        }
    }
}

@Composable
private fun GplV3LicenseDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val licenseText = remember(context) {
        runCatching {
            context.resources.openRawResource(R.raw.license_gplv3).bufferedReader().use { it.readText() }
        }.getOrElse {
            "GNU General Public License v3.0 (GPLv3)"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Gavel,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column {
                            Text("WidgetCraft · GPLv3", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Свободное ПО с открытым кодом",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Лицензия GNU General Public License v3.0",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Вы можете свободно запускать, изучать, изменять и распространять программу и её модификации под той же лицензией GPLv3. Поставляется «как есть» (AS IS), без гарантий.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Text(
                        text = licenseText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    )
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Понятно")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialThemeCustomizerSheet(
    themePrefs: ThemePreferences,
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (MaterialYouPalette) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Оформление Material You", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            Text("Режим темы", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = ThemeMode.entries
                modes.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = themePrefs.themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                    ) {
                        Text(mode.displayName)
                    }
                }
            }

            Text("Палитра акцентов", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MaterialYouPalette.entries) { palette ->
                    val swatchColor = when (palette) {
                        MaterialYouPalette.DYNAMIC -> MaterialTheme.colorScheme.primary
                        MaterialYouPalette.SAGE_TEAL -> Color(0xFF006A60)
                        MaterialYouPalette.TERRACOTTA -> Color(0xFF9C4227)
                        MaterialYouPalette.OCEAN_INDIGO -> Color(0xFF2B5EA7)
                        MaterialYouPalette.PLUM_BERRY -> Color(0xFF7B4888)
                    }
                    FilterChip(
                        selected = themePrefs.palette == palette,
                        onClick = { onPaletteChange(palette) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                        },
                        label = { Text(palette.displayName) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FullscreenWidgetPreviewDialog(
    data: FullscreenWidgetData,
    appThemePrefs: ThemePreferences,
    onOpenAppScreen: (String) -> Unit,
    onBridgeMessage: (String, String) -> Unit,
    onEditInStudio: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val effectivePalette = resolveEffectivePalette(appThemePrefs.palette, data.paletteOverride)
    val colorScheme = remember(context, appThemePrefs.themeMode, effectivePalette) {
        resolveWidgetCraftColorScheme(
            context = context,
            themeMode = appThemePrefs.themeMode,
            palette = effectivePalette
        )
    }
    val isDarkTheme = when (appThemePrefs.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val textScale = LocalDensity.current.fontScale.coerceIn(0.6f, 2.5f)
    var refreshRevision by remember(data) { mutableStateOf(1) }
    val widgetStateMap = remember(data.localWidgetId, refreshRevision) {
        if (data.localWidgetId > 0L) WidgetStateStore.loadState(context, data.localWidgetId) else emptyMap()
    }
    val htmlDoc = remember(data, colorScheme, textScale, isDarkTheme, widgetStateMap) {
        HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = data.htmlCode,
            cssCode = data.cssCode,
            jsCode = data.jsCode,
            phpCode = data.phpCode,
            useMaterialTokens = data.useMaterialTokens,
            colorScheme = colorScheme,
            widgetTitle = data.title,
            widgetSize = data.sizePreset.rawValue,
            textScale = textScale,
            backgroundAlpha = data.backgroundAlpha,
            backgroundColorHex = data.backgroundColorHex,
            shadowElevationDp = data.shadowElevationDp,
            phpAutoescape = data.phpAutoescape,
            widgetState = widgetStateMap,
            onPhpStateUpdated = { updated ->
                if (data.localWidgetId > 0L) {
                    WidgetStateStore.saveState(context, updated, localWidgetId = data.localWidgetId)
                }
            },
            enableMutationObserver = true,
            paletteName = effectivePalette.name.lowercase(),
            isDarkTheme = isDarkTheme
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = data.title.ifBlank { "Предпросмотр виджета" },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Интерактивный режим · ${data.sizePreset.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onEditInStudio != null) {
                            FilledTonalButton(
                                onClick = onEditInStudio,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("В студию")
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Закрыть предпросмотр")
                        }
                    }
                }

                WidgetAspectStage(
                    htmlDocument = htmlDoc,
                    runRevision = refreshRevision,
                    sizePreset = data.sizePreset,
                    cornerRadius = 28.dp,
                    interactive = true,
                    localWidgetId = data.localWidgetId,
                    paletteName = effectivePalette.name.lowercase(),
                    isDarkTheme = isDarkTheme,
                    textScale = textScale,
                    previewDescription = "Полноэкранный предпросмотр виджета ${data.title.ifBlank { "виджета" }}",
                    onRefreshRequested = { refreshRevision++ },
                    onOpenAppScreen = onOpenAppScreen,
                    onBridgeMessage = onBridgeMessage,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(8.dp)
                )
            }
        }
    }
}

private fun openSafeGitHubUrl(context: Context, url: String): Boolean {
    if (!GitHubUpdateChecker.isAllowedGitHubHttpsUrl(url)) return false
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

private fun formatIsoReleaseDate(iso: String): String {
    if (iso.isBlank()) return ""
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(iso) ?: return ""
        val out = SimpleDateFormat("dd.MM.yyyy", Locale("ru", "RU"))
        out.format(date)
    }.getOrDefault("")
}

@Composable
private fun UpdateAvailableDialog(
    release: GitHubReleaseInfo,
    currentVersion: String,
    downloadState: ApkDownloadState,
    canInstallPackages: Boolean,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenReleasePage: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit
) {
    val publishedDate = remember(release.publishedAtIso) { formatIsoReleaseDate(release.publishedAtIso) }
    val sizeLabel = remember(release.apkSizeBytes) { GitHubUpdateChecker.formatBytesLabel(release.apkSizeBytes) }
    val activeDownloadState = remember(downloadState, release.tagName) {
        when (downloadState) {
            is ApkDownloadState.Downloading ->
                if (downloadState.tagName == release.tagName) downloadState else ApkDownloadState.Idle
            is ApkDownloadState.ReadyToInstall ->
                if (downloadState.tagName == release.tagName) downloadState else ApkDownloadState.Idle
            is ApkDownloadState.Error ->
                if (downloadState.tagName == release.tagName) downloadState else ApkDownloadState.Idle
            ApkDownloadState.Idle -> ApkDownloadState.Idle
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("update_available_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.NewReleases,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Доступна новая версия",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    append("v${currentVersion.ifBlank { "1.0" }} → ${release.tagName}")
                                    if (publishedDate.isNotBlank()) append(" · $publishedDate")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                }

                if (release.releaseTitle.isNotBlank() && release.releaseTitle != release.tagName) {
                    Text(
                        text = release.releaseTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp, max = 215.dp)
                        .testTag("update_release_notes_container")
                ) {
                    ReleaseNotesMarkdown(
                        markdown = release.releaseNotes.ifBlank {
                            "Опубликован новый релиз в репозитории GitHub. Нажмите **Скачать APK**, чтобы установить обновление прямо в приложении."
                        },
                        onOpenUrl = onOpenUrl,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    )
                }

                when (val state = activeDownloadState) {
                    is ApkDownloadState.Downloading -> {
                        val total = state.totalBytes?.takeIf { it > 0L }
                        val progressFraction = total?.let {
                            (state.downloadedBytes.toFloat() / it.toFloat()).coerceIn(0f, 1f)
                        }
                        val downloadedLabel = GitHubUpdateChecker.formatBytesLabel(state.downloadedBytes) ?: "0 КБ"
                        val totalLabel = GitHubUpdateChecker.formatBytesLabel(total)

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_download_progress_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Скачивание ${state.fileName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (progressFraction != null) {
                                        Text(
                                            text = "${(progressFraction * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                if (progressFraction != null) {
                                    LinearProgressIndicator(
                                        progress = { progressFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                }
                                Text(
                                    text = if (totalLabel != null) {
                                        "$downloadedLabel из $totalLabel"
                                    } else {
                                        "Загружено: $downloadedLabel"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onCancelDownload,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_cancel_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Отменить загрузку")
                        }
                    }

                    is ApkDownloadState.ReadyToInstall -> {
                        val readySizeLabel = GitHubUpdateChecker.formatBytesLabel(state.fileSizeBytes) ?: sizeLabel
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_ready_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = buildString {
                                            append("APK загружен: ${state.fileName}")
                                            if (readySizeLabel != null) append(" · $readySizeLabel")
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                if (!canInstallPackages) {
                                    Text(
                                        text = "Нажмите кнопку ниже и разрешите установку обновлений из WidgetCraft в настройках Android.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { onInstallApk(state.apkFilePath) },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_install_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.InstallMobile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (canInstallPackages) "Установить обновление" else "Разрешить и установить")
                        }
                    }

                    is ApkDownloadState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        Button(
                            onClick = onDownload,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_retry_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Повторить загрузку")
                        }
                    }

                    ApkDownloadState.Idle -> {
                        if (!release.apkFileName.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = buildString {
                                            append(release.apkFileName)
                                            if (sizeLabel != null) append(" · $sizeLabel")
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onDownload,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (release.apkDownloadUrl != null) "Скачать APK в приложении" else "Открыть релиз")
                        }
                    }
                }

                if (release.apkDownloadUrl != null) {
                    FilledTonalButton(
                        onClick = onOpenReleasePage,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Страница релиза на GitHub")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onSkipVersion,
                        modifier = Modifier.testTag("update_skip_button")
                    ) {
                        Text("Пропустить версию")
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("update_later_button")
                    ) {
                        Text("Позже")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GitHubUpdatesBottomSheet(
    updatePrefs: UpdatePreferences,
    updateStatus: AppUpdateUiState,
    onCheckNow: (autoCheckOnLaunch: Boolean) -> Unit,
    onSaveSettings: (autoCheckOnLaunch: Boolean) -> Unit,
    onOpenUpdatePopup: (GitHubReleaseInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var autoCheck by remember(updatePrefs.autoCheckOnLaunch) { mutableStateOf(updatePrefs.autoCheckOnLaunch) }
    val configuredRepo = remember { GitHubUpdateChecker.normalizeRepoSlug(BuildConfig.GITHUB_REPOSITORY) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column {
                        Text("Обновления с GitHub", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Текущая версия: v${BuildConfig.VERSION_NAME} (сборка ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Проверять при запуске", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Показывать окно при выходе нового релиза",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoCheck,
                        onCheckedChange = { checked ->
                            autoCheck = checked
                            onSaveSettings(checked)
                        }
                    )
                }
            }

            when (updateStatus) {
                is AppUpdateUiState.Available -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Найдена новая версия: ${updateStatus.release.tagName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            FilledTonalButton(
                                onClick = { onOpenUpdatePopup(updateStatus.release) },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Показать детали и скачать")
                            }
                        }
                    }
                }

                is AppUpdateUiState.UpToDate -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (updateStatus.latestTag != null) {
                                    "Установлена актуальная версия (${updateStatus.latestTag})"
                                } else {
                                    "Опубликованных релизов пока нет"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                AppUpdateUiState.RepoNotConfigured -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Источник релизов задаётся при сборке приложения.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                is AppUpdateUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = updateStatus.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                else -> Unit
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Button(
                onClick = { onCheckNow(autoCheck) },
                enabled = updateStatus !is AppUpdateUiState.Checking && configuredRepo != null,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("check_updates_now_button")
            ) {
                if (updateStatus is AppUpdateUiState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Проверяем релизы…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Проверить обновления сейчас")
                }
            }
        }
    }
}
