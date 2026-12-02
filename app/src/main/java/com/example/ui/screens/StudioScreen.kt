package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.WidgetRepository
import com.example.model.AiProviderConfig
import com.example.model.ConsoleEntry
import com.example.model.ConsoleLevel
import com.example.model.WidgetRefreshInterval
import com.example.model.WidgetSizePreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.colorSchemeToCssTokens
import com.example.ui.viewmodel.AiGenerationUiState
import com.example.ui.viewmodel.EditorDraftState
import com.example.ui.viewmodel.StudioCodeTab
import com.example.ui.webview.HtmlWidgetDocumentBuilder
import com.example.ui.webview.WidgetAspectStage
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    editorState: EditorDraftState,
    aiConfig: AiProviderConfig,
    aiGenerationState: AiGenerationUiState,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onHtmlChange: (String) -> Unit,
    onCssChange: (String) -> Unit,
    onJsChange: (String) -> Unit,
    onPhpChange: (String) -> Unit,
    onSizePresetChange: (WidgetSizePreset) -> Unit,
    onRefreshIntervalMillisChange: (Long) -> Unit,
    onMaterialTokensChange: (Boolean) -> Unit,
    onFavoriteChange: (Boolean) -> Unit,
    onTabSelected: (StudioCodeTab) -> Unit,
    onToggleAutoRun: () -> Unit,
    onManualRun: () -> Unit,
    onConsoleMessage: (ConsoleLevel, String, Int) -> Unit,
    onClearConsole: () -> Unit,
    onInsertSnippet: (String) -> Unit,
    onSave: () -> Unit,
    onExportWcr: () -> Unit,
    onShareCode: () -> Unit,
    onPinToHomeScreen: () -> Unit,
    onFullscreenPreview: () -> Unit,
    onTokenCopiedFeedback: (String) -> Unit,
    onGenerateWithAi: (prompt: String, modifyExisting: Boolean, onSuccess: () -> Unit) -> Unit,
    onOpenAiSettings: () -> Unit,
    onResetAiState: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    var renderedDocument by remember {
        mutableStateOf(
            HtmlWidgetDocumentBuilder.buildPreviewDocument(
                htmlCode = editorState.htmlCode,
                cssCode = editorState.cssCode,
                jsCode = editorState.jsCode,
                phpCode = editorState.phpCode,
                useMaterialTokens = editorState.useMaterialTokens,
                colorScheme = colorScheme,
                widgetTitle = editorState.title,
                widgetSize = editorState.sizePreset.rawValue
            )
        )
    }

    LaunchedEffect(
        editorState.htmlCode,
        editorState.cssCode,
        editorState.jsCode,
        editorState.phpCode,
        editorState.title,
        editorState.sizePreset,
        editorState.useMaterialTokens,
        editorState.autoRun,
        colorScheme
    ) {
        if (editorState.autoRun) {
            delay(320)
            renderedDocument = HtmlWidgetDocumentBuilder.buildPreviewDocument(
                htmlCode = editorState.htmlCode,
                cssCode = editorState.cssCode,
                jsCode = editorState.jsCode,
                phpCode = editorState.phpCode,
                useMaterialTokens = editorState.useMaterialTokens,
                colorScheme = colorScheme,
                widgetTitle = editorState.title,
                widgetSize = editorState.sizePreset.rawValue
            )
        }
    }

    LaunchedEffect(editorState.runRevision) {
        renderedDocument = HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = editorState.htmlCode,
            cssCode = editorState.cssCode,
            jsCode = editorState.jsCode,
            phpCode = editorState.phpCode,
            useMaterialTokens = editorState.useMaterialTokens,
            colorScheme = colorScheme,
            widgetTitle = editorState.title,
            widgetSize = editorState.sizePreset.rawValue
        )
    }

    var previewCollapsed by remember { mutableStateOf(false) }
    var showConsoleSheet by remember { mutableStateOf(false) }
    var showTokensSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }

    if (showConsoleSheet) {
        ConsoleBottomSheet(
            logs = editorState.consoleLogs,
            onClear = onClearConsole,
            onDismiss = { showConsoleSheet = false }
        )
    }

    if (showTokensSheet) {
        MaterialTokensBottomSheet(
            activeTab = editorState.activeTab,
            onInsertToken = { varExpr ->
                onInsertSnippet(varExpr)
                showTokensSheet = false
            },
            onCopied = onTokenCopiedFeedback,
            onDismiss = { showTokensSheet = false }
        )
    }

    if (showAiSheet) {
        AiAssistantBottomSheet(
            aiConfig = aiConfig,
            generationState = aiGenerationState,
            onGenerate = { prompt, modifyExisting ->
                onGenerateWithAi(prompt, modifyExisting) {
                    showAiSheet = false
                }
            },
            onOpenSettings = {
                showAiSheet = false
                onOpenAiSettings()
            },
            onDismiss = {
                onResetAiState()
                showAiSheet = false
            }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 840.dp
        val isImeVisible = WindowInsets.isImeVisible
        val showCompactPreview = !previewCollapsed && (!isImeVisible || maxHeight >= 800.dp)

        if (isWideLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioActionBar(
                        editorState = editorState,
                        previewCollapsed = false,
                        showCollapseButton = false,
                        onTogglePreview = {},
                        onManualRun = onManualRun,
                        onToggleAutoRun = onToggleAutoRun,
                        onOpenConsole = { showConsoleSheet = true },
                        onOpenTokens = { showTokensSheet = true },
                        onOpenAi = { showAiSheet = true },
                        onPinToHomeScreen = onPinToHomeScreen,
                        onFullscreen = onFullscreenPreview,
                        onExport = onExportWcr,
                        onSave = onSave
                    )
                    PreviewStageCard(
                        htmlDocument = renderedDocument,
                        runRevision = editorState.runRevision,
                        sizePreset = editorState.sizePreset,
                        title = editorState.title,
                        onConsoleMessage = onConsoleMessage,
                        modifier = Modifier.weight(1f)
                    )
                }

                CodeEditorPanel(
                    editorState = editorState,
                    onTitleChange = onTitleChange,
                    onDescriptionChange = onDescriptionChange,
                    onHtmlChange = onHtmlChange,
                    onCssChange = onCssChange,
                    onJsChange = onJsChange,
                    onPhpChange = onPhpChange,
                    onSizePresetChange = onSizePresetChange,
                    onRefreshIntervalMillisChange = onRefreshIntervalMillisChange,
                    onMaterialTokensChange = onMaterialTokensChange,
                    onFavoriteChange = onFavoriteChange,
                    onTabSelected = onTabSelected,
                    onInsertSnippet = onInsertSnippet,
                    onExportWcr = onExportWcr,
                    onShareCode = onShareCode,
                    onPinToHomeScreen = onPinToHomeScreen,
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(visible = showCompactPreview) {
                    PreviewStageCard(
                        htmlDocument = renderedDocument,
                        runRevision = editorState.runRevision,
                        sizePreset = editorState.sizePreset,
                        title = editorState.title,
                        onConsoleMessage = onConsoleMessage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                }

                StudioActionBar(
                    editorState = editorState,
                    previewCollapsed = previewCollapsed,
                    showCollapseButton = true,
                    onTogglePreview = { previewCollapsed = !previewCollapsed },
                    onManualRun = onManualRun,
                    onToggleAutoRun = onToggleAutoRun,
                    onOpenConsole = { showConsoleSheet = true },
                    onOpenTokens = { showTokensSheet = true },
                    onOpenAi = { showAiSheet = true },
                    onPinToHomeScreen = onPinToHomeScreen,
                    onFullscreen = onFullscreenPreview,
                    onExport = onExportWcr,
                    onSave = onSave
                )

                CodeEditorPanel(
                    editorState = editorState,
                    onTitleChange = onTitleChange,
                    onDescriptionChange = onDescriptionChange,
                    onHtmlChange = onHtmlChange,
                    onCssChange = onCssChange,
                    onJsChange = onJsChange,
                    onPhpChange = onPhpChange,
                    onSizePresetChange = onSizePresetChange,
                    onRefreshIntervalMillisChange = onRefreshIntervalMillisChange,
                    onMaterialTokensChange = onMaterialTokensChange,
                    onFavoriteChange = onFavoriteChange,
                    onTabSelected = onTabSelected,
                    onInsertSnippet = onInsertSnippet,
                    onExportWcr = onExportWcr,
                    onShareCode = onShareCode,
                    onPinToHomeScreen = onPinToHomeScreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PreviewStageCard(
    htmlDocument: String,
    runRevision: Int,
    sizePreset: WidgetSizePreset,
    title: String,
    onConsoleMessage: (ConsoleLevel, String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 22.dp.toPx()
                var x = step / 2
                while (x < size.width) {
                    var y = step / 2
                    while (y < size.height) {
                        drawCircle(color = dotColor, radius = 1.6.dp.toPx(), center = Offset(x, y))
                        y += step
                    }
                    x += step
                }
            }

            WidgetAspectStage(
                htmlDocument = htmlDocument,
                runRevision = runRevision,
                sizePreset = sizePreset,
                cornerRadius = 24.dp,
                interactive = true,
                onConsoleMessage = onConsoleMessage,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            )

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = "${title.ifBlank { "Без названия" }} · ${sizePreset.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioActionBar(
    editorState: EditorDraftState,
    previewCollapsed: Boolean,
    showCollapseButton: Boolean,
    onTogglePreview: () -> Unit,
    onManualRun: () -> Unit,
    onToggleAutoRun: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenTokens: () -> Unit,
    onOpenAi: () -> Unit,
    onPinToHomeScreen: () -> Unit,
    onFullscreen: () -> Unit,
    onExport: () -> Unit,
    onSave: () -> Unit
) {
    val errorCount = editorState.consoleLogs.count { it.level == ConsoleLevel.ERROR }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onManualRun,
                    modifier = Modifier.testTag("studio_run_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Запустить код"
                    )
                }

                if (showCollapseButton) {
                    FilledTonalIconButton(
                        onClick = onTogglePreview,
                        modifier = Modifier.testTag("studio_toggle_preview_button")
                    ) {
                        Icon(
                            imageVector = if (previewCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                            contentDescription = if (previewCollapsed) "Показать превью" else "Скрыть превью"
                        )
                    }
                }

                IconButton(onClick = onFullscreen) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = "Полноэкранный режим"
                    )
                }

                IconButton(
                    onClick = onExport,
                    modifier = Modifier.testTag("studio_export_wcr_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Экспорт в .wcr"
                    )
                }
            }

            Button(
                onClick = onSave,
                enabled = !editorState.isSaving,
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.testTag("studio_save_button")
            ) {
                if (editorState.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (editorState.isDirty || editorState.editingWidgetId == null) {
                            Icons.Rounded.Save
                        } else {
                            Icons.Rounded.Check
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (editorState.editingWidgetId == null) "Сохранить" else if (editorState.isDirty) "Обновить" else "Сохранено"
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                AssistChip(
                    onClick = onOpenAi,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("ИИ-ассистент") },
                    modifier = Modifier.testTag("studio_ai_button")
                )
            }
            item {
                AssistChip(
                    onClick = onPinToHomeScreen,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AddToHomeScreen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("На экран") },
                    modifier = Modifier.testTag("studio_pin_home_button")
                )
            }
            item {
                FilterChip(
                    selected = editorState.autoRun,
                    onClick = onToggleAutoRun,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Авто") }
                )
            }
            item {
                FilterChip(
                    selected = errorCount > 0,
                    onClick = onOpenConsole,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        val count = editorState.consoleLogs.size
                        Text(if (errorCount > 0) "Консоль ($errorCount ош.)" else if (count > 0) "Консоль ($count)" else "Консоль")
                    },
                    modifier = Modifier.testTag("studio_console_button")
                )
            }
            item {
                AssistChip(
                    onClick = onOpenTokens,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Токены MD3") },
                    modifier = Modifier.testTag("studio_tokens_button")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiAssistantBottomSheet(
    aiConfig: AiProviderConfig,
    generationState: AiGenerationUiState,
    onGenerate: (String, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var prompt by remember { mutableStateOf("") }
    var modifyExisting by remember { mutableStateOf(false) }

    val quickPrompts = listOf(
        "Виджет погоды с градиентом",
        "Трекер привычек с прогресс-баром",
        "Музыкальный мини-плеер",
        "Улучши дизайн и добавь анимацию"
    )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text("ИИ-генератор виджетов", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            Surface(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(18.dp),
                color = if (aiConfig.isReadyToUse()) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${aiConfig.preset.displayName} · ${aiConfig.model}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (aiConfig.isReadyToUse()) {
                                aiConfig.baseUrl
                            } else {
                                "Нажмите, чтобы указать API-ключ или локальный сервер (Ollama и др.)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Настройки ИИ"
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickPrompts) { suggestion ->
                    AssistChip(
                        onClick = {
                            prompt = suggestion
                            if (suggestion.contains("Улучши")) modifyExisting = true
                        },
                        label = { Text(suggestion) }
                    )
                }
            }

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Опишите виджет или правку") },
                placeholder = { Text("Например: сделай виджет курса валют с графиком и кнопкой обновления") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_prompt_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Изменить текущий код", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Передаёт текущие HTML, CSS, JS и PHP в контекст модели",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = modifyExisting,
                    onCheckedChange = { modifyExisting = it }
                )
            }

            if (generationState is AiGenerationUiState.Error) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = generationState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = { onGenerate(prompt, modifyExisting) },
                enabled = generationState !is AiGenerationUiState.Loading && prompt.isNotBlank(),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("ai_generate_submit_button")
            ) {
                if (generationState is AiGenerationUiState.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Генерация…")
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Сгенерировать в студию")
                }
            }
        }
    }
}

@Composable
private fun CodeEditorPanel(
    editorState: EditorDraftState,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onHtmlChange: (String) -> Unit,
    onCssChange: (String) -> Unit,
    onJsChange: (String) -> Unit,
    onPhpChange: (String) -> Unit,
    onSizePresetChange: (WidgetSizePreset) -> Unit,
    onRefreshIntervalMillisChange: (Long) -> Unit,
    onMaterialTokensChange: (Boolean) -> Unit,
    onFavoriteChange: (Boolean) -> Unit,
    onTabSelected: (StudioCodeTab) -> Unit,
    onInsertSnippet: (String) -> Unit,
    onExportWcr: () -> Unit,
    onShareCode: () -> Unit,
    onPinToHomeScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val tabs = StudioCodeTab.entries
                tabs.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = editorState.activeTab == tab,
                        onClick = { onTabSelected(tab) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        modifier = Modifier.testTag("studio_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }

            when (editorState.activeTab) {
                StudioCodeTab.HTML -> {
                    CodeEditorWorkspace(
                        code = editorState.htmlCode,
                        onCodeChange = onHtmlChange,
                        snippets = HTML_SNIPPETS,
                        onInsertSnippet = onInsertSnippet,
                        editorTag = "code_editor_html"
                    )
                }

                StudioCodeTab.CSS -> {
                    CodeEditorWorkspace(
                        code = editorState.cssCode,
                        onCodeChange = onCssChange,
                        snippets = CSS_SNIPPETS,
                        onInsertSnippet = onInsertSnippet,
                        editorTag = "code_editor_css"
                    )
                }

                StudioCodeTab.JS -> {
                    CodeEditorWorkspace(
                        code = editorState.jsCode,
                        onCodeChange = onJsChange,
                        snippets = JS_SNIPPETS,
                        onInsertSnippet = onInsertSnippet,
                        editorTag = "code_editor_js"
                    )
                }

                StudioCodeTab.PHP -> {
                    CodeEditorWorkspace(
                        code = editorState.phpCode,
                        onCodeChange = onPhpChange,
                        snippets = PHP_SNIPPETS,
                        onInsertSnippet = onInsertSnippet,
                        editorTag = "code_editor_php"
                    )
                }

                StudioCodeTab.SETTINGS -> {
                    WidgetSettingsPane(
                        editorState = editorState,
                        onTitleChange = onTitleChange,
                        onDescriptionChange = onDescriptionChange,
                        onSizePresetChange = onSizePresetChange,
                        onRefreshIntervalMillisChange = onRefreshIntervalMillisChange,
                        onMaterialTokensChange = onMaterialTokensChange,
                        onFavoriteChange = onFavoriteChange,
                        onExportWcr = onExportWcr,
                        onShareCode = onShareCode,
                        onPinToHomeScreen = onPinToHomeScreen
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeEditorWorkspace(
    code: String,
    onCodeChange: (String) -> Unit,
    snippets: List<Pair<String, String>>,
    onInsertSnippet: (String) -> Unit,
    editorTag: String
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(snippets) { (label, payload) ->
                Surface(
                    onClick = { onInsertSnippet(payload) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        val vScroll = rememberScrollState()
        val hScroll = rememberScrollState()
        val linesCount = remember(code) { maxOf(1, code.count { it == '\n' } + 1) }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(vScroll)
                    .padding(12.dp)
            ) {
                val gutterText = remember(linesCount) {
                    (1..linesCount).joinToString("\n")
                }
                Text(
                    text = gutterText,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.padding(end = 10.dp)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(hScroll)
                ) {
                    BasicTextField(
                        value = code,
                        onValueChange = onCodeChange,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 160.dp)
                            .testTag(editorTag)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Строк: $linesCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${code.length} / ${WidgetRepository.MAX_CODE_LEN}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WidgetSettingsPane(
    editorState: EditorDraftState,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onSizePresetChange: (WidgetSizePreset) -> Unit,
    onRefreshIntervalMillisChange: (Long) -> Unit,
    onMaterialTokensChange: (Boolean) -> Unit,
    onFavoriteChange: (Boolean) -> Unit,
    onExportWcr: () -> Unit,
    onShareCode: () -> Unit,
    onPinToHomeScreen: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        OutlinedTextField(
            value = editorState.title,
            onValueChange = onTitleChange,
            label = { Text("Название виджета") },
            singleLine = true,
            supportingText = { Text("${editorState.title.length}/${WidgetRepository.MAX_TITLE_LEN}") },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_title_input")
        )

        OutlinedTextField(
            value = editorState.description,
            onValueChange = onDescriptionChange,
            label = { Text("Описание") },
            maxLines = 3,
            supportingText = { Text("${editorState.description.length}/${WidgetRepository.MAX_DESC_LEN}") },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_desc_input")
        )

        Text(
            text = "Размер сетки виджета",
            style = MaterialTheme.typography.titleSmall
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(WidgetSizePreset.entries) { preset ->
                FilterChip(
                    selected = editorState.sizePreset == preset,
                    onClick = { onSizePresetChange(preset) },
                    label = { Text(preset.label) }
                )
            }
        }

        val isCustomRefresh = remember(editorState.refreshIntervalMillis) {
            editorState.refreshIntervalMillis > 0L &&
                WidgetRefreshInterval.findPresetOrNull(editorState.refreshIntervalMillis) == null
        }
        var customRefreshExpanded by remember(editorState.editingWidgetId) {
            mutableStateOf(isCustomRefresh)
        }
        var customSecondsInput by remember(editorState.editingWidgetId) {
            mutableStateOf(
                if (isCustomRefresh) {
                    WidgetRefreshInterval.formatSecondsValue(editorState.refreshIntervalMillis)
                } else {
                    ""
                }
            )
        }
        LaunchedEffect(isCustomRefresh, editorState.refreshIntervalMillis) {
            if (isCustomRefresh) {
                customRefreshExpanded = true
                val parsedCurrent = WidgetRefreshInterval.parseSecondsInputToMillis(customSecondsInput)
                if (parsedCurrent != editorState.refreshIntervalMillis) {
                    customSecondsInput = WidgetRefreshInterval.formatSecondsValue(editorState.refreshIntervalMillis)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Фоновое обновление",
                style = MaterialTheme.typography.titleSmall
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WidgetRefreshInterval.entries) { interval ->
                    FilterChip(
                        selected = !customRefreshExpanded && editorState.refreshIntervalMillis == interval.millis,
                        onClick = {
                            customRefreshExpanded = false
                            onRefreshIntervalMillisChange(interval.millis)
                        },
                        label = { Text(interval.label) },
                        modifier = Modifier.testTag("settings_refresh_${interval.millis}")
                    )
                }
                item {
                    FilterChip(
                        selected = customRefreshExpanded || isCustomRefresh,
                        onClick = {
                            customRefreshExpanded = true
                            val currentMs = editorState.refreshIntervalMillis
                            val initialMs = if (currentMs >= WidgetRefreshInterval.MIN_CUSTOM_MILLIS) currentMs else 500L
                            customSecondsInput = WidgetRefreshInterval.formatSecondsValue(initialMs)
                            if (currentMs < WidgetRefreshInterval.MIN_CUSTOM_MILLIS) {
                                onRefreshIntervalMillisChange(initialMs)
                            }
                        },
                        label = { Text("Своё (сек)") },
                        modifier = Modifier.testTag("settings_refresh_custom")
                    )
                }
            }
            if (customRefreshExpanded || isCustomRefresh) {
                val parsedInputMillis = WidgetRefreshInterval.parseSecondsInputToMillis(customSecondsInput)
                val showMinWarning = customSecondsInput.isNotBlank() && parsedInputMillis == null
                OutlinedTextField(
                    value = customSecondsInput,
                    onValueChange = { raw ->
                        val sanitized = buildString {
                            var hasDot = false
                            for (ch in raw.take(8)) {
                                if (ch.isDigit()) {
                                    append(ch)
                                } else if ((ch == '.' || ch == ',') && !hasDot) {
                                    append('.')
                                    hasDot = true
                                }
                            }
                        }
                        customSecondsInput = sanitized
                        val parsedMs = WidgetRefreshInterval.parseSecondsInputToMillis(sanitized)
                        if (parsedMs != null) {
                            onRefreshIntervalMillisChange(parsedMs)
                        }
                    },
                    label = { Text("Интервал в секундах (0.5–${WidgetRefreshInterval.MAX_CUSTOM_SECONDS})") },
                    suffix = { Text("сек") },
                    singleLine = true,
                    isError = showMinWarning,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = {
                        Text(
                            if (showMinWarning) {
                                "Минимум 0.5 сек · сейчас: ${WidgetRefreshInterval.formatLabel(editorState.refreshIntervalMillis)}"
                            } else {
                                "Текущее значение: ${WidgetRefreshInterval.formatLabel(editorState.refreshIntervalMillis)}"
                            }
                        )
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_refresh_custom_input")
                )
            }
            Text(
                text = "Интервалы от 0.5 сек работают при включённом экране. Для часов и живых виджетов задайте в JS window.onWidgetUpdate = fn.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Токены Material You (--md-*)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Автоматически передаёт системную палитру в CSS",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = editorState.useMaterialTokens,
                        onCheckedChange = onMaterialTokensChange
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("В избранном", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Закрепить виджет в быстром фильтре",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = editorState.favorite,
                        onCheckedChange = onFavoriteChange
                    )
                }
            }
        }

        Button(
            onClick = onPinToHomeScreen,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_pin_home_button")
        ) {
            Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Добавить на главный экран")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onExportWcr,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_export_wcr_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Экспорт .wcr")
            }
            FilledTonalButton(
                onClick = onShareCode,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Поделиться")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConsoleBottomSheet(
    logs: List<ConsoleEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Консоль JS и PHP", style = MaterialTheme.typography.titleLarge)
                Row {
                    TextButton(onClick = onClear) {
                        Icon(Icons.Rounded.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Очистить")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                }
            }

            if (logs.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Пока нет сообщений. Используйте console.log(...) в JS или error_log(...) в PHP.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(280.dp)
                ) {
                    items(logs, key = { it.id }) { entry ->
                        val bg = when (entry.level) {
                            ConsoleLevel.ERROR -> MaterialTheme.colorScheme.errorContainer
                            ConsoleLevel.WARN -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        }
                        val fg = when (entry.level) {
                            ConsoleLevel.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                            ConsoleLevel.WARN -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "[${entry.level.name}] ${entry.message}" + if (entry.line > 0) " (строка ${entry.line})" else "",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = fg,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialTokensBottomSheet(
    activeTab: StudioCodeTab,
    onInsertToken: (String) -> Unit,
    onCopied: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val tokens = remember(colorScheme) { colorSchemeToCssTokens(colorScheme).entries.toList() }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("CSS-токены Material You", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Нажмите на токен, чтобы скопировать var(...) или вставить в редактор",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(340.dp)
            ) {
                items(tokens, key = { it.key }) { (tokenName, hexValue) ->
                    val parsedColor = remember(hexValue) {
                        androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hexValue))
                    }
                    Surface(
                        onClick = {
                            val cssVar = "var($tokenName)"
                            clipboard.setText(AnnotatedString(cssVar))
                            if (activeTab == StudioCodeTab.CSS || activeTab == StudioCodeTab.HTML || activeTab == StudioCodeTab.PHP) {
                                onInsertToken(cssVar)
                            }
                            onCopied(cssVar)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(parsedColor)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tokenName,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                                Text(
                                    text = hexValue,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "var(...)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

private val HTML_SNIPPETS = listOf(
    "<div>" to "\n<div class=\"box\"></div>",
    "<button>" to "\n<button class=\"btn\">Кнопка</button>",
    "id=\"\"" to " id=\"item\"",
    "class=\"\"" to " class=\"card\"",
    "<svg>" to "\n<svg viewBox=\"0 0 100 100\"></svg>"
)

private val CSS_SNIPPETS = listOf(
    "var(--md-primary)" to "var(--md-primary)",
    "var(--md-primary-container)" to "var(--md-primary-container)",
    "flex" to "\ndisplay: flex;\nalign-items: center;\njustify-content: center;",
    "radius" to "\nborder-radius: 24px;"
)

private val JS_SNIPPETS = listOf(
    "getById" to "\ndocument.getElementById('')",
    "onClick" to "\n.addEventListener('click', () => {\n  \n});",
    "setInterval" to "\nsetInterval(() => {\n  \n}, 1000);",
    "console.log" to "\nconsole.log('');"
)

private val PHP_SNIPPETS = listOf(
    "<?php ?>" to "<?php\n\n?>",
    "<?= ?>" to "<?= \$value ?>",
    "echo" to "\necho \"\";",
    "date('H:i')" to "date('H:i')",
    "foreach" to "\nforeach (\$items as \$item) {\n  echo htmlspecialchars(\$item);\n}"
)
