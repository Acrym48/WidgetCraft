package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ThemePreferences
import com.example.data.WidgetStateStore
import com.example.model.WidgetProject
import com.example.model.WidgetRefreshInterval
import com.example.model.WidgetSizePreset
import com.example.ui.editor.DuplicateWithSizeDialog
import com.example.ui.editor.matchesWidgetSearch
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveEffectivePalette
import com.example.ui.theme.resolveWidgetCraftColorScheme
import com.example.ui.viewmodel.DashboardFilter
import com.example.ui.viewmodel.UiState
import com.example.ui.webview.HtmlWidgetDocumentBuilder
import com.example.ui.webview.WidgetAspectStage

@Composable
fun WidgetsScreen(
    widgetsState: UiState<List<WidgetProject>>,
    searchQuery: String,
    activeFilter: DashboardFilter,
    onSearchChange: (String) -> Unit,
    onFilterChange: (DashboardFilter) -> Unit,
    onCreateNew: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenInStudio: (WidgetProject) -> Unit,
    onFullscreenPreview: (WidgetProject) -> Unit,
    onToggleFavorite: (WidgetProject) -> Unit,
    onDuplicate: (WidgetProject) -> Unit,
    onExportWcr: (WidgetProject) -> Unit,
    onPinToHomeScreen: (WidgetProject) -> Unit,
    onDelete: (WidgetProject) -> Unit,
    modifier: Modifier = Modifier,
    appThemePrefs: ThemePreferences = ThemePreferences(),
    onDuplicateWithSize: (WidgetProject, WidgetSizePreset, Boolean) -> Unit = { _, _, _ -> },
    onExportCollectionWcr: (List<WidgetProject>) -> Unit = {}
) {
    var widgetPendingDelete by remember { mutableStateOf<WidgetProject?>(null) }
    var widgetPendingDuplicateSize by remember { mutableStateOf<WidgetProject?>(null) }

    if (widgetPendingDuplicateSize != null) {
        val source = widgetPendingDuplicateSize!!
        DuplicateWithSizeDialog(
            widget = source,
            onConfirm = { targetPreset, adaptCss ->
                widgetPendingDuplicateSize = null
                onDuplicateWithSize(source, targetPreset, adaptCss)
            },
            onDismiss = { widgetPendingDuplicateSize = null }
        )
    }

    if (widgetPendingDelete != null) {
        val target = widgetPendingDelete!!
        AlertDialog(
            onDismissRequest = { widgetPendingDelete = null },
            title = { Text("Удалить виджет?") },
            text = { Text("Виджет «${target.title}» будет удалён без возможности восстановления.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        widgetPendingDelete = null
                        onDelete(target)
                    }
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { widgetPendingDelete = null }) {
                    Text("Отмена")
                }
            }
        )
    }

    when (widgetsState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Загружаем ваши виджеты…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Ошибка загрузки",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = widgetsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        is UiState.Success -> {
            val allWidgets = widgetsState.data
            val filteredWidgets = remember(allWidgets, searchQuery, activeFilter) {
                allWidgets.mapNotNull { item ->
                    val searchMatch = matchesWidgetSearch(item, searchQuery) ?: return@mapNotNull null
                    val matchesFilter = when (activeFilter) {
                        DashboardFilter.ALL -> true
                        DashboardFilter.FAVORITES -> item.favorite
                        DashboardFilter.TWO_BY_TWO -> item.sizePreset == WidgetSizePreset.TWO_BY_TWO.rawValue
                        DashboardFilter.FOUR_BY_TWO -> item.sizePreset == WidgetSizePreset.FOUR_BY_TWO.rawValue
                        DashboardFilter.FOUR_BY_FOUR -> item.sizePreset == WidgetSizePreset.FOUR_BY_FOUR.rawValue
                    }
                    if (matchesFilter) item to searchMatch.matchedInCodeTab else null
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 300.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = modifier.fillMaxSize()
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            placeholder = { Text("Поиск по названию, описанию или коду…") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Поиск"
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Очистить поиск"
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("widgets_search_input")
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(DashboardFilter.entries) { filter ->
                                FilterChip(
                                    selected = activeFilter == filter,
                                    onClick = { onFilterChange(filter) },
                                    label = { Text(filter.label) },
                                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                                )
                            }
                        }

                        if (allWidgets.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Виджетов: ${allWidgets.size} · ★ ${allWidgets.count { it.favorite }}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = { onExportCollectionWcr(allWidgets) },
                                    shape = RoundedCornerShape(16.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("export_collection_wcr_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Экспорт коллекции (.wcr)")
                                }
                            }
                        }
                    }
                }

                if (allWidgets.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyWidgetsCard(
                            onCreateNew = onCreateNew,
                            onOpenTemplates = onOpenTemplates
                        )
                    }
                } else if (filteredWidgets.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Ничего не найдено",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Попробуйте изменить запрос или сбросить фильтр.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = {
                                        onSearchChange("")
                                        onFilterChange(DashboardFilter.ALL)
                                    }
                                ) {
                                    Text("Сбросить фильтры")
                                }
                            }
                        }
                    }
                } else {
                    items(filteredWidgets, key = { (widget, _) -> widget.id }) { (widget, matchedCodeTab) ->
                        WidgetGalleryCard(
                            widget = widget,
                            matchedCodeTab = matchedCodeTab,
                            appThemePrefs = appThemePrefs,
                            onOpenInStudio = { onOpenInStudio(widget) },
                            onFullscreenPreview = { onFullscreenPreview(widget) },
                            onToggleFavorite = { onToggleFavorite(widget) },
                            onDuplicate = { onDuplicate(widget) },
                            onDuplicateWithSize = { widgetPendingDuplicateSize = widget },
                            onExportWcr = { onExportWcr(widget) },
                            onPinToHomeScreen = { onPinToHomeScreen(widget) },
                            onRequestDelete = { widgetPendingDelete = widget }
                        )
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyWidgetsCard(
    onCreateNew: () -> Unit,
    onOpenTemplates: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_widgets),
                contentDescription = "Пустая коллекция виджетов",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Text(
                text = "Пока нет ни одного виджета",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Начните с чистого холста в студии или возьмите готовый шаблон — часы, таймер, трекер воды или калькулятор.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onCreateNew,
                    modifier = Modifier.testTag("empty_create_widget_button")
                ) {
                    Text("Создать виджет")
                }
                FilledTonalButton(
                    onClick = onOpenTemplates,
                    modifier = Modifier.testTag("empty_open_templates_button")
                ) {
                    Text("Открыть шаблоны")
                }
            }
        }
    }
}

@Composable
private fun WidgetGalleryCard(
    widget: WidgetProject,
    matchedCodeTab: String?,
    appThemePrefs: ThemePreferences,
    onOpenInStudio: () -> Unit,
    onFullscreenPreview: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onDuplicateWithSize: () -> Unit,
    onExportWcr: () -> Unit,
    onPinToHomeScreen: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val effectivePalette = resolveEffectivePalette(appThemePrefs.palette, widget.paletteOverride)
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
    val preset = widget.resolvedSizePreset()
    val refreshMillis = widget.resolvedRefreshIntervalMillis()
    val htmlDoc = remember(
        widget.id,
        widget.htmlCode,
        widget.cssCode,
        widget.jsCode,
        widget.phpCode,
        widget.title,
        widget.sizePreset,
        widget.useMaterialTokens,
        widget.paletteOverride,
        widget.backgroundAlpha,
        widget.backgroundColorHex,
        widget.shadowElevationDp,
        widget.phpAutoescape,
        widget.updatedAtMillis,
        colorScheme,
        textScale
    ) {
        val stateMap = WidgetStateStore.loadState(context, widget.id)
        HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = widget.htmlCode,
            cssCode = widget.cssCode,
            jsCode = widget.jsCode,
            phpCode = widget.phpCode,
            useMaterialTokens = widget.useMaterialTokens,
            colorScheme = colorScheme,
            widgetTitle = widget.title,
            widgetSize = widget.sizePreset,
            textScale = textScale,
            backgroundAlpha = widget.backgroundAlpha,
            backgroundColorHex = widget.backgroundColorHex,
            shadowElevationDp = widget.shadowElevationDp,
            phpAutoescape = widget.phpAutoescape,
            widgetState = stateMap,
            enableMutationObserver = false,
            paletteName = effectivePalette.name.lowercase(),
            isDarkTheme = isDarkTheme
        )
    }
    var menuExpanded by remember { mutableStateOf(false) }

    ElevatedCard(
        onClick = onOpenInStudio,
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("widget_card_${widget.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = widget.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (matchedCodeTab != null) {
                        Text(
                            text = "Совпадение: $matchedCodeTab",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (widget.description.isNotBlank()) {
                        Text(
                            text = widget.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (refreshMillis > 0L) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Автообновление: ${WidgetRefreshInterval.formatLabel(refreshMillis)}",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = WidgetRefreshInterval.formatShortLabel(refreshMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    if (widget.phpCode.isNotBlank() || widget.htmlCode.contains("<?")) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = "PHP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("favorite_btn_${widget.id}")
                    ) {
                        Icon(
                            imageVector = if (widget.favorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (widget.favorite) "Убрать из избранного" else "В избранное",
                            tint = if (widget.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Live WebView Thumbnail Stage
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                WidgetAspectStage(
                    htmlDocument = htmlDoc,
                    runRevision = 1,
                    sizePreset = preset,
                    cornerRadius = 20.dp,
                    interactive = false,
                    localWidgetId = widget.id,
                    paletteName = effectivePalette.name.lowercase(),
                    isDarkTheme = isDarkTheme,
                    textScale = textScale,
                    previewDescription = "Предпросмотр виджета ${widget.title} (${preset.label})",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onOpenInStudio,
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Редактор")
                    }
                    IconButton(
                        onClick = onFullscreenPreview,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Открыть полноэкранный виджет",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onPinToHomeScreen,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .testTag("pin_widget_${widget.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddToHomeScreen,
                            contentDescription = "На главный экран",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Действия с виджетом"
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("На главный экран") },
                            leadingIcon = {
                                Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onPinToHomeScreen()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Дублировать") },
                            leadingIcon = {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Дублировать с размером…") },
                            leadingIcon = {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onDuplicateWithSize()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Экспорт в .wcr") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onExportWcr()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Удалить", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRequestDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}
