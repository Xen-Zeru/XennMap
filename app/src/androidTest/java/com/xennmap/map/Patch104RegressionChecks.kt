package com.xennmap.map

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import com.xennmap.data.local.SessionStore
import com.xennmap.data.local.XennDatabase
import com.xennmap.data.repository.SavedPlaceRepositoryImpl
import com.xennmap.data.repository.TrackRepositoryImpl
import com.xennmap.data.tracking.TrackingController
import com.xennmap.data.session.SessionCoordinator
import com.xennmap.data.session.RuntimeRecording
import com.xennmap.domain.model.*
import com.xennmap.domain.repository.LocationRepository
import com.xennmap.domain.repository.PreferencesRepository
import com.xennmap.domain.repository.TrackRepository
import com.xennmap.domain.usecase.PlanNavigationUseCase
import com.xennmap.presentation.common.MapCommandBus
import com.xennmap.presentation.tracks.TracksViewModel
import com.xennmap.presentation.tracks.TracksScreen
import com.xennmap.MainActivity
import com.xennmap.ui.theme.XennTheme
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import java.io.File
import java.io.IOException

/** Real Room persistence/cascades and ViewModel failure/concurrency checks in isolated fixtures. */
class Patch104RegressionChecks(private val runner: Instrumentation) {
    fun run() {
        val root = File(runner.targetContext.cacheDir, "patch104-${System.nanoTime()}").apply { check(mkdirs()) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val store = ViewModelStore()
        var db: XennDatabase? = null
        val passed = mutableListOf<String>()
        fun test(name: String, action: () -> Unit) { action(); passed += name }
        fun open() = Room.databaseBuilder(runner.targetContext, XennDatabase::class.java, File(root, "fixture.db").absolutePath)
            .addMigrations(XennDatabase.MIGRATION_1_2, XennDatabase.MIGRATION_2_3).build()
        try {
            db = open()
            test("emptyAndUserPlacesSurviveReopen") {
                runBlocking {
                    var places = SavedPlaceRepositoryImpl(db!!.savedPlaceDao())
                    check(places.observePlaces().first().isEmpty())
                    // A genuine record can share all visible fields with a historical sample.
                    val id = places.save(SavedPlace(name = "Home Dock", latitude = 11.2011, longitude = 123.9672,
                        category = PlaceCategory.HOME_PORT, isFavorite = true, createdAt = 123L, updatedAt = 123L))
                    val expected = places.observePlaces().first()
                    db!!.close(); db = open(); places = SavedPlaceRepositoryImpl(db!!.savedPlaceDao())
                    check(places.observePlaces().first() == expected)
                    places.delete(id)
                    db!!.close(); db = open(); places = SavedPlaceRepositoryImpl(db!!.savedPlaceDao())
                    check(places.observePlaces().first().isEmpty())
                }
            }
            val database = db!!
            val tracks = TrackRepositoryImpl(database.trackDao())
            val places = SavedPlaceRepositoryImpl(database.savedPlaceDao())
            lateinit var a: Track
            lateinit var b: Track
            runBlocking {
                places.save(SavedPlace(name = "User waypoint", latitude = 10.0, longitude = 123.0,
                    createdAt = 10, updatedAt = 10))
                for (name in listOf("Selected test trip", "Keep this trip")) {
                    val id = tracks.createTrack(name)
                    repeat(2) { point -> tracks.addPoint(TrackPoint(trackId = id, latitude = 11.0 + point * .001,
                        longitude = 123.0, timestamp = point.toLong())) }
                    tracks.finishTrack(id, 50, 100.0, 2)
                }
                a = tracks.observeTracks().first().first { it.name == "Selected test trip" }
                b = tracks.observeTracks().first().first { it.name == "Keep this trip" }
            }
            val location = object : LocationRepository {
                override val gpsState = MutableStateFlow(GpsState())
                override fun acquire(owner: String) = Unit
                override fun release(owner: String) = Unit
                override fun refresh() = Unit
                override fun start() = Unit
                override fun stop() = Unit
            }
            val preferences = TestPreferences()
            val controlled = ControlledTracks(tracks)
            lateinit var coordinator: SessionCoordinator
            lateinit var controller: TrackingController
            lateinit var vm: TracksViewModel
            runner.runOnMainSync {
                coordinator = SessionCoordinator(runner.targetContext, SessionStore(database), location,
                    preferences, tracks, PlanNavigationUseCase(), scope)
                controller = TrackingController(coordinator, scope)
                vm = TracksViewModel(controlled, controller, location, preferences, MapCommandBus())
                store.put("tracks", vm)
                scope.launch { vm.uiState.collect() }
            }
            // Wait for initialization and the initial fake GPS emission before injecting UI states.
            // No start/resume commands are sent: this fixture never starts a foreground service.
            @Suppress("UNCHECKED_CAST")
            val coordinatorCommands = SessionCoordinator::class.java.getDeclaredField("commands")
                .apply { isAccessible = true }.get(coordinator) as Channel<suspend () -> Unit>
            runBlocking {
                val settled = CompletableDeferred<Unit>()
                coordinatorCommands.send { settled.complete(Unit); Unit }
                withTimeout(10_000) { settled.await() }
            }
            @Suppress("UNCHECKED_CAST")
            val fixtureRecording = SessionCoordinator::class.java.getDeclaredField("mutableRecording")
                .apply { isAccessible = true }.get(coordinator) as MutableStateFlow<RuntimeRecording?>
            fun main(action: () -> Unit) = runner.runOnMainSync(action)
            fun await(predicate: () -> Boolean) {
                val end = android.os.SystemClock.elapsedRealtime() + 10_000
                while (!predicate()) {
                    check(android.os.SystemClock.elapsedRealtime() < end) { "Timed out awaiting state" }
                    Thread.sleep(15)
                }
            }
            fun snapshot(): List<Any> = runBlocking {
                listOf(tracks.observeTracks().first(), tracks.points(a.id), tracks.points(b.id), places.observePlaces().first())
            }
            await { vm.uiState.value.tracks.size == 2 }
            test("requestAndDismissNeverDelete") {
                val before = snapshot()
                main { vm.requestDelete(a) }; await { vm.uiState.value.deleteCandidate?.id == a.id }
                check(controlled.calls == 0 && snapshot() == before)
                main { vm.dismissDelete() }; await { vm.uiState.value.deleteCandidate == null }
                check(controlled.calls == 0 && snapshot() == before)
            }
            test("singleConfirmationCascadesOnlySelectedTrack") {
                val other = runBlocking { tracks.points(b.id) }
                val saved = runBlocking { places.observePlaces().first() }
                controlled.gate = CompletableDeferred()
                main { vm.requestDelete(a) }; await { vm.uiState.value.deleteCandidate != null }
                main { repeat(4) { vm.confirmDelete() }; vm.dismissDelete() }
                await { controlled.calls == 1 && vm.uiState.value.isDeleting }
                check(runBlocking { tracks.points(a.id) }.size == 2)
                controlled.gate!!.complete(Unit)
                await { vm.uiState.value.deleteCandidate == null }
                check(controlled.calls == 1)
                check(runBlocking { tracks.points(a.id) }.isEmpty())
                check(runBlocking { tracks.observeTracks().first() } == listOf(b))
                check(runBlocking { tracks.points(b.id) } == other)
                check(runBlocking { places.observePlaces().first() } == saved)
                controlled.gate = null
                main { vm.consumeMessage() }
            }
            test("failureIsVisibleAndRetryable") {
                val before = snapshot(); controlled.fail = true
                main { vm.requestDelete(b) }; await { vm.uiState.value.deleteCandidate?.id == b.id }
                main { vm.confirmDelete() }
                await { vm.uiState.value.deleteError != null && !vm.uiState.value.isDeleting }
                check(snapshot() == before && vm.uiState.value.message == null)
                check(vm.uiState.value.deleteCandidate?.id == b.id)
                // A retry must keep the selected identity and run exactly once.
                val calls = controlled.calls; controlled.fail = false; controlled.gate = CompletableDeferred()
                main { vm.confirmDelete(); vm.confirmDelete() }; await { controlled.calls == calls + 1 }
                controlled.fail = true; controlled.gate!!.complete(Unit)
                await { vm.uiState.value.deleteError != null && !vm.uiState.value.isDeleting }
                check(controlled.calls == calls + 1 && snapshot() == before)
                controlled.gate = null; controlled.fail = false
                main { vm.dismissDelete() }; await { vm.uiState.value.deleteCandidate == null }
            }
            test("missingTrackDoesNotReportSuccess") {
                main { vm.requestDelete(a); vm.confirmDelete() }
                await { vm.uiState.value.deleteError?.contains("not be found") == true }
                check(vm.uiState.value.message == null)
                main { vm.dismissDelete() }; await { vm.uiState.value.deleteCandidate == null }
            }
            test("activePausedAndInterruptedRecordingsCannotBeDeleted") {
                // This checks deletion guards against adapter state, not service lifecycle behavior.
                val id = runBlocking { tracks.createTrack("Isolated recording guard trip") }
                val active = runBlocking { tracks.observeTracks().first().first { it.id == id } }
                main { fixtureRecording.value = RuntimeRecording(id, active.startedAt, false, 0, 0.0) }
                await { (controller.state.value as? TrackingController.State.Recording)?.trackId == id }
                val calls = controlled.calls
                main { vm.requestDelete(active); vm.confirmDelete() }
                await { vm.uiState.value.message?.contains("Stop recording") == true }
                check(vm.uiState.value.deleteCandidate == null && controlled.calls == calls)
                main { fixtureRecording.value = fixtureRecording.value!!.copy(isPaused = true) }
                await { (controller.state.value as? TrackingController.State.Recording)?.isPaused == true }
                main { vm.requestDelete(active); vm.confirmDelete() }
                check(vm.uiState.value.deleteCandidate == null && controlled.calls == calls)
                check(runBlocking { tracks.observeTracks().first() }.any { it.id == id })
                main { fixtureRecording.value = fixtureRecording.value!!.copy(interrupted = true) }
                await { (controller.state.value as? TrackingController.State.Recording)?.interrupted == true }
                main { vm.requestDelete(active); vm.confirmDelete() }
                check(vm.uiState.value.deleteCandidate == null && controlled.calls == calls)
                main { fixtureRecording.value = null }
                await { controller.state.value is TrackingController.State.Idle }
                runBlocking { tracks.finishTrack(id, System.currentTimeMillis(), 0.0, 0) }
            }
            // Render the actual screen with the same isolated DB/VM, not the target app's data.
            val keep = runBlocking { tracks.createTrack("UI keep trip") }
            Thread.sleep(2)
            val selected = runBlocking {
                val id = tracks.createTrack("UI selected trip")
                repeat(2) { tracks.addPoint(TrackPoint(trackId = id, latitude = 11.0, longitude = 123.0, timestamp = it.toLong())) }
                tracks.finishTrack(id, System.currentTimeMillis(), 10.0, 2)
                tracks.observeTracks().first().first { it.id == id }
            }
            val activity = runner.startActivitySync(Intent(runner.targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            main {
                vm.consumeMessage()
                activity.setContent { XennTheme(darkTheme = false) { TracksScreen(onGoToMap = {}, vm = vm) } }
            }
            await { node("Delete UI selected trip") != null }
            fun uiSnapshot() = runBlocking {
                listOf(tracks.observeTracks().first(), tracks.points(selected.id), tracks.points(keep), places.observePlaces().first())
            }
            for (how in listOf("Cancel", "Back", "Outside")) {
                test("dialog${how}PreservesAllRows") {
                    val before = uiSnapshot()
                    click("Delete UI selected trip")
                    await { node("Delete track?") != null }
                    check(nodeContaining("permanently deleted") != null)
                    check(nodeContaining("UI selected trip") != null && uiSnapshot() == before)
                    when (how) {
                        "Cancel" -> click("Cancel")
                        "Back" -> runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                        // Keep the outside-dialog tap inside the app window, below
                        // system bars/cutouts; API 37 rejects targeted SystemUI taps.
                        else -> tap(activity.resources.displayMetrics.widthPixels * .1f,
                            activity.resources.displayMetrics.heightPixels * .2f)
                    }
                    await { vm.uiState.value.deleteCandidate == null && node("Delete track?") == null }
                    check(uiSnapshot() == before)
                }
            }
            test("dialogFailureVisibleWithoutDataLoss") {
                val before = uiSnapshot(); controlled.fail = true
                click("Delete UI selected trip"); await { node("Delete track?") != null }; click("Delete")
                await { node("Could not delete this track. Please try again.") != null }
                check(uiSnapshot() == before && vm.uiState.value.message == null)
                click("Cancel"); await { vm.uiState.value.deleteCandidate == null }
                controlled.fail = false
            }
            test("dialogConfirmationDeletesOnlySelectedRows") {
                val beforeTracks = runBlocking { tracks.observeTracks().first() }.filter { it.id != selected.id }
                val beforePlaces = runBlocking { places.observePlaces().first() }
                controlled.gate = CompletableDeferred()
                click("Delete UI selected trip"); await { node("Delete track?") != null }; click("Delete")
                await { vm.uiState.value.isDeleting && node("Deleting…") != null }
                check(runBlocking { tracks.points(selected.id) }.size == 2)
                controlled.gate!!.complete(Unit)
                await { vm.uiState.value.deleteCandidate == null && node("Delete track?") == null }
                check(runBlocking { tracks.points(selected.id) }.isEmpty())
                check(runBlocking { tracks.observeTracks().first() } == beforeTracks)
                check(runBlocking { places.observePlaces().first() } == beforePlaces)
            }
            runner.finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "v1.0.4 regressions: ${passed.size}/11 passed\n${passed.joinToString("\n")}\n") })
        } catch (failure: Throwable) {
            runner.finish(Activity.RESULT_CANCELED, Bundle().apply { putString("stream", "v1.0.4 FAILED after ${passed.size} checks: $failure\n${failure.stackTraceToString()}") })
        } finally {
            runner.runOnMainSync { store.clear(); scope.cancel() }
            db?.close()
            root.deleteRecursively() // Only this test's newly created cache fixture.
        }
    }

    private fun find(test: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        fun walk(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (n.isVisibleToUser && test(n)) return n
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it)?.let { match -> return match } }
            return null
        }
        return runner.uiAutomation.rootInActiveWindow?.let { walk(it) }
    }
    private fun node(text: String) = find { it.text?.toString() == text || it.contentDescription?.toString() == text }
    private fun nodeContaining(text: String) = find { it.text?.toString()?.contains(text) == true }
    private fun click(text: String) {
        // Dialog state can clear before accessibility switches back to the
        // underlying window, especially on API 26. Wait for that window too.
        val deadline = android.os.SystemClock.elapsedRealtime() + 10_000
        while (node(text) == null && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(50)
        val found = checkNotNull(node(text)) { "Missing UI: $text" }
        val bounds = Rect(); found.getBoundsInScreen(bounds)
        tap(bounds.exactCenterX(), bounds.exactCenterY())
    }
    private fun tap(x: Float, y: Float) {
        val time = android.os.SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, time + 40, action, x, y, 0)
            runner.sendPointerSync(event); event.recycle()
        }
        runner.waitForIdleSync()
    }

    private class ControlledTracks(private val delegate: TrackRepository) : TrackRepository by delegate {
        @Volatile var calls = 0
        @Volatile var fail = false
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun deleteTrack(trackId: Long): Boolean {
            calls++
            gate?.await()
            if (fail) throw IOException("Injected isolated test failure")
            return delegate.deleteTrack(trackId)
        }
    }

    private class TestPreferences : PreferencesRepository {
        override val settingsState = MutableStateFlow(AppSettings())
        override val settings: Flow<AppSettings> = settingsState
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
        override suspend fun setDistanceUnit(unit: DistanceUnit) = Unit
        override suspend fun setDepthUnit(unit: DepthUnit) = Unit
        override suspend fun setSpeedUnit(unit: SpeedUnit) = Unit
        override suspend fun setAccuracyMode(mode: LocationAccuracyMode) = Unit
        override suspend fun setTrackingInterval(seconds: Int) = Unit
        override suspend fun setSailMode(enabled: Boolean) = Unit
        override suspend fun setTileStyleUrl(url: String) = Unit
        override suspend fun setLayers(layers: MapLayers) = Unit
        override suspend fun saveCamera(lat: Double, lng: Double, zoom: Double) = Unit
    }
}
