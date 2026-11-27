package oolong.client.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import oolong.client.R
import oolong.client.data.privatemessage.PrivateMessageRepository
import oolong.client.data.privatemessage.PrivateMessageSync
import oolong.client.model.PhotoViewData
import oolong.client.model.PicItem
import oolong.client.model.PrivateMessage
import oolong.client.model.User
import oolong.client.navigation.LocalNavigator
import oolong.client.navigation.PrivateChatKey
import oolong.client.navigation.UserProfileKey
import oolong.client.ui.components.ErrorScreen
import oolong.client.ui.components.NetworkImage
import oolong.client.ui.components.relativeTime
import oolong.client.ui.designsystem.BackNavigationIcon
import oolong.client.ui.designsystem.ContextMenuItem
import oolong.client.ui.designsystem.GlassScaffold
import oolong.client.ui.designsystem.GlassTopBar
import oolong.client.ui.designsystem.GlassTopBarTitle
import oolong.client.ui.designsystem.MyLazyColumn
import oolong.client.ui.designsystem.longPressMenu
import oolong.client.ui.designsystem.plus
import oolong.client.ui.designsystem.states.DefaultEmptyScreen
import oolong.client.ui.designsystem.states.DefaultLoadingScreen
import oolong.client.ui.designsystem.states.StateScreen
import oolong.client.ui.designsystem.theme.ExtendedTheme
import oolong.client.ui.designsystem.theme.Symbols
import oolong.client.ui.main.notifications.chats.FollowPrivateMessages
import oolong.client.util.TiebaUtil
import oolong.core.designsystem.theme.Corners
import java.io.File

private const val PageSize = 60

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = PrivateChatViewModel.Factory::class)
class PrivateChatViewModel @dagger.assisted.AssistedInject constructor(
    @dagger.assisted.Assisted val peerId: Long,
    private val repository: PrivateMessageRepository,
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

    val peer: StateFlow<User?> = repository.peer(peerId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sync: StateFlow<PrivateMessageSync> get() = repository.sync

    /** The saved file of the picture at [url], saving it first; null when it can't be had. */
    suspend fun picture(url: String): File? = repository.picture(url)

    /** Marks everything shown as seen. */
    fun markRead() {
        viewModelScope.launch { repository.markRead(peerId) }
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
            ChatList(list, padding, viewModel::loadOlder, viewModel::picture)
        }
    }
}

@Composable
private fun ChatList(list: List<PrivateMessage>, padding: PaddingValues, onLoadOlder: () -> Unit, picture: suspend (String) -> File?) {
    val items = remember(list) { chatItems(list).asReversed() }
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
        // No bar below: clear of the gesture bar on its own
        contentPadding = padding.plus(WindowInsets.navigationBars.asPaddingValues()).plus(PaddingValues(horizontal = 12.dp, vertical = 8.dp)),
        // Kept to the bottom while they don't fill the page
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
    ) {
        items(items, key = { it.key }) { item ->
            when (item) {
                is ChatItem.Time -> TimeLabel(item.time)
                is ChatItem.Message -> MessageRow(item.message, pictureView)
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
private fun MessageRow(message: PrivateMessage, pictures: PictureView) {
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

        is PrivateMessage.Content.Text -> Bubble(message.fromMe) { TextBubble(content.text, message.fromMe) }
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

@Composable
private fun TextBubble(text: String, fromMe: Boolean) {
    val context = LocalContext.current
    val colors = ExtendedTheme.colors
    val copy = stringResource(R.string.menu_copy)
    Text(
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
