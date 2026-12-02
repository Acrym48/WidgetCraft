package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.data.ThemePreferences
import com.example.data.ThemePreferencesRepository
import com.example.data.WidgetRepository
import com.example.data.local.AppDatabase
import com.example.model.WidgetProject
import com.example.model.WidgetTemplate
import com.example.model.WidgetTemplates
import com.example.ui.theme.WidgetCraftTheme
import com.example.ui.webview.HtmlWidgetDocumentBuilder
import com.example.ui.webview.WidgetAspectStage
import kotlinx.coroutines.launch

class WidgetPickerConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val cancelResult = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_CANCELED, cancelResult)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            val themeRepo = remember { ThemePreferencesRepository(applicationContext) }
            val themePrefs by themeRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = ThemePreferences()
            )
            val repository = remember {
                WidgetRepository(AppDatabase.getInstance(applicationContext).widgetDao())
            }
            val savedWidgets by repository.observeWidgets().collectAsStateWithLifecycle(
                initialValue = emptyList()
            )
            val currentlyBoundId = remember(appWidgetId) {
                WidgetBindingStore.getWidgetId(applicationContext, appWidgetId)
            }

            WidgetCraftTheme(
                themeMode = themePrefs.themeMode,
                palette = themePrefs.palette
            ) {
                WidgetPickerScreen(
                    savedWidgets = savedWidgets,
                    currentlyBoundId = currentlyBoundId,
                    onEditCurrentInStudio = { widgetId ->
                        val editIntent = Intent(this@WidgetPickerConfigActivity, MainActivity::class.java).apply {
                            putExtra(WidgetCraftAppWidgetProvider.EXTRA_EDIT_WIDGET_ID, widgetId)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        startActivity(editIntent)
                        finish()
                    },
                    onSelectWidget = { widget ->
                        confirmSelection(widget)
                    },
                    onSelectTemplate = { template ->
                        confirmTemplateSelection(repository, template)
                    },
                    onCancel = { finish() }
                )
            }
        }
    }

    @Composable
    @OptIn(ExperimentalMaterial3Api::class)
    private fun WidgetPickerScreen(
        savedWidgets: List<WidgetProject>,
        currentlyBoundId: Long?,
        onEditCurrentInStudio: (Long) -> Unit,
        onSelectWidget: suspend (WidgetProject) -> Unit,
        onSelectTemplate: suspend (WidgetTemplate) -> Unit,
        onCancel: () -> Unit
    ) {
        val scope = rememberCoroutineScope()
        val colorScheme = MaterialTheme.colorScheme
        var isApplying by remember { mutableStateOf(false) }

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "Настройка виджета",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, contentDescription = "Отмена")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (currentlyBoundId != null) {
                        item {
                            FilledTonalButton(
                                onClick = { onEditCurrentInStudio(currentlyBoundId) },
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Редактировать код текущего виджета")
                            }
                        }
                    }

                    if (savedWidgets.isNotEmpty()) {
                        item {
                            Text(
                                text = "Ваши виджеты",
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.primary
                            )
                        }
                        items(savedWidgets, key = { "w_${it.id}" }) { widget ->
                            PickerCard(
                                title = widget.title,
                                subtitle = widget.description.ifBlank { widget.resolvedSizePreset().label },
                                htmlDoc = remember(widget, colorScheme) {
                                    HtmlWidgetDocumentBuilder.buildPreviewDocument(
                                        htmlCode = widget.htmlCode,
                                        cssCode = widget.cssCode,
                                        jsCode = widget.jsCode,
                                        useMaterialTokens = widget.useMaterialTokens,
                                        colorScheme = colorScheme,
                                        phpCode = widget.phpCode,
                                        widgetTitle = widget.title,
                                        widgetSize = widget.sizePreset
                                    )
                                },
                                aspectRatio = widget.resolvedSizePreset().aspectRatio,
                                isSelected = widget.id == currentlyBoundId,
                                onClick = {
                                    if (!isApplying) {
                                        isApplying = true
                                        scope.launch { onSelectWidget(widget) }
                                    }
                                }
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Стартовые шаблоны",
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.secondary
                        )
                    }
                    items(WidgetTemplates.all, key = { "t_${it.id}" }) { template ->
                        PickerCard(
                            title = template.title,
                            subtitle = template.description,
                            htmlDoc = remember(template, colorScheme) {
                                HtmlWidgetDocumentBuilder.buildPreviewDocument(
                                    htmlCode = template.htmlCode,
                                    cssCode = template.cssCode,
                                    jsCode = template.jsCode,
                                    useMaterialTokens = true,
                                    colorScheme = colorScheme,
                                    phpCode = template.phpCode,
                                    widgetTitle = template.title,
                                    widgetSize = template.sizePreset.rawValue
                                )
                            },
                            aspectRatio = template.sizePreset.aspectRatio,
                            isSelected = false,
                            onClick = {
                                if (!isApplying) {
                                    isApplying = true
                                    scope.launch { onSelectTemplate(template) }
                                }
                            }
                        )
                    }
                }

                if (isApplying) {
                    Surface(
                        color = colorScheme.scrim.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = colorScheme.surface
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    Text("Подготовка виджета…")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PickerCard(
        title: String,
        subtitle: String,
        htmlDoc: String,
        aspectRatio: Float?,
        isSelected: Boolean,
        onClick: () -> Unit
    ) {
        ElevatedCard(
            onClick = onClick,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(84.dp)
                ) {
                    WidgetAspectStage(
                        htmlDocument = htmlDoc,
                        runRevision = 1,
                        aspectRatio = aspectRatio,
                        cornerRadius = 12.dp,
                        interactive = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isSelected) "$title · выбран" else title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.AddToHomeScreen,
                    contentDescription = "Выбрать виджет",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    private suspend fun confirmSelection(widget: WidgetProject) {
        HeadlessWidgetRuntimePool.invalidateAppWidget(applicationContext, appWidgetId)
        WidgetBindingStore.bind(applicationContext, appWidgetId, widget.id)
        WidgetCraftAppWidgetProvider.updateAppWidgetSuspend(
            context = applicationContext,
            appWidgetManager = AppWidgetManager.getInstance(applicationContext),
            appWidgetId = appWidgetId,
            forceRerender = true
        )
        WidgetBackgroundUpdateScheduler.syncSchedule(applicationContext)
        val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, resultValue)
        finish()
    }

    private suspend fun confirmTemplateSelection(
        repository: WidgetRepository,
        template: WidgetTemplate
    ) {
        val createdId = repository.createWidget(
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
        ).getOrNull()

        if (createdId != null && createdId > 0L) {
            HeadlessWidgetRuntimePool.invalidateAppWidget(applicationContext, appWidgetId)
            WidgetBindingStore.bind(applicationContext, appWidgetId, createdId)
            WidgetCraftAppWidgetProvider.updateAppWidgetSuspend(
                context = applicationContext,
                appWidgetManager = AppWidgetManager.getInstance(applicationContext),
                appWidgetId = appWidgetId,
                forceRerender = true
            )
            WidgetBackgroundUpdateScheduler.syncSchedule(applicationContext)
            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(RESULT_OK, resultValue)
        }
        finish()
    }
}
