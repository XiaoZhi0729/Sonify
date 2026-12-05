package yos.music.player.data.objects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yos.music.player.ui.widgets.effects.progressiveblur.RecommendCardBlurBaker

class RecommendBlurCacheTest {

    @Test
    fun keyOfRejectsNullBlankAndPrefixesRecipeVersion() {
        assertNull(RecommendBlurCache.keyOf(null))
        assertNull(RecommendBlurCache.keyOf(""))
        assertNull(RecommendBlurCache.keyOf("   "))

        val expected = "v${RecommendCardBlurBaker.RECIPE_VERSION}|https://img.example.com/a.jpg"
        assertEquals(expected, RecommendBlurCache.keyOf("https://img.example.com/a.jpg"))
    }
}
