package yos.music.player.ui.pages.discovery

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.ui.navigation.TrackBackdropGradient

class PersonalFmRenderStateTest {

    @Test
    fun viewportIncludesItemsThatAreOnlyPartlyVisibleAtEitherEdge() {
        assertTrue(fmIntersectsViewport(offset = 90, size = 11, start = 100, end = 200))
        assertTrue(fmIntersectsViewport(offset = 199, size = 20, start = 100, end = 200))
    }

    @Test
    fun viewportIncludesContainedItemsAndItemsThatCoverTheWholeViewport() {
        assertTrue(fmIntersectsViewport(offset = 110, size = 20, start = 100, end = 200))
        assertTrue(fmIntersectsViewport(offset = 100, size = 100, start = 100, end = 200))
        assertTrue(fmIntersectsViewport(offset = 0, size = 300, start = 100, end = 200))
    }

    @Test
    fun touchingViewportBoundariesWithoutOverlapIsNotVisible() {
        assertFalse(fmIntersectsViewport(offset = 80, size = 20, start = 100, end = 200))
        assertFalse(fmIntersectsViewport(offset = 200, size = 20, start = 100, end = 200))
        assertFalse(fmIntersectsViewport(offset = 0, size = 20, start = 100, end = 200))
        assertFalse(fmIntersectsViewport(offset = 220, size = 20, start = 100, end = 200))
    }

    @Test
    fun emptyOrReversedViewportNeverIntersectsAnItem() {
        assertFalse(fmIntersectsViewport(offset = 0, size = 300, start = 100, end = 100))
        assertFalse(fmIntersectsViewport(offset = 0, size = 300, start = 200, end = 100))
    }

    @Test
    fun itemsWithNoPositiveSizeAreNotVisible() {
        assertFalse(fmIntersectsViewport(offset = 150, size = 0, start = 100, end = 200))
        assertFalse(fmIntersectsViewport(offset = 150, size = -1, start = 100, end = 200))
    }

    @Test
    fun viewportIntersectionDoesNotOverflowWhenComputingTheItemEnd() {
        assertTrue(
            fmIntersectsViewport(
                offset = Int.MAX_VALUE - 4,
                size = 10,
                start = Int.MAX_VALUE - 2,
                end = Int.MAX_VALUE
            )
        )
        assertFalse(
            fmIntersectsViewport(offset = Int.MIN_VALUE, size = Int.MAX_VALUE, start = 0, end = 100)
        )
    }

    @Test
    fun anInitiallyPausedClockKeepsItsPhaseAndDoesNotRequestMotion() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = false, nowMs = 1_000L)
        clock.update(phase, playing = false, nowMs = 1_000L)

        assertFalse(clock.isMoving(nowMs = 1_000L))
        clock.publish(nowMs = 60_000L)

        assertRotation(0.0, phase)
        assertFalse(clock.isMoving(nowMs = 60_000L))
    }

    @Test
    fun aClockWithoutAnAttachedPhaseDoesNotAccrueRotationForTheNextStation() {
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        assertFalse(clock.isMoving(nowMs = 5_000L))
        clock.publish(nowMs = 5_000L)

        val phase = FmRotationPhase()
        clock.update(phase, playing = true, nowMs = 10_000L)
        assertRotation(0.0, phase)
        assertTrue(clock.isMoving(nowMs = 10_000L))

        clock.publish(nowMs = 10_100L)
        assertRotation(2.0, phase)
    }

    @Test
    fun updatesAndMotionQueriesWithoutPublicationDoNotWriteComposeStatePerFrame() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 0L)
        clock.publish(nowMs = 16L)
        var stateWrites = 0

        Snapshot.observe(readObserver = null, writeObserver = { stateWrites++ }) {
            repeat(120) { frame ->
                val nowMs = 32L + frame * 16L
                clock.update(phase, playing = true, nowMs = nowMs)
                assertTrue(clock.isMoving(nowMs = nowMs))
            }
        }

        assertEquals(0, stateWrites)
        assertEquals(38.72, phase.degrees, 0.000000001)
        assertEquals(0.32f, phase.publishedDegrees.floatValue, 0.0001f)

        // Verify that the observer can see the real state write when publication resumes.
        Snapshot.observe(readObserver = null, writeObserver = { stateWrites++ }) {
            clock.publish(nowMs = 1_936L)
        }
        assertEquals(1, stateWrites)
        assertRotation(38.72, phase)
    }

    @Test
    fun returningAfterAnHourSynchronizesTheFullElapsedAngleInOnePublication() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 0L)
        clock.publish(nowMs = 250L)
        var stateWrites = 0

        Snapshot.observe(readObserver = null, writeObserver = { stateWrites++ }) {
            assertTrue(clock.isMoving(nowMs = 3_600_250L))
            assertRotation(5.0, phase)
            clock.publish(nowMs = 3_600_250L)
        }

        assertEquals(1, stateWrites)
        assertRotation(72_005.0, phase)
    }

    @Test
    fun pausingDeceleratesForExactlyTwoHundredMillisecondsThenKeepsTheFinalAngle() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 0L)
        clock.publish(nowMs = 1_000L)
        assertRotation(20.0, phase)
        clock.update(phase, playing = false, nowMs = 1_000L)

        clock.publish(nowMs = 1_050L)
        assertRotation(20.875, phase)
        // Repeating the same playback state must not restart the deceleration ramp.
        clock.update(phase, playing = false, nowMs = 1_050L)
        clock.publish(nowMs = 1_100L)
        assertRotation(21.5, phase)
        clock.publish(nowMs = 1_199L)
        assertRotation(21.99995, phase)
        assertTrue(clock.isMoving(nowMs = 1_199L))

        clock.publish(nowMs = 1_200L)
        assertRotation(22.0, phase)
        assertFalse(clock.isMoving(nowMs = 1_200L))
        clock.publish(nowMs = 60_000L)
        assertRotation(22.0, phase)
    }

    @Test
    fun resumingAcceleratesOverTwoHundredMillisecondsBeforeReachingFullSpeed() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = false, nowMs = 0L)
        clock.update(phase, playing = false, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 1_000L)
        assertTrue(clock.isMoving(nowMs = 1_000L))

        clock.publish(nowMs = 1_050L)
        assertRotation(0.125, phase)
        clock.publish(nowMs = 1_100L)
        assertRotation(0.5, phase)
        clock.publish(nowMs = 1_200L)
        assertRotation(2.0, phase)
        clock.publish(nowMs = 1_250L)
        assertRotation(3.0, phase)
    }

    @Test
    fun resumingHalfwayThroughAPausePreservesBothTheAngleAndTheCurrentSpeed() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 0L)
        clock.update(phase, playing = false, nowMs = 1_000L)
        clock.publish(nowMs = 1_100L)
        assertRotation(21.5, phase)

        clock.update(phase, playing = true, nowMs = 1_100L)
        clock.publish(nowMs = 1_100L)
        assertRotation(21.5, phase)
        assertTrue(clock.isMoving(nowMs = 1_100L))
        clock.publish(nowMs = 1_200L)
        assertRotation(22.75, phase)
        clock.publish(nowMs = 1_300L)
        assertRotation(24.5, phase)
        clock.publish(nowMs = 1_400L)
        assertRotation(26.5, phase)
    }

    @Test
    fun pausingHalfwayThroughAResumeDeceleratesFromTheCurrentSpeedWithoutAJump() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = false, nowMs = 0L)
        clock.update(phase, playing = false, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 1_000L)
        clock.publish(nowMs = 1_100L)
        assertRotation(0.5, phase)

        clock.update(phase, playing = false, nowMs = 1_100L)
        clock.publish(nowMs = 1_100L)
        assertRotation(0.5, phase)
        assertTrue(clock.isMoving(nowMs = 1_100L))
        clock.publish(nowMs = 1_200L)
        assertRotation(1.25, phase)
        clock.publish(nowMs = 1_300L)
        assertRotation(1.5, phase)
        assertFalse(clock.isMoving(nowMs = 1_300L))
        clock.publish(nowMs = 2_000L)
        assertRotation(1.5, phase)
    }

    @Test
    fun aPauseAndResumeWhileUnpublishedStillIntegratesBothRamps() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 0L)
        clock.publish(nowMs = 100L)
        var stateWrites = 0

        Snapshot.observe(readObserver = null, writeObserver = { stateWrites++ }) {
            clock.update(phase, playing = false, nowMs = 1_000L)
            clock.update(phase, playing = true, nowMs = 5_000L)
        }

        assertEquals(0, stateWrites)
        assertEquals(22.0, phase.degrees, 0.000000001)
        assertEquals(2f, phase.publishedDegrees.floatValue, 0.0001f)
        clock.publish(nowMs = 6_000L)
        assertRotation(40.0, phase)
    }

    @Test
    fun switchingStationsWhileUnpublishedKeepsEachStationsOwnPhase() {
        val first = FmRotationPhase()
        val second = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        clock.update(first, playing = true, nowMs = 0L)
        clock.publish(nowMs = 100L)

        // No frame publications while away; each switch accounts for the outgoing station's time.
        clock.update(second, playing = true, nowMs = 1_000L)
        assertEquals(20.0, first.degrees, 0.000000001)
        assertRotation(0.0, second)
        clock.update(first, playing = true, nowMs = 2_500L)
        assertEquals(20.0, first.degrees, 0.000000001)
        assertEquals(30.0, second.degrees, 0.000000001)

        clock.publish(nowMs = 2_750L)
        assertRotation(25.0, first)
        assertEquals(30.0, second.degrees, 0.000000001)
        clock.update(second, playing = true, nowMs = 3_000L)
        clock.publish(nowMs = 3_100L)
        assertEquals(30.0, first.degrees, 0.000000001)
        assertRotation(32.0, second)
    }

    @Test
    fun detachingAStationKeepsItsPhaseWithoutChargingItForTheUnattachedInterval() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 0L)
        clock.update(nextPhase = null, playing = true, nowMs = 1_000L)
        assertEquals(20.0, phase.degrees, 0.000000001)
        assertFalse(clock.isMoving(nowMs = 100_000L))
        clock.publish(nowMs = 100_000L)

        clock.update(phase, playing = true, nowMs = 200_000L)
        clock.publish(nowMs = 200_100L)
        assertRotation(22.0, phase)
    }

    @Test
    fun clockAnglesContinueForwardAcrossThreeHundredAndSixtyDegrees() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 0L)
        clock.update(phase, playing = true, nowMs = 0L)

        clock.publish(nowMs = 17_950L)
        assertRotation(359.0, phase)
        clock.publish(nowMs = 18_050L)
        assertRotation(361.0, phase)
        clock.publish(nowMs = 18_100L)
        assertRotation(362.0, phase)
    }

    @Test
    fun timestampsBeforeTheLastUpdateCannotReverseTheAngleOrRestartElapsedTime() {
        val phase = FmRotationPhase()
        val clock = FmRotationClock(initialPlaying = true, nowMs = 1_000L)
        clock.update(phase, playing = true, nowMs = 1_000L)
        clock.publish(nowMs = 1_100L)
        assertRotation(2.0, phase)
        clock.publish(nowMs = 1_000L)
        assertRotation(2.0, phase)
        clock.update(phase, playing = false, nowMs = 1_050L)

        clock.publish(nowMs = 1_200L)
        assertRotation(3.5, phase)
        clock.publish(nowMs = 1_300L)
        assertRotation(4.0, phase)
        assertFalse(clock.isMoving(nowMs = 1_300L))
    }

    @Test
    fun sparseAndFrequentPublicationsIntegrateToTheSameRampAngle() {
        val sparsePhase = FmRotationPhase()
        val frequentPhase = FmRotationPhase()
        val sparseClock = FmRotationClock(initialPlaying = false, nowMs = 0L)
        val frequentClock = FmRotationClock(initialPlaying = false, nowMs = 0L)
        sparseClock.update(sparsePhase, playing = true, nowMs = 0L)
        frequentClock.update(frequentPhase, playing = true, nowMs = 0L)
        repeat(20) { frame -> frequentClock.publish(nowMs = (frame + 1) * 25L) }
        sparseClock.update(sparsePhase, playing = false, nowMs = 500L)
        frequentClock.update(frequentPhase, playing = false, nowMs = 500L)
        repeat(12) { frame -> frequentClock.publish(nowMs = 500L + (frame + 1) * 25L) }
        sparseClock.publish(nowMs = 800L)

        assertRotation(10.0, sparsePhase)
        assertRotation(10.0, frequentPhase)
        assertFalse(sparseClock.isMoving(nowMs = 800L))
        assertFalse(frequentClock.isMoving(nowMs = 800L))
    }

    @Test
    fun captureInputsProduceTheirFirstVersionEvenWhenEveryFieldHasItsDefaultValue() {
        val inputs = FmBackdropCaptureInputs()
        val initial = CaptureInput(
            page = 0,
            songCount = 0,
            songKey = null,
            smear = null,
            dark = false,
            pageColor = Color.Unspecified,
            gradient = null,
            gradientBucket = 0,
            coverVersion = 0,
            hasPhase = false,
            phaseDegrees = 0f
        )

        assertEquals(1L, inputs.update(initial))
        assertEquals(1L, inputs.update(initial))
    }

    @Test
    fun equalCaptureInputsKeepTheirVersionIncludingEqualNewBrushAndGradientInstances() {
        val inputs = FmBackdropCaptureInputs()
        val original = CaptureInput()
        val equalCopy = CaptureInput(songKey = String("station-a".toCharArray()))
        assertNotSame(original.smear, equalCopy.smear)
        assertNotSame(original.gradient, equalCopy.gradient)
        assertEquals(original, equalCopy)

        assertEquals(1L, inputs.update(original))
        repeat(5) { assertEquals(1L, inputs.update(equalCopy)) }
    }

    @Test
    fun changingTheCapturePageIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(page = it.page + 1) }
    }

    @Test
    fun changingTheCaptureSongCountIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(songCount = it.songCount + 1) }
    }

    @Test
    fun changingTheCaptureSongKeyIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(songKey = "station-b") }
    }

    @Test
    fun changingTheCaptureSmearIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(smear = SolidColor(Color.Blue)) }
    }

    @Test
    fun changingTheCaptureDarkModeIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(dark = !it.dark) }
    }

    @Test
    fun changingTheCapturePageColorIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(pageColor = Color.Black) }
    }

    @Test
    fun changingTheCaptureGradientIncrementsTheVersion() {
        assertCaptureInputChange {
            it.copy(
                gradient = TrackBackdropGradient(
                    stops = listOf(Color.Red, Color.Blue),
                    positions = listOf(0f, 1f)
                )
            )
        }
    }

    @Test
    fun changingTheCaptureGradientBucketIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(gradientBucket = it.gradientBucket + 1) }
    }

    @Test
    fun changingTheCaptureCoverVersionIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(coverVersion = it.coverVersion + 1) }
    }

    @Test
    fun changingWhetherACapturePhaseExistsIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(hasPhase = false) }
    }

    @Test
    fun changingAnExistingCapturePhaseAngleIncrementsTheVersion() {
        assertCaptureInputChange { it.copy(phaseDegrees = it.phaseDegrees + 1f) }
    }

    @Test
    fun nullableCaptureInputsInvalidateWhenRemovedAndWhenRestored() {
        assertCaptureInputChange { it.copy(songKey = null) }
        assertCaptureInputChange { it.copy(smear = null) }
        assertCaptureInputChange { it.copy(gradient = null) }
    }

    @Test
    fun capturePhaseDegreesAreIgnoredWhileNoPhaseExists() {
        val inputs = FmBackdropCaptureInputs()
        val initial = CaptureInput(hasPhase = false, phaseDegrees = 45f)
        assertEquals(1L, inputs.update(initial))
        for (degrees in listOf(90f, Float.NaN, -0f, Float.POSITIVE_INFINITY)) {
            assertEquals(1L, inputs.update(initial.copy(phaseDegrees = degrees)))
        }

        val attached = initial.copy(hasPhase = true, phaseDegrees = 90f)
        assertEquals(2L, inputs.update(attached))
        assertEquals(3L, inputs.update(attached.copy(phaseDegrees = 91f)))
    }

    @Test
    fun capturePhaseCanonicalizesDifferentNanPayloads() {
        val inputs = FmBackdropCaptureInputs()
        val initial = CaptureInput(phaseDegrees = Float.fromBits(0x7fc00001))
        assertEquals(1L, inputs.update(initial))
        assertEquals(1L, inputs.update(initial.copy(phaseDegrees = Float.fromBits(0x7fc00002))))
        assertEquals(2L, inputs.update(initial.copy(phaseDegrees = 45f)))
    }

    @Test
    fun capturePhaseDistinguishesPositiveAndNegativeZero() {
        val inputs = FmBackdropCaptureInputs()
        val positiveZero = CaptureInput(phaseDegrees = 0f)
        val negativeZero = positiveZero.copy(phaseDegrees = -0f)
        assertEquals(1L, inputs.update(positiveZero))
        assertEquals(2L, inputs.update(negativeZero))
        assertEquals(2L, inputs.update(negativeZero))
        assertEquals(3L, inputs.update(positiveZero))
    }

    @Test
    fun aFirstCaptureIsRequiredEvenDuringMorphingAndQueriesDoNotCommitIt() {
        val tracker = FmCaptureTracker()
        val size = IntSize(300, 180)
        repeat(3) {
            assertTrue(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = true))
        }

        assertEquals(1, tracker.recorded(size, version = 1L, live = false))
        assertFalse(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = false))
    }

    @Test
    fun anUnchangedNonLiveCaptureCanBeReused() {
        val tracker = FmCaptureTracker()
        val size = IntSize(300, 180)
        tracker.recorded(size, version = 1L, live = false)

        repeat(3) {
            assertFalse(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = false))
            assertFalse(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = true))
        }
    }

    @Test
    fun aCaptureVersionChangeStaysDirtyUntilRecordingSucceeds() {
        val tracker = FmCaptureTracker()
        val size = IntSize(300, 180)
        assertEquals(1, tracker.recorded(size, version = 1L, live = false))

        // An attempted or skipped recording that never calls recorded must remain pending.
        repeat(3) {
            assertTrue(tracker.needsRecord(size, version = 2L, live = false, sidebarMorphing = false))
        }
        assertEquals(2, tracker.recorded(size, version = 2L, live = false))
        assertFalse(tracker.needsRecord(size, version = 2L, live = false, sidebarMorphing = false))
    }

    @Test
    fun eitherCaptureDimensionChangingRequiresARecord() {
        val size = IntSize(300, 180)
        for (changedSize in listOf(IntSize(301, 180), IntSize(300, 181))) {
            val tracker = FmCaptureTracker()
            tracker.recorded(size, version = 1L, live = false)

            repeat(2) {
                assertTrue(
                    tracker.needsRecord(changedSize, version = 1L, live = false, sidebarMorphing = false)
                )
            }
            tracker.recorded(changedSize, version = 1L, live = false)
            assertFalse(
                tracker.needsRecord(changedSize, version = 1L, live = false, sidebarMorphing = false)
            )
        }
    }

    @Test
    fun aLiveCaptureRecordsEveryFrameAndOneFinalNonLiveFrame() {
        val tracker = FmCaptureTracker()
        val size = IntSize(300, 180)
        assertEquals(1, tracker.recorded(size, version = 1L, live = false))
        repeat(3) { frame ->
            assertTrue(tracker.needsRecord(size, version = 1L, live = true, sidebarMorphing = false))
            assertEquals(frame + 2, tracker.recorded(size, version = 1L, live = true))
        }

        repeat(3) {
            assertTrue(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = false))
        }
        assertEquals(5, tracker.recorded(size, version = 1L, live = false))
        assertFalse(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = false))
    }

    @Test
    fun morphingDefersChangedInputsUntilTheLatestSizeAndVersionAreSuccessfullyRecorded() {
        val tracker = FmCaptureTracker()
        val originalSize = IntSize(300, 180)
        val finalSize = IntSize(340, 200)
        assertEquals(1, tracker.recorded(originalSize, version = 1L, live = false))
        assertFalse(
            tracker.needsRecord(originalSize, version = 2L, live = false, sidebarMorphing = true)
        )
        assertFalse(
            tracker.needsRecord(finalSize, version = 3L, live = true, sidebarMorphing = true)
        )

        repeat(3) {
            assertTrue(
                tracker.needsRecord(finalSize, version = 3L, live = false, sidebarMorphing = false)
            )
        }
        // Committing an older successful capture cannot mark newer inputs clean.
        assertEquals(2, tracker.recorded(originalSize, version = 2L, live = false))
        assertTrue(tracker.needsRecord(finalSize, version = 3L, live = false, sidebarMorphing = false))
        assertEquals(3, tracker.recorded(finalSize, version = 3L, live = false))
        assertFalse(tracker.needsRecord(finalSize, version = 3L, live = false, sidebarMorphing = false))
    }

    @Test
    fun morphingCannotConsumeThePendingFinalFrameAfterLiveCaptureEnds() {
        val tracker = FmCaptureTracker()
        val size = IntSize(300, 180)
        assertEquals(1, tracker.recorded(size, version = 1L, live = true))

        repeat(3) {
            assertFalse(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = true))
        }
        repeat(3) {
            assertTrue(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = false))
        }
        assertEquals(2, tracker.recorded(size, version = 1L, live = false))
        assertFalse(tracker.needsRecord(size, version = 1L, live = false, sidebarMorphing = false))
    }

    private fun assertRotation(expectedDegrees: Double, phase: FmRotationPhase) {
        assertEquals(expectedDegrees, phase.degrees, 0.000000001)
        assertEquals(expectedDegrees.toFloat(), phase.publishedDegrees.floatValue, 0.0001f)
    }

    private fun assertCaptureInputChange(change: (CaptureInput) -> CaptureInput) {
        val inputs = FmBackdropCaptureInputs()
        val original = CaptureInput()
        val changed = change(original)
        assertEquals(1L, inputs.update(original))
        assertEquals(2L, inputs.update(changed))
        assertEquals(2L, inputs.update(changed))
        assertEquals(3L, inputs.update(original))
        assertEquals(3L, inputs.update(original))
    }

    private fun FmBackdropCaptureInputs.update(input: CaptureInput): Long = update(
        page = input.page,
        songCount = input.songCount,
        songKey = input.songKey,
        smear = input.smear,
        dark = input.dark,
        pageColor = input.pageColor,
        gradient = input.gradient,
        gradientBucket = input.gradientBucket,
        coverVersion = input.coverVersion,
        hasPhase = input.hasPhase,
        phaseDegrees = input.phaseDegrees
    )

    private data class CaptureInput(
        val page: Int = 2,
        val songCount: Int = 5,
        val songKey: String? = "station-a",
        val smear: Brush? = SolidColor(Color.Red),
        val dark: Boolean = false,
        val pageColor: Color = Color.White,
        val gradient: TrackBackdropGradient? = TrackBackdropGradient(
            stops = listOf(Color.Black, Color.White),
            positions = listOf(0f, 1f)
        ),
        val gradientBucket: Int = 3,
        val coverVersion: Int = 1,
        val hasPhase: Boolean = true,
        val phaseDegrees: Float = 45f
    )
}
