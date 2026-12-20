package yos.music.player.code.usb

import org.junit.Assert.assertEquals
import org.junit.Test

class UsbExclusiveStateTest {
    @Test
    fun selectingAnUnpermittedDeviceNeverReportsReady() {
        val previous = UsbExclusiveState(enabled = true, status = UsbExclusiveStatus.READY)

        val status = statusAfterDeviceRefresh(
            previous,
            UsbExclusiveDevice(id = 7, name = "USB DAC", vendorId = 1, productId = 2, hasPermission = false),
        )

        assertEquals(UsbExclusiveStatus.PERMISSION_REQUIRED, status)
    }

    @Test
    fun refreshKeepsActiveStatusWhenPermissionRemainsGranted() {
        val previous = UsbExclusiveState(enabled = true, status = UsbExclusiveStatus.PLAYING)

        val status = statusAfterDeviceRefresh(
            previous,
            UsbExclusiveDevice(id = 7, name = "USB DAC", vendorId = 1, productId = 2, hasPermission = true),
        )

        assertEquals(UsbExclusiveStatus.PLAYING, status)
    }

    @Test
    fun refreshDoesNotHideAnOutstandingPermissionPrompt() {
        val previous = UsbExclusiveState(enabled = true, status = UsbExclusiveStatus.REQUESTING_PERMISSION)

        val status = statusAfterDeviceRefresh(
            previous,
            UsbExclusiveDevice(id = 7, name = "USB DAC", vendorId = 1, productId = 2, hasPermission = false),
        )

        assertEquals(UsbExclusiveStatus.REQUESTING_PERMISSION, status)
    }

    @Test
    fun refreshPromotesRequestingPermissionToReadyOnceGranted() {
        val previous = UsbExclusiveState(enabled = true, status = UsbExclusiveStatus.REQUESTING_PERMISSION)

        val status = statusAfterDeviceRefresh(
            previous,
            UsbExclusiveDevice(id = 7, name = "USB DAC", vendorId = 1, productId = 2, hasPermission = true),
        )

        assertEquals(UsbExclusiveStatus.READY, status)
    }

    @Test
    fun disabledModeAlwaysReportsNormalOutput() {
        val previous = UsbExclusiveState(enabled = false, status = UsbExclusiveStatus.PLAYING)

        assertEquals(UsbExclusiveStatus.OFF, statusAfterDeviceRefresh(previous, null))
    }
}
