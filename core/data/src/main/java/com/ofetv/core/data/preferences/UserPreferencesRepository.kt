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

data class AppPreferences(
    val disclaimerAccepted: Boolean = false,
    val parentalControlEnabled: Boolean = false,
    val parentalPinConfigured: Boolean = false,
    val lockedGroups: Set<String> = emptySet(),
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
    }

    val preferences: Flow<AppPreferences> = dataStore.data.map { prefs ->
        AppPreferences(
            disclaimerAccepted = prefs[Keys.DISCLAIMER_ACCEPTED] ?: false,
            parentalControlEnabled = prefs[Keys.PARENTAL_ENABLED] ?: false,
            parentalPinConfigured = !prefs[Keys.PARENTAL_PIN_HASH].isNullOrBlank(),
            lockedGroups = prefs[Keys.LOCKED_GROUPS] ?: emptySet(),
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

    companion object {
        private const val PIN_SALT = "ofe_tv_parental_v1:"

        fun hashPin(pin: String): String {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest((PIN_SALT + pin.trim()).toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
