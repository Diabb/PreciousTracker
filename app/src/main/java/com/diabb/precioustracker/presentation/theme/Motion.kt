package com.diabb.precioustracker.presentation.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring

/**
 * Specs d'animation partagées, inspirées des principes d'Apple :
 * ressorts amortis de façon critique (pas de rebond), réponse ~300 ms.
 * Les ressorts sont interruptibles et repartent de la valeur affichée,
 * contrairement aux tween à durée fixe.
 */
object Motion {
    private const val STIFFNESS_RESPONSE_300MS = 380f
    private const val STIFFNESS_RESPONSE_600MS = 110f

    val defaultSpring: AnimationSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = STIFFNESS_RESPONSE_300MS,
    )

    val gentleSpring: AnimationSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = STIFFNESS_RESPONSE_600MS,
    )
}
