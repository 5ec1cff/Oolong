package oolong.client.ui.newthread

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableList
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
import oolong.client.ui.designsystem.Button
import oolong.client.ui.designsystem.ConfirmDialog
import oolong.client.ui.designsystem.GlassScaffold
import oolong.client.ui.designsystem.GlassTopBar
import oolong.client.ui.designsystem.VerticalDivider
import oolong.client.ui.designsystem.WavyLoader
import oolong.client.ui.designsystem.choiceMenuItems
import oolong.client.ui.designsystem.clickMenu
import oolong.client.ui.designsystem.floatingGlass
import oolong.client.ui.designsystem.rememberDialogState
import oolong.client.ui.designsystem.theme.ExtendedTheme
import oolong.client.ui.designsystem.theme.Symbols
import oolong.client.ui.designsystem.verticalScrollUnderBar
import oolong.client.ui.editor.EditRequest
import oolong.client.ui.editor.EditorPlace
import oolong.client.ui.editor.LocalImageEditor
import oolong.client.ui.reply.ComposerIconButton
import oolong.client.ui.reply.EmoticonPanel
import oolong.client.ui.reply.NoticeRow
import oolong.client.ui.reply.PanelButton
import oolong.client.ui.reply.ReplyEditor
import oolong.client.ui.reply.RowButton
import oolong.client.ui.reply.ToggleChip
import oolong.client.ui.reply.rememberImeHeight
import oolong.client.ui.reply.rememberReplyEditorState
import oolong.core.designsystem.theme.Corners
import oolong.core.designsystem.theme.PressFeedback
import oolong.core.designsystem.theme.Radius
import java.io.File
import java.util.UUID

/** The most a title takes, in characters. */
private const val MaxTitleLength = 31

/** The title's length shows once this few characters are left. */
private const val TitleCountFrom = 10

/** The most pictures a thread carries. */
private const val MaxImages = 10

/**
 * Starting a thread, on paper like the thread it becomes: an optional title, the moderators' tab
 * to file it under when the forum has any, the content as a reply is written (text, emoticons,
 * pictures in a grid), and the tools on glass over the keyboard or the emoticons. Sent from the
 * bar's button; once it went through, the new thread opens in place of this page. Leaving with
 * something written asks first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewThreadPage(
    key: NewThreadKey,
    navigator: Navigator = LocalNavigator.current,
    viewModel: NewThreadViewModel = hiltViewModel(),
) {
    val colors = ExtendedTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val settings = rememberSettings()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val editor = rememberReplyEditorState()
    var title by rememberSaveable { mutableStateOf("") }
    var tabId by rememberSaveable { mutableStateOf<Int?>(null) }
    var panel by rememberSaveable { mutableStateOf(false) }
    var showNotice by remember { mutableStateOf(settings[SettingKeys.PostOrReplyWarning]) }
    val discardDialog = rememberDialogState()
    val picker = rememberLauncherForActivityResult(PickMediasContract) { uris -> viewModel.addImages(uris.map(Uri::toString)) }
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeHeight = rememberImeHeight(imeBottom, WindowInsets.imeAnimationTarget.getBottom(density))
    // The keyboard coming up, as when a field is tapped, takes the panel's place
    LaunchedEffect(imeBottom > 0) { if (imeBottom > 0) panel = false }
    LaunchedEffect(viewModel) {
        viewModel.posted.collect { posted ->
            navigator.navigateUp()
            navigator.navigate(ThreadKey(threadId = posted.threadId, forumId = key.forumId))
        }
    }
    val written = title.isNotBlank() || editor.text.isNotBlank() || state.images.isNotEmpty()
    val canSend = !state.busy && (editor.text.isNotBlank() || state.images.isNotEmpty())
    fun leave() {
        if (written) discardDialog.show() else navigator.navigateUp()
    }
    BackHandler(enabled = panel) { panel = false }
    BackHandler(enabled = !panel && written) { leave() }
    fun send() {
        panel = false
        editor.hideKeyboard()
        val tab = key.tabs.firstOrNull { it.id == tabId }?.let { ForumTab.Custom(it.id, it.name, CustomTabType) }
        viewModel.send(NewThread(key.forumId, key.forumName, title, editor.text.trim(), tab), key.tbs)
    }

    // Out of a picture's thumbnail into the editor, and back into the same place
    val thumbnails = remember { mutableStateMapOf<Int, Rect>() }
    val imageEditor = LocalImageEditor.current
    fun editImage(index: Int) {
        val source = state.images.getOrNull(index) ?: return
        imageEditor ?: return
        val output = File(context.cacheDir, "edited/${UUID.randomUUID()}.jpg")
        val place = { thumbnails[index]?.let { EditorPlace(it, Radius.sm) } }
        imageEditor.open(EditRequest(source.toUri(), output), from = place, back = { place() }) { edited ->
            if (edited) viewModel.replaceImage(index, Uri.fromFile(output).toString())
        }
    }

    ConfirmDialog(
        dialogState = discardDialog,
        onConfirm = { navigator.navigateUp() },
        confirmText = stringResource(R.string.editor_discard),
        cancelText = stringResource(R.string.editor_keep_editing),
    ) {
        Text(text = stringResource(R.string.new_thread_discard_title))
    }
    GlassScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            GlassTopBar(
                title = { BarTitle(forumName = key.forumName) },
                navigationIcon = {
                    IconButton(onClick = ::leave) {
                        Icon(imageVector = Symbols.Close, contentDescription = stringResource(R.string.btn_close))
                    }
                },
                actionsInCapsule = false,
                actions = { PublishButton(busy = state.busy, enabled = canSend, onClick = ::send) },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (panel) Modifier else Modifier.navigationBarsPadding().imePadding()),
            ) {
                ToolBar(
                    panel = panel,
                    enabled = !state.busy,
                    images = state.images.size,
                    original = state.originalImages,
                    onPanel = {
                        if (panel) {
                            panel = false
                            editor.showKeyboard()
                        } else {
                            editor.hideKeyboard()
                            panel = true
                        }
                    },
                    onPick = { picker.launch(MaxImages - state.images.size) },
                    onOriginal = viewModel::setOriginalImages,
                )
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
        },
        modifier = Modifier.fillMaxSize(),
    ) { padding ->
        // Locked and faded while it goes, so what is sent is what shows
        val faded by animateFloatAsState(if (state.busy) 0.5f else 1f, label = "newThreadBusy")
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScrollUnderBar()
                .padding(padding)
                .padding(bottom = 16.dp),
        ) {
            if (showNotice) {
                NoticeRow(icon = Symbols.Warning, text = stringResource(R.string.new_thread_notice_risk)) {
                    RowButton(stringResource(R.string.reply_notice_dismiss)) {
                        showNotice = false
                        settings[SettingKeys.PostOrReplyWarning] = false
                    }
                }
            }
            state.error?.let { error -> ErrorRow(error, viewModel, onVerify = { viewModel.captcha()?.let(navigator::navigate) }, onRetry = ::send) }
            Column(modifier = Modifier.alpha(faded)) {
                TitleField(title = title, enabled = !state.busy, onTitle = { title = it.take(MaxTitleLength) }, onFocus = { panel = false })
                if (key.tabs.isNotEmpty()) {
                    TabSelector(tabs = key.tabs, selected = tabId, enabled = !state.busy, onSelect = { tabId = it })
                }
                VerticalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                ReplyEditor(
                    state = editor,
                    hint = stringResource(R.string.new_thread_content_hint),
                    enabled = !state.busy,
                    onFocus = { panel = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (state.images.isNotEmpty()) {
                    PictureGrid(
                        images = state.images,
                        enabled = !state.busy,
                        onAdd = { picker.launch(MaxImages - state.images.size) },
                        onRemove = viewModel::removeImage,
                        onEdit = ::editImage,
                        onPlaced = { index, bounds -> thumbnails[index] = bounds },
                    )
                }
            }
        }
    }
}

/** The type of the moderators' own tabs, as the forum page lists them. */
private const val CustomTabType = 15

/** 「发帖」, and under it the forum the thread goes to. */
@Composable
private fun BarTitle(forumName: String) {
    Column {
        Text(text = stringResource(R.string.title_new_thread), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = stringResource(R.string.title_forum, forumName),
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Normal,
            color = ExtendedTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The bar's primary button: muted with nothing to post, and the app's loader while it goes. */
@Composable
private fun PublishButton(busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = ExtendedTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        minHeight = 34.dp,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        modifier = Modifier.padding(end = 4.dp),
    ) {
        if (busy) {
            WavyLoader(color = colors.onEmphasis, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.size(6.dp))
        }
        Text(text = stringResource(if (busy) R.string.new_thread_sending else R.string.new_thread_send))
    }
}

@Composable
private fun TitleField(title: String, enabled: Boolean, onTitle: (String) -> Unit, onFocus: () -> Unit) {
    val colors = ExtendedTheme.colors
    val style = TextStyle(color = colors.text, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (title.isEmpty()) {
                Text(text = stringResource(R.string.new_thread_title_hint), style = style.copy(color = colors.textDisabled))
            }
            BasicTextField(
                value = title,
                onValueChange = { onTitle(it.replace('\n', ' ')) },
                enabled = enabled,
                singleLine = true,
                textStyle = style,
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) onFocus() },
            )
        }
        // Only near the limit, where it matters
        if (MaxTitleLength - title.length <= TitleCountFrom) {
            Text(text = "${title.length}/$MaxTitleLength", color = colors.textSecondary, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** The tab chosen, or 「分区」 for none, opening the tabs as a menu in place. */
@Composable
private fun TabSelector(tabs: List<NewThreadKey.Tab>, selected: Int?, enabled: Boolean, onSelect: (Int?) -> Unit) {
    val colors = ExtendedTheme.colors
    val none = stringResource(R.string.new_thread_no_tab)
    val chosen = tabs.firstOrNull { it.id == selected }
    Row(
        modifier = Modifier
            .padding(start = 16.dp, top = 2.dp, bottom = 6.dp)
            .height(28.dp)
            .clip(Corners.full)
            .background(colors.chip)
            .clickMenu(
                items = { choiceMenuItems(listOf<Pair<Int?, String>>(null to none) + tabs.map { it.id to it.name }, selected, onSelect) },
                enabled = enabled,
                indication = PressFeedback.overlay(Corners.full),
            )
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = "#", fontSize = 12.5.sp, color = colors.textSecondary)
        Text(
            text = chosen?.name ?: stringResource(R.string.new_thread_tab),
            fontSize = 12.5.sp,
            fontWeight = if (chosen != null) FontWeight.SemiBold else FontWeight.Normal,
            color = if (chosen != null) colors.text else colors.textSecondary,
        )
        Icon(imageVector = Symbols.UnfoldMore, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
    }
}

/** The pictures three to a row, each removable and opening the editor; the add tile after them while there is room. */
@Composable
private fun PictureGrid(
    images: ImmutableList<String>,
    enabled: Boolean,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    onPlaced: (index: Int, bounds: Rect) -> Unit,
) {
    val colors = ExtendedTheme.colors
    // The pictures' indices, then the add tile's place while there is room
    val cells: List<Int> = images.indices.toList() + if (images.size < MaxImages) listOf(AddTile) else emptyList()
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        cells.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { index ->
                    val cell = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .clip(Corners.sm)
                        .background(colors.chip)
                    if (index == AddTile) {
                        Box(
                            modifier = cell.clickable(
                                interactionSource = null,
                                indication = PressFeedback.overlay(Corners.sm),
                                enabled = enabled,
                                role = Role.Button,
                                onClick = onAdd,
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(imageVector = Symbols.Add, contentDescription = stringResource(R.string.desc_add_image), tint = colors.textSecondary)
                            Text(
                                text = "${images.size}/$MaxImages",
                                fontSize = 10.5.sp,
                                color = colors.textDisabled,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                            )
                        }
                    } else {
                        Box(modifier = cell) {
                            AsyncImage(
                                model = images[index],
                                contentDescription = stringResource(R.string.desc_image),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onGloballyPositioned { onPlaced(index, it.boundsInWindow()) }
                                    .clickable(enabled = enabled, role = Role.Button) { onEdit(index) },
                            )
                            // Taken in a larger corner than the mark shows, to be easy to hit
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(36.dp)
                                    .clickable(enabled = enabled, role = Role.Button) { onRemove(index) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Symbols.Close,
                                        contentDescription = stringResource(R.string.desc_remove_image),
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                // A short last row keeps its cells the size of the others
                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/** The add tile's place among the pictures' indices. */
private const val AddTile = -1

/** The tools on glass over the keyboard or the emoticons: emoticons, pictures, and with pictures the original-size choice. */
@Composable
private fun ToolBar(
    panel: Boolean,
    enabled: Boolean,
    images: Int,
    original: Boolean,
    onPanel: () -> Unit,
    onPick: () -> Unit,
    onOriginal: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp)
            .fillMaxWidth()
            .height(44.dp)
            .floatingGlass(Corners.full, barButton = false)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PanelButton(shown = panel, onClick = onPanel)
        ComposerIconButton(
            icon = Symbols.Image,
            contentDescription = stringResource(R.string.insert_photo),
            enabled = enabled && images < MaxImages,
            onClick = onPick,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (images > 0) {
            ToggleChip(
                text = stringResource(R.string.origin_image),
                icon = Symbols.Hd,
                checked = original,
                onCheckedChange = onOriginal,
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
