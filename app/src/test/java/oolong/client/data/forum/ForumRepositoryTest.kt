package oolong.client.data.forum

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import oolong.client.model.ForumDetail
import oolong.client.model.ForumIntro
import oolong.client.model.ForumLevel
import oolong.client.model.ForumRuleAuthor
import oolong.client.model.ForumRuleDetail
import oolong.client.model.ForumRuleItem
import oolong.client.model.ForumSort
import oolong.client.model.ForumTab
import oolong.client.model.ForumTeamGroup
import oolong.client.model.ForumTeamMember
import oolong.client.model.FriendForum
import oolong.client.model.GoodClass
import oolong.client.model.PostContent
import oolong.client.model.TextSpan
import oolong.core.network.forum.ForumRemoteDataSource
import oolong.core.network.forum.ForumSidebar
import oolong.core.network.forum.FrsTab
import oolong.core.network.forum.LikeForumResponse
import oolong.core.network.forum.LikeRemoteDataSource
import oolong.core.network.protos.AlaLiveInfo
import oolong.core.network.protos.Anti
import oolong.core.network.protos.BawuRoleDes
import oolong.core.network.protos.BawuRoleInfoPub
import oolong.core.network.protos.BawuTeam
import oolong.core.network.protos.ForumRule
import oolong.core.network.protos.ForumRuleStatus
import oolong.core.network.protos.FrsTabInfo
import oolong.core.network.protos.LevelInfo
import oolong.core.network.protos.Page
import oolong.core.network.protos.PbContent
import oolong.core.network.protos.RecommendForumInfo
import oolong.core.network.protos.ThreadInfo
import oolong.core.network.protos.User
import oolong.core.network.protos.VideoInfo
import oolong.core.network.protos.feed.ComponentFactory
import oolong.core.network.protos.feed.FeedAuthorSocial
import oolong.core.network.protos.feed.FeedKV
import oolong.core.network.protos.feed.FeedLayout
import oolong.core.network.protos.feed.FrsTopThreadCardLayout
import oolong.core.network.protos.feed.FrsTopThreadComponent
import oolong.core.network.protos.feed.LayoutFactory
import oolong.core.network.protos.feed.PageData
import oolong.core.network.protos.forumRuleDetail.ForumRuleDetailResponseData
import oolong.core.network.protos.forumRuleDetail.ForumRuleParagraph
import oolong.core.network.protos.forumRuleDetail.ForumRuleSection
import oolong.core.network.protos.frsPage.ActivityHead
import oolong.core.network.protos.frsPage.Classify
import oolong.core.network.protos.frsPage.ForumInfo
import oolong.core.network.protos.frsPage.FrsPageResponseData
import oolong.core.network.protos.frsPage.HeadImgs
import oolong.core.network.protos.frsPage.NavTabInfo
import oolong.core.network.protos.frsPage.RankInfo
import oolong.core.network.protos.frsPage.SignForum
import oolong.core.network.protos.frsPage.SignInfo
import oolong.core.network.protos.frsPage.SignUser
import oolong.core.network.protos.generalTabList.GeneralTabListResponseData
import oolong.core.network.protos.getLevelInfo.GetLevelInfoResponseData
import oolong.core.network.protos.threadList.ThreadListResponseData
import oolong.core.network.sign.SignRemoteDataSource
import oolong.core.network.sign.SignResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ForumRepositoryTest {
    private val remote = mockk<ForumRemoteDataSource>()
    private val likeRemote = mockk<LikeRemoteDataSource>()
    private val signRemote = mockk<SignRemoteDataSource>()
    private var hidesVideos = false
    private val repository = forumRepository(remote, likeRemote, signRemote, videoFilter = { hidesVideos })

    private fun thread(id: Long, authorId: Long = 0, live: Boolean = false, video: Boolean = false) = ThreadInfo(
        id = id,
        authorId = authorId,
        author = User(id = authorId).takeIf { authorId != 0L },
        ala_info = if (live) AlaLiveInfo() else null,
        videoInfo = if (video) VideoInfo() else null,
    )

    private fun frsPage(
        threads: List<ThreadInfo> = listOf(thread(1)),
        ids: List<Long> = emptyList(),
        hasMore: Boolean = true,
        users: List<User> = emptyList(),
        forum: ForumInfo = ForumInfo(id = FORUM_ID, name = "吧名", avatar = "a"),
    ) = FrsPageResponseData(
        forum = forum,
        page = Page(has_more = if (hasMore) 1 else 0),
        thread_list = threads,
        thread_id_list = ids,
        user_list = users,
        anti = Anti(tbs = "page-tbs"),
    )

    @Test
    fun `forum levels keep the API's names and experience in level order`() = runTest {
        coEvery { remote.levelInfo(FORUM_ID) } returns GetLevelInfoResponseData(
            level_info = listOf(LevelInfo(id = 18, name = "论外", score = 300_000), LevelInfo(id = 1, name = "一所悬命", score = 1)),
        )

        assertEquals(
            listOf(ForumLevel(1, "一所悬命", 1), ForumLevel(18, "论外", 300_000)),
            repository.levels(FORUM_ID),
        )
    }

    @Test
    fun `maps a forum's intro with its introduction as plain text`() = runTest {
        coEvery { remote.forumDetail(52) } returns RecommendForumInfo(
            forum_name = "测试", avatar = "a", member_count = 10, thread_count = 20, slogan = "标语",
            content = listOf(PbContent(type = 0, text = "介绍")),
        )
        coEvery { remote.sidebar(52) } returns ForumSidebar()
        coEvery { remote.bawuInfo(52) } returns BawuTeam()

        assertEquals(ForumIntro("测试", "a", 10, 20, "标语", "介绍"), repository.forumIntro(52))
    }

    @Test
    fun `uses App team groups including broadcast editors and helpers alongside PC forum details`() = runTest {
        coEvery { remote.forumDetail(52) } returns RecommendForumInfo(forum_name = "测试")
        coEvery { remote.sidebar(52) } returns ForumSidebar(
            brief = ForumSidebar.Brief("2010.01.16"),
            friends = listOf(ForumSidebar.Friend("朋友吧", "avatar")),
        )
        coEvery { remote.bawuInfo(52) } returns BawuTeam(
            total_num = 6,
            bawu_team_list = listOf(
                BawuRoleDes("吧主", listOf(BawuRoleInfoPub(user_id = 1, role_name = "manager", name_show = "吧主", portrait = "m"))),
                BawuRoleDes("小吧主", listOf(BawuRoleInfoPub(user_id = 2, role_name = "assist", user_name = "小吧主一", portrait = "a"))),
                BawuRoleDes(
                    "广播小编",
                    listOf(
                        BawuRoleInfoPub(user_id = 3, role_name = "broadcast_admin", name_show = "浦重痕", portrait = "b1"),
                        BawuRoleInfoPub(user_id = 4, role_name = "broadcast_admin", name_show = "Lagseeing啊", portrait = "b2"),
                        BawuRoleInfoPub(user_id = 5, role_name = "broadcast_admin", name_show = "铁木真的使臣", portrait = "b3"),
                    ),
                ),
                BawuRoleDes("吧主助手", listOf(BawuRoleInfoPub(user_id = 6, role_name = "forum_helper", name_show = "测试吧"))),
            ),
        )

        val intro = repository.forumIntro(52)

        assertEquals("2010.01.16", intro.createDay)
        assertEquals(
            persistentListOf(
                ForumTeamGroup("manager", "吧主", persistentListOf(ForumTeamMember(1, "吧主", "m"))),
                ForumTeamGroup("assist", "小吧主", persistentListOf(ForumTeamMember(2, "小吧主一", "a"))),
                ForumTeamGroup(
                    "broadcast_admin", "广播小编",
                    persistentListOf(ForumTeamMember(3, "浦重痕", "b1"), ForumTeamMember(4, "Lagseeing啊", "b2"), ForumTeamMember(5, "铁木真的使臣", "b3")),
                ),
                ForumTeamGroup("forum_helper", "吧主助手", persistentListOf(ForumTeamMember(6, "测试吧", ""))),
            ),
            intro.team,
        )
        assertEquals(persistentListOf(FriendForum("朋友吧", "avatar")), intro.friends)
    }

    @Test
    fun `the first page of a forum comes with the forum and its tabs`() = runTest {
        coEvery { remote.page("吧名", 0, any(), 1, 1, 0, 0, any(), any()) } returns frsPage(
            forum = ForumInfo(
                id = FORUM_ID, name = "吧名", avatar = "a", member_num = 10, is_like = 1, user_level = 7,
                level_name = "七级", cur_score = 30, levelup_score = 100, has_frs_star = 1,
                sign_in_info = SignInfo(
                    user_info = SignUser(is_sign_in = 1, cont_sign_num = 5),
                    forum_info = SignForum(current_rank_info = RankInfo(sign_count = 1_200)),
                ),
                good_classify = listOf(Classify(class_id = 0, class_name = "全部"), Classify(class_id = 3, class_name = "攻略")),
            ),
        ).copy(
            nav_tab_info = NavTabInfo(
                tab = listOf(
                    FrsTabInfo(tabId = 1, tabType = 13, tabName = "热门"),
                    FrsTabInfo(tabId = 99, tabType = 15, tabName = "吧友互助", isGeneralTab = 1),
                    FrsTabInfo(tabId = 502, tabType = FrsTab.VideoType, tabName = "视频", isGeneralTab = 1),
                    FrsTabInfo(tabId = 98, tabType = 15, tabName = "前瞻消息", isGeneralTab = 1, no_can_post = 1),
                    FrsTabInfo(tabId = 501, tabType = FrsTab.VideoType, tabName = "不显示的非通用标签"),
                    FrsTabInfo(tabId = 507, tabType = 102, tabName = "合辑", isGeneralTab = 1),
                ),
            ),
            forum_rule = ForumRuleStatus(has_forum_rule = 1, title = "吧规"),
        )

        val page = repository.threads("吧名", 0, ForumTab.Latest, ForumCursor.FrsPage(1))

        assertEquals(
            ForumDetail(
                id = FORUM_ID, name = "吧名", avatar = "a", memberCount = 10, liked = true, level = 7,
                levelName = "七级", score = 30, levelUpScore = 100, signedIn = true, signedDays = 5,
                todaySignCount = 1_200, hasHead = true, ruleTitle = "吧规",
                goodClasses = persistentListOf(GoodClass(0, "全部"), GoodClass(3, "攻略")),
                tabs = persistentListOf(
                    ForumTab.Latest, ForumTab.Hot, ForumTab.Good,
                    ForumTab.Custom(502, "视频", FrsTab.VideoType), ForumTab.Custom(99, "吧友互助", 15), ForumTab.Custom(98, "前瞻消息", 15),
                ),
                postTabs = persistentListOf(ForumTab.Custom(99, "吧友互助", 15)),
            ),
            page.forum,
        )
        assertEquals("page-tbs", page.tbs)
    }

    @Test
    fun `only a non-ad type 1 still image is shown in the forum header`() = runTest {
        val image = HeadImgs(type = 1, img_url = "https://example.com/head.jpg")
        val cases = listOf(
            null to null,
            ActivityHead(head_imgs = listOf(image.copy(type = 2))) to null,
            ActivityHead(is_ad = true, head_imgs = listOf(image)) to null,
            ActivityHead(head_imgs = listOf(image.copy(play_url = "https://example.com/video.mp4"))) to null,
            ActivityHead(head_imgs = listOf(image.copy(img_url = ""))) to null,
            ActivityHead(head_imgs = listOf(image.copy(type = 0), image, image.copy(img_url = "https://example.com/second.jpg"))) to image.img_url,
        )
        for ((head, expected) in cases) {
            coEvery { remote.page("吧名", 0, any(), 1, 1, 0, 0, any(), any()) } returns
                FrsPageResponseData.ADAPTER.decode(frsPage().copy(activity_head = head).encode())

            val page = repository.threads("吧名", 0, ForumTab.Latest, ForumCursor.FrsPage(1))

            assertEquals(expected, page.forum?.headImage, "header: $head")
        }
    }

    @Test
    fun `the threads listed by id are loaded in batches before the next page`() = runTest {
        val ids = (100L until 140L).toList()
        coEvery { remote.page("吧名", FORUM_ID, any(), 1, 1, 1, 0, any(), any()) } returns frsPage(ids = ids)
        coEvery { remote.threadList(FORUM_ID, "吧名", 1, 1, any(), false, any(), any()) } answers {
            ThreadListResponseData(thread_list = arg<List<Long>>(4).map { thread(it) })
        }
        coEvery { remote.page("吧名", FORUM_ID, any(), 2, 2, 1, 0, any(), any()) } returns frsPage(threads = listOf(thread(200)), hasMore = false)

        var cursor: ForumCursor? = ForumCursor.FrsPage(1)
        val loaded = mutableListOf<Long>()
        while (cursor != null) {
            val page = repository.threads("吧名", FORUM_ID, ForumTab.Latest, cursor, sortType = ForumSort.POST_TIME).threads
            loaded += page.items.map { it.id }
            cursor = page.next
        }

        assertEquals(listOf(1L) + ids + 200L, loaded)
        coVerify { remote.threadList(FORUM_ID, "吧名", 1, 1, ids.take(30), false, any(), any()) }
        coVerify { remote.threadList(FORUM_ID, "吧名", 1, 1, ids.drop(30), false, any(), any()) }
    }

    @Test
    fun `hot and good threads are asked for by their own tabs, in the server's order`() = runTest {
        coEvery { remote.page(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns frsPage(hasMore = false)

        repository.threads("吧名", 0, ForumTab.Hot, ForumCursor.FrsPage(1), sortType = ForumSort.POST_TIME)
        repository.threads("吧名", 0, ForumTab.Good, ForumCursor.FrsPage(1), goodClassId = 3)

        coVerify { remote.page("吧名", 0, FrsTab(1, 13, "热门"), 1, 1, -1, 0, any(), any()) }
        coVerify { remote.page("吧名", 0, FrsTab(301, FrsTab.GoodType, "精华"), 1, 1, -1, 3, any(), any()) }
    }

    @Test
    fun `a forum opens with one request for the latest threads in reply order`() = runTest {
        coEvery { remote.page(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            frsPage(hasMore = false).copy(page_data_tab_id = 503)

        val page = repository.threads("吧名", 0, ForumTab.Latest, ForumCursor.FrsPage(1))

        assertEquals(FORUM_ID, page.forum?.id)
        assertEquals(listOf(1L), page.threads.items.map { it.id })
        coVerify(exactly = 1) { remote.page("吧名", 0, FrsTab(503, 14, "最新"), 1, 1, ForumSort.REPLY_TIME, 0, any(), any()) }
        coVerify(exactly = 1) { remote.page(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a forum opens in the order picked for it without asking again`() = runTest {
        coEvery { remote.page(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            frsPage(hasMore = false).copy(page_data_tab_id = 503, sort_type = ForumSort.POST_TIME)

        repository.threads("吧名", 0, ForumTab.Latest, ForumCursor.FrsPage(1), sortType = ForumSort.POST_TIME)

        coVerify(exactly = 1) { remote.page("吧名", 0, FrsTab(503, 14, "最新"), 1, 1, ForumSort.POST_TIME, 0, any(), any()) }
        coVerify(exactly = 1) { remote.page(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `the first page keeps pinned threads and pagination from the same response`() = runTest {
        val pinned = LayoutFactory(
            layout = "frs_top_thread_card",
            frs_top_thread_card = FrsTopThreadCardLayout(
                components = listOf(
                    ComponentFactory(
                        component = "frs_top_thread",
                        frs_top_thread = FrsTopThreadComponent(author_social = FeedAuthorSocial(tid = 7)),
                    ),
                ),
            ),
        )
        val ordinary = LayoutFactory(
            layout = "feed",
            feed = FeedLayout(
                business_info = listOf(FeedKV(key = "thread_id", value_ = "9"), FeedKV(key = "title", value_ = "帖子 9")),
            ),
        )
        coEvery { remote.page(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            frsPage(threads = emptyList(), ids = listOf(7, 9, 11, 12)).copy(page_data = PageData(feed_list = listOf(pinned, ordinary)))

        val page = repository.threads("吧名", 0, ForumTab.Latest, ForumCursor.FrsPage(1))

        assertEquals(listOf(7L, 9L), page.threads.items.map { it.id })
        assertEquals(listOf(true, false), page.threads.items.map { it.isTop })
        assertEquals(ForumCursor.FrsThreads(1, listOf(11, 12), pageHasMore = true, shown = 2), page.threads.next)
        assertEquals(FORUM_ID, page.forum?.id)
        assertEquals("page-tbs", page.tbs)
        coVerify(exactly = 1) { remote.page(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a moderators' tab pages by number`() = runTest {
        val tab = ForumTab.Custom(99, "吧友互助", 15)
        coEvery { remote.generalTabList(FORUM_ID, "吧名", 99, "吧友互助", 15, 1, any(), any()) } returns
            GeneralTabListResponseData(general_list = listOf(thread(5), thread(6)), has_more = 1)
        coEvery { remote.generalTabList(FORUM_ID, "吧名", 99, "吧友互助", 15, 2, any(), any()) } returns
            GeneralTabListResponseData(general_list = listOf(thread(7)), has_more = 0)

        val first = repository.threads("吧名", FORUM_ID, tab, ForumCursor.first(tab)).threads
        val second = repository.threads("吧名", FORUM_ID, tab, first.next!!).threads

        assertEquals(listOf(5L, 6L, 7L), (first.items + second.items).map { it.id })
        assertNull(second.next)
    }

    @Test
    fun `the video tab loads and pages through generalTabList`() = runTest {
        val tab = ForumTab.Custom(502, "视频", FrsTab.VideoType)
        coEvery { remote.generalTabList(FORUM_ID, "吧名", 502, "视频", FrsTab.VideoType, 1, any(), any()) } returns
            GeneralTabListResponseData(general_list = listOf(thread(5, video = true)), has_more = 1)
        coEvery { remote.generalTabList(FORUM_ID, "吧名", 502, "视频", FrsTab.VideoType, 2, any(), any()) } returns
            GeneralTabListResponseData(general_list = listOf(thread(6, video = true)), has_more = 0)

        val first = repository.threads("吧名", FORUM_ID, tab, ForumCursor.first(tab)).threads
        val second = repository.threads("吧名", FORUM_ID, tab, first.next!!).threads

        assertEquals(listOf(5L, 6L), (first.items + second.items).map { it.id })
        assertTrue((first.items + second.items).all { it.video != null })
        assertNull(second.next)
    }

    @Test
    fun `live streams and hidden videos are dropped and authors filled in`() = runTest {
        hidesVideos = true
        coEvery { remote.page(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns frsPage(
            threads = listOf(thread(1, authorId = 20), thread(2, live = true), thread(3, video = true)),
            users = listOf(User(id = 20, name = "作者")),
            hasMore = false,
        )

        val threads = repository.threads("吧名", 0, ForumTab.Latest, ForumCursor.FrsPage(1)).threads.items

        assertEquals(listOf(1L), threads.map { it.id })
        assertEquals("作者", threads.single().author.name)
    }

    @Test
    fun `signing in updates the level, score and days`() = runTest {
        val forum = ForumDetail(id = FORUM_ID, name = "吧名", avatar = "", liked = true, level = 7, score = 30, levelUpScore = 100)
        coEvery { signRemote.sign(FORUM_ID, "吧名", "tbs") } returns SignResponse(
            userInfo = SignResponse.UserInfo(
                isSignIn = "1", contSignNum = "6", userSignRank = "12", signBonusPoint = "8",
                levelName = "八级", levelUpScore = "200",
                allLevelInfo = listOf(SignResponse.LevelInfo("7", "七级", "50"), SignResponse.LevelInfo("8", "八级", "100"), SignResponse.LevelInfo("9", "九级", "200")),
            ),
        )

        val result = repository.signIn(forum, "tbs")

        assertEquals(forum.copy(signedIn = true, signedDays = 6, score = 38, levelUpScore = 200, level = 8, levelName = "八级"), result.forum)
        assertEquals(8, result.bonusPoints)
        assertEquals(12, result.rank)
    }

    @Test
    fun `following takes the level and member count the server sends`() = runTest {
        val forum = ForumDetail(id = FORUM_ID, name = "吧名", avatar = "", hasHead = true)
        coEvery { likeRemote.like(FORUM_ID, "吧名", true, "tbs") } returns LikeForumResponse(
            info = LikeForumResponse.Info(levelId = "1", levelName = "一级", memberSum = "11", curScore = "0", levelUpScore = "5"),
        )

        assertEquals(
            forum.copy(liked = true, level = 1, levelName = "一级", memberCount = 11, score = 0, levelUpScore = 5),
            repository.like(forum, "tbs"),
        )
    }

    @Test
    fun `maps the forum rule response`() = runTest {
        coEvery { remote.forumRuleDetail(FORUM_ID) } returns forumRuleData()

        assertEquals(forumRuleDetail(), repository.forumRuleDetail(FORUM_ID))
    }

    @Test
    fun `keeps consecutive text pieces of a rule in one block`() = runTest {
        val rule = ForumRule(
            title = "规则",
            content = listOf(PbContent(type = 0, text = "第一句"), PbContent(type = 0, text = "第二句")),
        )
        coEvery { remote.forumRuleDetail(FORUM_ID) } returns forumRuleData(rules = listOf(rule))

        val detail = repository.forumRuleDetail(FORUM_ID)
        assertEquals(
            persistentListOf(PostContent.Text(persistentListOf(TextSpan.Plain("第一句"), TextSpan.Plain("第二句")))),
            detail.rules.single().content,
        )
    }

    @Test
    fun `reads the rules in sections, each paragraph a block`() = runTest {
        fun paragraph(text: String) = ForumRuleParagraph(content = listOf(PbContent(type = 0, text = text)))
        coEvery { remote.forumRuleDetail(FORUM_ID) } returns forumRuleData(rules = emptyList()).copy(
            sections = listOf(
                ForumRuleSection(title = "禁违法信息", paragraphs = listOf(paragraph("严禁违法信息。"))),
                ForumRuleSection(title = "禁止水贴", paragraphs = listOf(paragraph("不发无关内容。"), paragraph("不刷屏。"))),
            ),
        )

        val rules = repository.forumRuleDetail(FORUM_ID).rules

        fun text(vararg spans: String) = PostContent.Text(spans.map { TextSpan.Plain(it) }.toImmutableList())
        assertEquals(
            listOf(
                ForumRuleItem("禁违法信息", persistentListOf(text("严禁违法信息。"))),
                ForumRuleItem("禁止水贴", persistentListOf(text("不发无关内容。"), text("不刷屏。"))),
            ),
            rules,
        )
    }

    @Test
    fun `fails when the rule has no author`() = runTest {
        coEvery { remote.forumRuleDetail(FORUM_ID) } returns ForumRuleDetailResponseData(title = "本吧吧规")

        assertFailsWith<IllegalStateException> { repository.forumRuleDetail(FORUM_ID) }
    }
}

internal const val FORUM_ID = 52L

internal fun forumRepository(
    remote: ForumRemoteDataSource,
    likeRemote: LikeRemoteDataSource = mockk(),
    signRemote: SignRemoteDataSource = mockk(),
    videoFilter: VideoThreadFilter = VideoThreadFilter { false },
) = ForumRepository(remote, likeRemote, signRemote, mockk(relaxed = true), videoFilter, Dispatchers.Unconfined, { _, _ -> })

internal fun forumRuleData(
    rules: List<ForumRule> = listOf(
        ForumRule(title = "一、发帖规范", content = listOf(PbContent(type = 0, text = "标题需清楚描述帖子内容。"))),
    ),
) = ForumRuleDetailResponseData(
    title = "本吧吧规",
    preface = "请遵守以下规定。",
    publish_time = "2026-10-31",
    rules = rules,
    bazhu = BawuRoleInfoPub(user_name = "bazhu", name_show = "吧主", portrait = "tb.1.abc"),
)

internal fun forumRuleDetail() = ForumRuleDetail(
    title = "本吧吧规",
    publishTime = "2026-10-31",
    preface = "请遵守以下规定。",
    author = ForumRuleAuthor(name = "bazhu", nameShow = "吧主", portrait = "tb.1.abc"),
    rules = persistentListOf(
        ForumRuleItem("一、发帖规范", persistentListOf(PostContent.Text(persistentListOf(TextSpan.Plain("标题需清楚描述帖子内容。"))))),
    ),
)
