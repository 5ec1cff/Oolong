package oolong.client.ui.newthread

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.toImmutableList
import oolong.client.R
import oolong.client.data.post.NewThread
import oolong.client.data.settings.SettingKeys
import oolong.client.data.settings.rememberSettings
import oolong.client.media.PickMediasContract
import oolong.client.model.ForumTab
import oolong.client.navigation.LocalNavigator
import oolong.client.navigation.Navigator
import oolong.client.navigation.NewThreadKey
import oolong.client.navigation.ThreadKey
import oolong.client.ui.designsystem.BackNavigationIcon
import oolong.client.ui.designsystem.GlassScaffold
import oolong.client.ui.designsystem.GlassTopBar
import oolong.client.ui.designsystem.GlassTopBarTitle
import oolong.client.ui.designsystem.VerticalDivider
import oolong.client.ui.designsystem.theme.ExtendedTheme
import oolong.client.ui.designsystem.theme.Symbols
import oolong.client.ui.reply.ComposerIconButton
import oolong.client.ui.reply.EmoticonPanel
import oolong.client.ui.reply.NoticeRow
import oolong.client.ui.reply.PictureStrip
import oolong.client.ui.reply.ReplyEditor
import oolong.client.ui.reply.RowButton
import oolong.client.ui.reply.rememberImeHeight
import oolong.client.ui.reply.rememberReplyEditorState
import oolong.core.designsystem.theme.Corners
import oolong.core.designsystem.theme.PressFeedback

/** The most a title takes, in characters. */
private const val MaxTitleLength = 31

/** The most pictures a thread carries. */
private const val MaxImages = 10

/**
 * Starting a thread: an optional title, the moderators' tab to file it under when the forum has
 * any, and the content, written as a reply is (text, emoticons, pictures). Sent from the bar's
 * button; once it went through, the new thread opens in place of this page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewThreadPage(
    key: NewThreadKey,
    navigator: Navigator = LocalNavigator.current,
    viewModel: NewThreadViewModel = hiltViewModel(),
) {
    val colors = ExtendedTheme.colors
    val density = LocalDensity.current
    val settings = rememberSettings()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val editor = rememberReplyEditorState()
    var title by rememberSaveable { mutableStateOf("") }
    var tabId by rememberSaveable { mutableStateOf<Int?>(null) }
    var panel by rememberSaveable { mutableStateOf(false) }
    var showNotice by remember { mutableStateOf(settings[SettingKeys.PostOrReplyWarning]) }
    val picker = rememberLauncherForActivityResult(PickMediasContract) { uris -> viewModel.addImages(uris.map(Uri::toString)) }
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeHeight = rememberImeHeight(imeBottom, WindowInsets.imeAnimationTarget.getBottom(density))
    LaunchedEffect(imeBottom > 0) { if (imeBottom > 0) panel = false }
    BackHandler(enabled = panel) { panel = false }
    LaunchedEffect(viewModel) {
        viewModel.posted.collect { posted ->
            navigator.navigateUp()
            navigator.navigate(ThreadKey(threadId = posted.threadId, forumId = key.forumId))
        }
    }
    val canSend = !state.busy && (editor.text.isNotBlank() || state.images.isNotEmpty())
    fun send() {
        val tab = key.tabs.firstOrNull { it.id == tabId }?.let { ForumTab.Custom(it.id, it.name, CustomTabType) }
        viewModel.send(NewThread(key.forumId, key.forumName, title, editor.text.trim(), tab), key.tbs)
    }

    GlassScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            GlassTopBar(
                title = { GlassTopBarTitle(text = stringResource(R.string.title_new_thread_in, key.forumName)) },
                navigationIcon = { BackNavigationIcon(onBackPressed = { navigator.navigateUp() }) },
                actions = {
                    Text(
                        text = stringResource(if (state.busy) R.string.new_thread_sending else R.string.new_thread_send),
                        color = if (canSend) colors.accent else colors.textDisabled,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clickable(enabled = canSend, indication = PressFeedback.overlay(Corners.full), interactionSource = null) { send() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                },
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .then(if (panel) Modifier else Modifier.navigationBarsPadding().imePadding()),
        ) {
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (showNotice) {
                    NoticeRow(icon = Symbols.Warning, text = stringResource(R.string.new_thread_notice_risk)) {
                        RowButton(stringResource(R.string.reply_notice_dismiss)) {
                            showNotice = false
                            settings[SettingKeys.PostOrReplyWarning] = false
                        }
                    }
                }
                state.error?.let { error -> ErrorRow(error, viewModel, onVerify = { viewModel.captcha()?.let(navigator::navigate) }, onRetry = ::send) }
                TitleField(title = title, onTitle = { title = it.take(MaxTitleLength) }, onFocus = { panel = false })
                VerticalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                if (key.tabs.isNotEmpty()) {
                    TabChips(tabs = key.tabs, selected = tabId, onSelect = { tabId = if (tabId == it) null else it })
                }
                ReplyEditor(
                    state = editor,
                    hint = stringResource(R.string.new_thread_content_hint),
                    enabled = !state.busy,
                    onFocus = { panel = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
                if (state.images.isNotEmpty()) {
                    PictureStrip(
                        images = state.images.toImmutableList(),
                        onAdd = { picker.launch(MaxImages - state.images.size) },
                        onRemove = viewModel::removeImage,
                        onEdit = {},
                        onPlaced = { _, _ -> },
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ComposerIconButton(
                    icon = if (panel) Symbols.Keyboard else Symbols.Mood,
                    contentDescription = stringResource(if (panel) R.string.reply_show_keyboard else R.string.insert_emotions),
                    onClick = {
                        if (panel) {
                            panel = false
                            editor.showKeyboard()
                        } else {
                            editor.hideKeyboard()
                            panel = true
                        }
                    },
                )
                ComposerIconButton(
                    icon = Symbols.Image,
                    contentDescription = stringResource(R.string.insert_photo),
                    enabled = state.images.size < MaxImages,
                    onClick = { picker.launch(MaxImages - state.images.size) },
                )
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
}

/** The type of the moderators' own tabs, as the forum page lists them. */
private const val CustomTabType = 15

@Composable
private fun TitleField(title: String, onTitle: (String) -> Unit, onFocus: () -> Unit) {
    val colors = ExtendedTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (title.isEmpty()) {
                Text(text = stringResource(R.string.new_thread_title_hint), color = colors.textDisabled, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            BasicTextField(
                value = title,
                onValueChange = { onTitle(it.replace('\n', ' ')) },
                singleLine = true,
                textStyle = TextStyle(color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) onFocus() },
            )
        }
        if (title.isNotEmpty()) {
            Text(text = "${title.length}/$MaxTitleLength", color = colors.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** The moderators' tabs as chips, none chosen at first; choosing the chosen one again unchooses it. */
@Composable
private fun TabChips(tabs: List<NewThreadKey.Tab>, selected: Int?, onSelect: (Int) -> Unit) {
    val colors = ExtendedTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.new_thread_tab), color = colors.textSecondary, fontSize = 13.sp)
        tabs.forEach { tab ->
            val on = tab.id == selected
            Text(
                text = tab.name,
                fontSize = 13.sp,
                color = if (on) colors.onAccent else colors.text,
                modifier = Modifier
                    .background(if (on) colors.accent else colors.chip, Corners.full)
                    .clickable(indication = PressFeedback.overlay(Corners.full), interactionSource = null) { onSelect(tab.id) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ErrorRow(error: NewThreadError, viewModel: NewThreadViewModel, onVerify: () -> Unit, onRetry: () -> Unit) {
    val unknown = stringResource(R.string.error_unknown)
    val text = when (error) {
        is NewThreadError.Verification -> stringResource(R.string.reply_error_verification)
        is NewThreadError.Upload -> stringResource(R.string.reply_error_upload, error.message.ifEmpty { unknown })
        is NewThreadError.Send -> stringResource(R.string.reply_error_send, error.message.ifEmpty { unknown })
        NewThreadError.Unknown -> stringResource(R.string.new_thread_unknown)
    }
    NoticeRow(icon = if (error is NewThreadError.Verification) Symbols.VerifiedUser else Symbols.Warning, text = text) {
        when {
            error is NewThreadError.Verification && error.canVerify -> RowButton(stringResource(R.string.reply_verify), onVerify)
            error == NewThreadError.Unknown -> RowButton(stringResource(R.string.new_thread_retry)) {
                viewModel.dismissError()
                onRetry()
            }
        }
    }
}
