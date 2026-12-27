package com.diabb.precioustracker.mobile.feature.common

import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.shared.protocol.CommandStatus

internal fun commandMessageRes(status: CommandStatus, isCompanionMode: Boolean = true): Int = when (status) {
    CommandStatus.OK -> if (isCompanionMode) R.string.msg_command_ok else R.string.msg_command_ok_local
    CommandStatus.OVERLAP -> R.string.msg_command_overlap
    CommandStatus.NO_OVERLAP -> R.string.msg_command_no_overlap
    CommandStatus.INVALID_RANGE -> R.string.msg_command_invalid_range
    CommandStatus.FUTURE_END -> R.string.msg_command_future_end
    else -> R.string.msg_command_failed
}
