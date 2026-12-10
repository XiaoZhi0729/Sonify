package yos.music.player.data.listentogether

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenTogetherTest {

    @Test
    fun `error classification handles dissolved and conflict codes`() {
        assertTrue(isDissolvedRoomError(ListenTogetherApiError("gone", 55006)))
        assertTrue(isDissolvedRoomError(ListenTogetherApiError("gone", 20005)))
        assertTrue(isDissolvedRoomError(ListenTogetherApiError("群组不存在", 20002)))
        assertFalse(isDissolvedRoomError(ListenTogetherApiError("other error", 20002)))
        assertTrue(isSessionConflictError(ListenTogetherApiError("conflict", 20006)))
        assertFalse(isSessionConflictError(ListenTogetherApiError("auth", 51002)))

        assertEquals(
            "房间音乐配置不完整",
            listenTogetherErrorText(ListenTogetherApiError("create group failed", 20003)),
        )
        assertEquals(
            "自定义中文报错",
            listenTogetherErrorText(ListenTogetherApiError("自定义中文报错", 20003)),
        )
    }

    @Test
    fun `ensureListenTogetherSuccess rejects business failures on HTTP 200`() {
        val ok = ensureListenTogetherSuccess(mapOf("status" to 1, "error_code" to 0, "data" to mapOf("room_id" to "99")))
        assertEquals("99", extractRoomId(ok))

        var caught: ListenTogetherApiError? = null
        try {
            ensureListenTogetherSuccess(mapOf("status" to 0, "error_code" to 55006, "error_msg" to "房间已解散"))
        } catch (e: ListenTogetherApiError) {
            caught = e
        }
        assertEquals(55006, caught?.code)
        assertTrue(isDissolvedRoomError(caught!!))
    }

    @Test
    fun `cache busting timestamp increments sequence within same millisecond`() {
        val a = buildCacheBustingTimestamp(nowMs = 1700000000000L, seq = 1)
        val b = buildCacheBustingTimestamp(nowMs = 1700000000000L, seq = 2)
        assertNotEquals(a, b)
        assertEquals("1700000000000001", a)
        assertEquals("1700000000000002", b)
    }

    @Test
    fun `cover normalization and private audio url filtering`() {
        assertEquals(
            "https://imge.kugou.com/stdmusic/400/test.jpg",
            normalizeListenCoverUrl("http://c1.kgimg.com/stdmusic/{size}/test.jpg"),
        )
        assertTrue(isKugouPrivateAudioUrl("https://cdn.example.com/track.kgs?token=1"))
        assertTrue(isKugouPrivateAudioUrl("https://cdn.example.com/track%2Ekgm?token=1"))
        assertFalse(isKugouPrivateAudioUrl("https://cdn.example.com/track.mp3?token=1"))

        val picked = pickPlayableRoomAudioUrl(
            listOf(
                "https://cdn.example.com/a.kgs",
                "https://cdn.example.com/b.ogg",
                "https://cdn.example.com/c.mp3",
            )
        )
        assertEquals("https://cdn.example.com/b.ogg", picked)
    }

    @Test
    fun `music room brief and mergeMyRooms respect priority and closed filter`() {
        val raw = mapOf(
            "room_info" to mapOf(
                "room_id" to "r1",
                "pic" to "http://c1.kgimg.com/bg/{size}.jpg",
                "online_count" to 7,
            ),
            "owner_info" to mapOf("userid" to "u1", "nickname" to "阿明"),
            "song_info" to mapOf(
                "song_name" to "晴天",
                "author_name" to "周杰伦",
                "album_info" to mapOf("sizable_cover" to "http://img.kugou.com/{size}/a.jpg"),
            ),
        )
        val brief = MusicRoomBrief.fromJson(raw)
        assertEquals("r1", brief.roomId)
        assertEquals("阿明的众乐房", brief.name)
        assertEquals(7, brief.memberCount)
        assertEquals("https://img.kugou.com/400/a.jpg", brief.thumbnailUrl)

        val merged = mergeMyRooms(
            created = listOf(brief.copy(name = "权威房名")),
            detailed = listOf(
                brief.copy(name = "详情房名"),
                brief.copy(roomId = "r2", ownerId = "u1", closed = true),
            ),
            history = listOf(
                brief.copy(name = "历史房名"),
                brief.copy(roomId = "r3", ownerId = "otherUser"),
            ),
            selfUserId = "u1",
        )
        assertEquals(1, merged.size)
        assertEquals("权威房名", merged.first().name)
    }

    @Test
    fun `room song matching and richer merge preserve identity`() {
        val cached = RoomSong(
            hash = "abc123",
            originalHash = "ogg999",
            mixSongId = "555",
            name = "歌手 - 歌名.mp3",
            singer = "",
            coverUrl = "",
        )
        val incoming = RoomSong(
            hash = "ABC123",
            originalHash = "",
            mixSongId = "",
            name = "晴天",
            singer = "周杰伦",
            durationSeconds = 269,
            coverUrl = "https://img.kugou.com/400/a.jpg",
        )
        assertTrue(cached.sameAs(incoming))
        assertEquals("歌手 - 歌名", cached.displayName)

        val merged = mergeRoomSongPreferRicher(cached, incoming)
        assertEquals("abc123", merged.hash)
        assertEquals("ogg999", merged.originalHash)
        assertEquals("555", merged.mixSongId)
        assertEquals("晴天", merged.name)
        assertEquals("周杰伦", merged.singer)
        assertEquals(269, merged.durationSeconds)
        assertEquals("https://img.kugou.com/400/a.jpg", merged.coverUrl)
    }

    @Test
    fun `player sync state parsing and sync decisions`() {
        val now = 1_700_000_100_000L
        val payload = mapOf(
            "data" to mapOf(
                "pause" to "1",
                "timestamp" to (now / 1000L - 3L),
                "progress_info" to """{"cur_song":"HASH_A","progress":30,"album_audio_id":"888"}""",
                "list_version" to "v42",
            )
        )
        val state = PlayerSyncState.fromJson(payload, nowMs = now)
        assertEquals("HASH_A", state.hash)
        assertEquals("888", state.mixSongId)
        assertTrue(state.isPlaying)
        assertEquals(30_000L, state.progressMs)
        assertEquals("v42", state.listVersion)
        assertEquals(33_000L, projectRemotePosition(state, now))

        // 换歌优先级高于听众本地暂停豁免
        val switchDecision = decideSync(
            localHash = "HASH_OLD",
            localPlaying = false,
            localPositionMs = 0L,
            remote = state,
            nowMs = now,
            guestLocallyPaused = true,
        )
        assertEquals(SyncAction.SWITCH_SONG, switchDecision.action)

        // 同歌且听众本地暂停：不自动拉回播放
        val pausedExempt = decideSync(
            localHash = "hash_a",
            localPlaying = false,
            localPositionMs = 10_000L,
            remote = state,
            nowMs = now,
            guestLocallyPaused = true,
        )
        assertEquals(SyncAction.NONE, pausedExempt.action)

        // 播放中偏差 10s > 8s 容差 → 触发 seek
        val driftSeek = decideSync(
            localHash = "hash_a",
            localPlaying = true,
            localPositionMs = 23_000L,
            remote = state,
            nowMs = now,
        )
        assertEquals(SyncAction.SEEK, driftSeek.action)
        assertEquals(33_000L, driftSeek.targetPositionMs)

        // 播放中偏差 2s <= 8s → 常规不 seek，但 force 下 (>750ms) 会 seek
        val withinNormal = decideSync(
            localHash = "hash_a",
            localPlaying = true,
            localPositionMs = 31_000L,
            remote = state,
            nowMs = now,
            force = false,
        )
        assertEquals(SyncAction.NONE, withinNormal.action)
        val tightForce = decideSync(
            localHash = "hash_a",
            localPlaying = true,
            localPositionMs = 31_000L,
            remote = state,
            nowMs = now,
            force = true,
        )
        assertEquals(SyncAction.SEEK, tightForce.action)
    }

    @Test
    fun `seek guards, EWMA latency, follow target, enrichment split, and member helpers`() {
        val key = buildSeekKey("r1", "ABC", 1000L, 25000L)
        assertFalse(shouldApplyRemoteSeek(25000L, playbackReady = false, key, null, 2000L, 0L))
        assertTrue(shouldApplyRemoteSeek(25000L, playbackReady = true, key, null, 2000L, 0L))
        assertFalse(shouldApplyRemoteSeek(25000L, playbackReady = true, key, key, 3000L, 2000L))
        assertTrue(shouldApplyRemoteSeek(25000L, playbackReady = true, key, key, 5000L, 2000L))

        assertEquals(0L, updateSeekLatencyEwma(0L, 100L))
        assertEquals(600L, updateSeekLatencyEwma(0L, 600L))
        assertEquals(720L, updateSeekLatencyEwma(600L, 1000L))
        assertEquals(SEEK_LATENCY_LEAD_CAP_MS, seekLatencyLeadMs(99_999L))

        val remote = PlayerSyncState("h2", "", "", true, 0L, 0L, "", 1000L)
        val target = resolveFollowTarget(listOf(RoomSong("h1")), remote)
        assertFalse(target.fromPlaylist)
        assertEquals("h2", target.song.hash)

        val split = splitEnriched(
            enriched = listOf(RoomSong("p"), RoomSong("s1"), RoomSong("s2"), RoomSong("o1")),
            hasPending = true,
            extraCount = 1,
        )
        assertEquals("p", split.pending?.hash)
        assertEquals(listOf("s1", "s2"), split.playlist.map { it.hash })
        assertEquals(listOf("o1"), split.extra.map { it.hash })

        val ordered = prioritizeCurrentForEnrichment(
            listOf(RoomSong("a"), RoomSong("b"), RoomSong("c")),
            currentHash = "B",
        )
        assertEquals(listOf("b", "a", "c"), ordered.map { it.hash })

        val members = ensureSelfInMembers(
            members = emptyList(),
            selfUserId = "me",
            nickname = "小明",
            ownerUserId = "owner1",
            ownerName = "房主A",
        )
        assertEquals(listOf("me", "owner1"), members.map { it.userId })
        val filled = backfillOwnerAvatar(members, "owner1", "https://img/owner.jpg")
        assertEquals("https://img/owner.jpg", filled.first { it.userId == "owner1" }.avatar)

        val tracker = MetadataAttemptTracker(maxAttempts = 2)
        tracker.bump("h1")
        assertFalse(tracker.isExhausted("h1"))
        tracker.bump("h1")
        assertTrue(tracker.isExhausted("h1"))
        tracker.refund("h1")
        assertFalse(tracker.isExhausted("h1"))
        tracker.settle("h1")
        assertFalse(tracker.isExhausted("h1"))

        assertTrue(shouldPromptGuestPlay(inRoom = true, isOwner = false, isTakeoverTarget = false))
        assertFalse(shouldPromptGuestPlay(inRoom = true, isOwner = true, isTakeoverTarget = false))
        assertFalse(shouldPromptGuestPlay(inRoom = true, isOwner = false, isTakeoverTarget = true))
        assertEquals(FollowLoadAction.PAUSE, resolveFollowLoadPlayback(startPaused = true, latestIsPlaying = true, localPlaying = true))
        assertEquals(FollowLoadAction.PLAY, resolveFollowLoadPlayback(startPaused = false, latestIsPlaying = true, localPlaying = false))
        assertNull(splitEnriched(emptyList(), hasPending = false).pending)
    }

    @Test
    fun mergeRoomBriefPreferRicher_preservesSquareOwnerAndCoverOverSparseDetail() {
        val sparseDetail = MusicRoomBrief.fromJson(mapOf("room_id" to "158257", "member_count" to 2))
        val squareBrief = MusicRoomBrief(
            roomId = "158257",
            name = "小手冰凉的众乐房",
            notice = "",
            backgroundUrl = "https://img/bg.jpg",
            currentSongCover = "https://img/song.jpg",
            memberCount = 2,
            capacity = 0,
            ownerId = "u1",
            ownerName = "小手冰凉",
            currentSongName = "慢慢",
            currentArtistName = "张学友",
            closed = false,
        )
        val merged = mergeRoomBriefPreferRicher(sparseDetail, squareBrief)
        assertEquals("小手冰凉", merged.ownerName)
        assertEquals("小手冰凉的众乐房", merged.name)
        assertEquals("https://img/song.jpg", merged.currentSongCover)
        assertEquals("慢慢", merged.currentSongName)

        // 无广场回落（房号直进）时从成员列表补全房主昵称
        val members = listOf(RoomMember(userId = "u9", nickname = "夜听客", avatar = ""))
        val fromMembers = mergeRoomBriefPreferRicher(sparseDetail, null, members)
        assertEquals("夜听客", fromMembers.ownerName)
        assertEquals("夜听客的众乐房", fromMembers.name)
    }

    @Test
    fun `room state alive and dissolved helpers distinguish active closed and missing payloads`() {
        val alive = mapOf("status" to 1, "data" to mapOf("room_state" to 1))
        val dissolved = mapOf("status" to 1, "data" to mapOf("room_state" to 2))
        val zeroDissolved = mapOf("status" to 1, "data" to mapOf("room_state" to 0))
        val missing = mapOf("status" to 1, "data" to emptyMap<String, Any?>())

        assertTrue(isRoomStateAlive(alive))
        assertFalse(isRoomStateDissolved(alive))

        assertFalse(isRoomStateAlive(dissolved))
        assertTrue(isRoomStateDissolved(dissolved))

        assertFalse(isRoomStateAlive(zeroDissolved))
        assertTrue(isRoomStateDissolved(zeroDissolved))

        assertFalse(isRoomStateAlive(missing))
        assertFalse(isRoomStateDissolved(missing))
        assertFalse(isRoomStateAlive(null))
        assertFalse(isRoomStateDissolved(null))
    }
}
