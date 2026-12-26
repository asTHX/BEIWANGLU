package com.example.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Chrono-Paper Atelier Shape Scale passed directly to MaterialTheme(shapes = CampusShapes).
 * Slightly softer, sculptural curvature (6 / 10 / 16 / 22 / 28dp) balancing Swiss precision
 * with tactile Material Design 3 Expressive craft.
 */
val CampusShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * Extended sculptural shape tokens covering floating docks, modal sheets,
 * pills, and full circular action buttons.
 */
object CampusShapeTokens {
    val none: Shape = RoundedCornerShape(0.dp)
    val extraSmall: Shape = RoundedCornerShape(6.dp)
    val small: Shape = RoundedCornerShape(10.dp)
    val medium: Shape = RoundedCornerShape(16.dp)
    val large: Shape = RoundedCornerShape(22.dp)
    val largeIncreased: Shape = RoundedCornerShape(24.dp)
    val extraLarge: Shape = RoundedCornerShape(28.dp)
    val extraLargeIncreased: Shape = RoundedCornerShape(32.dp)
    val extraExtraLarge: Shape = RoundedCornerShape(48.dp)
    val full: Shape = CircleShape

    /** Signature MD3 ModalBottomSheet top-corner silhouette (28.dp). */
    val extraLargeTop: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    /** Capsule / pill silhouette for floating dock, active nav pill, and primary CTAs. */
    val pill: Shape = CircleShape

    /** Floating navigation dock outer capsule silhouette. */
    val floatingDock: Shape = CircleShape

    /** Editorial action button cluster capsule in Top Header. */
    val actionCluster: Shape = CircleShape
}

/**
 * Material 3 Expressive (M3E) Segmented / Grouped List item shape helper:
 * - Single item (`count <= 1`): all four corners `24.dp`
 * - First item (`index == 0`): outer top `24.dp`, inner bottom `6.dp`
 * - Middle item: all four corners `6.dp`
 * - Last item (`index == count - 1`): inner top `6.dp`, outer bottom `24.dp`
 */
fun atelierGroupedItemShape(index: Int, count: Int): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(24.dp)
    return when {
        index <= 0 -> RoundedCornerShape(
            topStart = 24.dp,
            topEnd = 24.dp,
            bottomStart = 6.dp,
            bottomEnd = 6.dp
        )
        index >= count - 1 -> RoundedCornerShape(
            topStart = 6.dp,
            topEnd = 6.dp,
            bottomStart = 24.dp,
            bottomEnd = 24.dp
        )
        else -> RoundedCornerShape(6.dp)
    }
}

