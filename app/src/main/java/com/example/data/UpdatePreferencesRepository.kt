package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.updateDataStore: DataStore<Preferences> by preferencesDataStore(name = "widgetcraft_update_prefs")

data class UpdatePreferences(
    val githubRepo: String = BuildConfig.GITHUB_REPOSITORY,
    val autoCheckOnLaunch: Boolean = true,
    val skippedTag: String = "",
    val lastCheckedAtMillis: Long = 0L
)

class UpdatePreferencesRepository(private val context: Context) {
    private val appContext = context.applicationContext

    val preferencesFlow: Flow<UpdatePreferences> = appContext.updateDataStore.data.map { prefs ->
        val savedRepo = prefs[KEY_GITHUB_REPO]?.trim().orEmpty()
        val effectiveRepo = savedRepo.ifBlank { BuildConfig.GITHUB_REPOSITORY.trim() }
        UpdatePreferences(
            githubRepo = effectiveRepo,
            autoCheckOnLaunch = prefs[KEY_AUTO_CHECK] ?: true,
            skippedTag = prefs[KEY_SKIPPED_TAG].orEmpty(),
            lastCheckedAtMillis = prefs[KEY_LAST_CHECKED_AT] ?: 0L
        )
    }

    suspend fun setGithubRepo(repoInput: String) {
        val normalized = GitHubUpdateChecker.normalizeRepoSlug(repoInput) ?: repoInput.trim()
        appContext.updateDataStore.edit { prefs ->
            prefs[KEY_GITHUB_REPO] = normalized
            prefs.remove(KEY_SKIPPED_TAG)
        }
    }

    suspend fun setAutoCheckOnLaunch(enabled: Boolean) {
        appContext.updateDataStore.edit { prefs ->
            prefs[KEY_AUTO_CHECK] = enabled
        }
    }

    suspend fun setSkippedTag(tag: String) {
        appContext.updateDataStore.edit { prefs ->
            prefs[KEY_SKIPPED_TAG] = tag.trim()
        }
    }

    suspend fun recordCheckedNow(timestampMillis: Long = System.currentTimeMillis()) {
        appContext.updateDataStore.edit { prefs ->
            prefs[KEY_LAST_CHECKED_AT] = timestampMillis
        }
    }

    private companion object {
        val KEY_GITHUB_REPO = stringPreferencesKey("github_repo")
        val KEY_AUTO_CHECK = booleanPreferencesKey("auto_check_on_launch")
        val KEY_SKIPPED_TAG = stringPreferencesKey("skipped_tag")
        val KEY_LAST_CHECKED_AT = longPreferencesKey("last_checked_at_millis")
    }
}
