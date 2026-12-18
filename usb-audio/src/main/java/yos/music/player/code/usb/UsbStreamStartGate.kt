package yos.music.player.code.usb

/** Runs device handoff once, immediately before the first isochronous stream starts. */
internal class UsbStreamStartGate(private val handoff: () -> Unit) {
    private var handedOff = false

    @Synchronized
    fun start(startStream: () -> Unit) {
        if (!handedOff) {
            handoff()
            handedOff = true
        }
        startStream()
    }
}
