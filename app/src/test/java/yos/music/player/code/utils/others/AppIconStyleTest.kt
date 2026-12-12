package yos.music.player.code.utils.others

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.libraries.AppIconStyle

class AppIconStyleTest {

    @Test
    fun fromStorageReturnsMatchingStyle() {
        AppIconStyle.entries.forEach { style ->
            assertEquals(style, AppIconStyle.fromStorage(style.storageValue))
        }
    }

    @Test
    fun fromStorageFallsBackToClassic() {
        assertEquals(AppIconStyle.Classic, AppIconStyle.fromStorage(null))
        assertEquals(AppIconStyle.Classic, AppIconStyle.fromStorage(""))
        assertEquals(AppIconStyle.Classic, AppIconStyle.fromStorage("unknown"))
    }

    @Test
    fun storageValuesAndAliasNamesAreUnique() {
        val values = AppIconStyle.entries.map { it.storageValue }
        val aliases = AppIconStyle.entries.map { it.aliasName }
        assertEquals(values.size, values.toSet().size)
        assertEquals(aliases.size, aliases.toSet().size)
        assertTrue(aliases.all { it.matches(Regex("[A-Z][A-Za-z]*")) })
    }
}
