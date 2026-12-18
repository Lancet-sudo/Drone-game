package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.model.CompanionStance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aerosweep_prefs")

data class ControlSettings(
    val floatingJoystick: Boolean = true,
    val sensitivity: Float = 1.15f,
    val deadzone: Float = 0.08f,
    val autoHoverBrake: Boolean = true,
    val steeringCurve: Float = 1.45f,
    val hapticsEnabled: Boolean = true,
    val showAiVectors: Boolean = true,
    val defaultStance: CompanionStance = CompanionStance.ADAPTIVE
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val FLOATING_JOYSTICK = booleanPreferencesKey("floating_joystick")
        val SENSITIVITY = floatPreferencesKey("sensitivity")
        val DEADZONE = floatPreferencesKey("deadzone")
        val AUTO_HOVER_BRAKE = booleanPreferencesKey("auto_hover_brake")
        val STEERING_CURVE = floatPreferencesKey("steering_curve")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SHOW_AI_VECTORS = booleanPreferencesKey("show_ai_vectors")
        val DEFAULT_STANCE = stringPreferencesKey("default_stance")
    }

    val settingsFlow: Flow<ControlSettings> = context.dataStore.data.map { prefs ->
        val stanceName = prefs[Keys.DEFAULT_STANCE] ?: CompanionStance.ADAPTIVE.name
        val stance = CompanionStance.entries.firstOrNull { it.name == stanceName }
            ?: CompanionStance.ADAPTIVE
        ControlSettings(
            floatingJoystick = prefs[Keys.FLOATING_JOYSTICK] ?: true,
            sensitivity = prefs[Keys.SENSITIVITY] ?: 1.15f,
            deadzone = prefs[Keys.DEADZONE] ?: 0.08f,
            autoHoverBrake = prefs[Keys.AUTO_HOVER_BRAKE] ?: true,
            steeringCurve = prefs[Keys.STEERING_CURVE] ?: 1.45f,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            showAiVectors = prefs[Keys.SHOW_AI_VECTORS] ?: true,
            defaultStance = stance
        )
    }

    suspend fun updateSettings(transform: (ControlSettings) -> ControlSettings) {
        context.dataStore.edit { prefs ->
            val current = ControlSettings(
                floatingJoystick = prefs[Keys.FLOATING_JOYSTICK] ?: true,
                sensitivity = prefs[Keys.SENSITIVITY] ?: 1.15f,
                deadzone = prefs[Keys.DEADZONE] ?: 0.08f,
                autoHoverBrake = prefs[Keys.AUTO_HOVER_BRAKE] ?: true,
                steeringCurve = prefs[Keys.STEERING_CURVE] ?: 1.45f,
                hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
                showAiVectors = prefs[Keys.SHOW_AI_VECTORS] ?: true,
                defaultStance = CompanionStance.entries.firstOrNull {
                    it.name == (prefs[Keys.DEFAULT_STANCE] ?: CompanionStance.ADAPTIVE.name)
                } ?: CompanionStance.ADAPTIVE
            )
            val updated = transform(current)
            prefs[Keys.FLOATING_JOYSTICK] = updated.floatingJoystick
            prefs[Keys.SENSITIVITY] = updated.sensitivity.coerceIn(0.6f, 1.8f)
            prefs[Keys.DEADZONE] = updated.deadzone.coerceIn(0.02f, 0.25f)
            prefs[Keys.AUTO_HOVER_BRAKE] = updated.autoHoverBrake
            prefs[Keys.STEERING_CURVE] = updated.steeringCurve.coerceIn(1.0f, 2.2f)
            prefs[Keys.HAPTICS_ENABLED] = updated.hapticsEnabled
            prefs[Keys.SHOW_AI_VECTORS] = updated.showAiVectors
            prefs[Keys.DEFAULT_STANCE] = updated.defaultStance.name
        }
    }
}
