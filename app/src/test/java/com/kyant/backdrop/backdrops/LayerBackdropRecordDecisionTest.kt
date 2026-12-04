package com.kyant.backdrop.backdrops

import org.junit.Assert.assertEquals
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
}
