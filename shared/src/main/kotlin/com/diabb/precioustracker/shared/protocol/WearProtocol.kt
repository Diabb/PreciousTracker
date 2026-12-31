package com.diabb.precioustracker.shared.protocol

import kotlinx.serialization.json.Json

object WearProtocol {
    const val PROTOCOL_VERSION = 1
    const val CAPABILITY_WATCH = "precious_watch"
    const val CAPABILITY_COMPANION = "precious_companion"
    const val PATH_COMMAND = "/precious/cmd/v1"
    const val PATH_SNAPSHOT_CHANNEL = "/precious/snapshot/v1"
    const val PATH_BACKUP_IMPORT_CHANNEL = "/precious/backup/import/v1"
    const val PATH_WATCH_APK_CHANNEL = "/precious/update/apk/v1"
    const val PATH_WATCH_UPDATE_STATUS = "/precious/update/status/v1"
    const val MAX_TRANSFER_BYTES = 2 * 1024 * 1024
    const val MAX_APK_TRANSFER_BYTES = 32 * 1024 * 1024
    const val COMMAND_TIMEOUT_MS = 8_000L
    const val CHANNEL_TIMEOUT_MS = 30_000L
    const val APK_TRANSFER_TIMEOUT_MS = 300_000L

    val JsonFormat: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
}
