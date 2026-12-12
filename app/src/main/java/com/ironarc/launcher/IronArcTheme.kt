package com.ironarc.launcher

import android.graphics.Color

data class IronArcTheme(
    val mark: Int,
    val name: String,
    val isInkMode: Boolean,
    val bgColor: Int,
    val primaryColor: Int,
    val accentColor: Int,
    val textColor: Int,
    val subTextColor: Int,
    val glowEnabled: Boolean
)

object MarkRegistry {
    val marks = listOf(
        // MODE 1: COLORFUL COCKPIT (Marks 11 - 16)
        IronArcTheme(11, "ARC CYAN", false, Color.parseColor("#04070D"), Color.parseColor("#00E5FF"), Color.parseColor("#FFAB00"), Color.parseColor("#E6F7FF"), Color.parseColor("#7AA2B8"), true),
        IronArcTheme(12, "VIOLET CYBER", false, Color.parseColor("#000000"), Color.parseColor("#A855F7"), Color.parseColor("#E879F9"), Color.parseColor("#F5E8FF"), Color.parseColor("#9B7CB8"), true),
        IronArcTheme(13, "CRIMSON PULSE", false, Color.parseColor("#0C0306"), Color.parseColor("#FF1744"), Color.parseColor("#FF80AB"), Color.parseColor("#FFE8EE"), Color.parseColor("#B87A88"), true),
        IronArcTheme(14, "EMERALD MATRIX", false, Color.parseColor("#030B06"), Color.parseColor("#00E676"), Color.parseColor("#69F0AE"), Color.parseColor("#E8FFF0"), Color.parseColor("#7AB893"), true),
        IronArcTheme(15, "SOLAR AMBER", false, Color.parseColor("#0D0703"), Color.parseColor("#FFAB00"), Color.parseColor("#FF6D00"), Color.parseColor("#FFF5E6"), Color.parseColor("#B89A7A"), true),
        IronArcTheme(16, "COBALT PLASMA", false, Color.parseColor("#030712"), Color.parseColor("#2979FF"), Color.parseColor("#00B0FF"), Color.parseColor("#E8F1FF"), Color.parseColor("#7A98B8"), true),

        // MODE 2: BLACK & WHITE / BAMBOO INK (Marks 21 - 26)
        IronArcTheme(21, "E-INK PAPER", true, Color.parseColor("#FAFAFA"), Color.parseColor("#111111"), Color.parseColor("#333333"), Color.parseColor("#000000"), Color.parseColor("#555555"), false),
        IronArcTheme(22, "ZEN PARCHMENT", true, Color.parseColor("#F2EFE9"), Color.parseColor("#1C1C1C"), Color.parseColor("#8C2D19"), Color.parseColor("#141414"), Color.parseColor("#5C544B"), false),
        IronArcTheme(23, "SUMI OBSIDIAN", true, Color.parseColor("#0B0B0B"), Color.parseColor("#E5E5E5"), Color.parseColor("#FFFFFF"), Color.parseColor("#F5F5F5"), Color.parseColor("#888888"), false),
        IronArcTheme(24, "SEPIA SCROLL", true, Color.parseColor("#EDE0CE"), Color.parseColor("#3B2C1E"), Color.parseColor("#7D4427"), Color.parseColor("#2B1F14"), Color.parseColor("#6E5A47"), false),
        IronArcTheme(25, "NOIR CONTRAST", true, Color.parseColor("#000000"), Color.parseColor("#FFFFFF"), Color.parseColor("#CCCCCC"), Color.parseColor("#FFFFFF"), Color.parseColor("#777777"), false),
        IronArcTheme(26, "SLATE GRAPHITE", true, Color.parseColor("#1A1C1E"), Color.parseColor("#D0D5DD"), Color.parseColor("#98A2B3"), Color.parseColor("#F2F4F7"), Color.parseColor("#667085"), false)
    )

    fun getMark(markNumber: Int): IronArcTheme {
        return marks.find { it.mark == markNumber } ?: marks.first()
    }
}
