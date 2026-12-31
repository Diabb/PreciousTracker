package com.diabb.precioustracker.surfaces.companion

import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.CompanionSync
import com.diabb.precioustracker.core.domain.ManualSessionResult
import com.diabb.precioustracker.core.domain.RemoveWearTimeResult
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.shared.domain.DomainValidation
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import com.diabb.precioustracker.surfaces.update.WatchAppInfoProvider
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatchCommandHandler @Inject constructor(
    private val controller: TrackingController,
    private val companionSync: CompanionSync,
    private val timeSource: TimeSource,
    private val appInfoProvider: WatchAppInfoProvider,
) {
    suspend fun handleRequest(senderNodeId: String, payload: ByteArray): ByteArray {
        val raw = payload.decodeToString()
        val element = try {
            WearProtocol.JsonFormat.parseToJsonElement(raw)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        val response = when {
            element == null -> WatchResponse(status = CommandStatus.INVALID_PAYLOAD)
            hasUnsupportedVersion(element) -> WatchResponse(status = CommandStatus.UNSUPPORTED_VERSION)
            else -> {
                val command = try {
                    WearProtocol.JsonFormat.decodeFromJsonElement(WatchCommand.serializer(), element)
                } catch (_: SerializationException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
                if (command == null) {
                    WatchResponse(status = CommandStatus.INVALID_PAYLOAD)
                } else if (command is WatchCommand.GetWatchInfo) {
                    WatchResponse(
                        status = CommandStatus.OK,
                        revisionEpochMs = timeSource.now().toEpochMilli(),
                        watchInfo = appInfoProvider.currentAppInfo().copy(
                            hasOpenSession = controller.hasOpenSession(),
                        ),
                    )
                } else if (command is WatchCommand.CheckMigrationConflicts) {
                    val nowMs = timeSource.now().toEpochMilli()
                    val watchSessions = controller.buildCompanionSnapshot().sessions
                    val conflicts = SnapshotAnalytics.findMigrationConflicts(
                        phoneSessions = command.sessions,
                        watchSessions = watchSessions,
                        nowEpochMs = nowMs,
                    )
                    WatchResponse(
                        status = CommandStatus.OK,
                        revisionEpochMs = nowMs,
                        conflicts = conflicts,
                    )
                } else {
                    WatchResponse(
                        status = executeCommand(senderNodeId, command),
                        revisionEpochMs = timeSource.now().toEpochMilli(),
                    )
                }
            }
        }
        return encodeResponse(response)
    }

    private fun hasUnsupportedVersion(element: JsonElement): Boolean {
        val obj = element as? JsonObject ?: return false
        val version = obj["protocolVersion"]?.jsonPrimitive?.intOrNull ?: return false
        return version != WearProtocol.PROTOCOL_VERSION
    }

    private suspend fun executeCommand(senderNodeId: String, command: WatchCommand): CommandStatus = when (command) {
        WatchCommand.Start -> {
            controller.start()
            CommandStatus.OK
        }
        WatchCommand.Pause -> {
            controller.pause()
            CommandStatus.OK
        }
        WatchCommand.Resume -> {
            controller.resume()
            CommandStatus.OK
        }
        is WatchCommand.ResumeAt -> {
            if (controller.resumeAt(Instant.ofEpochMilli(command.startEpochMs))) {
                CommandStatus.OK
            } else {
                CommandStatus.INVALID_RANGE
            }
        }
        WatchCommand.Finish -> {
            controller.finish()
            CommandStatus.OK
        }
        WatchCommand.RequestSnapshot -> {
            companionSync.pushSnapshotToNode(senderNodeId)
            CommandStatus.OK
        }
        WatchCommand.GetWatchInfo -> CommandStatus.OK
        is WatchCommand.CheckMigrationConflicts -> CommandStatus.OK
        WatchCommand.ClearAll -> {
            controller.clearAll()
            CommandStatus.OK
        }
        is WatchCommand.AddManualSession -> mapManualResult(
            controller.addManualSession(
                start = Instant.ofEpochMilli(command.startEpochMs),
                end = Instant.ofEpochMilli(command.endEpochMs),
            ),
        )
        is WatchCommand.RemoveWearTime -> mapRemoveResult(
            controller.removeWearTime(
                start = Instant.ofEpochMilli(command.startEpochMs),
                end = Instant.ofEpochMilli(command.endEpochMs),
                targetDate = command.targetDateEpochDay?.let(LocalDate::ofEpochDay),
            ),
        )
        is WatchCommand.DeleteSession -> {
            controller.deleteSession(command.sessionId)
            CommandStatus.OK
        }
        is WatchCommand.AddSpermTest -> handleAddSpermTest(command)
        is WatchCommand.UpdateSpermTest -> handleUpdateSpermTest(command)
        is WatchCommand.DeleteSpermTest -> {
            controller.deleteSpermTest(command.id)
            CommandStatus.OK
        }
        is WatchCommand.UpdateSettings -> handleUpdateSettings(command.settings)
        is WatchCommand.SetNextTestOverride -> {
            val epochMs = command.epochMs
            if (epochMs != null && epochMs <= 0L) {
                CommandStatus.INVALID_RANGE
            } else {
                controller.setNextTestOverride(epochMs?.let(Instant::ofEpochMilli))
                CommandStatus.OK
            }
        }
    }

    private suspend fun handleAddSpermTest(command: WatchCommand.AddSpermTest): CommandStatus = if (
        !DomainValidation.isValidSpermTest(
            command.dateEpochMs,
            command.concentrationMillionPerMl,
            command.mobilityPercent,
            command.abstinenceDays,
        )
    ) {
        CommandStatus.INVALID_RANGE
    } else {
        controller.addSpermTest(
            date = Instant.ofEpochMilli(command.dateEpochMs),
            concentrationMillionPerMl = command.concentrationMillionPerMl,
            mobilityPercent = command.mobilityPercent,
            abstinenceDays = command.abstinenceDays,
            note = DomainValidation.sanitizeNote(command.note),
        )
        controller.setNextTestOverride(null)
        CommandStatus.OK
    }

    private suspend fun handleUpdateSpermTest(command: WatchCommand.UpdateSpermTest): CommandStatus = when {
        command.id <= 0L -> CommandStatus.INVALID_PAYLOAD
        !DomainValidation.isValidSpermTest(
            command.dateEpochMs,
            command.concentrationMillionPerMl,
            command.mobilityPercent,
            command.abstinenceDays,
        ) -> CommandStatus.INVALID_RANGE
        else -> {
            val updated = controller.updateSpermTest(
                id = command.id,
                date = Instant.ofEpochMilli(command.dateEpochMs),
                concentrationMillionPerMl = command.concentrationMillionPerMl,
                mobilityPercent = command.mobilityPercent,
                abstinenceDays = command.abstinenceDays,
                note = DomainValidation.sanitizeNote(command.note),
            )
            if (updated) CommandStatus.OK else CommandStatus.INVALID_PAYLOAD
        }
    }

    private suspend fun handleUpdateSettings(settings: SnapshotSettings): CommandStatus = if (!DomainValidation.isValidSettings(settings)) {
        CommandStatus.INVALID_RANGE
    } else {
        controller.applySettings(
            AppSettings(
                goalHours = settings.goalHours,
                goalNotifEnabled = settings.goalNotifEnabled,
                pauseNotifEnabled = settings.pauseNotifEnabled,
                morningNotifEnabled = settings.morningNotifEnabled,
                morningHour = settings.morningHour,
                morningMinute = settings.morningMinute,
                eveningNotifEnabled = settings.eveningNotifEnabled,
                eveningHour = settings.eveningHour,
                eveningMinute = settings.eveningMinute,
                nextTestOverride = settings.nextTestOverrideEpochMs?.takeIf { it > 0L }?.let(Instant::ofEpochMilli),
            ),
        )
        CommandStatus.OK
    }

    private fun mapManualResult(result: ManualSessionResult): CommandStatus = when (result) {
        ManualSessionResult.Success -> CommandStatus.OK
        ManualSessionResult.InvalidRange -> CommandStatus.INVALID_RANGE
        ManualSessionResult.FutureEnd -> CommandStatus.FUTURE_END
        ManualSessionResult.Overlap -> CommandStatus.OVERLAP
    }

    private fun mapRemoveResult(result: RemoveWearTimeResult): CommandStatus = when (result) {
        RemoveWearTimeResult.Success -> CommandStatus.OK
        RemoveWearTimeResult.InvalidRange -> CommandStatus.INVALID_RANGE
        RemoveWearTimeResult.FutureEnd -> CommandStatus.FUTURE_END
        RemoveWearTimeResult.NoOverlap -> CommandStatus.NO_OVERLAP
    }

    private fun encodeResponse(response: WatchResponse): ByteArray = WearProtocol.JsonFormat
        .encodeToString(WatchResponse.serializer(), response)
        .encodeToByteArray()
}
