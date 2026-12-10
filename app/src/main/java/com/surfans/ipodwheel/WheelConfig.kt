package com.surfans.ipodwheel

import android.content.Context
import android.graphics.Color
import android.os.Build

enum class ScrollAxis(val label: String) {
    VERTICAL("Vertical"),
    HORIZONTAL("Horizontal")
}

enum class WheelMode(val label: String) {
    FOCUS("Focus Highlight"),
    SWIPE("Swipe Gesture")
}

enum class CardinalDirection(val index: Int, val label: String) {
    TOP(0, "Top"),
    RIGHT(1, "Right"),
    BOTTOM(2, "Bottom"),
    LEFT(3, "Left");

    companion object {
        fun fromIndex(index: Int): CardinalDirection =
            entries.getOrElse(((index % 4) + 4) % 4) { TOP }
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
    MUTE_TOGGLE("mute_toggle", "Mute / Unmute"),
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

data class MaterialYouPalette(
    val accent: Int,
    val accentSoft: Int,
    val accentGlow: Int,
    val surfaceDeep: Int,
    val surfaceCard: Int,
    val surfaceElevated: Int,
    val textPrimary: Int,
    val textSecondary: Int
)

object WheelConfigStore {
    private const val PREFS_NAME = "f20_wheel_prefs"
    private const val KEY_INVERT_WHEEL = "invert_wheel"
    private const val KEY_SLOT_TYPE_PREFIX = "radial_type_"
    private const val KEY_SLOT_LABEL_PREFIX = "radial_label_"
    private const val KEY_SLOT_PKG_PREFIX = "radial_pkg_"
    private const val KEY_SLOT_QUERY_PREFIX = "radial_query_"
    private const val KEY_SLOT_TAP_X_PREFIX = "radial_tapx_"
    private const val KEY_SLOT_TAP_Y_PREFIX = "radial_tapy_"

    @Volatile
    var invertWheelDirection: Boolean = false
        private set

    @Volatile
    private var cachedSlots: List<RadialSlotConfig> = defaultSlots()

    private fun defaultSlots(): List<RadialSlotConfig> = listOf(
        RadialSlotConfig(CardinalDirection.TOP, RadialActionType.QUICK_SETTINGS),
        RadialSlotConfig(CardinalDirection.RIGHT, RadialActionType.MUSIC_SHUFFLE),
        RadialSlotConfig(CardinalDirection.BOTTOM, RadialActionType.LOCK_SCREEN),
        RadialSlotConfig(CardinalDirection.LEFT, RadialActionType.TOGGLE_SWIPE_MODE)
    )

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        invertWheelDirection = prefs.getBoolean(KEY_INVERT_WHEEL, false)

        val defaults = defaultSlots()
        cachedSlots = CardinalDirection.entries.mapIndexed { idx, dir ->
            val def = defaults[idx]
            val typeId = prefs.getString("$KEY_SLOT_TYPE_PREFIX${dir.name}", def.actionType.id)
            val actionType = RadialActionType.fromId(typeId)
            val label = prefs.getString("$KEY_SLOT_LABEL_PREFIX${dir.name}", null)
            val pkg = prefs.getString("$KEY_SLOT_PKG_PREFIX${dir.name}", null)
            val query = prefs.getString("$KEY_SLOT_QUERY_PREFIX${dir.name}", null)
            val tapX = prefs.getFloat("$KEY_SLOT_TAP_X_PREFIX${dir.name}", -1f)
            val tapY = prefs.getFloat("$KEY_SLOT_TAP_Y_PREFIX${dir.name}", -1f)

            when {
                actionType == RadialActionType.LAUNCH_APP && pkg.isNullOrBlank() -> def
                actionType == RadialActionType.MUSIC_CUSTOM_LABEL && query.isNullOrBlank() -> def
                actionType == RadialActionType.SCREEN_TAP_MACRO && (tapX < 0f || tapY < 0f) -> def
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

    fun getSlots(context: Context): List<RadialSlotConfig> {
        load(context)
        return cachedSlots
    }

    fun getSlot(direction: CardinalDirection): RadialSlotConfig =
        cachedSlots.getOrElse(direction.index) { defaultSlots()[direction.index] }

    fun setInvertWheel(context: Context, invert: Boolean) {
        invertWheelDirection = invert
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_INVERT_WHEEL, invert)
            .apply()
    }

    fun saveSlot(
        context: Context,
        direction: CardinalDirection,
        actionType: RadialActionType,
        customLabel: String? = null,
        packageName: String? = null,
        matchQuery: String? = null,
        tapXRatio: Float = -1f,
        tapYRatio: Float = -1f
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$KEY_SLOT_TYPE_PREFIX${direction.name}", actionType.id)
            .putString("$KEY_SLOT_LABEL_PREFIX${direction.name}", customLabel)
            .putString("$KEY_SLOT_PKG_PREFIX${direction.name}", packageName)
            .putString("$KEY_SLOT_QUERY_PREFIX${direction.name}", matchQuery)
            .putFloat("$KEY_SLOT_TAP_X_PREFIX${direction.name}", tapXRatio)
            .putFloat("$KEY_SLOT_TAP_Y_PREFIX${direction.name}", tapYRatio)
            .apply()
        load(context)
    }

    fun resolvePalette(context: Context): MaterialYouPalette {
        val defaultAccent = Color.parseColor("#38E8FF")
        val defaultSurfaceDeep = Color.parseColor("#101418")
        val defaultSurfaceCard = Color.parseColor("#1A2129")
        val defaultSurfaceElevated = Color.parseColor("#25303B")
        val defaultTextPrimary = Color.parseColor("#F1F5F9")
        val defaultTextSecondary = Color.parseColor("#9FB0C0")

        val accent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                context.getColor(android.R.color.system_accent1_200)
            } catch (_: Throwable) {
                defaultAccent
            }
        } else {
            defaultAccent
        }

        val surfaceDeep = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                blendColor(context.getColor(android.R.color.system_neutral1_900), Color.BLACK, 0.35f)
            } catch (_: Throwable) {
                defaultSurfaceDeep
            }
        } else {
            defaultSurfaceDeep
        }

        val surfaceCard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                blendColor(context.getColor(android.R.color.system_neutral1_800), Color.BLACK, 0.2f)
            } catch (_: Throwable) {
                defaultSurfaceCard
            }
        } else {
            defaultSurfaceCard
        }

        val surfaceElevated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                context.getColor(android.R.color.system_neutral2_700)
            } catch (_: Throwable) {
                defaultSurfaceElevated
            }
        } else {
            defaultSurfaceElevated
        }

        return MaterialYouPalette(
            accent = accent,
            accentSoft = withAlpha(accent, 42),
            accentGlow = withAlpha(accent, 96),
            surfaceDeep = surfaceDeep,
            surfaceCard = surfaceCard,
            surfaceElevated = surfaceElevated,
            textPrimary = defaultTextPrimary,
            textSecondary = defaultTextSecondary
        )
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(from) * inv + Color.red(to) * ratio).toInt()
        val g = (Color.green(from) * inv + Color.green(to) * ratio).toInt()
        val b = (Color.blue(from) * inv + Color.blue(to) * ratio).toInt()
        return Color.rgb(r, g, b)
    }
}
