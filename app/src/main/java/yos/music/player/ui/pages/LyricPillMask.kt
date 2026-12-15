package yos.music.player.ui.pages

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import yos.music.player.ui.theme.YosRoundedCornerShape

// 只从歌词层扣除按钮轮廓，保留按钮与动态背景原本的加性混合和镂空效果。
internal class LyricPillMask {
    private var translation by mutableStateOf(Rect.Zero)
    private var vocal by mutableStateOf(Rect.Zero)
    private var lyrics by mutableStateOf(Rect.Zero)
    private val shape = YosRoundedCornerShape(9.dp)

    val translationButton = Modifier.onGloballyPositioned { translation = it.boundsInRoot() }
    val vocalButton = Modifier.onGloballyPositioned { vocal = it.boundsInRoot() }

    fun lyricsLayer(visible: () -> Boolean) = Modifier
        .onGloballyPositioned { lyrics = it.boundsInRoot() }
        .drawWithCache {
            val viewport = lyrics
            if (!visible() || viewport.isEmpty) {
                return@drawWithCache onDrawWithContent { drawContent() }
            }
            val holes = Path()
            for (button in listOf(translation, vocal)) {
                if (button.isEmpty || !button.overlaps(viewport)) continue
                val outline = shape.createOutline(button.size, layoutDirection, this)
                val path = Path().apply { addOutline(outline) }
                holes.addPath(path, button.topLeft - viewport.topLeft)
            }
            onDrawWithContent {
                clipPath(holes, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
            }
        }
}
