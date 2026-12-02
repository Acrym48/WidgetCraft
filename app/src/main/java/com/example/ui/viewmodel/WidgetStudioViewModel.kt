package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AiPreferencesRepository
import com.example.data.AiWidgetService
import com.example.data.ApkDownloadState
import com.example.data.ApkUpdateDownloader
import com.example.data.GitHubReleaseInfo
import com.example.data.GitHubUpdateChecker
import com.example.data.ImportedWidgetArchive
import com.example.data.UpdateCheckResult
import com.example.data.UpdatePreferences
import com.example.data.UpdatePreferencesRepository
import com.example.data.WidgetRepository
import com.example.model.AiProviderConfig
import com.example.model.ConsoleEntry
import com.example.model.ConsoleLevel
import com.example.model.WidgetProject
import com.example.model.WidgetRefreshInterval
import com.example.model.WidgetSizePreset
import com.example.model.WidgetTemplate
import com.example.ui.editor.CssResizeAdapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiGenerationUiState {
    data object Idle : AiGenerationUiState
    data object Loading : AiGenerationUiState
    data class Error(val message: String) : AiGenerationUiState
}

sealed interface AiTestUiState {
    data object Idle : AiTestUiState
    data object Testing : AiTestUiState
    data class Success(val message: String) : AiTestUiState
    data class Error(val message: String) : AiTestUiState
}

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class Available(
        val release: GitHubReleaseInfo,
        val currentVersion: String
    ) : AppUpdateUiState
    data class UpToDate(
        val currentVersion: String,
        val latestTag: String?
    ) : AppUpdateUiState
    data object RepoNotConfigured : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

enum class StudioCodeTab(val label: String) {
    HTML("HTML"),
    CSS("CSS"),
    JS("JS"),
    PHP("PHP"),
    SETTINGS("Опции")
}

enum class DashboardFilter(val label: String) {
    ALL("Все"),
    FAVORITES("Избранные"),
    TWO_BY_TWO("2×2"),
    FOUR_BY_TWO("4×2"),
    FOUR_BY_FOUR("4×4")
}

private val DEFAULT_HTML = """
<div class="widget-card">
  <div class="badge">Material You</div>
  <div class="counter" id="count">0</div>
  <button class="action" id="tapBtn">Нажми меня</button>
</div>
""".trimIndent()

private val DEFAULT_CSS = """
.widget-card {
  width: 100%;
  height: 100%;
  background: var(--md-primary-container);
  color: var(--md-on-primary-container);
  border-radius: 26px;
  padding: clamp(8px, 6.5vmin, 16px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  gap: clamp(4px, 2vmin, 8px);
}
.badge {
  flex-shrink: 0;
  background: var(--md-surface);
  color: var(--md-primary);
  font-size: clamp(10px, 6vmin, 12px);
  font-weight: 700;
  padding: clamp(3px, 2vmin, 4px) clamp(8px, 5vmin, 12px);
  border-radius: 999px;
}
.counter {
  font-size: clamp(24px, 22vmin, 42px);
  font-weight: 800;
  line-height: 1;
  font-variant-numeric: tabular-nums;
}
.action {
  flex-shrink: 0;
  width: 100%;
  border: none;
  border-radius: 999px;
  padding: clamp(7px, 4.5vmin, 10px) 12px;
  background: var(--md-primary);
  color: var(--md-on-primary);
  font-size: clamp(11px, 6.5vmin, 14px);
  font-weight: 700;
  cursor: pointer;
}
""".trimIndent()

private val DEFAULT_JS = """
let taps = 0;
const countEl = document.getElementById('count');
document.getElementById('tapBtn').addEventListener('click', () => {
  taps++;
  countEl.textContent = taps;
  console.log('Нажатий:', taps);
});
""".trimIndent()

data class EditorVersionSnapshot(
    val id: Long,
    val timestampMillis: Long,
    val label: String,
    val title: String,
    val description: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String,
    val phpCode: String,
    val sizePreset: WidgetSizePreset,
    val useMaterialTokens: Boolean,
    val refreshIntervalMillis: Long,
    val paletteOverride: String,
    val backgroundAlpha: Float,
    val backgroundColorHex: String,
    val shadowElevationDp: Float,
    val phpAutoescape: Boolean
)

data class EditorDraftState(
    val editingWidgetId: Long? = null,
    val title: String = "Мой виджет",
    val description: String = "Интерактивный виджет Material You",
    val htmlCode: String = DEFAULT_HTML,
    val cssCode: String = DEFAULT_CSS,
    val jsCode: String = DEFAULT_JS,
    val phpCode: String = "",
    val sizePreset: WidgetSizePreset = WidgetSizePreset.TWO_BY_TWO,
    val favorite: Boolean = false,
    val useMaterialTokens: Boolean = true,
    val refreshIntervalMillis: Long = 0L,
    val paletteOverride: String = "",
    val backgroundAlpha: Float = 1.0f,
    val backgroundColorHex: String = "",
    val shadowElevationDp: Float = 0.0f,
    val phpAutoescape: Boolean = true,
    val activeTab: StudioCodeTab = StudioCodeTab.HTML,
    val autoRun: Boolean = true,
    val runRevision: Int = 1,
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val consoleLogs: List<ConsoleEntry> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val versionHistory: List<EditorVersionSnapshot> = emptyList()
)

class WidgetStudioViewModel(
    private val repository: WidgetRepository,
    private val aiPreferencesRepository: AiPreferencesRepository,
    private val aiWidgetService: AiWidgetService,
    private val updatePreferencesRepository: UpdatePreferencesRepository
) : ViewModel() {

    val widgetsState: StateFlow<UiState<List<WidgetProject>>> =
        repository.observeWidgets()
            .map<List<WidgetProject>, UiState<List<WidgetProject>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing local widgets", error)
                emit(UiState.Error(error.message ?: "Не удалось загрузить виджеты"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val aiConfig: StateFlow<AiProviderConfig> =
        aiPreferencesRepository.configFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = AiProviderConfig()
            )

    val updatePrefs: StateFlow<UpdatePreferences> =
        updatePreferencesRepository.preferencesFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UpdatePreferences()
            )

    private val _aiGenerationState = MutableStateFlow<AiGenerationUiState>(AiGenerationUiState.Idle)
    val aiGenerationState: StateFlow<AiGenerationUiState> = _aiGenerationState.asStateFlow()

    private val _aiTestState = MutableStateFlow<AiTestUiState>(AiTestUiState.Idle)
    val aiTestState: StateFlow<AiTestUiState> = _aiTestState.asStateFlow()

    private val _updateStatus = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val updateStatus: StateFlow<AppUpdateUiState> = _updateStatus.asStateFlow()

    private val _showUpdatePopup = MutableStateFlow<GitHubReleaseInfo?>(null)
    val showUpdatePopup: StateFlow<GitHubReleaseInfo?> = _showUpdatePopup.asStateFlow()

    private val _apkDownloadState = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
    val apkDownloadState: StateFlow<ApkDownloadState> = _apkDownloadState.asStateFlow()

    private val _editorState = MutableStateFlow(EditorDraftState())
    val editorState: StateFlow<EditorDraftState> = _editorState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeFilter = MutableStateFlow(DashboardFilter.ALL)
    val activeFilter: StateFlow<DashboardFilter> = _activeFilter.asStateFlow()

    private var consoleIdSeq = 0L
    private var snapshotIdSeq = 0L
    private var hasAutoCheckedUpdates = false
    private var apkDownloadJob: Job? = null
    private val undoStack = ArrayDeque<EditorDraftState>()
    private val redoStack = ArrayDeque<EditorDraftState>()
    private var lastEditUndoPushMs = 0L

    private fun clearUndoRedoStacks() {
        undoStack.clear()
        redoStack.clear()
        lastEditUndoPushMs = 0L
    }

    private fun toVersionSnapshot(
        state: EditorDraftState,
        label: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): EditorVersionSnapshot {
        snapshotIdSeq += 1
        return EditorVersionSnapshot(
            id = snapshotIdSeq,
            timestampMillis = timestampMillis,
            label = label,
            title = state.title,
            description = state.description,
            htmlCode = state.htmlCode,
            cssCode = state.cssCode,
            jsCode = state.jsCode,
            phpCode = state.phpCode,
            sizePreset = state.sizePreset,
            useMaterialTokens = state.useMaterialTokens,
            refreshIntervalMillis = state.refreshIntervalMillis,
            paletteOverride = state.paletteOverride,
            backgroundAlpha = state.backgroundAlpha,
            backgroundColorHex = state.backgroundColorHex,
            shadowElevationDp = state.shadowElevationDp,
            phpAutoescape = state.phpAutoescape
        )
    }

    private fun applyDraftMutation(
        coalesceTyping: Boolean = false,
        versionLabel: String? = null,
        transform: (EditorDraftState) -> EditorDraftState
    ) {
        val current = _editorState.value
        val now = System.currentTimeMillis()
        val shouldPushUndo = !coalesceTyping ||
            undoStack.isEmpty() ||
            (now - lastEditUndoPushMs) >= UNDO_COALESCE_WINDOW_MS

        if (shouldPushUndo) {
            undoStack.addLast(current.copy(versionHistory = emptyList()))
            if (undoStack.size > MAX_UNDO_STEPS) {
                undoStack.removeFirst()
            }
            lastEditUndoPushMs = now
        }
        redoStack.clear()

        val mutated = transform(current)
        val nextHistory = if (versionLabel != null) {
            (listOf(toVersionSnapshot(mutated, versionLabel, now)) + current.versionHistory)
                .take(MAX_VERSION_HISTORY)
        } else {
            mutated.versionHistory
        }
        _editorState.value = mutated.copy(
            canUndo = undoStack.isNotEmpty(),
            canRedo = false,
            versionHistory = nextHistory
        )
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setDashboardFilter(filter: DashboardFilter) {
        _activeFilter.value = filter
    }

    fun startNewWidget() {
        clearUndoRedoStacks()
        val fresh = EditorDraftState(
            editingWidgetId = null,
            title = "Новый виджет",
            description = "Создан в WidgetCraft",
            htmlCode = DEFAULT_HTML,
            cssCode = DEFAULT_CSS,
            jsCode = DEFAULT_JS,
            phpCode = "",
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            favorite = false,
            useMaterialTokens = true,
            refreshIntervalMillis = 0L,
            activeTab = StudioCodeTab.HTML,
            autoRun = true,
            runRevision = _editorState.value.runRevision + 1,
            isDirty = true,
            consoleLogs = emptyList()
        )
        _editorState.value = fresh.copy(
            versionHistory = listOf(toVersionSnapshot(fresh, "Новый виджет"))
        )
    }

    fun openWidgetInStudio(widget: WidgetProject) {
        clearUndoRedoStacks()
        val opened = EditorDraftState(
            editingWidgetId = widget.id.takeIf { it > 0L },
            title = widget.title,
            description = widget.description,
            htmlCode = widget.htmlCode,
            cssCode = widget.cssCode,
            jsCode = widget.jsCode,
            phpCode = widget.phpCode,
            sizePreset = widget.resolvedSizePreset(),
            favorite = widget.favorite,
            useMaterialTokens = widget.useMaterialTokens,
            refreshIntervalMillis = widget.resolvedRefreshIntervalMillis(),
            paletteOverride = widget.paletteOverride,
            backgroundAlpha = widget.backgroundAlpha.coerceIn(0f, 1f),
            backgroundColorHex = widget.backgroundColorHex,
            shadowElevationDp = widget.shadowElevationDp.coerceIn(0f, 24f),
            phpAutoescape = widget.phpAutoescape,
            activeTab = StudioCodeTab.HTML,
            autoRun = _editorState.value.autoRun,
            runRevision = _editorState.value.runRevision + 1,
            isDirty = false,
            createdAtMillis = widget.createdAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
            consoleLogs = emptyList()
        )
        _editorState.value = opened.copy(
            versionHistory = listOf(toVersionSnapshot(opened, "Открыто в студии"))
        )
    }

    fun openTemplateInStudio(template: WidgetTemplate) {
        clearUndoRedoStacks()
        val opened = EditorDraftState(
            editingWidgetId = null,
            title = template.title,
            description = template.description,
            htmlCode = template.htmlCode,
            cssCode = template.cssCode,
            jsCode = template.jsCode,
            phpCode = template.phpCode,
            sizePreset = template.sizePreset,
            favorite = false,
            useMaterialTokens = true,
            refreshIntervalMillis = template.refreshInterval.millis,
            activeTab = if (template.phpCode.isNotBlank()) StudioCodeTab.PHP else StudioCodeTab.HTML,
            autoRun = true,
            runRevision = _editorState.value.runRevision + 1,
            isDirty = true,
            consoleLogs = emptyList()
        )
        _editorState.value = opened.copy(
            versionHistory = listOf(toVersionSnapshot(opened, "Шаблон: ${template.title}"))
        )
    }

    fun cloneTemplateLocally(
        template: WidgetTemplate,
        onResult: (Result<Long>) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.createWidget(
                title = template.title,
                description = template.description,
                htmlCode = template.htmlCode,
                cssCode = template.cssCode,
                jsCode = template.jsCode,
                sizePreset = template.sizePreset,
                favorite = false,
                useMaterialTokens = true,
                refreshIntervalMillis = template.refreshInterval.millis,
                phpCode = template.phpCode
            )
            onResult(result)
        }
    }

    fun duplicateWidget(
        widget: WidgetProject,
        onResult: (Result<Long>) -> Unit
    ) {
        viewModelScope.launch {
            val copyTitle = "${widget.title} (копия)".take(WidgetRepository.MAX_TITLE_LEN)
            val result = repository.createWidget(
                title = copyTitle,
                description = widget.description,
                htmlCode = widget.htmlCode,
                cssCode = widget.cssCode,
                jsCode = widget.jsCode,
                sizePreset = widget.resolvedSizePreset(),
                favorite = false,
                useMaterialTokens = widget.useMaterialTokens,
                refreshIntervalMillis = widget.resolvedRefreshIntervalMillis(),
                phpCode = widget.phpCode,
                paletteOverride = widget.paletteOverride,
                backgroundAlpha = widget.backgroundAlpha,
                backgroundColorHex = widget.backgroundColorHex,
                shadowElevationDp = widget.shadowElevationDp,
                phpAutoescape = widget.phpAutoescape
            )
            onResult(result)
        }
    }

    fun duplicateWidgetWithSize(
        widget: WidgetProject,
        targetPreset: WidgetSizePreset,
        adaptCss: Boolean,
        onResult: (Result<Long>) -> Unit
    ) {
        viewModelScope.launch {
            val sourcePreset = widget.resolvedSizePreset()
            val nextCss = if (adaptCss) {
                CssResizeAdapter.adaptCssForSizeChange(widget.cssCode, sourcePreset, targetPreset)
            } else {
                widget.cssCode
            }
            val copyTitle = "${widget.title} (${targetPreset.label})".take(WidgetRepository.MAX_TITLE_LEN)
            val result = repository.createWidget(
                title = copyTitle,
                description = widget.description,
                htmlCode = widget.htmlCode,
                cssCode = nextCss,
                jsCode = widget.jsCode,
                sizePreset = targetPreset,
                favorite = false,
                useMaterialTokens = widget.useMaterialTokens,
                refreshIntervalMillis = widget.resolvedRefreshIntervalMillis(),
                phpCode = widget.phpCode,
                paletteOverride = widget.paletteOverride,
                backgroundAlpha = widget.backgroundAlpha,
                backgroundColorHex = widget.backgroundColorHex,
                shadowElevationDp = widget.shadowElevationDp,
                phpAutoescape = widget.phpAutoescape
            )
            onResult(result)
        }
    }

    fun importWidgetFromArchive(
        archive: ImportedWidgetArchive,
        onResult: (Result<WidgetProject>) -> Unit
    ) {
        viewModelScope.launch {
            val createRes = repository.createWidget(
                title = archive.title,
                description = archive.description,
                htmlCode = archive.htmlCode,
                cssCode = archive.cssCode,
                jsCode = archive.jsCode,
                sizePreset = archive.sizePreset,
                favorite = false,
                useMaterialTokens = archive.useMaterialTokens,
                refreshIntervalMillis = archive.refreshIntervalMillis,
                createdAtMillis = archive.createdAtMillis,
                phpCode = archive.phpCode,
                paletteOverride = archive.paletteOverride,
                backgroundAlpha = archive.backgroundAlpha,
                backgroundColorHex = archive.backgroundColorHex,
                shadowElevationDp = archive.shadowElevationDp,
                phpAutoescape = archive.phpAutoescape
            )
            createRes.fold(
                onSuccess = { newId ->
                    val project = repository.getWidgetById(newId) ?: WidgetProject(
                        id = newId,
                        title = archive.title,
                        description = archive.description,
                        htmlCode = archive.htmlCode,
                        cssCode = archive.cssCode,
                        jsCode = archive.jsCode,
                        phpCode = archive.phpCode,
                        sizePreset = archive.sizePreset.rawValue,
                        favorite = false,
                        useMaterialTokens = archive.useMaterialTokens,
                        refreshIntervalMinutes = (archive.refreshIntervalMillis / 60_000L).toInt(),
                        refreshIntervalSeconds = archive.refreshIntervalSeconds,
                        refreshIntervalMillis = archive.refreshIntervalMillis,
                        paletteOverride = archive.paletteOverride,
                        backgroundAlpha = archive.backgroundAlpha,
                        backgroundColorHex = archive.backgroundColorHex,
                        shadowElevationDp = archive.shadowElevationDp,
                        phpAutoescape = archive.phpAutoescape,
                        createdAtMillis = archive.createdAtMillis,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    openWidgetInStudio(project)
                    onResult(Result.success(project))
                },
                onFailure = { error ->
                    onResult(Result.failure(error))
                }
            )
        }
    }

    fun importWidgetsFromCollection(
        archives: List<ImportedWidgetArchive>,
        onResult: (Result<List<WidgetProject>>) -> Unit
    ) {
        if (archives.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Коллекция .wcr пуста")))
            return
        }
        viewModelScope.launch {
            val savedProjects = mutableListOf<WidgetProject>()
            for (archive in archives) {
                val createRes = repository.createWidget(
                    title = archive.title,
                    description = archive.description,
                    htmlCode = archive.htmlCode,
                    cssCode = archive.cssCode,
                    jsCode = archive.jsCode,
                    sizePreset = archive.sizePreset,
                    favorite = false,
                    useMaterialTokens = archive.useMaterialTokens,
                    refreshIntervalMillis = archive.refreshIntervalMillis,
                    createdAtMillis = archive.createdAtMillis,
                    phpCode = archive.phpCode,
                    paletteOverride = archive.paletteOverride,
                    backgroundAlpha = archive.backgroundAlpha,
                    backgroundColorHex = archive.backgroundColorHex,
                    shadowElevationDp = archive.shadowElevationDp,
                    phpAutoescape = archive.phpAutoescape
                )
                createRes.onSuccess { newId ->
                    val loaded = repository.getWidgetById(newId)
                    if (loaded != null) {
                        savedProjects += loaded
                    }
                }
            }
            if (savedProjects.isEmpty()) {
                onResult(Result.failure(IllegalStateException("Не удалось сохранить виджеты из коллекции")))
            } else {
                if (savedProjects.size == 1) {
                    openWidgetInStudio(savedProjects.first())
                }
                onResult(Result.success(savedProjects))
            }
        }
    }

    fun updateTitle(value: String) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(title = value.take(WidgetRepository.MAX_TITLE_LEN), isDirty = true)
        }
    }

    fun updateDescription(value: String) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(description = value.take(WidgetRepository.MAX_DESC_LEN), isDirty = true)
        }
    }

    fun updateHtmlCode(value: String) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(htmlCode = value.take(WidgetRepository.MAX_CODE_LEN), isDirty = true)
        }
    }

    fun updateCssCode(value: String) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(cssCode = value.take(WidgetRepository.MAX_CODE_LEN), isDirty = true)
        }
    }

    fun updateJsCode(value: String) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(jsCode = value.take(WidgetRepository.MAX_CODE_LEN), isDirty = true)
        }
    }

    fun updatePhpCode(value: String) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(phpCode = value.take(WidgetRepository.MAX_CODE_LEN), isDirty = true)
        }
    }

    fun updateSizePreset(preset: WidgetSizePreset) {
        applyDraftMutation(versionLabel = "Размер ${preset.label}") {
            it.copy(sizePreset = preset, isDirty = true)
        }
    }

    fun updateRefreshIntervalMillis(millis: Long) {
        val safe = if (millis <= 0L) {
            0L
        } else {
            millis.coerceIn(WidgetRefreshInterval.MIN_CUSTOM_MILLIS, WidgetRefreshInterval.MAX_CUSTOM_MILLIS)
        }
        applyDraftMutation { it.copy(refreshIntervalMillis = safe, isDirty = true) }
    }

    fun updateUseMaterialTokens(enabled: Boolean) {
        applyDraftMutation {
            it.copy(
                useMaterialTokens = enabled,
                isDirty = true,
                runRevision = it.runRevision + 1
            )
        }
    }

    fun updateEditorFavorite(favorite: Boolean) {
        applyDraftMutation { it.copy(favorite = favorite, isDirty = true) }
    }

    fun updatePaletteOverride(paletteRaw: String) {
        applyDraftMutation(versionLabel = "Палитра виджета") {
            it.copy(
                paletteOverride = paletteRaw.trim(),
                isDirty = true,
                runRevision = it.runRevision + 1
            )
        }
    }

    fun updateBackgroundAlpha(alpha: Float) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(
                backgroundAlpha = alpha.coerceIn(0f, 1f),
                isDirty = true
            )
        }
    }

    fun updateBackgroundColorHex(hex: String) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(
                backgroundColorHex = hex.trim().take(16),
                isDirty = true
            )
        }
    }

    fun updateShadowElevationDp(dp: Float) {
        applyDraftMutation(coalesceTyping = true) {
            it.copy(
                shadowElevationDp = dp.coerceIn(0f, 24f),
                isDirty = true
            )
        }
    }

    fun updatePhpAutoescape(enabled: Boolean) {
        applyDraftMutation(versionLabel = if (enabled) "Autoescape вкл" else "Autoescape выкл") {
            it.copy(
                phpAutoescape = enabled,
                isDirty = true,
                runRevision = it.runRevision + 1
            )
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        val current = _editorState.value
        redoStack.addLast(current.copy(versionHistory = emptyList()))
        _editorState.value = prev.copy(
            activeTab = current.activeTab,
            runRevision = current.runRevision + 1,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            versionHistory = current.versionHistory
        )
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        val current = _editorState.value
        undoStack.addLast(current.copy(versionHistory = emptyList()))
        _editorState.value = next.copy(
            activeTab = current.activeTab,
            runRevision = current.runRevision + 1,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            versionHistory = current.versionHistory
        )
    }

    fun saveVersionSnapshot(label: String = "Контрольная точка") {
        _editorState.update { state ->
            val snap = toVersionSnapshot(state, label)
            state.copy(
                versionHistory = (listOf(snap) + state.versionHistory).take(MAX_VERSION_HISTORY)
            )
        }
    }

    fun restoreVersionSnapshot(snapshotId: Long) {
        val current = _editorState.value
        val target = current.versionHistory.firstOrNull { it.id == snapshotId } ?: return
        applyDraftMutation(versionLabel = "Откат: ${target.label}") { state ->
            state.copy(
                title = target.title,
                description = target.description,
                htmlCode = target.htmlCode,
                cssCode = target.cssCode,
                jsCode = target.jsCode,
                phpCode = target.phpCode,
                sizePreset = target.sizePreset,
                useMaterialTokens = target.useMaterialTokens,
                refreshIntervalMillis = target.refreshIntervalMillis,
                paletteOverride = target.paletteOverride,
                backgroundAlpha = target.backgroundAlpha,
                backgroundColorHex = target.backgroundColorHex,
                shadowElevationDp = target.shadowElevationDp,
                phpAutoescape = target.phpAutoescape,
                isDirty = true,
                runRevision = state.runRevision + 1
            )
        }
    }

    fun selectCodeTab(tab: StudioCodeTab) {
        _editorState.update { state ->
            val withCheckpoint = if (state.isDirty && state.activeTab != tab) {
                val head = state.versionHistory.firstOrNull()
                val unchangedSinceHead = head != null &&
                    head.htmlCode == state.htmlCode &&
                    head.cssCode == state.cssCode &&
                    head.jsCode == state.jsCode &&
                    head.phpCode == state.phpCode
                if (unchangedSinceHead) {
                    state.versionHistory
                } else {
                    (listOf(toVersionSnapshot(state, "Вкладка ${state.activeTab.label}")) + state.versionHistory)
                        .take(MAX_VERSION_HISTORY)
                }
            } else {
                state.versionHistory
            }
            state.copy(activeTab = tab, versionHistory = withCheckpoint)
        }
    }

    fun toggleAutoRun() {
        _editorState.update {
            val next = !it.autoRun
            it.copy(autoRun = next, runRevision = if (next) it.runRevision + 1 else it.runRevision)
        }
    }

    fun triggerManualRun() {
        _editorState.update {
            it.copy(consoleLogs = emptyList(), runRevision = it.runRevision + 1)
        }
    }

    fun appendSnippetToActiveTab(snippet: String) {
        applyDraftMutation(versionLabel = "Сниппет ${_editorState.value.activeTab.label}") { state ->
            when (state.activeTab) {
                StudioCodeTab.HTML -> state.copy(
                    htmlCode = (state.htmlCode + snippet).take(WidgetRepository.MAX_CODE_LEN),
                    isDirty = true
                )
                StudioCodeTab.CSS -> state.copy(
                    cssCode = (state.cssCode + snippet).take(WidgetRepository.MAX_CODE_LEN),
                    isDirty = true
                )
                StudioCodeTab.JS -> state.copy(
                    jsCode = (state.jsCode + snippet).take(WidgetRepository.MAX_CODE_LEN),
                    isDirty = true
                )
                StudioCodeTab.PHP -> state.copy(
                    phpCode = (state.phpCode + snippet).take(WidgetRepository.MAX_CODE_LEN),
                    isDirty = true
                )
                StudioCodeTab.SETTINGS -> state
            }
        }
    }

    fun appendConsoleLog(level: ConsoleLevel, message: String, line: Int) {
        if (message.isBlank()) return
        consoleIdSeq += 1
        val entry = ConsoleEntry(
            id = consoleIdSeq,
            level = level,
            message = message,
            line = line
        )
        _editorState.update { state ->
            state.copy(consoleLogs = (state.consoleLogs + entry).takeLast(50))
        }
    }

    fun clearConsole() {
        _editorState.update { it.copy(consoleLogs = emptyList()) }
    }

    suspend fun getWidgetById(widgetId: Long): WidgetProject? =
        repository.getWidgetById(widgetId)

    fun saveCurrentWidget(onResult: (Result<Unit>) -> Unit) {
        saveCurrentWidgetWithId { res ->
            onResult(res.map { Unit })
        }
    }

    fun saveCurrentWidgetWithId(onResult: (Result<Long>) -> Unit) {
        val current = _editorState.value
        if (current.isSaving) return
        val cleanTitle = current.title.trim()
        if (cleanTitle.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Введите название виджета")))
            return
        }

        _editorState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val existingId = current.editingWidgetId
            if (existingId == null || existingId <= 0L) {
                val createRes = repository.createWidget(
                    title = cleanTitle,
                    description = current.description,
                    htmlCode = current.htmlCode,
                    cssCode = current.cssCode,
                    jsCode = current.jsCode,
                    sizePreset = current.sizePreset,
                    favorite = current.favorite,
                    useMaterialTokens = current.useMaterialTokens,
                    refreshIntervalMillis = current.refreshIntervalMillis,
                    phpCode = current.phpCode,
                    paletteOverride = current.paletteOverride,
                    backgroundAlpha = current.backgroundAlpha,
                    backgroundColorHex = current.backgroundColorHex,
                    shadowElevationDp = current.shadowElevationDp,
                    phpAutoescape = current.phpAutoescape
                )
                createRes.fold(
                    onSuccess = { newId ->
                        val savedWidget = repository.getWidgetById(newId)
                        _editorState.update {
                            val snap = toVersionSnapshot(it.copy(title = cleanTitle), "Сохранено")
                            it.copy(
                                editingWidgetId = newId,
                                title = cleanTitle,
                                isDirty = false,
                                isSaving = false,
                                createdAtMillis = savedWidget?.createdAtMillis?.takeIf { ts -> ts > 0L }
                                    ?: it.createdAtMillis,
                                versionHistory = (listOf(snap) + it.versionHistory).take(MAX_VERSION_HISTORY)
                            )
                        }
                        onResult(Result.success(newId))
                    },
                    onFailure = { error ->
                        _editorState.update { it.copy(isSaving = false) }
                        onResult(Result.failure(error))
                    }
                )
            } else {
                val updateRes = repository.updateWidget(
                    widgetId = existingId,
                    title = cleanTitle,
                    description = current.description,
                    htmlCode = current.htmlCode,
                    cssCode = current.cssCode,
                    jsCode = current.jsCode,
                    sizePreset = current.sizePreset,
                    favorite = current.favorite,
                    useMaterialTokens = current.useMaterialTokens,
                    refreshIntervalMillis = current.refreshIntervalMillis,
                    phpCode = current.phpCode,
                    paletteOverride = current.paletteOverride,
                    backgroundAlpha = current.backgroundAlpha,
                    backgroundColorHex = current.backgroundColorHex,
                    shadowElevationDp = current.shadowElevationDp,
                    phpAutoescape = current.phpAutoescape
                )
                updateRes.fold(
                    onSuccess = {
                        _editorState.update {
                            val snap = toVersionSnapshot(it.copy(title = cleanTitle), "Сохранено")
                            it.copy(
                                title = cleanTitle,
                                isDirty = false,
                                isSaving = false,
                                versionHistory = (listOf(snap) + it.versionHistory).take(MAX_VERSION_HISTORY)
                            )
                        }
                        onResult(Result.success(existingId))
                    },
                    onFailure = { error ->
                        _editorState.update { it.copy(isSaving = false) }
                        onResult(Result.failure(error))
                    }
                )
            }
        }
    }

    fun toggleFavorite(widget: WidgetProject, onError: (Throwable) -> Unit) {
        if (widget.id <= 0L) return
        viewModelScope.launch {
            val res = repository.toggleFavorite(widget.id, !widget.favorite)
            res.onFailure(onError)
        }
    }

    fun deleteWidget(widgetId: Long, onResult: (Result<Unit>) -> Unit) {
        if (widgetId <= 0L) return
        viewModelScope.launch {
            val res = repository.deleteWidget(widgetId)
            if (res.isSuccess && _editorState.value.editingWidgetId == widgetId) {
                _editorState.update { it.copy(editingWidgetId = null, isDirty = true) }
            }
            onResult(res)
        }
    }

    fun saveAiConfig(config: AiProviderConfig, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            aiPreferencesRepository.saveConfig(config)
            _aiTestState.value = AiTestUiState.Idle
            onSaved()
        }
    }

    fun resetAiStates() {
        _aiGenerationState.value = AiGenerationUiState.Idle
        _aiTestState.value = AiTestUiState.Idle
    }

    fun testAiConnection(config: AiProviderConfig) {
        _aiTestState.value = AiTestUiState.Testing
        viewModelScope.launch {
            val res = aiWidgetService.testConnection(config)
            _aiTestState.value = res.fold(
                onSuccess = { reply -> AiTestUiState.Success("Подключено ($reply)") },
                onFailure = { err -> AiTestUiState.Error(err.localizedMessage ?: "Ошибка подключения") }
            )
        }
    }

    fun generateWidgetWithAi(
        prompt: String,
        modifyExisting: Boolean,
        onGenerated: (String) -> Unit
    ) {
        val currentDraft = _editorState.value
        val activeConfig = aiConfig.value
        _aiGenerationState.value = AiGenerationUiState.Loading
        viewModelScope.launch {
            val res = aiWidgetService.generateWidget(
                config = activeConfig,
                userPrompt = prompt,
                currentTitle = currentDraft.title,
                currentHtml = currentDraft.htmlCode,
                currentCss = currentDraft.cssCode,
                currentJs = currentDraft.jsCode,
                modifyExisting = modifyExisting,
                currentPhp = currentDraft.phpCode
            )
            res.fold(
                onSuccess = { generated ->
                    applyDraftMutation(versionLabel = "ИИ: ${generated.title.ifBlank { "генерация" }}") { state ->
                        state.copy(
                            title = if (generated.title.isNotBlank()) generated.title else state.title,
                            description = if (generated.description.isNotBlank()) generated.description else state.description,
                            htmlCode = generated.htmlCode,
                            cssCode = generated.cssCode,
                            jsCode = generated.jsCode,
                            phpCode = generated.phpCode,
                            isDirty = true,
                            consoleLogs = emptyList(),
                            runRevision = state.runRevision + 1
                        )
                    }
                    _aiGenerationState.value = AiGenerationUiState.Idle
                    onGenerated(generated.title)
                },
                onFailure = { err ->
                    Log.e(TAG, "AI widget generation failed", err)
                    _aiGenerationState.value = AiGenerationUiState.Error(
                        err.localizedMessage ?: "Не удалось сгенерировать виджет"
                    )
                }
            )
        }
    }

    fun maybeAutoCheckUpdatesOnLaunch() {
        if (hasAutoCheckedUpdates) return
        hasAutoCheckedUpdates = true
        viewModelScope.launch {
            val prefs = updatePreferencesRepository.preferencesFlow.first()
            if (!prefs.autoCheckOnLaunch) return@launch
            val slug = GitHubUpdateChecker.normalizeRepoSlug(BuildConfig.GITHUB_REPOSITORY) ?: return@launch
            _updateStatus.value = AppUpdateUiState.Checking
            val result = GitHubUpdateChecker.checkForUpdates(slug, BuildConfig.VERSION_NAME)
            updatePreferencesRepository.recordCheckedNow()
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateStatus.value = AppUpdateUiState.Available(result.release, result.currentVersion)
                    if (!result.release.tagName.equals(prefs.skippedTag, ignoreCase = true)) {
                        _showUpdatePopup.value = result.release
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateStatus.value = AppUpdateUiState.UpToDate(result.currentVersion, result.latestTag)
                }
                UpdateCheckResult.RepoNotConfigured -> {
                    _updateStatus.value = AppUpdateUiState.RepoNotConfigured
                }
                is UpdateCheckResult.Error -> {
                    _updateStatus.value = AppUpdateUiState.Error(result.message)
                }
            }
        }
    }

    fun checkForUpdatesNow() {
        if (_updateStatus.value is AppUpdateUiState.Checking) return
        viewModelScope.launch {
            val normalizedSlug = GitHubUpdateChecker.normalizeRepoSlug(BuildConfig.GITHUB_REPOSITORY)
            if (normalizedSlug == null) {
                _updateStatus.value = AppUpdateUiState.RepoNotConfigured
                return@launch
            }
            _updateStatus.value = AppUpdateUiState.Checking
            val result = GitHubUpdateChecker.checkForUpdates(normalizedSlug, BuildConfig.VERSION_NAME)
            updatePreferencesRepository.recordCheckedNow()
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateStatus.value = AppUpdateUiState.Available(result.release, result.currentVersion)
                    _showUpdatePopup.value = result.release
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateStatus.value = AppUpdateUiState.UpToDate(result.currentVersion, result.latestTag)
                }
                UpdateCheckResult.RepoNotConfigured -> {
                    _updateStatus.value = AppUpdateUiState.RepoNotConfigured
                }
                is UpdateCheckResult.Error -> {
                    _updateStatus.value = AppUpdateUiState.Error(result.message)
                }
            }
        }
    }

    fun saveUpdatePreferences(autoCheckOnLaunch: Boolean) {
        viewModelScope.launch {
            updatePreferencesRepository.setAutoCheckOnLaunch(autoCheckOnLaunch)
        }
    }

    fun openUpdatePopup(release: GitHubReleaseInfo) {
        val currentState = _apkDownloadState.value
        val activeTag = when (currentState) {
            is ApkDownloadState.Downloading -> currentState.tagName
            is ApkDownloadState.ReadyToInstall -> currentState.tagName
            is ApkDownloadState.Error -> currentState.tagName
            ApkDownloadState.Idle -> null
        }
        if (activeTag != null && activeTag != release.tagName && currentState !is ApkDownloadState.Downloading) {
            _apkDownloadState.value = ApkDownloadState.Idle
        }
        _showUpdatePopup.value = release
    }

    fun dismissUpdatePopup() {
        _showUpdatePopup.value = null
    }

    fun skipUpdateVersion(tagName: String) {
        _showUpdatePopup.value = null
        cancelApkDownload()
        viewModelScope.launch {
            updatePreferencesRepository.setSkippedTag(tagName)
        }
    }

    fun startApkDownload(context: Context, release: GitHubReleaseInfo) {
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            _apkDownloadState.value = ApkDownloadState.Error(
                tagName = release.tagName,
                message = "В релизе ${release.tagName} не найден APK-файл для скачивания"
            )
            return
        }

        val current = _apkDownloadState.value
        if (current is ApkDownloadState.Downloading && current.tagName == release.tagName) {
            return
        }

        apkDownloadJob?.cancel()
        val appContext = context.applicationContext
        val displayFileName = release.apkFileName?.takeIf { it.isNotBlank() }
            ?: "WidgetCraft-${release.tagName}.apk"

        _apkDownloadState.value = ApkDownloadState.Downloading(
            tagName = release.tagName,
            fileName = displayFileName,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes
        )

        apkDownloadJob = viewModelScope.launch {
            try {
                val result = ApkUpdateDownloader.downloadReleaseApk(
                    context = appContext,
                    release = release,
                    onProgress = { downloaded, total ->
                        _apkDownloadState.value = ApkDownloadState.Downloading(
                            tagName = release.tagName,
                            fileName = displayFileName,
                            downloadedBytes = downloaded,
                            totalBytes = total
                        )
                    }
                )
                result.fold(
                    onSuccess = { apkFile ->
                        _apkDownloadState.value = ApkDownloadState.ReadyToInstall(
                            tagName = release.tagName,
                            fileName = apkFile.name,
                            apkFilePath = apkFile.absolutePath,
                            fileSizeBytes = apkFile.length()
                        )
                    },
                    onFailure = { err ->
                        Log.w(TAG, "APK download failed", err)
                        _apkDownloadState.value = ApkDownloadState.Error(
                            tagName = release.tagName,
                            message = err.localizedMessage ?: "Не удалось скачать APK"
                        )
                    }
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } finally {
                apkDownloadJob = null
            }
        }
    }

    fun cancelApkDownload() {
        apkDownloadJob?.cancel()
        apkDownloadJob = null
        _apkDownloadState.value = ApkDownloadState.Idle
    }

    private companion object {
        const val TAG = "WidgetStudioVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val MAX_UNDO_STEPS = 40
        const val MAX_VERSION_HISTORY = 25
        const val UNDO_COALESCE_WINDOW_MS = 700L
    }
}
