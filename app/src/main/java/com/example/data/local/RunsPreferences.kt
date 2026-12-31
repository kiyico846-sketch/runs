package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

enum class ThemeMode(val labelPt: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Escuro");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: SYSTEM
    }
}

private val Context.runsDataStore: DataStore<Preferences> by preferencesDataStore(name = "runs_prefs")

class RunsPreferences(private val context: Context) {

    object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VPN_DESIRED_ACTIVE = booleanPreferencesKey("vpn_desired_active")
        val AUTO_START_BOOT = booleanPreferencesKey("auto_start_boot")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val BLOCK_ADULT_ENABLED = booleanPreferencesKey("block_adult_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val PIN_LOCKOUT_UNTIL_MS = longPreferencesKey("pin_lockout_until_ms")
        val FOCUS_END_EPOCH_MS = longPreferencesKey("focus_end_epoch_ms")
        val FOCUS_DURATION_MIN = intPreferencesKey("focus_duration_min")
        val FOCUS_LABEL = stringPreferencesKey("focus_label")
        val MCP_TOKEN = stringPreferencesKey("mcp_token")
        val MCP_BRIDGE_ID = stringPreferencesKey("mcp_bridge_id")
        val MCP_BRIDGE_SECRET = stringPreferencesKey("mcp_bridge_secret")
        val MCP_SERVER_24H_ENABLED = booleanPreferencesKey("mcp_server_24h_enabled")
        val SLEEP_SCREEN_LOCK_ENABLED = booleanPreferencesKey("sleep_screen_lock_enabled")
        val LAST_SLEEP_LOCK_WINDOW = stringPreferencesKey("last_sleep_lock_window")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val OVERLAY_SIZE_DP = intPreferencesKey("overlay_size_dp")
        val OVERLAY_AUTO_HIDE_ENABLED = booleanPreferencesKey("overlay_auto_hide_enabled")
        val OVERLAY_AUTO_HIDE_SECONDS = intPreferencesKey("overlay_auto_hide_seconds")
        val MASCOT_VISUAL_STYLE = stringPreferencesKey("mascot_visual_style")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_FOCUS_TAGS = stringSetPreferencesKey("selected_focus_tags")
        val USER_NAME = stringPreferencesKey("user_name")
        val MASCOT_NAME = stringPreferencesKey("mascot_name")
        val DAILY_FOCUS_GOAL_MIN = intPreferencesKey("daily_focus_goal_min")
        val PRIMARY_DISTRACTION = stringPreferencesKey("primary_distraction")
        val RESTORE_OVERLAY_ON_BOOT = booleanPreferencesKey("restore_overlay_on_boot")
        val BOOT_NOTIFY_ENABLED = booleanPreferencesKey("boot_notify_enabled")
        val UPDATE_SOURCE_URL = stringPreferencesKey("update_source_url")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val DISMISSED_UPDATE_VERSION = stringPreferencesKey("dismissed_update_version")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val USE_WITHOUT_ACCOUNT = booleanPreferencesKey("use_without_account")
        val VISUAL_SHIELD_DESIRED = booleanPreferencesKey("visual_shield_desired")
        val VISUAL_SCAN_INTERVAL_SEC = intPreferencesKey("visual_scan_interval_sec")
        val PINTEREST_LINK_BLOCK_ENABLED = booleanPreferencesKey("pinterest_link_block_enabled")
        val SETTINGS_SELF_PROTECT_ENABLED = booleanPreferencesKey("settings_self_protect_enabled")
        val TEMP_SETTINGS_UNLOCK_UNTIL_MS = longPreferencesKey("temp_settings_unlock_until_ms")
        val PROTECT_A11Y_ARMED = booleanPreferencesKey("protect_a11y_armed")
        val PROTECT_OVERLAY_ARMED = booleanPreferencesKey("protect_overlay_armed")
        val PROTECT_ADMIN_ARMED = booleanPreferencesKey("protect_admin_armed")
        val PROACTIVE_MASCOT_ENABLED = booleanPreferencesKey("proactive_mascot_enabled")
        val MASCOT_MUTE_UNTIL_MS = longPreferencesKey("mascot_mute_until_ms")
        val DIAGNOSIS_SCORE = intPreferencesKey("diagnosis_score")
        val DIAGNOSIS_LEVEL = stringPreferencesKey("diagnosis_level")
        val ESTIMATED_DAILY_HOURS = floatPreferencesKey("estimated_daily_hours")
        val PROTECTION_PRESET = stringPreferencesKey("protection_preset")
        val ACCOUNT_EMAIL = stringPreferencesKey("account_email")
        val TERMS_ACCEPTED_VERSION = stringPreferencesKey("terms_accepted_version")
        val TERMS_ACCEPTED_AT_MS = longPreferencesKey("terms_accepted_at_ms")
    }

    val themeMode: Flow<ThemeMode> = context.runsDataStore.data.map { ThemeMode.fromKey(it[Keys.THEME_MODE]) }
    val darkTheme: Flow<Boolean> = context.runsDataStore.data.map { ThemeMode.fromKey(it[Keys.THEME_MODE]) != ThemeMode.LIGHT }
    val vpnDesiredActive: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.VPN_DESIRED_ACTIVE] ?: false }
    val autoStartOnBoot: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.AUTO_START_BOOT] ?: true }
    val notificationsEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.NOTIFICATIONS_ENABLED] ?: true }
    val blockAdultEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.BLOCK_ADULT_ENABLED] ?: true }
    val hasPin: Flow<Boolean> = context.runsDataStore.data.map { !it[Keys.PIN_HASH].isNullOrBlank() }
    val failedPinAttempts: Flow<Int> = context.runsDataStore.data.map { it[Keys.FAILED_PIN_ATTEMPTS] ?: 0 }
    val pinLockoutUntilMs: Flow<Long> = context.runsDataStore.data.map { it[Keys.PIN_LOCKOUT_UNTIL_MS] ?: 0L }
    val focusEndEpochMs: Flow<Long> = context.runsDataStore.data.map { it[Keys.FOCUS_END_EPOCH_MS] ?: 0L }
    val focusDurationMin: Flow<Int> = context.runsDataStore.data.map { it[Keys.FOCUS_DURATION_MIN] ?: 25 }
    val focusLabel: Flow<String> = context.runsDataStore.data.map { it[Keys.FOCUS_LABEL] ?: "Foco profundo" }
    val mcpToken: Flow<String> = context.runsDataStore.data.map { it[Keys.MCP_TOKEN] ?: "" }
    val mcpBridgeId: Flow<String> = context.runsDataStore.data.map { it[Keys.MCP_BRIDGE_ID] ?: "" }
    val mcpBridgeSecret: Flow<String> = context.runsDataStore.data.map { it[Keys.MCP_BRIDGE_SECRET] ?: "" }
    val mcpServer24hEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.MCP_SERVER_24H_ENABLED] ?: true }
    val sleepScreenLockEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.SLEEP_SCREEN_LOCK_ENABLED] ?: true }
    val overlayEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.OVERLAY_ENABLED] ?: false }
    val overlaySizeDp: Flow<Int> = context.runsDataStore.data.map { it[Keys.OVERLAY_SIZE_DP] ?: 68 }
    val overlayAutoHideEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.OVERLAY_AUTO_HIDE_ENABLED] ?: true }
    val overlayAutoHideSeconds: Flow<Int> = context.runsDataStore.data.map { (it[Keys.OVERLAY_AUTO_HIDE_SECONDS] ?: 8).coerceIn(4, 30) }
    val mascotVisualStyle: Flow<String> = context.runsDataStore.data.map { it[Keys.MASCOT_VISUAL_STYLE] ?: "AIMO_FLAT" }
    val onboardingCompleted: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.ONBOARDING_COMPLETED] ?: false }
    val selectedFocusTags: Flow<Set<String>> = context.runsDataStore.data.map { it[Keys.SELECTED_FOCUS_TAGS] ?: emptySet() }
    val userName: Flow<String> = context.runsDataStore.data.map { it[Keys.USER_NAME] ?: "" }
    val mascotName: Flow<String> = context.runsDataStore.data.map { (it[Keys.MASCOT_NAME] ?: "Winners").ifBlank { "Winners" } }
    val dailyFocusGoalMinutes: Flow<Int> = context.runsDataStore.data.map { it[Keys.DAILY_FOCUS_GOAL_MIN] ?: 60 }
    val primaryDistraction: Flow<String> = context.runsDataStore.data.map { it[Keys.PRIMARY_DISTRACTION] ?: "" }
    val restoreOverlayOnBoot: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.RESTORE_OVERLAY_ON_BOOT] ?: true }
    val bootNotifyEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.BOOT_NOTIFY_ENABLED] ?: true }
    val updateSourceUrl: Flow<String> = context.runsDataStore.data.map { it[Keys.UPDATE_SOURCE_URL] ?: "" }
    val autoCheckUpdates: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.AUTO_CHECK_UPDATES] ?: true }
    val dismissedUpdateVersion: Flow<String> = context.runsDataStore.data.map { it[Keys.DISMISSED_UPDATE_VERSION] ?: "" }
    val lastUpdateCheckMs: Flow<Long> = context.runsDataStore.data.map { it[Keys.LAST_UPDATE_CHECK_MS] ?: 0L }
    val useWithoutAccount: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.USE_WITHOUT_ACCOUNT] ?: false }
    val visualShieldDesired: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.VISUAL_SHIELD_DESIRED] ?: false }
    val visualScanIntervalSeconds: Flow<Int> = context.runsDataStore.data.map { (it[Keys.VISUAL_SCAN_INTERVAL_SEC] ?: 7).coerceIn(5, 20) }
    val pinterestLinkBlockEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.PINTEREST_LINK_BLOCK_ENABLED] ?: true }
    val settingsSelfProtectEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.SETTINGS_SELF_PROTECT_ENABLED] ?: true }
    val tempSettingsUnlockUntilMs: Flow<Long> = context.runsDataStore.data.map { it[Keys.TEMP_SETTINGS_UNLOCK_UNTIL_MS] ?: 0L }
    val proactiveMascotEnabled: Flow<Boolean> = context.runsDataStore.data.map { it[Keys.PROACTIVE_MASCOT_ENABLED] ?: true }
    val mascotMuteUntilMs: Flow<Long> = context.runsDataStore.data.map { it[Keys.MASCOT_MUTE_UNTIL_MS] ?: 0L }
    val diagnosisScore: Flow<Int> = context.runsDataStore.data.map { it[Keys.DIAGNOSIS_SCORE] ?: 0 }
    val diagnosisLevel: Flow<String> = context.runsDataStore.data.map { it[Keys.DIAGNOSIS_LEVEL] ?: "" }
    val estimatedDailyHours: Flow<Float> = context.runsDataStore.data.map { it[Keys.ESTIMATED_DAILY_HOURS] ?: 0f }
    val protectionPreset: Flow<String> = context.runsDataStore.data.map { it[Keys.PROTECTION_PRESET] ?: "EQUILIBRADO" }
    val accountEmail: Flow<String> = context.runsDataStore.data.map { it[Keys.ACCOUNT_EMAIL] ?: "" }
    val termsAcceptedVersion: Flow<String> = context.runsDataStore.data.map { it[Keys.TERMS_ACCEPTED_VERSION] ?: "" }
    val termsAcceptedAtMs: Flow<Long> = context.runsDataStore.data.map { it[Keys.TERMS_ACCEPTED_AT_MS] ?: 0L }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.runsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        setThemeMode(if (enabled) ThemeMode.DARK else ThemeMode.LIGHT)
    }

    suspend fun setVpnDesiredActive(active: Boolean) {
        context.runsDataStore.edit { it[Keys.VPN_DESIRED_ACTIVE] = active }
    }

    suspend fun setAutoStartOnBoot(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.AUTO_START_BOOT] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setRestoreOverlayOnBoot(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.RESTORE_OVERLAY_ON_BOOT] = enabled }
    }

    suspend fun setBootNotifyEnabled(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.BOOT_NOTIFY_ENABLED] = enabled }
    }

    suspend fun setUpdateSourceUrl(url: String) {
        context.runsDataStore.edit { it[Keys.UPDATE_SOURCE_URL] = url.trim().take(240) }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setDismissedUpdateVersion(version: String) {
        context.runsDataStore.edit { it[Keys.DISMISSED_UPDATE_VERSION] = version.trim().take(40) }
    }

    suspend fun setLastUpdateCheckMs(epochMs: Long) {
        context.runsDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = epochMs }
    }

    suspend fun setUseWithoutAccount(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.USE_WITHOUT_ACCOUNT] = enabled }
    }

    suspend fun setVisualShieldDesired(desired: Boolean) {
        context.runsDataStore.edit { it[Keys.VISUAL_SHIELD_DESIRED] = desired }
    }

    suspend fun setVisualScanIntervalSeconds(seconds: Int) {
        context.runsDataStore.edit { it[Keys.VISUAL_SCAN_INTERVAL_SEC] = seconds.coerceIn(5, 20) }
    }

    suspend fun getVisualScanIntervalSecondsSnapshot(): Int {
        return (context.runsDataStore.data.first()[Keys.VISUAL_SCAN_INTERVAL_SEC] ?: 7).coerceIn(5, 20)
    }

    suspend fun setPinterestLinkBlockEnabled(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.PINTEREST_LINK_BLOCK_ENABLED] = enabled }
    }

    suspend fun setSettingsSelfProtectEnabled(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.SETTINGS_SELF_PROTECT_ENABLED] = enabled }
    }

    suspend fun setTempSettingsUnlockUntilMs(epochMs: Long) {
        context.runsDataStore.edit { it[Keys.TEMP_SETTINGS_UNLOCK_UNTIL_MS] = epochMs }
    }

    suspend fun getTempSettingsUnlockUntilMsSnapshot(): Long {
        return context.runsDataStore.data.first()[Keys.TEMP_SETTINGS_UNLOCK_UNTIL_MS] ?: 0L
    }

    suspend fun setProactiveMascotEnabled(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.PROACTIVE_MASCOT_ENABLED] = enabled }
    }

    suspend fun isProactiveMascotEnabledSnapshot(): Boolean {
        return context.runsDataStore.data.first()[Keys.PROACTIVE_MASCOT_ENABLED] ?: true
    }

    suspend fun setMascotMuteUntilMs(epochMs: Long) {
        context.runsDataStore.edit { it[Keys.MASCOT_MUTE_UNTIL_MS] = epochMs }
    }

    suspend fun getMascotMuteUntilMsSnapshot(): Long {
        return context.runsDataStore.data.first()[Keys.MASCOT_MUTE_UNTIL_MS] ?: 0L
    }

    suspend fun setArmedProtections(a11y: Boolean? = null, overlay: Boolean? = null, admin: Boolean? = null) {
        context.runsDataStore.edit {
            if (a11y != null) it[Keys.PROTECT_A11Y_ARMED] = a11y
            if (overlay != null) it[Keys.PROTECT_OVERLAY_ARMED] = overlay
            if (admin != null) it[Keys.PROTECT_ADMIN_ARMED] = admin
        }
    }

    suspend fun getArmedProtectionsSnapshot(): Triple<Boolean, Boolean, Boolean> {
        val p = context.runsDataStore.data.first()
        return Triple(
            p[Keys.PROTECT_A11Y_ARMED] ?: false,
            p[Keys.PROTECT_OVERLAY_ARMED] ?: false,
            p[Keys.PROTECT_ADMIN_ARMED] ?: false
        )
    }

    suspend fun setBlockAdultEnabled(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.BLOCK_ADULT_ENABLED] = enabled }
    }

    suspend fun savePinHash(hash: String, salt: String) {
        context.runsDataStore.edit {
            it[Keys.PIN_HASH] = hash
            it[Keys.PIN_SALT] = salt
            it[Keys.FAILED_PIN_ATTEMPTS] = 0
            it[Keys.PIN_LOCKOUT_UNTIL_MS] = 0L
        }
    }

    suspend fun clearPin() {
        context.runsDataStore.edit {
            it.remove(Keys.PIN_HASH)
            it.remove(Keys.PIN_SALT)
            it[Keys.FAILED_PIN_ATTEMPTS] = 0
            it[Keys.PIN_LOCKOUT_UNTIL_MS] = 0L
        }
    }

    suspend fun getPinCredentials(): Pair<String, String>? {
        val prefs = context.runsDataStore.data.first()
        val hash = prefs[Keys.PIN_HASH] ?: return null
        val salt = prefs[Keys.PIN_SALT] ?: return null
        return hash to salt
    }

    suspend fun setFailedPinAttempts(count: Int) {
        context.runsDataStore.edit { it[Keys.FAILED_PIN_ATTEMPTS] = count }
    }

    suspend fun setPinLockoutUntilMs(epochMs: Long) {
        context.runsDataStore.edit { it[Keys.PIN_LOCKOUT_UNTIL_MS] = epochMs.coerceAtLeast(0L) }
    }

    suspend fun getPinLockoutUntilMsSnapshot(): Long {
        return context.runsDataStore.data.first()[Keys.PIN_LOCKOUT_UNTIL_MS] ?: 0L
    }

    suspend fun saveFocusSession(endEpochMs: Long, durationMin: Int, label: String) {
        context.runsDataStore.edit {
            it[Keys.FOCUS_END_EPOCH_MS] = endEpochMs
            it[Keys.FOCUS_DURATION_MIN] = durationMin
            it[Keys.FOCUS_LABEL] = label
        }
    }

    suspend fun clearFocusSession() {
        context.runsDataStore.edit { it[Keys.FOCUS_END_EPOCH_MS] = 0L }
    }

    suspend fun saveMcpToken(token: String) {
        context.runsDataStore.edit { it[Keys.MCP_TOKEN] = token }
    }

    suspend fun revokeMcpToken() {
        context.runsDataStore.edit { it.remove(Keys.MCP_TOKEN) }
    }

    suspend fun getMcpTokenSnapshot(): String {
        return context.runsDataStore.data.first()[Keys.MCP_TOKEN] ?: ""
    }

    suspend fun ensureMcpBridgeCredentials(preferredBridgeId: String? = null): Pair<String, String> {
        val current = context.runsDataStore.data.first()
        val existingId = current[Keys.MCP_BRIDGE_ID].orEmpty()
        val existingSecret = current[Keys.MCP_BRIDGE_SECRET].orEmpty()
        val finalId = preferredBridgeId?.takeIf { it.isNotBlank() } ?: existingId.ifBlank { randomToken("runs-", 10) }
        val finalSecret = existingSecret.ifBlank { randomToken("rk_", 28) }
        if (finalId != existingId || finalSecret != existingSecret) {
            context.runsDataStore.edit {
                it[Keys.MCP_BRIDGE_ID] = finalId
                it[Keys.MCP_BRIDGE_SECRET] = finalSecret
            }
        }
        return finalId to finalSecret
    }

    suspend fun regenerateMcpBridgeSecret(): String {
        val next = randomToken("rk_", 28)
        context.runsDataStore.edit { it[Keys.MCP_BRIDGE_SECRET] = next }
        return next
    }

    suspend fun setMcpServer24hEnabled(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.MCP_SERVER_24H_ENABLED] = enabled }
    }

    suspend fun isMcpServer24hEnabledSnapshot(): Boolean {
        return context.runsDataStore.data.first()[Keys.MCP_SERVER_24H_ENABLED] ?: true
    }

    suspend fun setSleepScreenLockEnabled(enabled: Boolean) {
        context.runsDataStore.edit { it[Keys.SLEEP_SCREEN_LOCK_ENABLED] = enabled }
    }

    suspend fun isSleepScreenLockEnabledSnapshot(): Boolean {
        return context.runsDataStore.data.first()[Keys.SLEEP_SCREEN_LOCK_ENABLED] ?: true
    }

    suspend fun getLastSleepLockWindow(): String {
        return context.runsDataStore.data.first()[Keys.LAST_SLEEP_LOCK_WINDOW] ?: ""
    }

    suspend fun setLastSleepLockWindow(key: String) {
        context.runsDataStore.edit { it[Keys.LAST_SLEEP_LOCK_WINDOW] = key }
    }

    suspend fun setOverlayConfig(enabled: Boolean, sizeDp: Int? = null) {
        context.runsDataStore.edit {
            it[Keys.OVERLAY_ENABLED] = enabled
            if (sizeDp != null) it[Keys.OVERLAY_SIZE_DP] = sizeDp.coerceIn(52, 96)
        }
    }

    suspend fun setOverlayAutoHide(enabled: Boolean, seconds: Int? = null) {
        context.runsDataStore.edit {
            it[Keys.OVERLAY_AUTO_HIDE_ENABLED] = enabled
            if (seconds != null) it[Keys.OVERLAY_AUTO_HIDE_SECONDS] = seconds.coerceIn(4, 30)
        }
    }

    suspend fun setMascotVisualStyle(styleKey: String) {
        context.runsDataStore.edit { it[Keys.MASCOT_VISUAL_STYLE] = styleKey }
    }

    suspend fun getMascotVisualStyleSnapshot(): String {
        return context.runsDataStore.data.first()[Keys.MASCOT_VISUAL_STYLE] ?: "AIMO_FLAT"
    }

    suspend fun isVpnDesiredActiveSnapshot(): Boolean {
        return context.runsDataStore.data.first()[Keys.VPN_DESIRED_ACTIVE] ?: false
    }

    suspend fun isAutoStartOnBootSnapshot(): Boolean {
        return context.runsDataStore.data.first()[Keys.AUTO_START_BOOT] ?: true
    }

    suspend fun getBootRestoreSnapshot(): BootRestorePrefs {
        val p = context.runsDataStore.data.first()
        return BootRestorePrefs(
            autoStartOnBoot = p[Keys.AUTO_START_BOOT] ?: true,
            vpnDesiredActive = p[Keys.VPN_DESIRED_ACTIVE] ?: false,
            restoreOverlayOnBoot = p[Keys.RESTORE_OVERLAY_ON_BOOT] ?: true,
            overlayEnabled = p[Keys.OVERLAY_ENABLED] ?: false,
            overlaySizeDp = (p[Keys.OVERLAY_SIZE_DP] ?: 68).coerceIn(52, 96),
            overlayAutoHideEnabled = p[Keys.OVERLAY_AUTO_HIDE_ENABLED] ?: true,
            overlayAutoHideSeconds = (p[Keys.OVERLAY_AUTO_HIDE_SECONDS] ?: 8).coerceIn(4, 30),
            mascotVisualStyle = p[Keys.MASCOT_VISUAL_STYLE] ?: "AIMO_FLAT",
            bootNotifyEnabled = p[Keys.BOOT_NOTIFY_ENABLED] ?: true,
            notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
            mcpServer24hEnabled = p[Keys.MCP_SERVER_24H_ENABLED] ?: true
        )
    }

    suspend fun setUserName(name: String) {
        context.runsDataStore.edit { it[Keys.USER_NAME] = name.trim().take(40) }
    }

    suspend fun setMascotName(name: String) {
        val clean = name.trim().take(24).ifBlank { "Winners" }
        context.runsDataStore.edit { it[Keys.MASCOT_NAME] = clean }
    }

    suspend fun setDailyFocusGoalMinutes(minutes: Int) {
        context.runsDataStore.edit { it[Keys.DAILY_FOCUS_GOAL_MIN] = minutes.coerceIn(15, 360) }
    }

    suspend fun setPrimaryDistraction(distraction: String) {
        context.runsDataStore.edit { it[Keys.PRIMARY_DISTRACTION] = distraction.trim().take(60) }
    }

    suspend fun setProtectionPreset(presetKey: String) {
        context.runsDataStore.edit { it[Keys.PROTECTION_PRESET] = presetKey.trim().uppercase() }
    }

    suspend fun setSelectedFocusTags(tags: Set<String>) {
        context.runsDataStore.edit { it[Keys.SELECTED_FOCUS_TAGS] = tags.map { t -> t.trim().take(32) }.filter { t -> t.isNotBlank() }.take(12).toSet() }
    }

    suspend fun setAccountEmail(email: String) {
        context.runsDataStore.edit { it[Keys.ACCOUNT_EMAIL] = email.trim().take(160) }
    }

    suspend fun setTermsAccepted(version: String, acceptedAtMs: Long = System.currentTimeMillis()) {
        context.runsDataStore.edit {
            it[Keys.TERMS_ACCEPTED_VERSION] = version.trim().take(24)
            it[Keys.TERMS_ACCEPTED_AT_MS] = acceptedAtMs.coerceAtLeast(0L)
        }
    }

    suspend fun getTermsAcceptedSnapshot(): Pair<String, Long> {
        val p = context.runsDataStore.data.first()
        return (p[Keys.TERMS_ACCEPTED_VERSION] ?: "") to (p[Keys.TERMS_ACCEPTED_AT_MS] ?: 0L)
    }

    suspend fun completeOnboarding(
        focusTags: Set<String>,
        userName: String = "",
        mascotName: String = "Winners",
        dailyFocusGoalMinutes: Int = 60,
        primaryDistraction: String = "",
        diagnosisScore: Int = 0,
        diagnosisLevel: String = "",
        estimatedDailyHours: Float = 0f,
        protectionPreset: String = "EQUILIBRADO"
    ) {
        context.runsDataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = true
            it[Keys.SELECTED_FOCUS_TAGS] = focusTags
            it[Keys.USER_NAME] = userName.trim().take(40)
            it[Keys.MASCOT_NAME] = mascotName.trim().take(24).ifBlank { "Winners" }
            it[Keys.DAILY_FOCUS_GOAL_MIN] = dailyFocusGoalMinutes.coerceIn(15, 360)
            it[Keys.PRIMARY_DISTRACTION] = primaryDistraction.trim().take(60)
            if (diagnosisScore > 0) it[Keys.DIAGNOSIS_SCORE] = diagnosisScore.coerceIn(0, 100)
            if (diagnosisLevel.isNotBlank()) it[Keys.DIAGNOSIS_LEVEL] = diagnosisLevel.trim().uppercase()
            if (estimatedDailyHours > 0f) it[Keys.ESTIMATED_DAILY_HOURS] = estimatedDailyHours.coerceIn(0.5f, 16f)
            it[Keys.PROTECTION_PRESET] = protectionPreset.trim().uppercase().ifBlank { "EQUILIBRADO" }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.runsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    private fun randomToken(prefix: String, length: Int): String {
        val alphabet = "abcdefghijkmnopqrstuvwxyz23456789"
        val rng = SecureRandom()
        val sb = StringBuilder(prefix)
        repeat(length) { sb.append(alphabet[rng.nextInt(alphabet.length)]) }
        return sb.toString()
    }

    companion object {
        const val CURRENT_TERMS_VERSION = "2.0.1"
    }
}

data class BootRestorePrefs(
    val autoStartOnBoot: Boolean,
    val vpnDesiredActive: Boolean,
    val restoreOverlayOnBoot: Boolean,
    val overlayEnabled: Boolean,
    val overlaySizeDp: Int,
    val overlayAutoHideEnabled: Boolean = true,
    val overlayAutoHideSeconds: Int = 8,
    val mascotVisualStyle: String = "AIMO_FLAT",
    val bootNotifyEnabled: Boolean,
    val notificationsEnabled: Boolean,
    val mcpServer24hEnabled: Boolean = true
)
