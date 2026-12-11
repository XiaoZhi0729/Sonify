package yos.music.player.data.libraries

/**
 * 竖屏播放页打开歌词后的排版风格：
 * - [TopHeader]：经典顶部信息栏（69dp 小封面 + 歌名/歌手在顶部，中部显示歌词，控件 2.5s 自动隐藏）。
 * - [BottomHeader]：底部信息栏（歌词铺满上方，48dp 小封面 + 歌名/歌手移至进度条正上方，控件常驻）。
 */
enum class NowPlayingLyricLayoutStyle(val storageValue: String) {
    TopHeader("top_header"),
    BottomHeader("bottom_header");

    companion object {
        fun fromStorage(raw: String?): NowPlayingLyricLayoutStyle =
            entries.firstOrNull { it.storageValue == raw } ?: TopHeader
    }
}
