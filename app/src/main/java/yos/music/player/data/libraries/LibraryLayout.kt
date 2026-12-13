package yos.music.player.data.libraries

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.tencent.mmkv.MMKV
import yos.music.player.code.utils.others.YosDiagnostics

/**
 * 资料库（在线音乐页）板块身份。key 是持久化标识，永不更改。
 */
enum class LibrarySectionId(val key: String) {
    HeroWidgets("hero_widgets"),
    RecentPlayed("recent_played"),
    FollowedArtists("followed_artists"),
    Collections("collections");

    companion object {
        fun fromKey(key: String): LibrarySectionId? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 资料库（在线音乐页）顶部三张功能卡片身份。key 是持久化标识，永不更改。
 */
enum class OnlineHeroCardId(val key: String) {
    DailyRecommend("daily_recommend"),
    PersonalFm("personal_fm"),
    ListenTogether("listen_together");

    companion object {
        fun fromKey(key: String): OnlineHeroCardId? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 资料库板块配置（持久化 DTO）。
 *
 * 每字段必须 @SerializedName：Gson 反射用运行时字段名，release 混淆后与 debug / 跨版本键名漂移，
 * 读回时字段整体为 null。R8 另需在 proguard-rules.pro 保留本类字段。
 */
data class LibrarySectionConfig(
    @SerializedName("id") val id: String,
    @SerializedName("visible") val visible: Boolean = true
)

/**
 * 资料库板块布局的**纯逻辑**（无 MMKV / 无 Compose 依赖），便于 JVM 单测。
 *
 * 不变量：结果恒为 [可见组...][隐藏组...] —— 编辑态的「已隐藏」标题依赖该分组边界。
 */
object LibraryLayoutLogic {

    /** 默认布局：现有源码顺序、全部显示。 */
    fun default(): List<LibrarySectionConfig> =
        LibrarySectionId.entries.map { LibrarySectionConfig(it.key, visible = true) }

    /**
     * 归一化：① 丢未知 id ② 去重（保首个）③ 补齐缺失的已知 id（visible=true）
     * ④ 最后固定重排为 [visible=true...][visible=false...]（组内保相对顺序）⑤ 空 → 默认布局。
     */
    fun normalize(raw: List<LibrarySectionConfig>): List<LibrarySectionConfig> {
        val seen = LinkedHashSet<String>()
        val known = ArrayList<LibrarySectionConfig>()
        for (rawConfig in raw) {
            if (LibrarySectionId.fromKey(rawConfig.id) == null) continue // ① 丢未知
            if (!seen.add(rawConfig.id)) continue                         // ② 去重
            known.add(rawConfig)
        }
        for (id in LibrarySectionId.entries) {                            // ③ 补齐缺失
            if (known.none { it.id == id.key }) known.add(LibrarySectionConfig(id.key, true))
        }
        if (known.isEmpty()) return default()                             // ⑤
        return known.filter { it.visible } + known.filterNot { it.visible } // ④ 分组
    }

    /** 翻转某板块可见性：隐藏 → 移到隐藏组末尾；恢复 → 追加到显示组末尾。 */
    fun toggle(list: List<LibrarySectionConfig>, id: LibrarySectionId): List<LibrarySectionConfig> {
        val target = list.firstOrNull { it.id == id.key } ?: return list
        val others = list.filterNot { it.id == id.key }
        val flipped = target.copy(visible = !target.visible)
        val visible = others.filter { it.visible } + listOfNotNull(flipped.takeIf { it.visible })
        val hidden = others.filterNot { it.visible } + listOfNotNull(flipped.takeIf { !it.visible })
        return visible + hidden
    }

    /** 仅在「显示组」内重排（隐藏组保持在后）。from / to 为显示组下标。 */
    fun reorderVisible(list: List<LibrarySectionConfig>, from: Int, to: Int): List<LibrarySectionConfig> {
        val visible = list.filter { it.visible }.toMutableList()
        val hidden = list.filterNot { it.visible }
        if (from !in visible.indices || to !in visible.indices || from == to) return list
        val moved = visible.removeAt(from)
        visible.add(to, moved)
        return visible + hidden
    }

    /**
     * 拖拽落位（显示/隐藏两组都能拖，可跨组）：把 [fromIndex] 处的胶囊移到 [toIndex]，
     * 并按落点区域决定其显示/隐藏。
     *
     * 不变量：列表恒为 [显示...][隐藏...]。移除被拖项后，前 [boundary] 个位置属于显示区
     * （boundary = 剩余项中可见的数量）；落点 toIndex <= boundary → 显示，否则隐藏。
     * 最后重新分组为 [显示][隐藏]（组内保序）。
     */
    fun dragCommit(full: List<LibrarySectionConfig>, fromIndex: Int, toIndex: Int): List<LibrarySectionConfig> {
        if (fromIndex !in full.indices) return full
        val list = full.toMutableList()
        val moved = list.removeAt(fromIndex)
        val boundary = list.count { it.visible }
        val visible = toIndex <= boundary
        list.add(toIndex.coerceIn(0, list.size), moved.copy(visible = visible))
        return list.filter { it.visible } + list.filterNot { it.visible }
    }

    /** 顶部卡片默认顺序：每日推荐 → 私人电台 → 一起听。 */
    fun defaultHeroCards(): List<OnlineHeroCardId> = OnlineHeroCardId.entries.toList()

    /** 归一化顶部卡片顺序：丢未知 key、去重（保首个）、补齐缺失卡片。 */
    fun normalizeHeroCards(rawKeys: List<String>): List<OnlineHeroCardId> {
        val seen = LinkedHashSet<OnlineHeroCardId>()
        for (k in rawKeys) {
            OnlineHeroCardId.fromKey(k)?.let { seen.add(it) }
        }
        for (id in OnlineHeroCardId.entries) {
            seen.add(id)
        }
        return seen.toList()
    }

    /** 重排顶部卡片顺序。 */
    fun reorderHeroCards(
        list: List<OnlineHeroCardId>,
        from: Int,
        to: Int
    ): List<OnlineHeroCardId> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        val mutable = list.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        return mutable
    }
}

/**
 * 资料库板块布局 Store（进程内单例）。
 *
 * 范式对齐 [HomeLayoutStore]：内存 mutableStateOf + 手动 MMKV/Gson 落盘。
 */
@Stable
object LibraryLayoutStore {

    private const val MMKV_ID = "yos_library_layout"
    private const val KEY = "library_section_layout_v1"
    private const val HERO_CARDS_KEY = "library_hero_card_order_v1"

    private val gson = Gson()

    private fun mmkv() = MMKV.mmkvWithID(MMKV_ID)

    /** 当前布局（Compose 状态：组合内读取即重组）。 */
    val sections = mutableStateOf(load())

    /** 当前顶部卡片顺序（Compose 状态：组合内读取即重组）。 */
    val heroCards = mutableStateOf(loadHeroCards())

    fun defaultLayout(): List<LibrarySectionConfig> = LibraryLayoutLogic.default()

    fun isDefault(): Boolean =
        sections.value == LibraryLayoutLogic.default() &&
            heroCards.value == LibraryLayoutLogic.defaultHeroCards()

    fun update(list: List<LibrarySectionConfig>) {
        val normalized = LibraryLayoutLogic.normalize(list)
        sections.value = normalized
        persist(normalized)
        LocalLibraryLayoutStore.syncSectionsFromOnlineIfEnabled(normalized)
    }

    fun toggle(id: LibrarySectionId) = update(LibraryLayoutLogic.toggle(sections.value, id))

    fun reorderVisible(from: Int, to: Int) =
        update(LibraryLayoutLogic.reorderVisible(sections.value, from, to))

    fun updateHeroCards(order: List<OnlineHeroCardId>) {
        val normalized = LibraryLayoutLogic.normalizeHeroCards(order.map { it.key })
        heroCards.value = normalized
        persistHeroCards(normalized)
        LocalLibraryLayoutStore.syncHeroCardsFromOnlineIfEnabled(normalized)
    }

    fun reorderHeroCards(from: Int, to: Int) =
        updateHeroCards(LibraryLayoutLogic.reorderHeroCards(heroCards.value, from, to))

    fun reset() {
        update(LibraryLayoutLogic.default())
        updateHeroCards(LibraryLayoutLogic.defaultHeroCards())
    }

    /** 当本地资料库同步回写在线资料库时调用，仅写入在线不反向触发。 */
    internal fun applySyncedFromLocal(list: List<LibrarySectionConfig>) {
        val normalized = LibraryLayoutLogic.normalize(list)
        sections.value = normalized
        persist(normalized)
    }

    /** 当本地顶部卡片同步回写在线资料库时调用，仅写入在线不反向触发。 */
    internal fun applySyncedHeroCardsFromLocal(order: List<OnlineHeroCardId>) {
        val normalized = LibraryLayoutLogic.normalizeHeroCards(order.map { it.key })
        heroCards.value = normalized
        persistHeroCards(normalized)
    }

    private fun load(): List<LibrarySectionConfig> = runCatching {
        val raw = mmkv().decodeString(KEY)
        if (raw.isNullOrEmpty()) return@runCatching null
        gson.fromJson(raw, Array<LibrarySectionConfig>::class.java)?.toList()
    }.getOrNull().let { LibraryLayoutLogic.normalize(it ?: LibraryLayoutLogic.default()) }

    private fun persist(list: List<LibrarySectionConfig>) {
        runCatching { mmkv().encode(KEY, gson.toJson(list)) }
            .onFailure { YosDiagnostics.log("LIBRARY_LAYOUT_PERSIST_FAIL", "err" to it.message) }
    }

    private fun loadHeroCards(): List<OnlineHeroCardId> = runCatching {
        val raw = mmkv().decodeString(HERO_CARDS_KEY)
        if (raw.isNullOrEmpty()) return@runCatching null
        gson.fromJson(raw, Array<String>::class.java)?.toList()
    }.getOrNull().let { LibraryLayoutLogic.normalizeHeroCards(it ?: emptyList()) }

    private fun persistHeroCards(list: List<OnlineHeroCardId>) {
        runCatching { mmkv().encode(HERO_CARDS_KEY, gson.toJson(list.map { it.key })) }
            .onFailure { YosDiagnostics.log("LIBRARY_HERO_CARDS_PERSIST_FAIL", "err" to it.message) }
    }
}
