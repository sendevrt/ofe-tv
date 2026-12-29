package com.ofetv.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

enum class AccentTheme(val label: String, val primaryArgb: Long) {
    AFRICAN_GOLD("African Gold", 0xFFF59E0B),
    OCEAN_BLUE("Ocean Blue", 0xFF38BDF8),
    EMERALD("Emerald", 0xFF14B8A6),
    AMETHYST("Amethyst", 0xFFA78BFA),
    CRIMSON("Crimson", 0xFFFB7185),
    TERRACOTTA("Terracotta", 0xFFEA580C),
}

data class SmbConfig(
    val enabled: Boolean = false,
    val host: String = "",
    val shareName: String = "",
    val folderPath: String = "OfeTvRecordings",
    val username: String = "",
    val password: String = "",
) {
    fun isConfigured(): Boolean = host.isNotBlank() && shareName.isNotBlank()
}

data class AppPreferences(
    val disclaimerAccepted: Boolean = false,
    val parentalControlEnabled: Boolean = false,
    val parentalPinConfigured: Boolean = false,
    val lockedGroups: Set<String> = emptySet(),
    val accentTheme: AccentTheme = AccentTheme.AFRICAN_GOLD,
    val autoFrameRateEnabled: Boolean = true,
    val smbConfig: SmbConfig = SmbConfig(),
    val tmdbApiKey: String = "",
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val DISCLAIMER_ACCEPTED = booleanPreferencesKey("disclaimer_accepted")
        val PARENTAL_ENABLED = booleanPreferencesKey("parental_control_enabled")
        val PARENTAL_PIN_HASH = stringPreferencesKey("parental_pin_hash")
        val LOCKED_GROUPS = stringSetPreferencesKey("locked_groups")
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val AUTO_FRAME_RATE = booleanPreferencesKey("auto_frame_rate_enabled")
        val SMB_ENABLED = booleanPreferencesKey("smb_enabled")
        val SMB_HOST = stringPreferencesKey("smb_host")
        val SMB_SHARE = stringPreferencesKey("smb_share")
        val SMB_FOLDER = stringPreferencesKey("smb_folder")
        val SMB_USER = stringPreferencesKey("smb_user")
        val SMB_PASS = stringPreferencesKey("smb_pass")
        val TMDB_API_KEY = stringPreferencesKey("tmdb_api_key")
    }

    val preferences: Flow<AppPreferences> = dataStore.data.map { prefs ->
        val themeName = prefs[Keys.ACCENT_THEME]
        val theme = AccentTheme.entries.firstOrNull { it.name == themeName } ?: AccentTheme.AFRICAN_GOLD
        AppPreferences(
            disclaimerAccepted = prefs[Keys.DISCLAIMER_ACCEPTED] ?: false,
            parentalControlEnabled = prefs[Keys.PARENTAL_ENABLED] ?: false,
            parentalPinConfigured = !prefs[Keys.PARENTAL_PIN_HASH].isNullOrBlank(),
            lockedGroups = prefs[Keys.LOCKED_GROUPS] ?: emptySet(),
            accentTheme = theme,
            autoFrameRateEnabled = prefs[Keys.AUTO_FRAME_RATE] ?: true,
            smbConfig = SmbConfig(
                enabled = prefs[Keys.SMB_ENABLED] ?: false,
                host = prefs[Keys.SMB_HOST].orEmpty(),
                shareName = prefs[Keys.SMB_SHARE].orEmpty(),
                folderPath = prefs[Keys.SMB_FOLDER] ?: "OfeTvRecordings",
                username = prefs[Keys.SMB_USER].orEmpty(),
                password = prefs[Keys.SMB_PASS].orEmpty(),
            ),
            tmdbApiKey = prefs[Keys.TMDB_API_KEY].orEmpty(),
        )
    }

    suspend fun setDisclaimerAccepted(accepted: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.DISCLAIMER_ACCEPTED] = accepted
        }
    }

    suspend fun setParentalPin(pin: String) {
        val hash = hashPin(pin)
        dataStore.edit { prefs ->
            prefs[Keys.PARENTAL_PIN_HASH] = hash
            prefs[Keys.PARENTAL_ENABLED] = true
        }
    }

    suspend fun setParentalControlEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.PARENTAL_ENABLED] = enabled
        }
    }

    suspend fun verifyParentalPin(pin: String): Boolean {
        val stored = dataStore.data.first()[Keys.PARENTAL_PIN_HASH] ?: return false
        return stored == hashPin(pin)
    }

    suspend fun toggleGroupLocked(groupTitle: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.LOCKED_GROUPS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(groupTitle)) {
                current.remove(groupTitle)
            }
            prefs[Keys.LOCKED_GROUPS] = current
        }
    }

    suspend fun setLockedGroups(groups: Set<String>) {
        dataStore.edit { prefs ->
            prefs[Keys.LOCKED_GROUPS] = groups
        }
    }

    suspend fun setAccentTheme(theme: AccentTheme) {
        dataStore.edit { prefs ->
            prefs[Keys.ACCENT_THEME] = theme.name
        }
    }

    suspend fun setAutoFrameRateEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_FRAME_RATE] = enabled
        }
    }

    suspend fun saveSmbConfig(config: SmbConfig) {
        dataStore.edit { prefs ->
            prefs[Keys.SMB_ENABLED] = config.enabled
            prefs[Keys.SMB_HOST] = config.host.trim()
            prefs[Keys.SMB_SHARE] = config.shareName.trim()
            prefs[Keys.SMB_FOLDER] = config.folderPath.trim().ifEmpty { "OfeTvRecordings" }
            prefs[Keys.SMB_USER] = config.username.trim()
            prefs[Keys.SMB_PASS] = config.password
        }
    }

    suspend fun setTmdbApiKey(apiKey: String) {
        dataStore.edit { prefs ->
            prefs[Keys.TMDB_API_KEY] = apiKey.trim()
        }
    }

    companion object {
        private const val PIN_SALT = "ofe_tv_parental_v1:"

        fun hashPin(pin: String): String {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest((PIN_SALT + pin.trim()).toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
