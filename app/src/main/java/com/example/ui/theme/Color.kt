package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Extended semantic color roles beyond standard Material 3 ColorScheme.
 * Guarantees WCAG AA (>= 4.5:1) contrast for success / warning / info badges,
 * live status pulses, and alert banners across Light, Dark, and Material You modes.
 */
@Immutable
data class ExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color
)

val LightExtendedColors = ExtendedColors(
    success = Color(0xFF1A6D42),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFD2F3DF),
    onSuccessContainer = Color(0xFF072B17),
    warning = Color(0xFF9C5300),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFE5BE),
    onWarningContainer = Color(0xFF331900),
    info = Color(0xFF1A5796),
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFD5E8FA),
    onInfoContainer = Color(0xFF07223F)
)

val DarkExtendedColors = ExtendedColors(
    success = Color(0xFF7FD9A2),
    onSuccess = Color(0xFF062916),
    successContainer = Color(0xFF15472B),
    onSuccessContainer = Color(0xFFD2F3DF),
    warning = Color(0xFFF6B969),
    onWarning = Color(0xFF321900),
    warningContainer = Color(0xFF563004),
    onWarningContainer = Color(0xFFFFE5BE),
    info = Color(0xFF8CC0F8),
    onInfo = Color(0xFF07213D),
    infoContainer = Color(0xFF163B63),
    onInfoContainer = Color(0xFFD5E8FA)
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

/**
 * 6 Curated Chrono-Paper Atelier Color Systems for 学途备忘录:
 * High-tension tonal separation between the paper canvas (`surface`), crisp card faces
 * (`surfaceContainerLowest` in Light / `surfaceContainerLow` in Dark), sculptural docks
 * (`surfaceContainerHigh`), and hairline rims (`outlineVariant`).
 * Preserves all existing palette IDs and legacy migration aliases.
 */
enum class CampusPalette(
    val id: String,
    val title: String,
    val subtitle: String,
    val previewPrimary: Color,
    val previewSecondary: Color,
    val previewSurface: Color
) {
    WARM_PAPER(
        id = "warm_paper",
        title = "素笺琥珀",
        subtitle = "暖麻纸与焦糖琥珀",
        previewPrimary = Color(0xFFB3500A),
        previewSecondary = Color(0xFFC24322),
        previewSurface = Color(0xFFF6F2EB)
    ),
    SWISS_PORCELAIN(
        id = "swiss_porcelain",
        title = "琉璃霁蓝",
        subtitle = "瑞士冷瓷与牛津钴蓝",
        previewPrimary = Color(0xFF1B52A8),
        previewSecondary = Color(0xFF16748B),
        previewSurface = Color(0xFFF2F5F9)
    ),
    BOTANICAL_JADE(
        id = "botanical_jade",
        title = "青瓷松烟",
        subtitle = "雾雪青宣与松烟翡翠",
        previewPrimary = Color(0xFF1C6B4B),
        previewSecondary = Color(0xFF1A6E72),
        previewSurface = Color(0xFFF2F7F4)
    ),
    ROSEWOOD_DUSK(
        id = "rosewood_dusk",
        title = "暮山绛紫",
        subtitle = "丝绒宣纸与陈酿绛红",
        previewPrimary = Color(0xFF94334A),
        previewSecondary = Color(0xFFAC4430),
        previewSurface = Color(0xFFF7F2F4)
    ),
    SCANDIC_INK(
        id = "scandic_ink",
        title = "烟雨青岚",
        subtitle = "石灰原纸与峡湾深靛",
        previewPrimary = Color(0xFF26507D),
        previewSecondary = Color(0xFF3A4E94),
        previewSurface = Color(0xFFF2F5F7)
    ),
    NOCTURNE_CARBON(
        id = "nocturne_carbon",
        title = "极简墨韵",
        subtitle = "素银纸面与曜石朱砂",
        previewPrimary = Color(0xFF1E2229),
        previewSecondary = Color(0xFF4B5566),
        previewSurface = Color(0xFFF3F4F6)
    ),
    CUSTOM(
        id = "custom",
        title = "自定义主色",
        subtitle = "挑选 1 个主色，自动生成整套深浅配色",
        previewPrimary = Color(CustomSeedColorEngine.DEFAULT_SEED_ARGB),
        previewSecondary = Color(0xFF8C5A3C),
        previewSurface = Color(0xFFF6F2EE)
    );

    fun colorScheme(
        darkTheme: Boolean,
        customSeedColorArgb: Int = DEFAULT_CUSTOM_SEED_COLOR
    ): ColorScheme = when (this) {
        WARM_PAPER -> if (darkTheme) WarmPaperDarkScheme else WarmPaperLightScheme
        SWISS_PORCELAIN -> if (darkTheme) SwissPorcelainDarkScheme else SwissPorcelainLightScheme
        BOTANICAL_JADE -> if (darkTheme) BotanicalJadeDarkScheme else BotanicalJadeLightScheme
        ROSEWOOD_DUSK -> if (darkTheme) RosewoodDuskDarkScheme else RosewoodDuskLightScheme
        SCANDIC_INK -> if (darkTheme) ScandicInkDarkScheme else ScandicInkLightScheme
        NOCTURNE_CARBON -> if (darkTheme) NocturneCarbonDarkScheme else NocturneCarbonLightScheme
        CUSTOM -> CustomSeedColorEngine.deriveColorScheme(
            seedColor = Color(customSeedColorArgb),
            isDark = darkTheme
        )
    }

    companion object {
        const val DEFAULT_CUSTOM_SEED_COLOR: Int = CustomSeedColorEngine.DEFAULT_SEED_ARGB

        val STATIC_PALETTES: List<CampusPalette> = listOf(
            WARM_PAPER,
            SWISS_PORCELAIN,
            BOTANICAL_JADE,
            ROSEWOOD_DUSK,
            SCANDIC_INK,
            NOCTURNE_CARBON
        )

        fun fromId(id: String?): CampusPalette {
            entries.firstOrNull { it.id == id }?.let { return it }
            return when (id) {
                "moleskine_paper" -> WARM_PAPER
                "swiss_graphite" -> SWISS_PORCELAIN
                "flomo_forest", "morandi_zen" -> BOTANICAL_JADE
                "kyoto_hojicha" -> ROSEWOOD_DUSK
                "nordic_slate" -> SCANDIC_INK
                else -> WARM_PAPER
            }
        }
    }
}

// ============================================================================
// Style A: 素笺琥珀 (Warm Linen Paper & Smoked Caramel Amber)
// ============================================================================
internal val WarmPaperLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFFB3500A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFCE2C4),
    onPrimaryContainer = Color(0xFF3B1500),
    secondary = Color(0xFFBA4020),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFADBD1),
    onSecondaryContainer = Color(0xFF3C0D04),
    tertiary = Color(0xFF20684C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFF0E2),
    onTertiaryContainer = Color(0xFF072C1D),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F2EB),
    onBackground = Color(0xFF1F1913),
    surface = Color(0xFFF6F2EB),
    onSurface = Color(0xFF1F1913),
    surfaceVariant = Color(0xFFE9E2D7),
    onSurfaceVariant = Color(0xFF4F453B),
    surfaceDim = Color(0xFFDCD4C9),
    surfaceBright = Color(0xFFFCF9F5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDFBF8),
    surfaceContainer = Color(0xFFEFEAE1),
    surfaceContainerHigh = Color(0xFFE7E0D5),
    surfaceContainerHighest = Color(0xFFDDD5C8),
    outline = Color(0xFF827568),
    outlineVariant = Color(0xFFD2C7B9),
    inverseSurface = Color(0xFF342D26),
    inverseOnSurface = Color(0xFFF8F1E7),
    inversePrimary = Color(0xFFF7B56A),
    scrim = Color(0xFF000000)
)

internal val WarmPaperDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFF7B56A),
    onPrimary = Color(0xFF4B2300),
    primaryContainer = Color(0xFF6E3502),
    onPrimaryContainer = Color(0xFFFCE2C4),
    secondary = Color(0xFFF49F83),
    onSecondary = Color(0xFF4E1607),
    secondaryContainer = Color(0xFF6E2411),
    onSecondaryContainer = Color(0xFFFADBD1),
    tertiary = Color(0xFF8CD5B6),
    onTertiary = Color(0xFF073824),
    tertiaryContainer = Color(0xFF155139),
    onTertiaryContainer = Color(0xFFCFF0E2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF13100C),
    onBackground = Color(0xFFEDE4DB),
    surface = Color(0xFF13100C),
    onSurface = Color(0xFFEDE4DB),
    surfaceVariant = Color(0xFF4F453B),
    onSurfaceVariant = Color(0xFFD3C6B8),
    surfaceDim = Color(0xFF13100C),
    surfaceBright = Color(0xFF3C352E),
    surfaceContainerLowest = Color(0xFF0E0B08),
    surfaceContainerLow = Color(0xFF1C1813),
    surfaceContainer = Color(0xFF221D17),
    surfaceContainerHigh = Color(0xFF2D2720),
    surfaceContainerHighest = Color(0xFF39322A),
    outline = Color(0xFF9B9083),
    outlineVariant = Color(0xFF4A4137),
    inverseSurface = Color(0xFFEDE4DB),
    inverseOnSurface = Color(0xFF332C25),
    inversePrimary = Color(0xFFB3500A),
    scrim = Color(0xFF000000)
)

// ============================================================================
// Style B: 琉璃霁蓝 (Swiss Porcelain & Oxford Cobalt)
// ============================================================================
internal val SwissPorcelainLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF1B52A8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5E4FE),
    onPrimaryContainer = Color(0xFF051A40),
    secondary = Color(0xFF16748B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCEEFF8),
    onSecondaryContainer = Color(0xFF052933),
    tertiary = Color(0xFFA05419),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFCE5D1),
    onTertiaryContainer = Color(0xFF361602),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF2F5F9),
    onBackground = Color(0xFF161A21),
    surface = Color(0xFFF2F5F9),
    onSurface = Color(0xFF161A21),
    surfaceVariant = Color(0xFFDFE4ED),
    onSurfaceVariant = Color(0xFF424854),
    surfaceDim = Color(0xFFD4DAE4),
    surfaceBright = Color(0xFFFAFBFD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFCFE),
    surfaceContainer = Color(0xFFEAEFF6),
    surfaceContainerHigh = Color(0xFFE1E7F0),
    surfaceContainerHighest = Color(0xFFD7DEE9),
    outline = Color(0xFF727885),
    outlineVariant = Color(0xFFC2C9D5),
    inverseSurface = Color(0xFF2B3038),
    inverseOnSurface = Color(0xFFEEF2F7),
    inversePrimary = Color(0xFFA5C6FF),
    scrim = Color(0xFF000000)
)

internal val SwissPorcelainDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFA5C6FF),
    onPrimary = Color(0xFF062C69),
    primaryContainer = Color(0xFF144085),
    onPrimaryContainer = Color(0xFFD5E4FE),
    secondary = Color(0xFF7FD4EA),
    onSecondary = Color(0xFF053543),
    secondaryContainer = Color(0xFF0F4E5F),
    onSecondaryContainer = Color(0xFFCEEFF8),
    tertiary = Color(0xFFF4B680),
    onTertiary = Color(0xFF482003),
    tertiaryContainer = Color(0xFF69330D),
    onTertiaryContainer = Color(0xFFFCE5D1),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE3E7EE),
    surface = Color(0xFF0E1116),
    onSurface = Color(0xFFE3E7EE),
    surfaceVariant = Color(0xFF424854),
    onSurfaceVariant = Color(0xFFC2C8D3),
    surfaceDim = Color(0xFF0E1116),
    surfaceBright = Color(0xFF343942),
    surfaceContainerLowest = Color(0xFF090C10),
    surfaceContainerLow = Color(0xFF161B22),
    surfaceContainer = Color(0xFF1C2129),
    surfaceContainerHigh = Color(0xFF262C36),
    surfaceContainerHighest = Color(0xFF313844),
    outline = Color(0xFF8C929F),
    outlineVariant = Color(0xFF3E4551),
    inverseSurface = Color(0xFFE3E7EE),
    inverseOnSurface = Color(0xFF2B3038),
    inversePrimary = Color(0xFF1B52A8),
    scrim = Color(0xFF000000)
)

// ============================================================================
// Style C: 青瓷松烟 (Alabaster Mist & Mineral Pine Jade)
// ============================================================================
internal val BotanicalJadeLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF1C6B4B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCEF2E3),
    onPrimaryContainer = Color(0xFF052B1B),
    secondary = Color(0xFF1A6E72),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDF1F2),
    onSecondaryContainer = Color(0xFF042B2D),
    tertiary = Color(0xFF885C2D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF8E6D2),
    onTertiaryContainer = Color(0xFF2E1A06),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF2F7F4),
    onBackground = Color(0xFF161E1A),
    surface = Color(0xFFF2F7F4),
    onSurface = Color(0xFF161E1A),
    surfaceVariant = Color(0xFFDCE6E0),
    onSurfaceVariant = Color(0xFF3E4A44),
    surfaceDim = Color(0xFFD2DDD7),
    surfaceBright = Color(0xFFFAFCFB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFEFC),
    surfaceContainer = Color(0xFFE8F0EB),
    surfaceContainerHigh = Color(0xFFDFE9E3),
    surfaceContainerHighest = Color(0xFFD5E1DA),
    outline = Color(0xFF6E7A74),
    outlineVariant = Color(0xFFBECBC3),
    inverseSurface = Color(0xFF2A322E),
    inverseOnSurface = Color(0xFFECF3EF),
    inversePrimary = Color(0xFF86D9B5),
    scrim = Color(0xFF000000)
)

internal val BotanicalJadeDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF86D9B5),
    onPrimary = Color(0xFF063723),
    primaryContainer = Color(0xFF0E5136),
    onPrimaryContainer = Color(0xFFCEF2E3),
    secondary = Color(0xFF82D5D8),
    onSecondary = Color(0xFF043739),
    secondaryContainer = Color(0xFF0E5052),
    onSecondaryContainer = Color(0xFFCDF1F2),
    tertiary = Color(0xFFE6BE91),
    onTertiary = Color(0xFF3E2509),
    tertiaryContainer = Color(0xFF5C3C1A),
    onTertiaryContainer = Color(0xFFF8E6D2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1411),
    onBackground = Color(0xFFE1E8E4),
    surface = Color(0xFF0E1411),
    onSurface = Color(0xFFE1E8E4),
    surfaceVariant = Color(0xFF3E4A44),
    onSurfaceVariant = Color(0xFFBFCBC4),
    surfaceDim = Color(0xFF0E1411),
    surfaceBright = Color(0xFF333C38),
    surfaceContainerLowest = Color(0xFF090E0B),
    surfaceContainerLow = Color(0xFF151C19),
    surfaceContainer = Color(0xFF1B231F),
    surfaceContainerHigh = Color(0xFF252E29),
    surfaceContainerHighest = Color(0xFF2F3A35),
    outline = Color(0xFF89958E),
    outlineVariant = Color(0xFF3C4741),
    inverseSurface = Color(0xFFE1E8E4),
    inverseOnSurface = Color(0xFF2A322E),
    inversePrimary = Color(0xFF1C6B4B),
    scrim = Color(0xFF000000)
)

// ============================================================================
// Style D: 暮山绛紫 (Silky Alabaster & Vintage Rosewood)
// ============================================================================
internal val RosewoodDuskLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF94334A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFCD9E1),
    onPrimaryContainer = Color(0xFF3B0816),
    secondary = Color(0xFFAC4430),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFBDCD5),
    onSecondaryContainer = Color(0xFF3D0D05),
    tertiary = Color(0xFF246A60),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD0F2EC),
    onTertiaryContainer = Color(0xFF062E28),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7F2F4),
    onBackground = Color(0xFF20191B),
    surface = Color(0xFFF7F2F4),
    onSurface = Color(0xFF20191B),
    surfaceVariant = Color(0xFFEBE0E3),
    onSurfaceVariant = Color(0xFF4F4145),
    surfaceDim = Color(0xFFDFD4D8),
    surfaceBright = Color(0xFFFCF9FA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDFBFC),
    surfaceContainer = Color(0xFFF0E8EB),
    surfaceContainerHigh = Color(0xFFE8DFE2),
    surfaceContainerHighest = Color(0xFFDFD5D9),
    outline = Color(0xFF817176),
    outlineVariant = Color(0xFFD2C3C8),
    inverseSurface = Color(0xFF342D2F),
    inverseOnSurface = Color(0xFFF8EDF0),
    inversePrimary = Color(0xFFF7A4B7),
    scrim = Color(0xFF000000)
)

internal val RosewoodDuskDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFF7A4B7),
    onPrimary = Color(0xFF511022),
    primaryContainer = Color(0xFF722136),
    onPrimaryContainer = Color(0xFFFCD9E1),
    secondary = Color(0xFFF5A493),
    onSecondary = Color(0xFF4F150B),
    secondaryContainer = Color(0xFF702618),
    onSecondaryContainer = Color(0xFFFBDCD5),
    tertiary = Color(0xFF8AD6C9),
    onTertiary = Color(0xFF063730),
    tertiaryContainer = Color(0xFF155047),
    onTertiaryContainer = Color(0xFFD0F2EC),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF141012),
    onBackground = Color(0xFFEDE0E3),
    surface = Color(0xFF141012),
    onSurface = Color(0xFFEDE0E3),
    surfaceVariant = Color(0xFF4F4145),
    onSurfaceVariant = Color(0xFFD5C3C8),
    surfaceDim = Color(0xFF141012),
    surfaceBright = Color(0xFF3C3437),
    surfaceContainerLowest = Color(0xFF0E0A0C),
    surfaceContainerLow = Color(0xFF1C1719),
    surfaceContainer = Color(0xFF231D1F),
    surfaceContainerHigh = Color(0xFF2E2629),
    surfaceContainerHighest = Color(0xFF393033),
    outline = Color(0xFF9E8D92),
    outlineVariant = Color(0xFF4C3F43),
    inverseSurface = Color(0xFFEDE0E3),
    inverseOnSurface = Color(0xFF342D2F),
    inversePrimary = Color(0xFF94334A),
    scrim = Color(0xFF000000)
)

// ============================================================================
// Style E: 烟雨青岚 (Mineral Limestone & Fjord Indigo)
// ============================================================================
internal val ScandicInkLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF26507D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD4E6FC),
    onPrimaryContainer = Color(0xFF071D36),
    secondary = Color(0xFF3A4E94),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE2FC),
    onSecondaryContainer = Color(0xFF0C1A45),
    tertiary = Color(0xFF885E2D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF8E7D2),
    onTertiaryContainer = Color(0xFF2E1B05),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF2F5F7),
    onBackground = Color(0xFF171B20),
    surface = Color(0xFFF2F5F7),
    onSurface = Color(0xFF171B20),
    surfaceVariant = Color(0xFFDFE4EA),
    onSurfaceVariant = Color(0xFF424850),
    surfaceDim = Color(0xFFD5DBE1),
    surfaceBright = Color(0xFFFAFBFD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFCFD),
    surfaceContainer = Color(0xFFE9EEF2),
    surfaceContainerHigh = Color(0xFFE1E6EC),
    surfaceContainerHighest = Color(0xFFD8DFE6),
    outline = Color(0xFF727881),
    outlineVariant = Color(0xFFC2C9D2),
    inverseSurface = Color(0xFF2B3036),
    inverseOnSurface = Color(0xFFEEF2F5),
    inversePrimary = Color(0xFF95C4F7),
    scrim = Color(0xFF000000)
)

internal val ScandicInkDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF95C4F7),
    onPrimary = Color(0xFF082D54),
    primaryContainer = Color(0xFF1A406B),
    onPrimaryContainer = Color(0xFFD4E6FC),
    secondary = Color(0xFFA9BBEB),
    onSecondary = Color(0xFF102255),
    secondaryContainer = Color(0xFF253A75),
    onSecondaryContainer = Color(0xFFDCE2FC),
    tertiary = Color(0xFFE6BF90),
    onTertiary = Color(0xFF3E2608),
    tertiaryContainer = Color(0xFF5D3E19),
    onTertiaryContainer = Color(0xFFF8E7D2),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1216),
    onBackground = Color(0xFFE3E7EC),
    surface = Color(0xFF0E1216),
    onSurface = Color(0xFFE3E7EC),
    surfaceVariant = Color(0xFF424850),
    onSurfaceVariant = Color(0xFFC2C8D1),
    surfaceDim = Color(0xFF0E1216),
    surfaceBright = Color(0xFF343940),
    surfaceContainerLowest = Color(0xFF090C0F),
    surfaceContainerLow = Color(0xFF161B20),
    surfaceContainer = Color(0xFF1C2127),
    surfaceContainerHigh = Color(0xFF262C33),
    surfaceContainerHighest = Color(0xFF313840),
    outline = Color(0xFF8C939C),
    outlineVariant = Color(0xFF3E454E),
    inverseSurface = Color(0xFFE3E7EC),
    inverseOnSurface = Color(0xFF2B3036),
    inversePrimary = Color(0xFF26507D),
    scrim = Color(0xFF000000)
)

// ============================================================================
// Style F: 极简墨韵 (Studio Silver Paper, Obsidian Ink & Vermilion Seal)
// ============================================================================
internal val NocturneCarbonLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF1E2229),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFE3EB),
    onPrimaryContainer = Color(0xFF131519),
    secondary = Color(0xFF4B5566),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1E6EE),
    onSecondaryContainer = Color(0xFF171E2A),
    tertiary = Color(0xFFB53B27),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFCDCD5),
    onTertiaryContainer = Color(0xFF3D0C04),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF3F4F6),
    onBackground = Color(0xFF16181C),
    surface = Color(0xFFF3F4F6),
    onSurface = Color(0xFF16181C),
    surfaceVariant = Color(0xFFE2E4E9),
    onSurfaceVariant = Color(0xFF44474E),
    surfaceDim = Color(0xFFD7D9DF),
    surfaceBright = Color(0xFFFAFAFC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFCFD),
    surfaceContainer = Color(0xFFE9EBEE),
    surfaceContainerHigh = Color(0xFFE0E3E8),
    surfaceContainerHighest = Color(0xFFD6DAE0),
    outline = Color(0xFF747780),
    outlineVariant = Color(0xFFC5C8D0),
    inverseSurface = Color(0xFF2C2E33),
    inverseOnSurface = Color(0xFFF0F1F4),
    inversePrimary = Color(0xFFD6DAE3),
    scrim = Color(0xFF000000)
)

internal val NocturneCarbonDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFD9DDE6),
    onPrimary = Color(0xFF16181C),
    primaryContainer = Color(0xFF30353E),
    onPrimaryContainer = Color(0xFFE8EBF2),
    secondary = Color(0xFFB0BACB),
    onSecondary = Color(0xFF181F2A),
    secondaryContainer = Color(0xFF2F3745),
    onSecondaryContainer = Color(0xFFE1E6EE),
    tertiary = Color(0xFFF59B88),
    onTertiary = Color(0xFF4C1309),
    tertiaryContainer = Color(0xFF6F2417),
    onTertiaryContainer = Color(0xFFFCDCD5),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E0F12),
    onBackground = Color(0xFFE5E6EA),
    surface = Color(0xFF0E0F12),
    onSurface = Color(0xFFE5E6EA),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C7CE),
    surfaceDim = Color(0xFF0E0F12),
    surfaceBright = Color(0xFF35373C),
    surfaceContainerLowest = Color(0xFF090A0C),
    surfaceContainerLow = Color(0xFF16181C),
    surfaceContainer = Color(0xFF1C1E23),
    surfaceContainerHigh = Color(0xFF26292F),
    surfaceContainerHighest = Color(0xFF31343B),
    outline = Color(0xFF8E9199),
    outlineVariant = Color(0xFF40434A),
    inverseSurface = Color(0xFFE5E6EA),
    inverseOnSurface = Color(0xFF2C2E33),
    inversePrimary = Color(0xFF1E2229),
    scrim = Color(0xFF000000)
)
