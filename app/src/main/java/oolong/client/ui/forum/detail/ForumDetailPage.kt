package oolong.client.ui.forum.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.persistentListOf
import oolong.client.R
import oolong.client.arch.LoadStatus
import oolong.client.model.ForumIntro
import oolong.client.model.ForumTeamGroup
import oolong.client.model.ForumTeamMember
import oolong.client.model.FriendForum
import oolong.client.model.PhotoViewData
import oolong.client.model.PicItem
import oolong.client.navigation.ForumDetailKey
import oolong.client.navigation.ForumKey
import oolong.client.navigation.ForumRuleDetailKey
import oolong.client.navigation.LocalNavigator
import oolong.client.navigation.Navigator
import oolong.client.navigation.UserProfileKey
import oolong.client.ui.components.ErrorScreen
import oolong.client.ui.components.NetworkImage
import oolong.client.ui.designsystem.Avatar
import oolong.client.ui.designsystem.BackNavigationIcon
import oolong.client.ui.designsystem.Chip
import oolong.client.ui.designsystem.Container
import oolong.client.ui.designsystem.GlassScaffold
import oolong.client.ui.designsystem.GlassTopBar
import oolong.client.ui.designsystem.GlassTopBarTitle
import oolong.client.ui.designsystem.HorizontalDivider
import oolong.client.ui.designsystem.Sizes
import oolong.client.ui.designsystem.states.StateScreen
import oolong.client.ui.designsystem.theme.ExtendedTheme
import oolong.client.ui.designsystem.theme.Symbols
import oolong.client.ui.designsystem.theme.TiebaLiteTheme
import oolong.client.ui.designsystem.trimToCharacters
import oolong.client.ui.designsystem.verticalScrollUnderBar
import oolong.client.util.StringUtil.getAvatarUrl
import oolong.client.util.StringUtil.getShortNumeralString
import oolong.core.designsystem.theme.Corners
import oolong.core.designsystem.theme.PressFeedback

@Composable
fun ForumDetailPage(
    key: ForumDetailKey,
    navigator: Navigator = LocalNavigator.current,
    viewModel: ForumDetailViewModel = hiltViewModel<ForumDetailViewModel, ForumDetailViewModel.Factory> { it.create(key) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ForumDetailScreen(
        state = state,
        onBack = { navigator.navigateUp() },
        onReload = viewModel::refresh,
        ruleTitle = key.ruleTitle,
        onOpenRule = { navigator.navigate(ForumRuleDetailKey(key.forumId)) },
        onOpenMember = { navigator.navigate(UserProfileKey(it.id)) },
        onOpenForum = { navigator.navigate(ForumKey(it.name)) },
    )
}

/** A forum's introduction and rules, followed by its date, team and friends. */
@Composable
fun ForumDetailScreen(
    state: ForumDetailState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    ruleTitle: String? = null,
    onOpenRule: () -> Unit = {},
    onOpenMember: (ForumTeamMember) -> Unit = {},
    onOpenForum: (FriendForum) -> Unit = {},
) {
    val error = (state.load as? LoadStatus.Error)?.error
    // The bar stays while the page loads or fails; only what is under it changes
    GlassScaffold(
        topBar = {
            GlassTopBar(
                title = {
                    GlassTopBarTitle(text = stringResource(id = R.string.title_forum_info))
                },
                navigationIcon = {
                    BackNavigationIcon(onBackPressed = onBack)
                }
            )
        }
    ) { paddingValues ->
        StateScreen(
            isEmpty = state.intro == null,
            isError = error != null,
            isLoading = state.load == LoadStatus.Loading,
            onReload = onReload,
            errorScreen = { ErrorScreen(error = error) },
            modifier = Modifier.fillMaxSize(),
        ) {
            Container(modifier = Modifier.fillMaxSize()) {
                state.intro?.let {
                    ForumDetailContent(
                        forumInfo = it,
                        ruleTitle = ruleTitle,
                        onOpenRule = onOpenRule,
                        onOpenMember = onOpenMember,
                        onOpenForum = onOpenForum,
                        contentPadding = paddingValues,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ForumDetailContent(
    forumInfo: ForumIntro,
    ruleTitle: String?,
    onOpenRule: () -> Unit,
    onOpenMember: (ForumTeamMember) -> Unit,
    onOpenForum: (FriendForum) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    Column(
        modifier = modifier
            .verticalScrollUnderBar()
            .padding(contentPadding)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NetworkImage(
                imageUri = forumInfo.avatar,
                contentDescription = stringResource(R.string.desc_user_avatar),
                modifier = Modifier.size(Sizes.Medium),
                contentScale = ContentScale.Crop,
                shape = CircleShape,
                skipNetworkCheck = true,
                photoViewData = remember(forumInfo.avatar) {
                    forumInfo.avatar.takeIf { it.isNotBlank() }?.let { avatar ->
                        PhotoViewData(picItems = persistentListOf(
                            PicItem(picId = "forum-avatar:$avatar", picIndex = 1, url = avatar, originUrl = avatar, showOriginBtn = false, originSize = 0),
                        ))
                    }
                },
            )
            Text(
                text = stringResource(id = R.string.title_forum, forumInfo.name),
                style = MaterialTheme.typography.h6
            )
        }
        Row(
            modifier = Modifier
                .background(color = ExtendedTheme.colors.chip, shape = Corners.sm)
                .padding(vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatCardItem(
                statNum = forumInfo.memberCount,
                statText = stringResource(id = R.string.forum_stat_members)
            )
            HorizontalDivider(color = Color(if (ExtendedTheme.colors.isNightMode) 0xFF808080 else 0xFFDEDEDE))
            StatCardItem(
                statNum = forumInfo.threadCount,
                statText = stringResource(id = R.string.text_stat_threads)
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Chip(text = stringResource(id = R.string.title_forum_intro))
            Column {
                Text(text = forumInfo.slogan, style = MaterialTheme.typography.body1)
                Text(text = forumInfo.intro, style = MaterialTheme.typography.body1)
            }
        }
        if (!ruleTitle.isNullOrEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(text = stringResource(id = R.string.desc_forum_rule))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = null, indication = PressFeedback.overlay(Corners.sm), onClick = onOpenRule)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = ruleTitle,
                        style = MaterialTheme.typography.body1,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Symbols.ChevronRight,
                        contentDescription = null,
                        tint = ExtendedTheme.colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(text = stringResource(R.string.forum_create_day))
            Text(text = forumInfo.createDay.ifEmpty { stringResource(R.string.tip_empty) })
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(text = stringResource(R.string.forum_team))
            if (forumInfo.team.isEmpty()) {
                Text(text = stringResource(R.string.tip_empty), color = ExtendedTheme.colors.textSecondary)
            }
            forumInfo.team.forEach { group ->
                Text(
                    text = when (group.role) {
                        "manager" -> stringResource(R.string.bawu_manager)
                        "assist" -> stringResource(R.string.bawu_assist)
                        "voiceadmin" -> stringResource(R.string.bawu_voiceadmin)
                        "picadmin" -> stringResource(R.string.bawu_picadmin)
                        "videoadmin" -> stringResource(R.string.bawu_videoadmin)
                        "publication_editor" -> stringResource(R.string.bawu_publication_editor)
                        "broadcast_admin" -> stringResource(R.string.bawu_broadcast_admin)
                        "forum_helper" -> stringResource(R.string.bawu_forum_helper)
                        else -> group.title
                    },
                    style = MaterialTheme.typography.subtitle2,
                    color = ExtendedTheme.colors.textSecondary,
                )
                group.members.chunked(2).forEach { members ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        members.forEach { member ->
                            ForumInfoItem(
                                name = member.name,
                                avatar = getAvatarUrl(member.portrait),
                                onClick = { onOpenMember(member) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (members.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(text = stringResource(R.string.forum_friends))
            if (forumInfo.friends.isEmpty()) {
                Text(text = stringResource(R.string.tip_empty), color = ExtendedTheme.colors.textSecondary)
            }
            forumInfo.friends.forEach { forum ->
                ForumInfoItem(
                    name = stringResource(R.string.title_forum, forum.name),
                    avatar = forum.avatar,
                    onClick = { onOpenForum(forum) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ForumInfoItem(name: String, avatar: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clickable(interactionSource = null, indication = PressFeedback.overlay(Corners.sm), onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(data = avatar, size = Sizes.Small, contentDescription = null)
        Text(text = name, style = MaterialTheme.typography.body1, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RowScope.StatCardItem(
    statNum: Int,
    statText: String,
) {
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = statNum.getShortNumeralString(),
            fontSize = 20.sp,
            fontFamily = oolong.client.ui.designsystem.rememberNumeralFontFamily(),
            modifier = Modifier.trimToCharacters(20.sp),
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = statText,
            fontSize = 12.sp,
            color = ExtendedTheme.colors.textSecondary,
            modifier = Modifier.trimToCharacters(12.sp),
        )
    }
}

@Preview("ForumDetailPage", backgroundColor = 0xFFFFFFFF, showBackground = true)
@Composable
fun PreviewForumDetailPage() {
    TiebaLiteTheme {
        ForumDetailContent(
            forumInfo = ForumDetailPreviewData.intro,
            ruleTitle = "测试吧吧规",
            onOpenRule = {},
            onOpenMember = {},
            onOpenForum = {},
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** A sample forum, shared by the preview above and the screenshot tests. */
internal object ForumDetailPreviewData {
    val intro = ForumIntro(
        name = "minecraft",
        avatar = "",
        memberCount = 2520287,
        threadCount = 31531580,
        slogan = "位于百度贴吧的像素点之家",
        intro = "minecraft……",
        createDay = "2009.09.27",
        team = persistentListOf(
            ForumTeamGroup("manager", "吧主", persistentListOf(ForumTeamMember(1, "方块世界", ""), ForumTeamMember(2, "像素之家", ""))),
            ForumTeamGroup("assist", "小吧主", persistentListOf(ForumTeamMember(3, "一位冒险家", ""), ForumTeamMember(4, "喜欢建造的玩家", ""))),
        ),
        friends = persistentListOf(FriendForum("泰拉瑞亚", ""), FriendForum("我的世界", "")),
    )
}
