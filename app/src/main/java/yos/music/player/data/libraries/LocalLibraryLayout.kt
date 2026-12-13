package yos.music.player.data.libraries

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import com.tencent.mmkv.MMKV
import yos.music.player.code.utils.others.YosDiagnostics

/**
 * 资料库（本地音乐页）板块身份。key 是持久化标识，永不更改；
 * 使用 `local_` 前缀与在线 [LibrarySectionId] 区分，避免编辑列表切换子页签时发生 LazyColumn key 碰撞。
 */
enum class LocalLibrarySectionId(val key: String) {
    HeroWidgets("local_hero_widgets"),
    QuickNavPills("local_quick_nav_pills"),
    RecentPlayed("local_recent_played"),
    LocalArtists("local_artists"),
    Collections("local_collections");

    companion object {
        fun fromKey(key: String): LocalLibrarySectionId? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 资料库（本地音乐页）顶部三张功能卡片身份。key 是持久化标识，永不更改。
 */
enum class LocalHeroCardId(val key: String) {
    LocalDaily("local_daily"),
    LocalRoam("local_roam"),
    RecentAdded("local_recent_added");

    companion object {
        fun fromKey(key: String): LocalHeroCardId? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 本地资料库板块与顶部卡片布局的**纯逻辑**（无 MMKV / 无 Compose 依赖），便于 JVM 单测。
 *
 * 复用 [LibrarySectionConfig]（已具备 @SerializedName 与 ProGuard keep 规则）。
 * 不变量：板块结果恒为 [可见组...][隐藏组...] —— 编辑态的「已隐藏」标题依赖该分组边界。
 */
object LocalLibraryLayoutLogic {

    /** 默认板块布局：现有源码顺序、全部显示。 */
    fun default(): List<LibrarySectionConfig> =
        LocalLibrarySectionId.entries.map { LibrarySectionConfig(it.key, visible = true) }

    /**
     * 归一化：① 丢未知 id ② 去重（保首个）③ 补齐缺失的已知 id（visible=true）
     * ④ 最后固定重排为 [visible=true...][visible=false...]（组内保相对顺序）⑤ 空 → 默认布局。
     */
    fun normalize(raw: List<LibrarySectionConfig>): List<LibrarySectionConfig> {
        val seen = LinkedHashSet<String>()
        val known = ArrayList<LibrarySectionConfig>()
        for (rawConfig in raw) {
            if (LocalLibrarySectionId.fromKey(rawConfig.id) == null) continue // ① 丢未知
            if (!seen.add(rawConfig.id)) continue                              // ② 去重
            known.add(rawConfig)
        }
        for (id in LocalLibrarySectionId.entries) {                            // ③ 补齐缺失
            if (known.none { it.id == id.key }) known.add(LibrarySectionConfig(id.key, true))
        }
        if (known.isEmpty()) return default()                                  // ⑤
        return known.filter { it.visible } + known.filterNot { it.visible }    // ④ 分组
    }

    /** 翻转某板块可见性：隐藏 → 移到隐藏组末尾；恢复 → 追加到显示组末尾。 */
    fun toggle(list: List<LibrarySectionConfig>, id: LocalLibrarySectionId): List<LibrarySectionConfig> {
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

    /** 顶部卡片默认顺序：本地每日推荐 → 本地漫游 → 最近添加。 */
    fun defaultHeroCards(): List<LocalHeroCardId> = LocalHeroCardId.entries.toList()

    /** 归一化顶部卡片顺序：丢未知 key、去重（保首个）、补齐缺失卡片。 */
    fun normalizeHeroCards(rawKeys: List<String>): List<LocalHeroCardId> {
        val seen = LinkedHashSet<LocalHeroCardId>()
        for (k in rawKeys) {
            LocalHeroCardId.fromKey(k)?.let { seen.add(it) }
        }
        for (id in LocalHeroCardId.entries) {
            seen.add(id)
        }
        return seen.toList()
    }

    /** 重排顶部卡片顺序。 */
    fun reorderHeroCards(
        list: List<LocalHeroCardId>,
        from: Int,
        to: Int
    ): List<LocalHeroCardId> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        val mutable = list.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        return mutable
    }

    /** 在线资料库板块 -> 本地资料库对应板块。 */
    fun onlineToLocalSection(id: LibrarySectionId): LocalLibrarySectionId = when (id) {
        LibrarySectionId.HeroWidgets -> LocalLibrarySectionId.HeroWidgets
        LibrarySectionId.RecentPlayed -> LocalLibrarySectionId.RecentPlayed
        LibrarySectionId.FollowedArtists -> LocalLibrarySectionId.LocalArtists
        LibrarySectionId.Collections -> LocalLibrarySectionId.Collections
    }

    /** 本地资料库板块 -> 在线资料库对应板块（快捷导航胶囊为本地独有，返回 null）。 */
    fun localToOnlineSection(id: LocalLibrarySectionId): LibrarySectionId? = when (id) {
        LocalLibrarySectionId.HeroWidgets -> LibrarySectionId.HeroWidgets
        LocalLibrarySectionId.QuickNavPills -> null
        LocalLibrarySectionId.RecentPlayed -> LibrarySectionId.RecentPlayed
        LocalLibrarySectionId.LocalArtists -> LibrarySectionId.FollowedArtists
        LocalLibrarySectionId.Collections -> LibrarySectionId.Collections
    }

    /** 在线资料库顶部卡片 -> 本地资料库对应顶部卡片。 */
    fun onlineToLocalHeroCard(id: OnlineHeroCardId): LocalHeroCardId = when (id) {
        OnlineHeroCardId.DailyRecommend -> LocalHeroCardId.LocalDaily
        OnlineHeroCardId.PersonalFm -> LocalHeroCardId.LocalRoam
        OnlineHeroCardId.ListenTogether -> LocalHeroCardId.RecentAdded
    }

    /** 本地资料库顶部卡片 -> 在线资料库对应顶部卡片。 */
    fun localToOnlineHeroCard(id: LocalHeroCardId): OnlineHeroCardId = when (id) {
        LocalHeroCardId.LocalDaily -> OnlineHeroCardId.DailyRecommend
        LocalHeroCardId.LocalRoam -> OnlineHeroCardId.PersonalFm
        LocalHeroCardId.RecentAdded -> OnlineHeroCardId.ListenTogether
    }

    /**
     * 将在线资料库的板块顺序与显隐同步到本地资料库。
     * 本地独有的 [LocalLibrarySectionId.QuickNavPills] 保留其原有显隐状态与相对位置。
     */
    fun syncSectionsFromOnline(
        onlineSections: List<LibrarySectionConfig>,
        currentLocalSections: List<LibrarySectionConfig>
    ): List<LibrarySectionConfig> {
        val normOnline = LibraryLayoutLogic.normalize(onlineSections)
        val normLocal = normalize(currentLocalSections)

        val mapped = normOnline.mapNotNull { cfg ->
            LibrarySectionId.fromKey(cfg.id)?.let { onlineId ->
                LibrarySectionConfig(
                    id = onlineToLocalSection(onlineId).key,
                    visible = cfg.visible
                )
            }
        }
        val mappedVisible = mapped.filter { it.visible }.toMutableList()
        val mappedHidden = mapped.filterNot { it.visible }.toMutableList()

        val pillsKey = LocalLibrarySectionId.QuickNavPills.key
        val pillsCfg = normLocal.firstOrNull { it.id == pillsKey }
            ?: LibrarySectionConfig(pillsKey, true)

        if (pillsCfg.visible) {
            val localVisible = normLocal.filter { it.visible }
            val oldPillsIndex = localVisible.indexOfFirst { it.id == pillsKey }
            val insertIndex = when {
                oldPillsIndex <= 0 -> 0
                else -> {
                    // 优先紧跟在原可见列表中最近的一个仍可见的前驱板块后面
                    val anchorId = localVisible.subList(0, oldPillsIndex)
                        .asReversed()
                        .firstOrNull { prev -> mappedVisible.any { it.id == prev.id } }
                        ?.id
                    if (anchorId != null) {
                        mappedVisible.indexOfFirst { it.id == anchorId } + 1
                    } else {
                        oldPillsIndex.coerceIn(0, mappedVisible.size)
                    }
                }
            }
            mappedVisible.add(insertIndex.coerceIn(0, mappedVisible.size), pillsCfg)
        } else {
            mappedHidden.add(pillsCfg)
        }

        return normalize(mappedVisible + mappedHidden)
    }

    /**
     * 将本地资料库的共同板块顺序与显隐同步到在线资料库（跳过本地独有的快捷导航胶囊）。
     */
    fun syncSectionsToOnline(
        localSections: List<LibrarySectionConfig>
    ): List<LibrarySectionConfig> {
        val normLocal = normalize(localSections)
        val mapped = normLocal.mapNotNull { cfg ->
            LocalLibrarySectionId.fromKey(cfg.id)?.let { localId ->
                localToOnlineSection(localId)?.let { onlineId ->
                    LibrarySectionConfig(id = onlineId.key, visible = cfg.visible)
                }
            }
        }
        return LibraryLayoutLogic.normalize(mapped)
    }

    /** 将在线顶部卡片顺序同步到本地顶部卡片顺序。 */
    fun syncHeroCardsFromOnline(onlineHeroCards: List<OnlineHeroCardId>): List<LocalHeroCardId> {
        val normOnline = LibraryLayoutLogic.normalizeHeroCards(onlineHeroCards.map { it.key })
        return normalizeHeroCards(normOnline.map { onlineToLocalHeroCard(it).key })
    }

    /** 将本地顶部卡片顺序同步到在线顶部卡片顺序。 */
    fun syncHeroCardsToOnline(localHeroCards: List<LocalHeroCardId>): List<OnlineHeroCardId> {
        val normLocal = normalizeHeroCards(localHeroCards.map { it.key })
        return LibraryLayoutLogic.normalizeHeroCards(normLocal.map { localToOnlineHeroCard(it).key })
    }
}

/**
 * 本地资料库板块布局 Store（进程内单例）。
 *
 * 范式对齐 [LibraryLayoutStore]：内存 mutableStateOf + 手动 MMKV/Gson 落盘。
 */
@Stable
object LocalLibraryLayoutStore {

    private const val MMKV_ID = "yos_local_library_layout"
    private const val KEY = "local_library_section_layout_v1"
    private const val HERO_CARDS_KEY = "local_library_hero_card_order_v1"
    private const val SYNC_WITH_ONLINE_KEY = "local_library_sync_with_online_v1"

    private val gson = Gson()

    private fun mmkv() = MMKV.mmkvWithID(MMKV_ID)

    /** 当前本地板块布局（Compose 状态：组合内读取即重组）。 */
    val sections = mutableStateOf(load())

    /** 当前本地顶部卡片顺序（Compose 状态：组合内读取即重组）。 */
    val heroCards = mutableStateOf(loadHeroCards())

    /** 是否与在线资料库同步布局与顶部卡片顺序。 */
    val syncWithOnline = mutableStateOf(loadSyncWithOnline())

    fun defaultLayout(): List<LibrarySectionConfig> = LocalLibraryLayoutLogic.default()

    fun isDefault(): Boolean =
        sections.value == LocalLibraryLayoutLogic.default() &&
            heroCards.value == LocalLibraryLayoutLogic.defaultHeroCards()

    fun setSyncWithOnline(enabled: Boolean) {
        if (syncWithOnline.value == enabled) return
        syncWithOnline.value = enabled
        persistSyncWithOnline(enabled)
        if (enabled) {
            applySyncedFromOnline(
                onlineSections = LibraryLayoutStore.sections.value,
                onlineHeroCards = LibraryLayoutStore.heroCards.value
            )
        }
    }

    fun update(list: List<LibrarySectionConfig>) {
        val normalized = LocalLibraryLayoutLogic.normalize(list)
        sections.value = normalized
        persist(normalized)
        if (syncWithOnline.value) {
            LibraryLayoutStore.applySyncedFromLocal(
                LocalLibraryLayoutLogic.syncSectionsToOnline(normalized)
            )
        }
    }

    fun toggle(id: LocalLibrarySectionId) = update(LocalLibraryLayoutLogic.toggle(sections.value, id))

    fun reorderVisible(from: Int, to: Int) =
        update(LocalLibraryLayoutLogic.reorderVisible(sections.value, from, to))

    fun updateHeroCards(order: List<LocalHeroCardId>) {
        val normalized = LocalLibraryLayoutLogic.normalizeHeroCards(order.map { it.key })
        heroCards.value = normalized
        persistHeroCards(normalized)
        if (syncWithOnline.value) {
            LibraryLayoutStore.applySyncedHeroCardsFromLocal(
                LocalLibraryLayoutLogic.syncHeroCardsToOnline(normalized)
            )
        }
    }

    fun reorderHeroCards(from: Int, to: Int) =
        updateHeroCards(LocalLibraryLayoutLogic.reorderHeroCards(heroCards.value, from, to))

    fun reset() {
        update(LocalLibraryLayoutLogic.default())
        updateHeroCards(LocalLibraryLayoutLogic.defaultHeroCards())
    }

    /** 当在线资料库更新且同步开关打开时，由 [LibraryLayoutStore] 内部调用，仅写入本地不反向触发。 */
    internal fun syncSectionsFromOnlineIfEnabled(onlineSections: List<LibrarySectionConfig>) {
        if (!syncWithOnline.value) return
        val synced = LocalLibraryLayoutLogic.syncSectionsFromOnline(onlineSections, sections.value)
        sections.value = synced
        persist(synced)
    }

    /** 当在线顶部卡片更新且同步开关打开时，由 [LibraryLayoutStore] 内部调用，仅写入本地不反向触发。 */
    internal fun syncHeroCardsFromOnlineIfEnabled(onlineHeroCards: List<OnlineHeroCardId>) {
        if (!syncWithOnline.value) return
        val synced = LocalLibraryLayoutLogic.syncHeroCardsFromOnline(onlineHeroCards)
        heroCards.value = synced
        persistHeroCards(synced)
    }

    private fun applySyncedFromOnline(
        onlineSections: List<LibrarySectionConfig>,
        onlineHeroCards: List<OnlineHeroCardId>
    ) {
        val syncedSections = LocalLibraryLayoutLogic.syncSectionsFromOnline(onlineSections, sections.value)
        sections.value = syncedSections
        persist(syncedSections)

        val syncedCards = LocalLibraryLayoutLogic.syncHeroCardsFromOnline(onlineHeroCards)
        heroCards.value = syncedCards
        persistHeroCards(syncedCards)
    }

    private fun load(): List<LibrarySectionConfig> = runCatching {
        val raw = mmkv().decodeString(KEY)
        if (raw.isNullOrEmpty()) return@runCatching null
        gson.fromJson(raw, Array<LibrarySectionConfig>::class.java)?.toList()
    }.getOrNull().let { LocalLibraryLayoutLogic.normalize(it ?: LocalLibraryLayoutLogic.default()) }

    private fun persist(list: List<LibrarySectionConfig>) {
        runCatching { mmkv().encode(KEY, gson.toJson(list)) }
            .onFailure { YosDiagnostics.log("LOCAL_LIBRARY_LAYOUT_PERSIST_FAIL", "err" to it.message) }
    }

    private fun loadHeroCards(): List<LocalHeroCardId> = runCatching {
        val raw = mmkv().decodeString(HERO_CARDS_KEY)
        if (raw.isNullOrEmpty()) return@runCatching null
        gson.fromJson(raw, Array<String>::class.java)?.toList()
    }.getOrNull().let { LocalLibraryLayoutLogic.normalizeHeroCards(it ?: emptyList()) }

    private fun persistHeroCards(list: List<LocalHeroCardId>) {
        runCatching { mmkv().encode(HERO_CARDS_KEY, gson.toJson(list.map { it.key })) }
            .onFailure { YosDiagnostics.log("LOCAL_LIBRARY_HERO_CARDS_PERSIST_FAIL", "err" to it.message) }
    }

    private fun loadSyncWithOnline(): Boolean = runCatching {
        mmkv().decodeBool(SYNC_WITH_ONLINE_KEY, false)
    }.getOrDefault(false)

    private fun persistSyncWithOnline(enabled: Boolean) {
        runCatching { mmkv().encode(SYNC_WITH_ONLINE_KEY, enabled) }
            .onFailure { YosDiagnostics.log("LOCAL_LIBRARY_SYNC_PERSIST_FAIL", "err" to it.message) }
    }
}
