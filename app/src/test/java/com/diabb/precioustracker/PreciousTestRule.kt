package com.diabb.precioustracker

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.ReceiveTurbine
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.core.domain.CompanionSync
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.SurfaceSync
import com.diabb.precioustracker.core.domain.TrackingController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.rules.ExternalResource
import java.io.File
import java.nio.file.Files
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PreciousTestRule(
    private val initialInstant: Instant = Instant.parse("2026-11-28T09:00:00Z"),
    private val prefsFileName: String = "test_prefs.preferences_pb",
) : ExternalResource() {
    lateinit var context: Context
        private set
    lateinit var db: PreciousDatabase
        private set
    lateinit var prefs: PreferencesStore
        private set
    lateinit var timeSource: FakeTimeSource
        private set
    lateinit var controller: TrackingController
        private set
    lateinit var dispatcher: TestDispatcher
        private set
    lateinit var syncSignals: Channel<Unit>
        private set
    val viewModelStore = ViewModelStore()

    var syncCalls: Int = 0
        private set
    var reminderSyncCalls: Int = 0
        private set
    var cancelAllCalls: Int = 0
        private set
    var lastMinDailyLeadSeconds: Long = 0L
        private set
    var dismissAlertsCalls: Int = 0
        private set
    var companionSyncCalls: Int = 0
        private set
    val pushedSnapshotNodeIds: MutableList<String> = mutableListOf()
    lateinit var companionSync: CompanionSync
        private set

    private var tempDir: File? = null
    private var dataStoreScope: TestScope? = null

    override fun before() {
        context = ApplicationProvider.getApplicationContext()
        db = PreciousDatabase.createInMemory(context)
        timeSource = FakeTimeSource(current = initialInstant)
        dispatcher = UnconfinedTestDispatcher()
        syncSignals = Channel(Channel.UNLIMITED)
        syncCalls = 0
        reminderSyncCalls = 0
        cancelAllCalls = 0
        lastMinDailyLeadSeconds = 0L
        dismissAlertsCalls = 0
        companionSyncCalls = 0
        pushedSnapshotNodeIds.clear()

        val dir = Files.createTempDirectory("precious_test_").toFile()
        tempDir = dir
        val scope = TestScope(dispatcher)
        dataStoreScope = scope
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(dir, prefsFileName) },
        )
        prefs = PreferencesStore.forTesting(dataStore)
        companionSync = object : CompanionSync {
            override fun notifyStateChanged() {
                companionSyncCalls++
            }

            override suspend fun pushSnapshotToNode(nodeId: String) {
                pushedSnapshotNodeIds.add(nodeId)
            }
        }
        controller = TrackingController(
            sessionDao = db.sessionDao(),
            spermTestDao = db.spermTestDao(),
            preferences = prefs,
            timeSource = timeSource,
            reminders = object : ReminderCoordinator {
                override suspend fun syncSchedules(progress: ActiveWearProgress, settings: AppSettings, minDailyLeadSeconds: Long) {
                    reminderSyncCalls++
                    lastMinDailyLeadSeconds = minDailyLeadSeconds
                }

                override fun cancelAll() {
                    cancelAllCalls++
                    reminderSyncCalls = 0
                }

                override fun dismissActiveAlerts() {
                    dismissAlertsCalls++
                }
            },
            surfaceSync = object : SurfaceSync {
                override fun requestRefresh() {
                    syncCalls++
                    syncSignals.trySend(Unit)
                }
            },
            companionSync = companionSync,
        )
    }

    fun <T : ViewModel> register(key: String, viewModel: T): T {
        viewModelStore.put(key, viewModel)
        return viewModel
    }

    fun newTempFile(name: String): File = File(requireNotNull(tempDir), name).apply { createNewFile() }

    override fun after() {
        viewModelStore.clear()
        dataStoreScope?.cancel()
        dataStoreScope = null
        db.close()
        tempDir?.deleteRecursively()
        tempDir = null
    }
}

suspend fun <T> ReceiveTurbine<T>.awaitUntil(predicate: (T) -> Boolean): T {
    while (true) {
        val item = awaitItem()
        if (predicate(item)) return item
    }
}
