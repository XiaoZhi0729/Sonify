package yos.music.player.ui.pages.search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import yos.music.player.data.objects.SearchDisplayMode
import yos.music.player.data.objects.SearchObject
import yos.music.player.data.repositories.KugouIpZone
import yos.music.player.ui.widgets.basic.LocalSonifyActiveContentBackdropHost
import yos.music.player.ui.widgets.basic.SonifyActiveContentBackdropHost

class SearchBackdropTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun searchResultsReplaceBrowseBackdropWithinTheSameEntry() {
        val host = SonifyActiveContentBackdropHost()
        lateinit var navController: NavHostController
        val previousMode = SearchObject.displayMode.value
        val previousZones = SearchObject.ipZones.value
        val previousHotWords = SearchObject.hotWords.value
        compose.runOnUiThread {
            SearchObject.setDisplayMode(SearchDisplayMode.BROWSE)
            SearchObject.ipZones.value = listOf(KugouIpZone(1, 1, "Test zone", null))
            SearchObject.hotWords.value = listOf("Test keyword")
        }

        try {
            compose.setContent {
                navController = rememberNavController()
                CompositionLocalProvider(LocalSonifyActiveContentBackdropHost provides host) {
                    NavHost(navController, startDestination = "search") {
                        composable("search") { SearchPage(navController) }
                    }
                }
            }

            val viewport = compose.onRoot().captureToImage()
            val entryId = compose.runOnIdle { requireNotNull(navController.currentBackStackEntry).id }
            val browseBackdrop = compose.runOnIdle { requireNotNull(host.resolve(false, entryId)) }

            compose.runOnIdle { SearchObject.setDisplayMode(SearchDisplayMode.INPUT) }
            val inputBackdrop = compose.runOnIdle { host.resolve(false, entryId) }
            compose.runOnIdle { SearchObject.setDisplayMode(SearchDisplayMode.RESULTS) }
            compose.onRoot().captureToImage()
            compose.runOnIdle {
                assertEquals(entryId, navController.currentBackStackEntry?.id)
                val resultsBackdrop = requireNotNull(host.resolve(false, entryId))
                assertNotSame(browseBackdrop, resultsBackdrop)
                assertTrue(resultsBackdrop.graphicsLayer.size.height >= viewport.height)
                assertNull(inputBackdrop)
            }

            compose.runOnIdle { SearchObject.setDisplayMode(SearchDisplayMode.BROWSE) }
            compose.runOnIdle { assertSame(browseBackdrop, host.resolve(false, entryId)) }
        } finally {
            compose.runOnUiThread {
                SearchObject.setDisplayMode(previousMode)
                SearchObject.ipZones.value = previousZones
                SearchObject.hotWords.value = previousHotWords
            }
        }
    }
}
