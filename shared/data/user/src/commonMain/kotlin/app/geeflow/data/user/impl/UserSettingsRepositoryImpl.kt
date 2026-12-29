@file:Suppress("TooManyFunctions")

package app.geeflow.data.user.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.geeflow.data.user.UserSettingsRepository
import app.geeflow.data.user.model.AppPaletteStyle
import app.geeflow.data.user.model.AppTheme
import app.geeflow.data.user.model.ChartType
import app.geeflow.data.user.model.TemperatureUnit
import app.geeflow.data.user.model.ThemeMode
import app.geeflow.data.user.model.WebDavSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single

@Single
class UserSettingsRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
) : UserSettingsRepository {

    override fun lastWebDavSync(userId: Long) =
        dataStore.data.map { it[lastSyncKey(userId)] }.distinctUntilChanged()

    override suspend fun recordWebDavSync(userId: Long, timestampMillis: Long) {
        dataStore.edit { it[lastSyncKey(userId)] = timestampMillis }
    }

    override fun webDavSettings(userId: Long) =
        dataStore.data.map { it.webDav(userId) }.distinctUntilChanged()

    private fun Preferences.webDav(userId: Long): WebDavSettings? {
        val folder = this[folderKey(userId)] ?: return null

        return WebDavSettings(
            folder = folder,
            username = checkNotNull(this[usernameKey(userId)]),
            automatic = this[syncKey(userId)] == true,
        )
    }

    override suspend fun webDavPassword(userId: Long, settings: WebDavSettings): String {
        val preferences = dataStore.data.first()
        check(preferences.webDav(userId) == settings)

        val reference = checkNotNull(preferences[secretKey(userId)])
        return withContext(secretDispatcher) { WebDavSecrets.load(reference) }
    }

    override suspend fun setWebDavSettings(
        userId: Long,
        settings: WebDavSettings?,
        password: String?,
    ) {
        withContext(secretDispatcher) {
            var obsolete: String? = null

            dataStore.edit { preferences ->
                val old = preferences[secretKey(userId)]

                if (settings == null) {
                    preferences.remove(folderKey(userId))
                    preferences.remove(usernameKey(userId))
                    preferences.remove(syncKey(userId))
                    preferences.remove(lastSyncKey(userId))
                    preferences.remove(secretKey(userId))
                    obsolete = old
                    return@edit
                }

                if (password != null) {
                    preferences[secretKey(userId)] = WebDavSecrets.store(password)
                    obsolete = old
                } else {
                    val current = preferences.webDav(userId)
                    check(current?.copy(automatic = settings.automatic) == settings)
                }

                preferences[folderKey(userId)] = settings.folder
                preferences[usernameKey(userId)] = settings.username
                preferences[syncKey(userId)] = settings.automatic
            }

            obsolete?.let(WebDavSecrets::remove)
        }
    }

    override fun visibleCharts(userId: Long): Flow<Set<ChartType>> = dataStore.data.map { preferences ->
        preferences[visibleChartsKey(userId)]
            ?.mapNotNull { ChartType.entries.find { entry -> entry.name == it } }
            ?.toSet()
            ?: setOf(ChartType.PRESSURE, ChartType.FLOW_RATE, ChartType.WEIGHT_RATE)
    }

    override fun darkMode(userId: Long): Flow<ThemeMode> = dataStore.data.map { preferences ->
        preferences[darkModeKey(userId)]
            ?.let { ThemeMode.entries.find { entry -> entry.name == it } }
            ?: ThemeMode.SYSTEM
    }

    override fun appTheme(userId: Long): Flow<AppTheme> = dataStore.data.map { preferences ->
        preferences[appThemeKey(userId)]
            ?.let { AppTheme.entries.find { entry -> entry.name == it } }
            ?: AppTheme.ESPRESSO
    }

    override fun paletteStyle(userId: Long): Flow<AppPaletteStyle> = dataStore.data.map { preferences ->
        preferences[paletteStyleKey(userId)]
            ?.let { AppPaletteStyle.entries.find { entry -> entry.name == it } }
            ?: AppPaletteStyle.TONAL_SPOT
    }

    override fun customSeedColor(userId: Long): Flow<Int> = dataStore.data.map { preferences ->
        preferences[customSeedColorKey(userId)] ?: DefaultCustomSeedColor
    }

    override fun fullScreenMode(userId: Long): Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[fullScreenModeKey(userId)] ?: false
    }

    override fun keepScreenOn(userId: Long): Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keepScreenOnKey(userId)] ?: false
    }

    override fun keepScreenOnOnlyWhileCharging(userId: Long): Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keepScreenOnOnlyWhileChargingKey(userId)] ?: false
    }

    override fun screensaverEnabled(userId: Long): Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[screensaverEnabledKey(userId)] ?: false
    }

    override fun screensaverTimeoutMinutes(userId: Long): Flow<Int> = dataStore.data.map { preferences ->
        preferences[screensaverTimeoutMinutesKey(userId)] ?: DefaultScreensaverTimeoutMinutes
    }

    override fun autoConnect(userId: Long): Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[autoConnectKey(userId)] ?: true
    }

    override fun temperatureUnit(userId: Long): Flow<TemperatureUnit> = dataStore.data.map { preferences ->
        preferences[temperatureUnitKey(userId)]
            ?.let { TemperatureUnit.entries.find { entry -> entry.name == it } }
            ?: TemperatureUnit.CELSIUS
    }

    override suspend fun setVisibleCharts(userId: Long, types: Set<ChartType>) {
        dataStore.edit { preferences ->
            preferences[visibleChartsKey(userId)] = types.map { it.name }.toSet()
        }
    }

    override suspend fun setDarkMode(userId: Long, mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[darkModeKey(userId)] = mode.name
        }
    }

    override suspend fun setAppTheme(userId: Long, theme: AppTheme) {
        dataStore.edit { preferences ->
            preferences[appThemeKey(userId)] = theme.name
        }
    }

    override suspend fun setPaletteStyle(userId: Long, style: AppPaletteStyle) {
        dataStore.edit { preferences ->
            preferences[paletteStyleKey(userId)] = style.name
        }
    }

    override suspend fun setCustomSeedColor(userId: Long, colorArgb: Int) {
        dataStore.edit { preferences ->
            preferences[customSeedColorKey(userId)] = colorArgb
        }
    }

    override suspend fun setFullScreenMode(userId: Long, enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[fullScreenModeKey(userId)] = enabled
        }
    }

    override suspend fun setKeepScreenOn(userId: Long, enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[keepScreenOnKey(userId)] = enabled
        }
    }

    override suspend fun setKeepScreenOnOnlyWhileCharging(userId: Long, enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[keepScreenOnOnlyWhileChargingKey(userId)] = enabled
        }
    }

    override suspend fun setScreensaverEnabled(userId: Long, enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[screensaverEnabledKey(userId)] = enabled
        }
    }

    override suspend fun setScreensaverTimeoutMinutes(userId: Long, minutes: Int) {
        dataStore.edit { preferences ->
            preferences[screensaverTimeoutMinutesKey(userId)] = minutes
        }
    }

    override suspend fun setAutoConnect(userId: Long, enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[autoConnectKey(userId)] = enabled
        }
    }

    override suspend fun setTemperatureUnit(userId: Long, unit: TemperatureUnit) {
        dataStore.edit { preferences ->
            preferences[temperatureUnitKey(userId)] = unit.name
        }
    }

    override suspend fun clearUserSettings(userId: Long) {
        setWebDavSettings(userId, null)
        dataStore.edit { preferences ->
            preferences.remove(visibleChartsKey(userId))
            preferences.remove(darkModeKey(userId))
            preferences.remove(appThemeKey(userId))
            preferences.remove(fullScreenModeKey(userId))
            preferences.remove(keepScreenOnKey(userId))
            preferences.remove(keepScreenOnOnlyWhileChargingKey(userId))
            preferences.remove(screensaverEnabledKey(userId))
            preferences.remove(screensaverTimeoutMinutesKey(userId))
            preferences.remove(autoConnectKey(userId))
            preferences.remove(temperatureUnitKey(userId))
            preferences.remove(paletteStyleKey(userId))
            preferences.remove(customSeedColorKey(userId))
        }
    }

    @Suppress("InjectDispatcher")
    private val secretDispatcher = Dispatchers.IO

    private fun folderKey(userId: Long) = stringPreferencesKey(key("webdav_folder", userId))
    private fun usernameKey(userId: Long) = stringPreferencesKey(key("webdav_username", userId))
    private fun secretKey(userId: Long) = stringPreferencesKey(key("webdav_secret", userId))
    private fun lastSyncKey(userId: Long) = longPreferencesKey(key("webdav_last_sync", userId))
    private fun syncKey(userId: Long) = booleanPreferencesKey(key("webdav_auto", userId))

    private fun key(name: String, userId: Long) = "${name}_$userId"

    private fun visibleChartsKey(userId: Long) = stringSetPreferencesKey(key("visible_charts", userId))
    private fun darkModeKey(userId: Long) = stringPreferencesKey(key("dark_mode", userId))
    private fun appThemeKey(userId: Long) = stringPreferencesKey(key("app_theme", userId))
    private fun paletteStyleKey(userId: Long) = stringPreferencesKey(key("palette_style", userId))
    private fun customSeedColorKey(userId: Long) = intPreferencesKey(key("custom_seed_color", userId))
    private fun fullScreenModeKey(userId: Long) = booleanPreferencesKey(key("full_screen_mode", userId))
    private fun keepScreenOnKey(userId: Long) = booleanPreferencesKey(key("keep_screen_on", userId))
    private fun keepScreenOnOnlyWhileChargingKey(userId: Long) =
        booleanPreferencesKey(key("keep_screen_on_only_while_charging", userId))
    private fun screensaverEnabledKey(userId: Long) = booleanPreferencesKey(key("screensaver_enabled", userId))
    private fun screensaverTimeoutMinutesKey(userId: Long) = intPreferencesKey(key("screensaver_timeout_minutes", userId))
    private fun autoConnectKey(userId: Long) = booleanPreferencesKey(key("auto_connect", userId))
    private fun temperatureUnitKey(userId: Long) = stringPreferencesKey(key("temperature_unit", userId))

    companion object {
        private const val DefaultCustomSeedColor = 0xFF1E88E5.toInt()
        private const val DefaultScreensaverTimeoutMinutes = 5
    }
}
