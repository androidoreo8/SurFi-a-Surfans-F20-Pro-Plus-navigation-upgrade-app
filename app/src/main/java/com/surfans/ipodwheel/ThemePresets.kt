package com.surfans.ipodwheel

import android.content.Context
import android.graphics.Color
import android.os.Build

enum class SurfiThemeId(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    MATERIAL_YOU("material_you", "Material You", "Dynamic Android 12 palette"),
    SURFI_OCEAN("surfi_ocean", "SurFí Ocean", "Deep Pacific navy & crisp aqua"),
    OLED_BLACK("oled_black", "OLED Pitch Black", "True black AMOLED & electric mint"),
    WALKMAN_GOLD("walkman_gold", "Walkman Gold", "Brushed obsidian & copper-gold"),
    HIFI_CREAM("hifi_cream", "Hi-Fi Cream", "Warm analog paper & studio orange"),
    IPOD_CLASSIC("ipod_classic", "iPod Classic", "Brushed silver, Click Wheel & Apple blue"),
    ROCKBOX_CABBIE("rockbox_cabbie", "Rockbox Cabbie", "Monospace LCD boxes & amber-gold");

    companion object {
        fun fromId(id: String?): SurfiThemeId =
            entries.firstOrNull { it.id == id } ?: MATERIAL_YOU
    }
}

enum class ThemeWheelStyle {
    STANDARD,
    IPOD_CLASSIC,
    ROCKBOX
}

data class MaterialYouPalette(
    val themeId: SurfiThemeId = SurfiThemeId.MATERIAL_YOU,
    val wheelStyle: ThemeWheelStyle = ThemeWheelStyle.STANDARD,
    val isLight: Boolean = false,
    val useMonospace: Boolean = false,
    val cornerRadiusDp: Float = 16f,
    val buttonRadiusDp: Float = 13f,
    val accent: Int,
    val accentTextOnFill: Int,
    val accentSoft: Int,
    val accentGlow: Int,
    val surfaceDeep: Int,
    val surfaceCard: Int,
    val surfaceElevated: Int,
    val borderColor: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val wheelDiscColor: Int,
    val wheelHubColor: Int,
    val wheelRimColor: Int
)

object ThemePresets {

    fun resolve(context: Context, themeId: SurfiThemeId): MaterialYouPalette {
        return when (themeId) {
            SurfiThemeId.MATERIAL_YOU -> buildMaterialYou(context)

            SurfiThemeId.SURFI_OCEAN -> buildPalette(
                id = themeId,
                wheelStyle = ThemeWheelStyle.STANDARD,
                isLight = false,
                useMonospace = false,
                cornerRadiusDp = 16f,
                buttonRadiusDp = 13f,
                accent = Color.parseColor("#38E8FF"),
                accentTextOnFill = Color.parseColor("#061822"),
                surfaceDeep = Color.parseColor("#071622"),
                surfaceCard = Color.parseColor("#0F2436"),
                surfaceElevated = Color.parseColor("#18354D"),
                borderColor = Color.parseColor("#2A4D69"),
                textPrimary = Color.parseColor("#F0F8FF"),
                textSecondary = Color.parseColor("#98BED8"),
                wheelDiscColor = Color.parseColor("#0A1D2C"),
                wheelHubColor = Color.parseColor("#132D42"),
                wheelRimColor = Color.parseColor("#356080")
            )

            SurfiThemeId.OLED_BLACK -> buildPalette(
                id = themeId,
                wheelStyle = ThemeWheelStyle.STANDARD,
                isLight = false,
                useMonospace = false,
                cornerRadiusDp = 16f,
                buttonRadiusDp = 13f,
                accent = Color.parseColor("#2EE6A6"),
                accentTextOnFill = Color.parseColor("#041A12"),
                surfaceDeep = Color.parseColor("#000000"),
                surfaceCard = Color.parseColor("#0D1117"),
                surfaceElevated = Color.parseColor("#19202B"),
                borderColor = Color.parseColor("#2B3545"),
                textPrimary = Color.parseColor("#F3F6FA"),
                textSecondary = Color.parseColor("#8FA3B8"),
                wheelDiscColor = Color.parseColor("#06090D"),
                wheelHubColor = Color.parseColor("#111720"),
                wheelRimColor = Color.parseColor("#2F3D4E")
            )

            SurfiThemeId.WALKMAN_GOLD -> buildPalette(
                id = themeId,
                wheelStyle = ThemeWheelStyle.STANDARD,
                isLight = false,
                useMonospace = false,
                cornerRadiusDp = 14f,
                buttonRadiusDp = 11f,
                accent = Color.parseColor("#E0B44A"),
                accentTextOnFill = Color.parseColor("#171204"),
                surfaceDeep = Color.parseColor("#121215"),
                surfaceCard = Color.parseColor("#1B1B20"),
                surfaceElevated = Color.parseColor("#292930"),
                borderColor = Color.parseColor("#473E2A"),
                textPrimary = Color.parseColor("#F6F2E9"),
                textSecondary = Color.parseColor("#B4AA99"),
                wheelDiscColor = Color.parseColor("#141418"),
                wheelHubColor = Color.parseColor("#222126"),
                wheelRimColor = Color.parseColor("#705C30")
            )

            SurfiThemeId.HIFI_CREAM -> buildPalette(
                id = themeId,
                wheelStyle = ThemeWheelStyle.STANDARD,
                isLight = true,
                useMonospace = false,
                cornerRadiusDp = 14f,
                buttonRadiusDp = 11f,
                accent = Color.parseColor("#D95D39"),
                accentTextOnFill = Color.parseColor("#FFFFFF"),
                surfaceDeep = Color.parseColor("#F3EFE6"),
                surfaceCard = Color.parseColor("#FFFFFF"),
                surfaceElevated = Color.parseColor("#E5DEC9"),
                borderColor = Color.parseColor("#C8BFAA"),
                textPrimary = Color.parseColor("#1D211E"),
                textSecondary = Color.parseColor("#5F665E"),
                wheelDiscColor = Color.parseColor("#FAF7F0"),
                wheelHubColor = Color.parseColor("#EBE4D5"),
                wheelRimColor = Color.parseColor("#B5AC96")
            )

            SurfiThemeId.IPOD_CLASSIC -> buildPalette(
                id = themeId,
                wheelStyle = ThemeWheelStyle.IPOD_CLASSIC,
                isLight = true,
                useMonospace = false,
                cornerRadiusDp = 10f,
                buttonRadiusDp = 8f,
                accent = Color.parseColor("#0A84FF"),
                accentTextOnFill = Color.parseColor("#FFFFFF"),
                surfaceDeep = Color.parseColor("#E4E7EC"),
                surfaceCard = Color.parseColor("#FFFFFF"),
                surfaceElevated = Color.parseColor("#D5DAE3"),
                borderColor = Color.parseColor("#AEB6C4"),
                textPrimary = Color.parseColor("#1D1D1F"),
                textSecondary = Color.parseColor("#5B626E"),
                wheelDiscColor = Color.parseColor("#EAECEF"),
                wheelHubColor = Color.parseColor("#FDFDFE"),
                wheelRimColor = Color.parseColor("#B2BAC7")
            )

            SurfiThemeId.ROCKBOX_CABBIE -> buildPalette(
                id = themeId,
                wheelStyle = ThemeWheelStyle.ROCKBOX,
                isLight = false,
                useMonospace = true,
                cornerRadiusDp = 2f,
                buttonRadiusDp = 2f,
                accent = Color.parseColor("#FFB300"),
                accentTextOnFill = Color.parseColor("#0B0E13"),
                surfaceDeep = Color.parseColor("#0B0E13"),
                surfaceCard = Color.parseColor("#141922"),
                surfaceElevated = Color.parseColor("#1F2633"),
                borderColor = Color.parseColor("#4B5563"),
                textPrimary = Color.parseColor("#E6EDF3"),
                textSecondary = Color.parseColor("#8D99A8"),
                wheelDiscColor = Color.parseColor("#0E131B"),
                wheelHubColor = Color.parseColor("#1B222E"),
                wheelRimColor = Color.parseColor("#64748B")
            )
        }
    }

    private fun buildMaterialYou(context: Context): MaterialYouPalette {
        val defaultAccent = Color.parseColor("#38E8FF")
        val defaultDeep = Color.parseColor("#101418")
        val defaultCard = Color.parseColor("#1A2129")
        val defaultElevated = Color.parseColor("#25303B")

        val accent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                context.getColor(android.R.color.system_accent1_200)
            } catch (_: Throwable) {
                defaultAccent
            }
        } else {
            defaultAccent
        }

        val deep = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                blendColor(context.getColor(android.R.color.system_neutral1_900), Color.BLACK, 0.35f)
            } catch (_: Throwable) {
                defaultDeep
            }
        } else {
            defaultDeep
        }

        val card = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                blendColor(context.getColor(android.R.color.system_neutral1_800), Color.BLACK, 0.2f)
            } catch (_: Throwable) {
                defaultCard
            }
        } else {
            defaultCard
        }

        val elevated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                context.getColor(android.R.color.system_neutral2_700)
            } catch (_: Throwable) {
                defaultElevated
            }
        } else {
            defaultElevated
        }

        val textSec = Color.parseColor("#9FB0C0")
        return buildPalette(
            id = SurfiThemeId.MATERIAL_YOU,
            wheelStyle = ThemeWheelStyle.STANDARD,
            isLight = false,
            useMonospace = false,
            cornerRadiusDp = 16f,
            buttonRadiusDp = 13f,
            accent = accent,
            accentTextOnFill = Color.parseColor("#081318"),
            surfaceDeep = deep,
            surfaceCard = card,
            surfaceElevated = elevated,
            borderColor = WheelConfigStore.withAlpha(textSec, 44),
            textPrimary = Color.parseColor("#F1F5F9"),
            textSecondary = textSec,
            wheelDiscColor = deep,
            wheelHubColor = card,
            wheelRimColor = WheelConfigStore.withAlpha(textSec, 85)
        )
    }

    private fun buildPalette(
        id: SurfiThemeId,
        wheelStyle: ThemeWheelStyle,
        isLight: Boolean,
        useMonospace: Boolean,
        cornerRadiusDp: Float,
        buttonRadiusDp: Float,
        accent: Int,
        accentTextOnFill: Int,
        surfaceDeep: Int,
        surfaceCard: Int,
        surfaceElevated: Int,
        borderColor: Int,
        textPrimary: Int,
        textSecondary: Int,
        wheelDiscColor: Int,
        wheelHubColor: Int,
        wheelRimColor: Int
    ): MaterialYouPalette {
        return MaterialYouPalette(
            themeId = id,
            wheelStyle = wheelStyle,
            isLight = isLight,
            useMonospace = useMonospace,
            cornerRadiusDp = cornerRadiusDp,
            buttonRadiusDp = buttonRadiusDp,
            accent = accent,
            accentTextOnFill = accentTextOnFill,
            accentSoft = WheelConfigStore.withAlpha(accent, if (isLight) 36 else 44),
            accentGlow = WheelConfigStore.withAlpha(accent, 96),
            surfaceDeep = surfaceDeep,
            surfaceCard = surfaceCard,
            surfaceElevated = surfaceElevated,
            borderColor = borderColor,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            wheelDiscColor = wheelDiscColor,
            wheelHubColor = wheelHubColor,
            wheelRimColor = wheelRimColor
        )
    }

    private fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(from) * inv + Color.red(to) * ratio).toInt()
        val g = (Color.green(from) * inv + Color.green(to) * ratio).toInt()
        val b = (Color.blue(from) * inv + Color.blue(to) * ratio).toInt()
        return Color.rgb(r, g, b)
    }
}
