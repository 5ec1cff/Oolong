package oolong.client.ui.chat

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import oolong.client.R
import oolong.client.arch.ApplicationScope
import oolong.client.background.notify.PrivateMessageNotifier
import oolong.client.data.privatemessage.PrivateMessageRepository
import oolong.client.data.privatemessage.PrivateMessageSync
import oolong.client.data.settings.SettingKeys
import oolong.client.data.settings.rememberSettings
import oolong.client.model.PhotoViewData
import oolong.client.model.PicItem
import oolong.client.model.PrivateMessage
import oolong.client.model.User
import oolong.client.navigation.LocalNavigator
import oolong.client.navigation.PrivateChatKey
import oolong.client.navigation.UserProfileKey
import oolong.client.ui.components.EmoticonText
import oolong.client.ui.components.ErrorScreen
import oolong.client.ui.components.NetworkImage
import oolong.client.ui.components.relativeTime
import oolong.client.ui.designsystem.BackNavigationIcon
import oolong.client.ui.designsystem.ContextMenuItem
import oolong.client.ui.designsystem.GlassScaffold
import oolong.client.ui.designsystem.GlassTopBar
import oolong.client.ui.designsystem.GlassTopBarTitle
import oolong.client.ui.designsystem.MyLazyColumn
import oolong.client.ui.designsystem.floatingGlass
import oolong.client.ui.designsystem.longPressMenu
import oolong.client.ui.designsystem.plus
import oolong.client.ui.designsystem.states.DefaultEmptyScreen
import oolong.client.ui.designsystem.states.DefaultLoadingScreen
import oolong.client.ui.designsystem.states.StateScreen
import oolong.client.ui.designsystem.theme.ExtendedTheme
import oolong.client.ui.designsystem.theme.Symbols
import oolong.client.ui.main.notifications.chats.FollowPrivateMessages
import oolong.client.ui.reply.EmoticonPanel
import oolong.client.ui.reply.PanelButton
import oolong.client.ui.reply.ReplyEditor
import oolong.client.ui.reply.rememberImeHeight
import oolong.client.ui.reply.rememberReplyEditorState
import oolong.client.util.TiebaUtil
import oolong.core.designsystem.theme.Corners
import oolong.core.designsystem.theme.PressFeedback
import oolong.core.designsystem.theme.pressScale
import java.io.File

private const val PageSize = 60

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = PrivateChatViewModel.Factory::class)
class PrivateChatViewModel @dagger.assisted.AssistedInject constructor(
    @dagger.assisted.Assisted val peerId: Long,
    private val repository: PrivateMessageRepository,
    @ApplicationScope private val applicationScope: CoroutineScope,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    @dagger.assisted.AssistedFactory
    interface Factory {
        fun create(peerId: Long): PrivateChatViewModel
    }

    private val limit = MutableStateFlow(PageSize)

    /** The newest messages, as many as scrolled back to, oldest first; null until the first read of them. */
    val messages: StateFlow<List<PrivateMessage>?> = limit
        .flatMapLatest { repository.messages(peerId, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Shows older messages too, when all those asked for so far are shown. */
    fun loadOlder() {
        val shown = messages.value?.size ?: return
        if (shown >= limit.value) limit.value += PageSize
    }

    /** How far the other side read the user's messages. */
    val peerReadUpTo: StateFlow<Long> = repository.peerReadUpTo(peerId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val peer: StateFlow<User?> = repository.peer(peerId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sync: StateFlow<PrivateMessageSync> get() = repository.sync

    /** The saved file of the picture at [url], saving it first; null when it can't be had. */
    suspend fun picture(url: String): File? = repository.picture(url)

    /** Marks everything shown as seen. */
    fun markRead() {
        repository.accountUid?.let { PrivateMessageNotifier.cancel(context, it, peerId) }
        viewModelScope.launch { repository.markRead(peerId) }
    }

    /** Sends [text]; it shows at once, and as failed if the server doesn't take it. */
    fun send(text: String) {
        // Not tied to the page: a text on its way finishes even if the page is left
        applicationScope.launch { repository.send(peerId, text) }
    }

    fun resend(message: PrivateMessage) {
        applicationScope.launch { repository.resend(message) }
    }
}

/** What the conversation's list shows: messages, and the time over a message after a gap. */
private sealed interface ChatItem {
    val key: Any

    data class Message(val message: PrivateMessage) : ChatItem {
        override val key: Any get() = message.id
    }

    data class Time(val time: Long) : ChatItem {
        override val key: Any get() = "time_$time"
    }
}

/** [messages] (oldest first) with the time over the first one and each after a gap. */
private fun chatItems(messages: List<PrivateMessage>): List<ChatItem> = buildList {
    var previous: PrivateMessage? = null
    for (message in messages) {
        if (previous == null || message.time - previous.time > TimeGapSeconds) add(ChatItem.Time(message.time))
        add(ChatItem.Message(message))
        previous = message
    }
}

private const val TimeGapSeconds = 5 * 60L

@Composable
fun PrivateChatPage(
    key: PrivateChatKey,
    viewModel: PrivateChatViewModel = hiltViewModel<PrivateChatViewModel, PrivateChatViewModel.Factory> { it.create(key.peerId) },
) {
    val navigator = LocalNavigator.current
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val peer by viewModel.peer.collectAsStateWithLifecycle()
    val peerRead by viewModel.peerReadUpTo.collectAsStateWithLifecycle()
    var sync by remember { mutableStateOf<PrivateMessageSync>(PrivateMessageSync.Idle) }
    FollowPrivateMessages(active = true, viewModel.sync) { sync = it }
    // Whatever is on screen counts as seen, also what comes in while it is open
    LaunchedEffect(messages?.lastOrNull()?.id) { if (messages != null) viewModel.markRead() }
    val name = peer?.displayName ?: key.name
    val openProfile = { navigator.navigate(UserProfileKey(key.peerId)) }
    GlassScaffold(
        topBar = {
            GlassTopBar(
                title = { Box(modifier = Modifier.clickable(onClick = openProfile)) { GlassTopBarTitle(name) } },
                navigationIcon = { BackNavigationIcon { navigator.navigateUp() } },
            )
        },
        bottomBar = { ChatComposer(onSend = viewModel::send) },
        modifier = Modifier.fillMaxSize(),
    ) { padding ->
        val list = messages.orEmpty()
        val failure = (sync as? PrivateMessageSync.Failed)?.error
        StateScreen(
            isEmpty = list.isEmpty(),
            isError = failure != null,
            isLoading = messages == null || sync == PrivateMessageSync.Connecting || sync == PrivateMessageSync.Idle,
            modifier = Modifier.fillMaxSize(),
            errorScreen = { ErrorScreen(error = failure, modifier = Modifier.padding(padding), showReload = false) },
            loadingScreen = { Box(modifier = Modifier.padding(padding)) { DefaultLoadingScreen() } },
            emptyScreen = { Box(modifier = Modifier.padding(padding)) { DefaultEmptyScreen() } },
        ) {
            ChatList(list, peerRead, padding, viewModel::loadOlder, viewModel::picture, viewModel::resend)
        }
    }
}

@Composable
private fun ChatList(
    list: List<PrivateMessage>,
    peerRead: Long,
    padding: PaddingValues,
    onLoadOlder: () -> Unit,
    picture: suspend (String) -> File?,
    onResend: (PrivateMessage) -> Unit,
) {
    val items = remember(list) { chatItems(list).asReversed() }
    // Under the user's newest message, once the other side has read it
    val read = remember(list, peerRead) {
        list.lastOrNull { it.fromMe && it.content !is PrivateMessage.Content.Tip }
            ?.takeIf { it.delivery == PrivateMessage.Delivery.Sent && it.id <= peerRead }?.id
    }
    val pictures = remember(list) {
        list.mapNotNull { (it.content as? PrivateMessage.Content.Picture)?.let { picture -> it.id to picture } }
    }
    // Pictures shown so far, by address: the viewer opens the saved files of these
    val saved = remember { mutableStateMapOf<String, String>() }
    val pictureView = PictureView(pictures, saved, picture)
    val state = rememberLazyListState()
    // Near the top, which is the list's end, older messages come in
    val nearTop by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= state.layoutInfo.totalItemsCount - 10 } == true } }
    LaunchedEffect(nearTop, list.size) { if (nearTop) onLoadOlder() }
    // Newest at the bottom, where the list starts
    MyLazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = state,
        reverseLayout = true,
        contentPadding = padding.plus(PaddingValues(horizontal = 12.dp, vertical = 8.dp)),
        // Kept to the bottom while they don't fill the page
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
    ) {
        items(items, key = { it.key }) { item ->
            when (item) {
                is ChatItem.Time -> TimeLabel(item.time)
                is ChatItem.Message -> Column(horizontalAlignment = Alignment.End) {
                    MessageRow(item.message, pictureView, onResend)
                    if (item.message.id == read) {
                        Text(
                            text = stringResource(R.string.private_message_read),
                            modifier = Modifier.padding(top = 2.dp, end = 4.dp),
                            fontSize = 12.sp,
                            color = ExtendedTheme.colors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeLabel(time: Long) {
    Text(
        text = relativeTime(time),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        textAlign = TextAlign.Center,
        fontSize = 12.sp,
        color = ExtendedTheme.colors.textSecondary,
    )
}

@Composable
private fun MessageRow(message: PrivateMessage, pictures: PictureView, onResend: (PrivateMessage) -> Unit) {
    when (val content = message.content) {
        is PrivateMessage.Content.Tip -> Text(
            text = content.text,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 24.dp),
            textAlign = TextAlign.Center,
            fontSize = 12.sp,
            color = ExtendedTheme.colors.textSecondary,
        )

        is PrivateMessage.Content.Text -> Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End.takeIf { message.fromMe } ?: Alignment.Start) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeliveryMark(message, onResend)
                Bubble(message.fromMe) { TextBubble(content.text, message.fromMe) }
            }
            if (message.delivery == PrivateMessage.Delivery.Failed) {
                Text(
                    text = message.failure ?: stringResource(R.string.private_message_send_failed),
                    modifier = Modifier.padding(top = 2.dp, end = 4.dp),
                    fontSize = 12.sp,
                    color = MaterialTheme.colors.error,
                )
            }
        }
        is PrivateMessage.Content.Picture -> Bubble(message.fromMe) { PictureBubble(message.id, content, pictures) }
    }
}

/** A message's place in the row: the other side's on the left, the user's own on the right. */
@Composable
private fun Bubble(fromMe: Boolean, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val most = this.maxWidth * 0.78f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (fromMe) Arrangement.End else Arrangement.Start,
        ) {
            Box(modifier = Modifier.widthIn(max = most)) { content() }
        }
    }
}

/** Beside a text of the user's the server hasn't taken: a clock while sending, a mark to send it again once failed. */
@Composable
private fun RowScope.DeliveryMark(message: PrivateMessage, onResend: (PrivateMessage) -> Unit) {
    val colors = ExtendedTheme.colors
    when (message.delivery) {
        PrivateMessage.Delivery.Sent -> Unit
        PrivateMessage.Delivery.Sending -> Icon(
            imageVector = Symbols.Schedule,
            contentDescription = stringResource(R.string.private_message_sending),
            tint = colors.textSecondary,
            modifier = Modifier
                .padding(end = 6.dp)
                .size(16.dp),
        )

        PrivateMessage.Delivery.Failed -> Box(
            modifier = Modifier
                .padding(end = 6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colors.error)
                .clickable(
                    onClickLabel = stringResource(R.string.private_message_resend),
                    role = Role.Button,
                ) { onResend(message) },
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "!", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * A text field with the emoticons button and a send button, floating over the bottom of the page,
 * the first-time notice over them, and the emoticons in place of the keyboard while they show.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatComposer(onSend: (String) -> Unit) {
    val colors = ExtendedTheme.colors
    val density = LocalDensity.current
    val settings = rememberSettings()
    var showNotice by remember { mutableStateOf(settings[SettingKeys.PrivateMessageWarning]) }
    val editor = rememberReplyEditorState()
    var panel by rememberSaveable { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeHeight = rememberImeHeight(imeBottom, WindowInsets.imeAnimationTarget.getBottom(density))
    // The keyboard coming up, as when the field is tapped, takes the panel's place
    LaunchedEffect(imeBottom > 0) { if (imeBottom > 0) panel = false }
    BackHandler(enabled = panel) { panel = false }
    val blank = editor.text.isBlank()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (panel) Modifier else Modifier.navigationBarsPadding().imePadding())
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showNotice) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .floatingGlass(Corners.lg, barButton = false)
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(imageVector = Symbols.Warning, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.private_message_notice_risk),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = colors.text,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            showNotice = false
                            settings[SettingKeys.PrivateMessageWarning] = false
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Symbols.Close,
                            contentDescription = stringResource(R.string.reply_notice_dismiss),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .floatingGlass(Corners.full, barButton = false)
                        .padding(start = 16.dp, end = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReplyEditor(
                        state = editor,
                        hint = stringResource(R.string.private_message_hint),
                        enabled = true,
                        onFocus = { panel = false },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(max = 140.dp)
                            .padding(vertical = 10.dp),
                    )
                    PanelButton(shown = panel) {
                        if (panel) {
                            panel = false
                            editor.showKeyboard()
                        } else {
                            editor.hideKeyboard()
                            panel = true
                        }
                    }
                }
                val press = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .pressScale(press)
                        .size(44.dp)
                        .floatingGlass(CircleShape, barButton = false)
                        .clickable(
                            interactionSource = press,
                            indication = PressFeedback.overlay(CircleShape),
                            enabled = !blank,
                            role = Role.Button,
                        ) {
                            onSend(editor.text.trim())
                            editor.setText("")
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Symbols.Send,
                        contentDescription = stringResource(R.string.private_message_send),
                        tint = if (blank) colors.textDisabled else colors.accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        if (panel) {
            EmoticonPanel(
                onEmoticonClick = { editor.insert("#(${it.name})") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(with(density) { imeHeight.toDp() })
                    .background(colors.background)
                    .navigationBarsPadding(),
            )
        }
    }
}

@Composable
private fun TextBubble(text: String, fromMe: Boolean) {
    val context = LocalContext.current
    val colors = ExtendedTheme.colors
    val copy = stringResource(R.string.menu_copy)
    EmoticonText(
        text = text,
        modifier = Modifier
            .background(if (fromMe) colors.accent else colors.chip, Corners.lg)
            .longPressMenu(items = { listOf(ContextMenuItem(Symbols.ContentCopy, copy, onClick = { TiebaUtil.copyText(context, text) })) })
            .padding(horizontal = 14.dp, vertical = 9.dp),
        color = if (fromMe) colors.onAccent else colors.text,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    )
}

/** The conversation's pictures as the viewer pages through them, and where each is saved once shown. */
private class PictureView(
    val pictures: List<Pair<Long, PrivateMessage.Content.Picture>>,
    val saved: MutableMap<String, String>,
    val load: suspend (String) -> File?,
)

@Composable
private fun PictureBubble(
    id: Long,
    picture: PrivateMessage.Content.Picture,
    view: PictureView,
) {
    val ratio = if (picture.width > 0 && picture.height > 0) picture.width.toFloat() / picture.height else 1f
    // Shown from its saved file, saved the first time; from its address only when that fails
    val shown by produceState<String?>(view.saved[picture.url], picture.url) {
        if (value == null) {
            value = (view.load(picture.url)?.toUri()?.toString() ?: picture.url).also { view.saved[picture.url] = it }
        }
    }
    val modifier = Modifier
        .widthIn(max = 220.dp)
        .aspectRatio(ratio.coerceIn(0.5f, 2f))
    val uri = shown
    if (uri == null) {
        Box(modifier = modifier.background(ExtendedTheme.colors.chip, Corners.lg))
        return
    }
    NetworkImage(
        imageUri = uri,
        contentDescription = stringResource(R.string.private_message_picture),
        modifier = modifier,
        photoViewData = PhotoViewData(
            picItems = view.pictures.mapIndexed { index, (messageId, it) ->
                val at = view.saved[it.url] ?: it.url
                PicItem(
                    picId = "pm_$messageId",
                    picIndex = index + 1,
                    url = at,
                    originUrl = at,
                    showOriginBtn = false,
                    originSize = 0,
                )
            }.toImmutableList(),
            index = view.pictures.indexOfFirst { it.first == id }.coerceAtLeast(0),
        ),
        contentScale = ContentScale.Crop,
        skipNetworkCheck = true,
        shape = Corners.lg,
    )
}
