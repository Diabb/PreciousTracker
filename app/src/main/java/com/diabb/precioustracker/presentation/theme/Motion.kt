package com.diabb.precioustracker.presentation.theme

import android.provider.Settings
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Specs d'animation partagées :
 * ressorts amortis de façon critique (pas de rebond), réponse ~300 ms.
 * Les ressorts sont interruptibles et repartent de la valeur affichée,
 * contrairement aux tween à durée fixe.
 */
object Motion {
    private const val STIFFNESS_RESPONSE_300MS = 380f
    private const val STIFFNESS_RESPONSE_600MS = 110f

    val defaultSpring: SpringSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = STIFFNESS_RESPONSE_300MS,
    )

    val gentleSpring: SpringSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = STIFFNESS_RESPONSE_600MS,
    )
}

/**
 * Indique si l'utilisateur a désactivé les animations au niveau du système
 * (Accessibilité -> Supprimer les animations / ANIMATOR_DURATION_SCALE == 0).
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}
