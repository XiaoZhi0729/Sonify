package com.kyant.backdrop.backdrops

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LayerBackdropRecordDecisionTest {

    @Test
    fun disabledOrNoRecordNeededAlwaysSkipsRecord() {
        assertEquals(
            LayerBackdropRecordDecision.SKIP_RECORD,
            decideLayerBackdropDraw(
                enabled = false,
                shouldRecord = true,
                contentOnlyCapture = true,
                hasClipRect = false,
                activeParentRecordDepth = 0,
                hasRecordedBefore = false,
            )
        )
        assertEquals(
            LayerBackdropRecordDecision.SKIP_RECORD,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = false,
                contentOnlyCapture = true,
                hasClipRect = false,
                activeParentRecordDepth = 0,
                hasRecordedBefore = false,
            )
        )
    }

    @Test
    fun twoPassParentsAlwaysDrawFirstThenRecord() {
        // NavPageVisual: custom onDraw (contentOnlyCapture = false) + bottom clip band
        assertEquals(
            LayerBackdropRecordDecision.DRAW_FIRST_THEN_RECORD,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = true,
                contentOnlyCapture = false,
                hasClipRect = true,
                activeParentRecordDepth = 0,
                hasRecordedBefore = false,
            )
        )
        // Title without overlay: blit = true (contentOnlyCapture = true) + top 200dp clip band
        assertEquals(
            LayerBackdropRecordDecision.DRAW_FIRST_THEN_RECORD,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = true,
                contentOnlyCapture = true,
                hasClipRect = true,
                activeParentRecordDepth = 0,
                hasRecordedBefore = true,
            )
        )
        // Custom onDraw without clip
        assertEquals(
            LayerBackdropRecordDecision.DRAW_FIRST_THEN_RECORD,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = true,
                contentOnlyCapture = false,
                hasClipRect = false,
                activeParentRecordDepth = 0,
                hasRecordedBefore = false,
            )
        )
    }

    @Test
    fun singlePassBlitChoosesRecordAndBlit() {
        // LiquidSwitch trackBackdrop / Title with overlay: contentOnlyCapture = true, clip = null
        assertEquals(
            LayerBackdropRecordDecision.RECORD_AND_BLIT,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = true,
                contentOnlyCapture = true,
                hasClipRect = false,
                activeParentRecordDepth = 0,
                hasRecordedBefore = false,
            )
        )
    }

    @Test
    fun neverRecordedNestedChildIsNotStarvedInsideParentRecord() {
        // Even if a child layerBackdrop is first encountered while depth > 0,
        // it must still record once rather than staying permanently empty.
        assertEquals(
            LayerBackdropRecordDecision.RECORD_AND_BLIT,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = true,
                contentOnlyCapture = true,
                hasClipRect = false,
                activeParentRecordDepth = 1,
                hasRecordedBefore = false,
            )
        )
        assertEquals(
            LayerBackdropRecordDecision.DRAW_FIRST_THEN_RECORD,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = true,
                contentOnlyCapture = false,
                hasClipRect = false,
                activeParentRecordDepth = 1,
                hasRecordedBefore = false,
            )
        )
    }

    @Test
    fun alreadyRecordedNestedChildSkipsRedundantRecordInParentSecondPass() {
        // Once recorded in Pass 1, an unlayered child skips redundant re-recording during Pass 2.
        assertEquals(
            LayerBackdropRecordDecision.SKIP_RECORD,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = true,
                contentOnlyCapture = true,
                hasClipRect = false,
                activeParentRecordDepth = 1,
                hasRecordedBefore = true,
            )
        )
        assertEquals(
            LayerBackdropRecordDecision.SKIP_RECORD,
            decideLayerBackdropDraw(
                enabled = true,
                shouldRecord = true,
                contentOnlyCapture = false,
                hasClipRect = true,
                activeParentRecordDepth = 1,
                hasRecordedBefore = true,
            )
        )
    }

    @Test
    fun croppedBackdropStripSnapsAndClampsToPixelGrid() {
        val full = Size(1280f, 2772f)
        // Top 200dp band
        assertEquals(
            CroppedBackdropStrip(offsetX = 0f, offsetY = 0f, width = 1280, height = 650),
            computeCroppedBackdropStrip(Rect(0f, 0f, 1280f, 650f), full)
        )
        // Bottom nav band with fractional top snaps outward (floor top, ceil bottom)
        assertEquals(
            CroppedBackdropStrip(offsetX = 0f, offsetY = 2171f, width = 1280, height = 601),
            computeCroppedBackdropStrip(Rect(0f, 2171.6f, 1280f, 2772f), full)
        )
        // Out-of-bounds rect clamps strictly within [0..fullSize]
        assertEquals(
            CroppedBackdropStrip(offsetX = 0f, offsetY = 2500f, width = 1280, height = 272),
            computeCroppedBackdropStrip(Rect(-20f, 2500.2f, 1400f, 2900f), full)
        )
        // Empty or zero-sized rect returns null
        assertNull(computeCroppedBackdropStrip(Rect(0f, 100f, 1280f, 100f), full))
        assertNull(computeCroppedBackdropStrip(Rect(0f, 0f, 100f, 100f), Size.Zero))
    }

    @Test
    fun sharedHazeMatchingValidatesSigmaAndDownsampleScale() {
        org.junit.Assert.assertTrue(
            isSharedHazeMatching(
                bakedSigmaPx = 50.7f,
                requestedSigmaPx = 50.7f,
                bakedScale = 0.5f,
                requestedScale = 0.5f,
            )
        )
        org.junit.Assert.assertTrue(
            isSharedHazeMatching(
                bakedSigmaPx = 50.7f,
                requestedSigmaPx = 50.9f,
                bakedScale = 0.5f,
                requestedScale = 0.5f,
            )
        )
        // PlayerShell expanding (opticWeight < 1f shrinks sigma) must fall back cleanly
        org.junit.Assert.assertFalse(
            isSharedHazeMatching(
                bakedSigmaPx = 50.7f,
                requestedSigmaPx = 35.0f,
                bakedScale = 0.5f,
                requestedScale = 0.5f,
            )
        )
        // Different downsample scale or zero sigma never matches
        org.junit.Assert.assertFalse(
            isSharedHazeMatching(
                bakedSigmaPx = 50.7f,
                requestedSigmaPx = 50.7f,
                bakedScale = 0.5f,
                requestedScale = 0.75f,
            )
        )
        org.junit.Assert.assertFalse(
            isSharedHazeMatching(
                bakedSigmaPx = 0f,
                requestedSigmaPx = 50.7f,
                bakedScale = 0.5f,
                requestedScale = 0.5f,
            )
        )
    }
}
