package yos.music.player.data.libraries

/**
 * 资料库显示内容模式：支持同时显示在线与本地、仅在线、或仅本地。
 */
enum class LibraryDisplayMode(val key: String) {
    /** 同时显示在线资料库与本地资料库（默认）。 */
    BOTH("both"),

    /** 仅显示在线资料库（隐藏本地音乐）。 */
    ONLINE_ONLY("online_only"),

    /** 仅显示本地资料库（隐藏在线音乐）。 */
    LOCAL_ONLY("local_only");

    val showsOnline: Boolean get() = this != LOCAL_ONLY
    val showsLocal: Boolean get() = this != ONLINE_ONLY
    val showsSwitcher: Boolean get() = this == BOTH

    /** 将期望的资料库子页校正到当前显示模式下可用的子页。 */
    fun resolveSource(preferred: LibrarySourceChoice): LibrarySourceChoice = when (this) {
        BOTH -> preferred
        ONLINE_ONLY -> LibrarySourceChoice.ONLINE
        LOCAL_ONLY -> LibrarySourceChoice.LOCAL
    }

    companion object {
        fun fromKey(key: String?): LibraryDisplayMode? =
            if (key.isNullOrEmpty()) null else entries.firstOrNull { it.key == key }

        /**
         * 解析持久化配置并兼容旧版 [SettingsLibrary.ShowLocalLibrary] 开关：
         * 当新键未写入时，`legacyShowLocal = true -> BOTH`，`false -> ONLINE_ONLY`。
         */
        fun resolve(storedKey: String?, legacyShowLocal: Boolean): LibraryDisplayMode =
            fromKey(storedKey) ?: if (legacyShowLocal) BOTH else ONLINE_ONLY
    }
}

/**
 * 资料库子页来源选择（纯数据层枚举，避免 data 层反向依赖 UI 层组件枚举）。
 */
enum class LibrarySourceChoice(val key: String) {
    ONLINE("online"),
    LOCAL("local");

    companion object {
        fun fromKey(key: String?): LibrarySourceChoice =
            entries.firstOrNull { it.key == key } ?: ONLINE
    }
}
