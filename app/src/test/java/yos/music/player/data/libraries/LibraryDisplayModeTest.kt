package yos.music.player.data.libraries

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryDisplayModeTest {

    @Test
    fun resolveMigratesLegacyShowLocalLibraryWhenNewKeyUnset() {
        assertEquals(
            LibraryDisplayMode.BOTH,
            LibraryDisplayMode.resolve(storedKey = "", legacyShowLocal = true)
        )
        assertEquals(
            LibraryDisplayMode.ONLINE_ONLY,
            LibraryDisplayMode.resolve(storedKey = "", legacyShowLocal = false)
        )
        assertEquals(
            LibraryDisplayMode.BOTH,
            LibraryDisplayMode.resolve(storedKey = null, legacyShowLocal = true)
        )
        assertEquals(
            LibraryDisplayMode.ONLINE_ONLY,
            LibraryDisplayMode.resolve(storedKey = "unknown_mode", legacyShowLocal = false)
        )
    }

    @Test
    fun resolveUsesExplicitStoredKeyOverLegacyFlag() {
        assertEquals(
            LibraryDisplayMode.LOCAL_ONLY,
            LibraryDisplayMode.resolve(storedKey = "local_only", legacyShowLocal = false)
        )
        assertEquals(
            LibraryDisplayMode.ONLINE_ONLY,
            LibraryDisplayMode.resolve(storedKey = "online_only", legacyShowLocal = true)
        )
        assertEquals(
            LibraryDisplayMode.BOTH,
            LibraryDisplayMode.resolve(storedKey = "both", legacyShowLocal = false)
        )
    }

    @Test
    fun visibilityFlagsAndSourceResolutionMatchEachMode() {
        assertTrue(LibraryDisplayMode.BOTH.showsOnline)
        assertTrue(LibraryDisplayMode.BOTH.showsLocal)
        assertTrue(LibraryDisplayMode.BOTH.showsSwitcher)
        assertEquals(
            LibrarySourceChoice.ONLINE,
            LibraryDisplayMode.BOTH.resolveSource(LibrarySourceChoice.ONLINE)
        )
        assertEquals(
            LibrarySourceChoice.LOCAL,
            LibraryDisplayMode.BOTH.resolveSource(LibrarySourceChoice.LOCAL)
        )

        assertTrue(LibraryDisplayMode.ONLINE_ONLY.showsOnline)
        assertFalse(LibraryDisplayMode.ONLINE_ONLY.showsLocal)
        assertFalse(LibraryDisplayMode.ONLINE_ONLY.showsSwitcher)
        assertEquals(
            LibrarySourceChoice.ONLINE,
            LibraryDisplayMode.ONLINE_ONLY.resolveSource(LibrarySourceChoice.LOCAL)
        )

        assertFalse(LibraryDisplayMode.LOCAL_ONLY.showsOnline)
        assertTrue(LibraryDisplayMode.LOCAL_ONLY.showsLocal)
        assertFalse(LibraryDisplayMode.LOCAL_ONLY.showsSwitcher)
        assertEquals(
            LibrarySourceChoice.LOCAL,
            LibraryDisplayMode.LOCAL_ONLY.resolveSource(LibrarySourceChoice.ONLINE)
        )
    }

    @Test
    fun librarySourceChoiceFromKeyFallsBackToOnline() {
        assertEquals(LibrarySourceChoice.ONLINE, LibrarySourceChoice.fromKey("online"))
        assertEquals(LibrarySourceChoice.LOCAL, LibrarySourceChoice.fromKey("local"))
        assertEquals(LibrarySourceChoice.ONLINE, LibrarySourceChoice.fromKey(null))
        assertEquals(LibrarySourceChoice.ONLINE, LibrarySourceChoice.fromKey("bogus"))
    }
}
