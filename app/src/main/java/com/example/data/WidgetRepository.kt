package com.example.data

import com.example.data.local.WidgetDao
import com.example.data.local.WidgetEntity
import com.example.model.WidgetProject
import com.example.model.WidgetRefreshInterval
import com.example.model.WidgetSizePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WidgetRepository(private val widgetDao: WidgetDao) {

    fun observeWidgets(): Flow<List<WidgetProject>> =
        widgetDao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    suspend fun getWidgetById(id: Long): WidgetProject? =
        widgetDao.getById(id)?.toDomain()

    suspend fun createWidget(
        title: String,
        description: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        sizePreset: WidgetSizePreset,
        favorite: Boolean,
        useMaterialTokens: Boolean,
        refreshInterval: WidgetRefreshInterval = WidgetRefreshInterval.OFF,
        refreshIntervalSeconds: Int = refreshInterval.seconds,
        refreshIntervalMillis: Long = refreshInterval.millis,
        createdAtMillis: Long? = null,
        phpCode: String = "",
        paletteOverride: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true
    ): Result<Long> = try {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty() && cleanTitle.length <= MAX_TITLE_LEN) {
            "Название виджета должно содержать от 1 до $MAX_TITLE_LEN символов"
        }
        val cleanDesc = description.trim()
        require(cleanDesc.length <= MAX_DESC_LEN) {
            "Описание не должно превышать $MAX_DESC_LEN символов"
        }
        require(
            htmlCode.length <= MAX_CODE_LEN &&
                cssCode.length <= MAX_CODE_LEN &&
                jsCode.length <= MAX_CODE_LEN &&
                phpCode.length <= MAX_CODE_LEN
        ) {
            "Размер кода превышает допустимый предел ($MAX_CODE_LEN символов)"
        }
        val now = System.currentTimeMillis()
        val resolvedCreatedAt = createdAtMillis?.takeIf { it > 0L } ?: now
        val safeRefreshMillis = WidgetRefreshInterval.resolveMillis(
            millis = refreshIntervalMillis,
            legacySeconds = refreshIntervalSeconds
        )
        val id = widgetDao.insert(
            WidgetEntity(
                title = cleanTitle,
                description = cleanDesc,
                htmlCode = htmlCode,
                cssCode = cssCode,
                jsCode = jsCode,
                phpCode = phpCode,
                sizePreset = sizePreset.rawValue,
                favorite = favorite,
                useMaterialTokens = useMaterialTokens,
                refreshIntervalMinutes = (safeRefreshMillis / 60_000L).toInt(),
                refreshIntervalSeconds = (safeRefreshMillis / 1000L).toInt(),
                refreshIntervalMillis = safeRefreshMillis,
                paletteOverride = paletteOverride.trim(),
                backgroundAlpha = backgroundAlpha.coerceIn(0f, 1f),
                backgroundColorHex = backgroundColorHex.trim().take(16),
                shadowElevationDp = shadowElevationDp.coerceIn(0f, 24f),
                phpAutoescape = phpAutoescape,
                createdAtMillis = resolvedCreatedAt,
                updatedAtMillis = now
            )
        )
        Result.success(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateWidget(
        widgetId: Long,
        title: String,
        description: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        sizePreset: WidgetSizePreset,
        favorite: Boolean,
        useMaterialTokens: Boolean,
        refreshInterval: WidgetRefreshInterval = WidgetRefreshInterval.OFF,
        refreshIntervalSeconds: Int = refreshInterval.seconds,
        refreshIntervalMillis: Long = refreshInterval.millis,
        phpCode: String = "",
        paletteOverride: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true
    ): Result<Unit> = try {
        require(widgetId > 0L) { "Некорректный ID виджета" }
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty() && cleanTitle.length <= MAX_TITLE_LEN) {
            "Название виджета должно содержать от 1 до $MAX_TITLE_LEN символов"
        }
        val cleanDesc = description.trim()
        require(cleanDesc.length <= MAX_DESC_LEN) {
            "Описание не должно превышать $MAX_DESC_LEN символов"
        }
        require(
            htmlCode.length <= MAX_CODE_LEN &&
                cssCode.length <= MAX_CODE_LEN &&
                jsCode.length <= MAX_CODE_LEN &&
                phpCode.length <= MAX_CODE_LEN
        ) {
            "Размер кода превышает допустимый предел ($MAX_CODE_LEN символов)"
        }
        val existing = widgetDao.getById(widgetId)
        val createdAt = existing?.createdAtMillis ?: System.currentTimeMillis()
        val safeRefreshMillis = WidgetRefreshInterval.resolveMillis(
            millis = refreshIntervalMillis,
            legacySeconds = refreshIntervalSeconds
        )
        widgetDao.update(
            WidgetEntity(
                id = widgetId,
                title = cleanTitle,
                description = cleanDesc,
                htmlCode = htmlCode,
                cssCode = cssCode,
                jsCode = jsCode,
                phpCode = phpCode,
                sizePreset = sizePreset.rawValue,
                favorite = favorite,
                useMaterialTokens = useMaterialTokens,
                refreshIntervalMinutes = (safeRefreshMillis / 60_000L).toInt(),
                refreshIntervalSeconds = (safeRefreshMillis / 1000L).toInt(),
                refreshIntervalMillis = safeRefreshMillis,
                paletteOverride = paletteOverride.trim(),
                backgroundAlpha = backgroundAlpha.coerceIn(0f, 1f),
                backgroundColorHex = backgroundColorHex.trim().take(16),
                shadowElevationDp = shadowElevationDp.coerceIn(0f, 24f),
                phpAutoescape = phpAutoescape,
                createdAtMillis = createdAt,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleFavorite(widgetId: Long, favorite: Boolean): Result<Unit> = try {
        require(widgetId > 0L) { "Некорректный ID виджета" }
        widgetDao.updateFavorite(widgetId, favorite, System.currentTimeMillis())
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteWidget(widgetId: Long): Result<Unit> = try {
        require(widgetId > 0L) { "Некорректный ID виджета" }
        widgetDao.deleteById(widgetId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun WidgetEntity.toDomain(): WidgetProject = WidgetProject(
        id = id,
        title = title,
        description = description,
        htmlCode = htmlCode,
        cssCode = cssCode,
        jsCode = jsCode,
        phpCode = phpCode,
        sizePreset = sizePreset,
        favorite = favorite,
        useMaterialTokens = useMaterialTokens,
        refreshIntervalMinutes = refreshIntervalMinutes,
        refreshIntervalSeconds = resolvedRefreshIntervalSeconds(),
        refreshIntervalMillis = resolvedRefreshIntervalMillis(),
        paletteOverride = paletteOverride,
        backgroundAlpha = backgroundAlpha.coerceIn(0f, 1f),
        backgroundColorHex = backgroundColorHex,
        shadowElevationDp = shadowElevationDp.coerceIn(0f, 24f),
        phpAutoescape = phpAutoescape,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        const val MAX_TITLE_LEN = 80
        const val MAX_DESC_LEN = 240
        const val MAX_CODE_LEN = 65536
    }
}
