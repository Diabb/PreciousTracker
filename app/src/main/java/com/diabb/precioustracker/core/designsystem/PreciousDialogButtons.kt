package com.diabb.precioustracker.core.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import com.diabb.precioustracker.R

private val DIALOG_ACTION_BUTTON_SIZE = 56.dp
private val DIALOG_ACTION_ICON_SIZE = 24.dp

/**
 * Symmetrical circular confirm button for Wear OS [androidx.wear.compose.material3.AlertDialog].
 * Uses color and icon role (primary vs destructive) rather than asymmetric shape distortion
 * to distinguish confirmation from cancellation.
 */
@Composable
fun PreciousDialogConfirmButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    @DrawableRes iconRes: Int = if (destructive) R.drawable.ic_delete else R.drawable.ic_check,
) {
    val colors = if (destructive) {
        IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        )
    } else {
        IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
    }

    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(DIALOG_ACTION_BUTTON_SIZE),
        shapes = IconButtonDefaults.shapes(CircleShape),
        colors = colors,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(DIALOG_ACTION_ICON_SIZE),
        )
    }
}

/**
 * Symmetrical circular dismiss/cancel button matching [PreciousDialogConfirmButton] dimensions.
 */
@Composable
fun PreciousDialogDismissButton(onClick: () -> Unit, modifier: Modifier = Modifier, contentDescription: String = stringResource(R.string.action_cancel)) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.size(DIALOG_ACTION_BUTTON_SIZE),
        shapes = IconButtonDefaults.shapes(CircleShape),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = contentDescription,
            modifier = Modifier.size(DIALOG_ACTION_ICON_SIZE),
        )
    }
}
