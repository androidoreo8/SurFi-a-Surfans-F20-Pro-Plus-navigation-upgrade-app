package com.surfans.ipodwheel

import android.content.Context
import android.graphics.Color
import android.os.Build

enum class ScrollAxis(val label: String) {
    VERTICAL("Vertical"),
    HORIZONTAL("Horizontal");

    companion object {
        fun fromName(name: String?): ScrollAxis =
            entries.firstOrNull { it.name == name } ?: VERTICAL
    }
}

enum class WheelMode(val label: String) {
    FOCUS("Focus Highlight"),
    SWIPE("Swipe Gesture");

    companion object {
        fun fromName(name: String?): WheelMode =
            entries.firstOrNull { it.name == name } ?: FOCUS
    }
}

enum class CenterVolAction(val label: String) {
    SMART_FOCUS_OR_PLAY("Smart (Click Focus or Play/Pause)"),
    PLAY_PAUSE("Play / Pause"),
    CENTER_TAP("Tap Screen Center");

    companion object {
        fun fromName(name: String?): CenterVolAction =
            entries.firstOrNull { it.name == name } ?: SMART_FOCUS_OR_PLAY
    }
}

enum class CardinalDirection(
    val index: Int,
    val label: String,
    val angleDeg: Float
) {
    TOP(0, "Top", -90f),
    TOP_RIGHT(1, "Top-Right", -45f),
    RIGHT(2, "Right", 0f),
    BOTTOM_RIGHT(3, "Bottom-Right", 45f),
    BOTTOM(4, "Bottom", 90f),
    BOTTOM_LEFT(5, "Bottom-Left", 135f),
    LEFT(6, "Left", 180f),
    TOP_LEFT(7, "Top-Left", 225f);

    companion object {
        fun activeDirections(slotCount: Int): List<CardinalDirection> =
            if (slotCount >= 8) entries.toList() else listOf(TOP, RIGHT, BOTTOM, LEFT)
    }
}

enum class RadialActionType(val id: String, val defaultLabel: String) {
    QUICK_SETTINGS("quick_settings", "Quick Settings"),
    NOTIFICATIONS("notifications", "Notifications"),
    LOCK_SCREEN("lock_screen", "Lock Screen"),
    SCREENSHOT("screenshot", "Screenshot"),
    TOGGLE_SWIPE_MODE("toggle_swipe", "Swipe / Focus"),
    TOGGLE_AXIS("toggle_axis", "Vert / Horiz"),
    RECENTS("recents", "Recent Apps"),
    BACK("back", "Back"),
    HOME("home", "Home"),
    MEDIA_PLAY_PAUSE("media_play_pause", "Play / Pause"),
    MEDIA_NEXT("media_next", "Next Track"),
    MEDIA_PREV("media_prev", "Prev Track"),
    SEEK_FORWARD_15("seek_fwd_15", "Seek +15s"),
    SEEK_BACK_15("seek_back_15", "Seek -15s"),
    MUTE_TOGGLE("mute_toggle", "Mute / Unmute"),
    BRIGHTNESS_UP("brightness_up", "Bright +"),
    BRIGHTNESS_DOWN("brightness_down", "Bright -"),
    KEEP_SCREEN_ON("keep_screen_on", "Keep Awake"),
    POCKET_LOCK("pocket_lock", "Pocket Lock"),
    OPEN_SURFI_SETTINGS("open_settings", "SurFí Settings"),
    LAUNCH_APP("launch_app", "Launch App"),
    MUSIC_SHUFFLE("music_shuffle", "Shuffle"),
    MUSIC_REPEAT("music_repeat", "Repeat"),
    MUSIC_LIKE("music_like", "Like / Fav"),
    MUSIC_ADD_PLAYLIST("music_add_playlist", "Add Playlist"),
    MUSIC_LIBRARY("music_library", "Library"),
    MUSIC_QUEUE("music_queue", "Queue"),
    MUSIC_SEARCH("music_search", "Search Music"),
    MUSIC_CUSTOM_LABEL("music_custom_label", "Custom Button"),
    SCREEN_TAP_MACRO("screen_tap_macro", "Tap Spot");

    companion object {
        fun fromId(id: String?): RadialActionType =
            entries.firstOrNull { it.id == id } ?: QUICK_SETTINGS
    }
}

data class RadialSlotConfig(
    val direction: CardinalDirection,
    val actionType: RadialActionType,
    val customLabel: String? = null,
    val packageName: String? = null,
    val matchQuery: String? = null,
    val tapXRatio: Float = -1f,
    val tapYRatio: Float = -1f
) {
    val displayLabel: String
        get() = customLabel?.takeIf { it.isNotBlank() } ?: actionType.defaultLabel
}

data class AppProfileInfo(
    val packageName: String,
    val label: String,
    val preferredWheelMode: WheelMode? = null
)

object WheelConfigStore {
    const val GLOBAL_PROFILE_ID = "global"

    const val DEFAULT_SWIPE_SENSITIVITY = 55
    const val DEFAULT_WHEEL_DEBOUNCE_MS = 42
    const val DEFAULT_LONG_PRESS_MS = 450
    const val DEFAULT_HAPTIC_STRENGTH = 75
    const val DEFAULT_INVERT_WHEEL = false
    const val DEFAULT_SCREEN_OFF_PASSTHROUGH = true
    const val DEFAULT_AUTO_SWITCH_APP = true
    const val DEFAULT_REDUCE_ANIMATIONS = false

    private const val PREFS_NAME = "f20_wheel_prefs"
    private const val KEY_INVERT_WHEEL = "invert_wheel"
    private const val KEY_NAV_MODE = "persisted_nav_mode"
    private const val KEY_SCROLL_AXIS = "persisted_scroll_axis"
    private const val KEY_WHEEL_MODE = "persisted_wheel_mode"
    private const val KEY_HIDE_FROM_RECENTS = "hide_from_recents"
    private const val KEY_SCREEN_OFF_PASSTHROUGH = "screen_off_volume_passthrough"
    private const val KEY_WHEEL_SLOT_COUNT = "wheel_slot_count"
    private const val KEY_SWIPE_SENSITIVITY = "swipe_sensitivity"
    private const val KEY_WHEEL_DEBOUNCE_MS = "wheel_debounce_ms"
    private const val KEY_LONG_PRESS_MS = "long_press_delay_ms"
    private const val KEY_HAPTIC_STRENGTH = "haptic_strength"
    private const val KEY_CENTER_VOL_ACTION = "center_vol_action"
    private const val KEY_AUTO_SWITCH_APP = "auto_switch_per_app"
    private const val KEY_REDUCE_ANIMATIONS = "reduce_animations"
    private const val KEY_THEME_ID = "selected_theme_id"
    private const val KEY_APP_PROFILES = "app_profile_packages"
    private const val KEY_PROFILE_LABEL_PREFIX = "profile_label_"
    private const val KEY_PROFILE_WHEEL_MODE_PREFIX = "profile_wheel_mode_"

    private const val KEY_SLOT_TYPE_PREFIX = "radial_type_"
    private const val KEY_SLOT_LABEL_PREFIX = "radial_label_"
    private const val KEY_SLOT_PKG_PREFIX = "radial_pkg_"
    private const val KEY_SLOT_QUERY_PREFIX = "radial_query_"
    private const val KEY_SLOT_TAP_X_PREFIX = "radial_tapx_"
    private const val KEY_SLOT_TAP_Y_PREFIX = "radial_tapy_"

    @Volatile var invertWheelDirection: Boolean = DEFAULT_INVERT_WHEEL; private set
    @Volatile var persistedNavMode: Boolean = true; private set
    @Volatile var persistedScrollAxis: ScrollAxis = ScrollAxis.VERTICAL; private set
    @Volatile var persistedWheelMode: WheelMode = WheelMode.FOCUS; private set
    @Volatile var hideFromRecents: Boolean = true; private set
    @Volatile var screenOffVolumePassthrough: Boolean = DEFAULT_SCREEN_OFF_PASSTHROUGH; private set
    @Volatile var wheelSlotCount: Int = 4; private set
    @Volatile var swipeSensitivity: Int = DEFAULT_SWIPE_SENSITIVITY; private set
    @Volatile var wheelDebounceMs: Int = DEFAULT_WHEEL_DEBOUNCE_MS; private set
    @Volatile var longPressDelayMs: Int = DEFAULT_LONG_PRESS_MS; private set
    @Volatile var hapticStrength: Int = DEFAULT_HAPTIC_STRENGTH; private set
    @Volatile var centerVolAction: CenterVolAction = CenterVolAction.SMART_FOCUS_OR_PLAY; private set
    @Volatile var autoSwitchPerApp: Boolean = DEFAULT_AUTO_SWITCH_APP; private set
    @Volatile var reduceAnimations: Boolean = DEFAULT_REDUCE_ANIMATIONS; private set
    @Volatile var selectedTheme: SurfiThemeId = SurfiThemeId.MATERIAL_YOU; private set
    @Volatile private var cachedPalette: MaterialYouPalette? = null
    @Volatile private var cachedPaletteTheme: SurfiThemeId? = null

    private fun defaultActionFor(dir: CardinalDirection): RadialActionType = when (dir) {
        CardinalDirection.TOP -> RadialActionType.QUICK_SETTINGS
        CardinalDirection.TOP_RIGHT -> RadialActionType.MUSIC_REPEAT
        CardinalDirection.RIGHT -> RadialActionType.MUSIC_SHUFFLE
        CardinalDirection.BOTTOM_RIGHT -> RadialActionType.MUSIC_LIKE
        CardinalDirection.BOTTOM -> RadialActionType.LOCK_SCREEN
        CardinalDirection.BOTTOM_LEFT -> RadialActionType.NOTIFICATIONS
        CardinalDirection.LEFT -> RadialActionType.TOGGLE_SWIPE_MODE
        CardinalDirection.TOP_LEFT -> RadialActionType.TOGGLE_AXIS
    }

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        invertWheelDirection = prefs.getBoolean(KEY_INVERT_WHEEL, false)
        persistedNavMode = prefs.getBoolean(KEY_NAV_MODE, true)
        persistedScrollAxis = ScrollAxis.fromName(prefs.getString(KEY_SCROLL_AXIS, ScrollAxis.VERTICAL.name))
        persistedWheelMode = WheelMode.fromName(prefs.getString(KEY_WHEEL_MODE, WheelMode.FOCUS.name))
        hideFromRecents = prefs.getBoolean(KEY_HIDE_FROM_RECENTS, true)
        screenOffVolumePassthrough = prefs.getBoolean(KEY_SCREEN_OFF_PASSTHROUGH, true)
        wheelSlotCount = if (prefs.getInt(KEY_WHEEL_SLOT_COUNT, 4) >= 8) 8 else 4
        swipeSensitivity = prefs.getInt(KEY_SWIPE_SENSITIVITY, 55).coerceIn(10, 100)
        wheelDebounceMs = prefs.getInt(KEY_WHEEL_DEBOUNCE_MS, 42).coerceIn(20, 110)
        longPressDelayMs = prefs.getInt(KEY_LONG_PRESS_MS, 450).coerceIn(250, 850)
        hapticStrength = prefs.getInt(KEY_HAPTIC_STRENGTH, 75).coerceIn(0, 100)
        centerVolAction = CenterVolAction.fromName(
            prefs.getString(KEY_CENTER_VOL_ACTION, CenterVolAction.SMART_FOCUS_OR_PLAY.name)
        )
        autoSwitchPerApp = prefs.getBoolean(KEY_AUTO_SWITCH_APP, DEFAULT_AUTO_SWITCH_APP)
        reduceAnimations = prefs.getBoolean(KEY_REDUCE_ANIMATIONS, DEFAULT_REDUCE_ANIMATIONS)
        selectedTheme = SurfiThemeId.fromId(prefs.getString(KEY_THEME_ID, SurfiThemeId.MATERIAL_YOU.id))
    }

    fun getSlots(context: Context, profileId: String = GLOBAL_PROFILE_ID): List<RadialSlotConfig> {
        load(context)
        val directions = CardinalDirection.activeDirections(wheelSlotCount)
        return readSlotsForDirections(context, profileId, directions)
    }

    private fun readSlotsForDirections(
        context: Context,
        profileId: String,
        directions: List<CardinalDirection>
    ): List<RadialSlotConfig> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = slotPrefixFor(profileId)
        return directions.map { dir ->
            val fallbackType = defaultActionFor(dir)
            val fallbackSlot = RadialSlotConfig(dir, fallbackType)
            val typeId = prefs.getString("${prefix}type_${dir.name}", null)
                ?: if (profileId == GLOBAL_PROFILE_ID) prefs.getString("$KEY_SLOT_TYPE_PREFIX${dir.name}", null) else null
            val actionType = if (typeId != null) RadialActionType.fromId(typeId) else fallbackType

            val label = prefs.getString("${prefix}label_${dir.name}", null)
                ?: if (profileId == GLOBAL_PROFILE_ID) prefs.getString("$KEY_SLOT_LABEL_PREFIX${dir.name}", null) else null
            val pkg = prefs.getString("${prefix}pkg_${dir.name}", null)
                ?: if (profileId == GLOBAL_PROFILE_ID) prefs.getString("$KEY_SLOT_PKG_PREFIX${dir.name}", null) else null
            val query = prefs.getString("${prefix}query_${dir.name}", null)
                ?: if (profileId == GLOBAL_PROFILE_ID) prefs.getString("$KEY_SLOT_QUERY_PREFIX${dir.name}", null) else null
            val tapX = prefs.getFloat("${prefix}tapx_${dir.name}", Float.MIN_VALUE).let {
                if (it != Float.MIN_VALUE) it
                else if (profileId == GLOBAL_PROFILE_ID) prefs.getFloat("$KEY_SLOT_TAP_X_PREFIX${dir.name}", -1f)
                else -1f
            }
            val tapY = prefs.getFloat("${prefix}tapy_${dir.name}", Float.MIN_VALUE).let {
                if (it != Float.MIN_VALUE) it
                else if (profileId == GLOBAL_PROFILE_ID) prefs.getFloat("$KEY_SLOT_TAP_Y_PREFIX${dir.name}", -1f)
                else -1f
            }

            when {
                actionType == RadialActionType.LAUNCH_APP && pkg.isNullOrBlank() -> fallbackSlot
                actionType == RadialActionType.MUSIC_CUSTOM_LABEL && query.isNullOrBlank() -> fallbackSlot
                actionType == RadialActionType.SCREEN_TAP_MACRO && (tapX < 0f || tapY < 0f) -> fallbackSlot
                else -> RadialSlotConfig(
                    direction = dir,
                    actionType = actionType,
                    customLabel = label,
                    packageName = pkg,
                    matchQuery = query,
                    tapXRatio = tapX,
                    tapYRatio = tapY
                )
            }
        }
    }

    fun saveSlot(
        context: Context,
        direction: CardinalDirection,
        actionType: RadialActionType,
        customLabel: String? = null,
        packageName: String? = null,
        matchQuery: String? = null,
        tapXRatio: Float = -1f,
        tapYRatio: Float = -1f,
        profileId: String = GLOBAL_PROFILE_ID
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = slotPrefixFor(profileId)
        val ed = prefs.edit()
            .putString("${prefix}type_${direction.name}", actionType.id)
            .putString("${prefix}label_${direction.name}", customLabel)
            .putString("${prefix}pkg_${direction.name}", packageName)
            .putString("${prefix}query_${direction.name}", matchQuery)
            .putFloat("${prefix}tapx_${direction.name}", tapXRatio)
            .putFloat("${prefix}tapy_${direction.name}", tapYRatio)

        if (profileId == GLOBAL_PROFILE_ID) {
            ed.putString("$KEY_SLOT_TYPE_PREFIX${direction.name}", actionType.id)
                .putString("$KEY_SLOT_LABEL_PREFIX${direction.name}", customLabel)
                .putString("$KEY_SLOT_PKG_PREFIX${direction.name}", packageName)
                .putString("$KEY_SLOT_QUERY_PREFIX${direction.name}", matchQuery)
                .putFloat("$KEY_SLOT_TAP_X_PREFIX${direction.name}", tapXRatio)
                .putFloat("$KEY_SLOT_TAP_Y_PREFIX${direction.name}", tapYRatio)
        }
        ed.apply()
    }

    fun getAppProfiles(context: Context): List<AppProfileInfo> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_APP_PROFILES, emptySet()).orEmpty()
        return set.map { pkg ->
            val label = prefs.getString("$KEY_PROFILE_LABEL_PREFIX$pkg", pkg) ?: pkg
            val modeName = prefs.getString("$KEY_PROFILE_WHEEL_MODE_PREFIX$pkg", null)
            val mode = if (modeName != null && WheelMode.entries.any { it.name == modeName }) {
                WheelMode.fromName(modeName)
            } else {
                null
            }
            AppProfileInfo(pkg, label, mode)
        }.sortedBy { it.label.lowercase() }
    }

    fun hasProfile(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_APP_PROFILES, emptySet())?.contains(packageName) == true
    }

    fun getEffectiveProfileId(context: Context, foregroundPackage: String?): String {
        load(context)
        if (!autoSwitchPerApp || foregroundPackage.isNullOrBlank()) return GLOBAL_PROFILE_ID
        return if (hasProfile(context, foregroundPackage)) foregroundPackage else GLOBAL_PROFILE_ID
    }

    fun getProfilePreferredWheelMode(context: Context, packageName: String): WheelMode? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val modeName = prefs.getString("$KEY_PROFILE_WHEEL_MODE_PREFIX$packageName", null) ?: return null
        return if (WheelMode.entries.any { it.name == modeName }) WheelMode.fromName(modeName) else null
    }

    fun setProfilePreferredWheelMode(context: Context, packageName: String, mode: WheelMode?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$KEY_PROFILE_WHEEL_MODE_PREFIX$packageName", mode?.name)
            .apply()
    }

    fun createAppProfile(context: Context, packageName: String, label: String, copyFromGlobal: Boolean = true) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = (prefs.getStringSet(KEY_APP_PROFILES, emptySet()) ?: emptySet()).toMutableSet()
        val alreadyExists = updated.contains(packageName)
        updated.add(packageName)
        prefs.edit()
            .putStringSet(KEY_APP_PROFILES, updated)
            .putString("$KEY_PROFILE_LABEL_PREFIX$packageName", label)
            .apply()

        if (!alreadyExists && copyFromGlobal) {
            val allGlobal = readSlotsForDirections(context, GLOBAL_PROFILE_ID, CardinalDirection.entries)
            for (slot in allGlobal) {
                saveSlot(
                    context = context,
                    direction = slot.direction,
                    actionType = slot.actionType,
                    customLabel = slot.customLabel,
                    packageName = slot.packageName,
                    matchQuery = slot.matchQuery,
                    tapXRatio = slot.tapXRatio,
                    tapYRatio = slot.tapYRatio,
                    profileId = packageName
                )
            }
        }
    }

    fun deleteAppProfile(context: Context, packageName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = (prefs.getStringSet(KEY_APP_PROFILES, emptySet()) ?: emptySet()).toMutableSet()
        updated.remove(packageName)
        val ed = prefs.edit()
            .putStringSet(KEY_APP_PROFILES, updated)
            .remove("$KEY_PROFILE_LABEL_PREFIX$packageName")
            .remove("$KEY_PROFILE_WHEEL_MODE_PREFIX$packageName")
        val prefix = slotPrefixFor(packageName)
        for (dir in CardinalDirection.entries) {
            ed.remove("${prefix}type_${dir.name}")
                .remove("${prefix}label_${dir.name}")
                .remove("${prefix}pkg_${dir.name}")
                .remove("${prefix}query_${dir.name}")
                .remove("${prefix}tapx_${dir.name}")
                .remove("${prefix}tapy_${dir.name}")
        }
        ed.apply()
    }

    private fun slotPrefixFor(profileId: String): String =
        if (profileId == GLOBAL_PROFILE_ID) "radial_" else "p_${profileId}_"

    fun setPersistedModes(
        context: Context,
        isNavigationMode: Boolean? = null,
        scrollAxis: ScrollAxis? = null,
        wheelMode: WheelMode? = null
    ) {
        val ed = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        isNavigationMode?.let {
            persistedNavMode = it
            ed.putBoolean(KEY_NAV_MODE, it)
        }
        scrollAxis?.let {
            persistedScrollAxis = it
            ed.putString(KEY_SCROLL_AXIS, it.name)
        }
        wheelMode?.let {
            persistedWheelMode = it
            ed.putString(KEY_WHEEL_MODE, it.name)
        }
        ed.apply()
    }

    fun setBooleanPref(context: Context, key: String, value: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(key, value).apply()
        load(context)
    }

    fun setIntPref(context: Context, key: String, value: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt(key, value).apply()
        load(context)
    }

    fun setInvertWheel(context: Context, invert: Boolean) = setBooleanPref(context, KEY_INVERT_WHEEL, invert)
    fun setHideFromRecents(context: Context, hide: Boolean) = setBooleanPref(context, KEY_HIDE_FROM_RECENTS, hide)
    fun setScreenOffVolumePassthrough(context: Context, enabled: Boolean) = setBooleanPref(context, KEY_SCREEN_OFF_PASSTHROUGH, enabled)
    fun setAutoSwitchPerApp(context: Context, enabled: Boolean) = setBooleanPref(context, KEY_AUTO_SWITCH_APP, enabled)
    fun setReduceAnimations(context: Context, enabled: Boolean) = setBooleanPref(context, KEY_REDUCE_ANIMATIONS, enabled)
    fun setWheelSlotCount(context: Context, count: Int) = setIntPref(context, KEY_WHEEL_SLOT_COUNT, if (count >= 8) 8 else 4)
    fun setSwipeSensitivity(context: Context, value: Int) = setIntPref(context, KEY_SWIPE_SENSITIVITY, value.coerceIn(10, 100))
    fun setWheelDebounceMs(context: Context, value: Int) = setIntPref(context, KEY_WHEEL_DEBOUNCE_MS, value.coerceIn(20, 110))
    fun setLongPressDelayMs(context: Context, value: Int) = setIntPref(context, KEY_LONG_PRESS_MS, value.coerceIn(250, 850))
    fun setHapticStrength(context: Context, value: Int) = setIntPref(context, KEY_HAPTIC_STRENGTH, value.coerceIn(0, 100))

    fun setCenterVolAction(context: Context, action: CenterVolAction) {
        centerVolAction = action
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CENTER_VOL_ACTION, action.name)
            .apply()
    }

    fun setSelectedTheme(context: Context, themeId: SurfiThemeId) {
        selectedTheme = themeId
        cachedPalette = null
        cachedPaletteTheme = null
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_ID, themeId.id)
            .apply()
    }

    fun resetWheelBehaviorDefaults(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SWIPE_SENSITIVITY, DEFAULT_SWIPE_SENSITIVITY)
            .putInt(KEY_WHEEL_DEBOUNCE_MS, DEFAULT_WHEEL_DEBOUNCE_MS)
            .putInt(KEY_LONG_PRESS_MS, DEFAULT_LONG_PRESS_MS)
            .putInt(KEY_HAPTIC_STRENGTH, DEFAULT_HAPTIC_STRENGTH)
            .putBoolean(KEY_INVERT_WHEEL, DEFAULT_INVERT_WHEEL)
            .putBoolean(KEY_SCREEN_OFF_PASSTHROUGH, DEFAULT_SCREEN_OFF_PASSTHROUGH)
            .putBoolean(KEY_AUTO_SWITCH_APP, DEFAULT_AUTO_SWITCH_APP)
            .putBoolean(KEY_REDUCE_ANIMATIONS, DEFAULT_REDUCE_ANIMATIONS)
            .putString(KEY_CENTER_VOL_ACTION, CenterVolAction.SMART_FOCUS_OR_PLAY.name)
            .apply()
        load(context)
    }

    fun isCompactDisplay(context: Context): Boolean {
        val cfg = context.resources.configuration
        val dm = context.resources.displayMetrics
        return cfg.smallestScreenWidthDp <= 340 || dm.widthPixels <= 540
    }

    fun resolvePalette(context: Context): MaterialYouPalette {
        val existing = cachedPalette
        if (existing != null && cachedPaletteTheme == selectedTheme) {
            return existing
        }
        load(context)
        val resolved = ThemePresets.resolve(context, selectedTheme)
        cachedPalette = resolved
        cachedPaletteTheme = selectedTheme
        return resolved
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
