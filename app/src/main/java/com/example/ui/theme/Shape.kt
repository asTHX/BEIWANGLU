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
