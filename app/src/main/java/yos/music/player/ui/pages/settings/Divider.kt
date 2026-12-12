package yos.music.player.ui.pages.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import yos.music.player.ui.theme.headline
import yos.music.player.ui.theme.headlineDark
import yos.music.player.ui.theme.withNight

/**
 * 设置项目的横向分割线
 */
@Composable
fun Divider(modifier: Modifier = Modifier) {
    // 直接把 0.2f 透明度乘进底色，避免 Modifier.alpha 触发每条分割线独立的 alpha saveLayer（设置页单帧 30+ 次）。
    val baseColor = headline withNight headlineDark
    Spacer(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 18.5.dp)
            .height(0.5.dp)
            .background(color = baseColor.copy(alpha = baseColor.alpha * 0.2f))
    )
}

/**
 * 设置区块的填充，一般在 ListHeader 上面
 */
@Composable
fun GroupSpacer(modifier: Modifier = Modifier) =
    Spacer(
        modifier
            .height(23.dp)
    )

/**
 * 设置区块的填充，一般在 ListHeader 上面
 */
@Composable
fun GroupSpacerMedium(modifier: Modifier = Modifier) =
    Spacer(
        modifier
            .height(17.dp)
    )