package yos.music.player.ui.pages.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 设置项目的横向分割线
 */
@Composable
fun Divider(modifier: Modifier = Modifier) {
    // 直接使用不透明 outlineVariant：避免 alpha saveLayer，且在开启莫奈染色时自动匹配胶囊柔和同色系线条。
    Spacer(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 18.5.dp)
            .height(0.5.dp)
            .background(color = MaterialTheme.colorScheme.outlineVariant)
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