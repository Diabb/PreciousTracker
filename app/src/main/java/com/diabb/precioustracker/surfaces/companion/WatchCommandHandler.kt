package com.diabb.precioustracker.surfaces.companion

import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.CompanionSync
import com.diabb.precioustracker.core.domain.ManualSessionResult
import com.diabb.precioustracker.core.domain.RemoveWearTimeResult
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchCommand
import com.diabb.precioustracker.shared.protocol.WatchResponse
import com.diabb.precioustracker.shared.protocol.WearProtocol
import kotlinx.serialization.SerializationException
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
) {
    suspend fun handleRequest(senderNodeId: String, payload: ByteArray): ByteArray {
        val raw = payload.decodeToString()
        val versionError = checkProtocolVersion(raw)
        val response = if (versionError != null) {
            versionError
        } else {
            val command = try {
                WearProtocol.JsonFormat.decodeFromString(WatchCommand.serializer(), raw)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
            if (command == null) {
                WatchResponse(status = CommandStatus.INVALID_PAYLOAD)
            } else {
                WatchResponse(
                    status = executeCommand(senderNodeId, command),
                    revisionEpochMs = timeSource.now().toEpochMilli(),
                )
            }
        }
        return encodeResponse(response)
    }

    private fun checkProtocolVersion(raw: String): WatchResponse? {
        val element = runCatching { WearProtocol.JsonFormat.parseToJsonElement(raw) }.getOrNull()
        val obj = element as? JsonObject ?: return null
        val version = obj["protocolVersion"]?.jsonPrimitive?.intOrNull ?: return null
        return if (version != WearProtocol.PROTOCOL_VERSION) {
            WatchResponse(status = CommandStatus.UNSUPPORTED_VERSION)
        } else {
            null
        }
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
        WatchCommand.Finish -> {
            controller.finish()
            CommandStatus.OK
        }
        WatchCommand.RequestSnapshot -> {
            companionSync.pushSnapshotToNode(senderNodeId)
            CommandStatus.OK
        }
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
            controller.setNextTestOverride(command.epochMs?.let(Instant::ofEpochMilli))
            CommandStatus.OK
        }
    }

    private fun areSpermTestInputsValid(dateEpochMs: Long, conc: Double?, mob: Int?, abst: Int?): Boolean {
        val concValid = conc == null || (conc.isFinite() && conc in 0.0..DomainConstants.MAX_CONCENTRATION_MILLION_PER_ML)
        val mobValid = mob == null || mob in 0..DomainConstants.MAX_MOBILITY_PERCENT
        val abstValid = abst == null || abst in DomainConstants.MIN_ABSTINENCE_DAYS..DomainConstants.MAX_ABSTINENCE_DAYS
        return dateEpochMs > 0L && concValid && mobValid && abstValid && (conc != null || mob != null)
    }

    private suspend fun handleAddSpermTest(command: WatchCommand.AddSpermTest): CommandStatus = if (
        !areSpermTestInputsValid(command.dateEpochMs, command.concentrationMillionPerMl, command.mobilityPercent, command.abstinenceDays)
    ) {
        CommandStatus.INVALID_RANGE
    } else {
        controller.addSpermTest(
            date = Instant.ofEpochMilli(command.dateEpochMs),
            concentrationMillionPerMl = command.concentrationMillionPerMl,
            mobilityPercent = command.mobilityPercent,
            abstinenceDays = command.abstinenceDays,
            note = command.note.trim().take(DomainConstants.MAX_NOTE_LENGTH),
        )
        CommandStatus.OK
    }

    private suspend fun handleUpdateSpermTest(command: WatchCommand.UpdateSpermTest): CommandStatus = when {
        command.id <= 0L -> CommandStatus.INVALID_PAYLOAD
        !areSpermTestInputsValid(command.dateEpochMs, command.concentrationMillionPerMl, command.mobilityPercent, command.abstinenceDays) ->
            CommandStatus.INVALID_RANGE
        else -> {
            val updated = controller.updateSpermTest(
                id = command.id,
                date = Instant.ofEpochMilli(command.dateEpochMs),
                concentrationMillionPerMl = command.concentrationMillionPerMl,
                mobilityPercent = command.mobilityPercent,
                abstinenceDays = command.abstinenceDays,
                note = command.note.trim().take(DomainConstants.MAX_NOTE_LENGTH),
            )
            if (updated) CommandStatus.OK else CommandStatus.INVALID_PAYLOAD
        }
    }

    private suspend fun handleUpdateSettings(settings: SnapshotSettings): CommandStatus {
        val validGoal = settings.goalHours in DomainConstants.MIN_GOAL_HOURS..DomainConstants.MAX_GOAL_HOURS
        val validMorning = settings.morningHour in 0..MAX_HOUR && settings.morningMinute in 0..MAX_MINUTE
        val validEvening = settings.eveningHour in 0..MAX_HOUR && settings.eveningMinute in 0..MAX_MINUTE
        return if (!validGoal || !validMorning || !validEvening) {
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

    companion object {
        private const val MAX_HOUR = 23
        private const val MAX_MINUTE = 59
    }
}
