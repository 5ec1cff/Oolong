package oolong.client.ui.newthread

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import oolong.client.arch.Actions
import oolong.client.data.error.getErrorCode
import oolong.client.data.post.CaptchaAnswer
import oolong.client.data.post.NewThread
import oolong.client.data.post.PostRepository
import oolong.client.data.post.PostResultUnknownException
import oolong.client.data.post.PostedThread
import oolong.client.navigation.CaptchaKey
import oolong.client.ui.captcha.CaptchaResults
import oolong.client.ui.captcha.inApp
import oolong.core.network.VerificationChallenge
import oolong.core.network.VerificationRequiredException
import java.util.UUID
import javax.inject.Inject

/** Why the last attempt to post did not go through, shown above what was written, which stays. */
sealed interface NewThreadError {
    /** The server wants the account verified first; with [canVerify], by a captcha done in the app. */
    data class Verification(val canVerify: Boolean) : NewThreadError

    data class Upload(val message: String) : NewThreadError

    data class Send(val code: Int, val message: String) : NewThreadError

    /** No answer came, and the thread was not found among the account's: it may be sent again. */
    data object Unknown : NewThreadError
}

@Immutable
data class NewThreadState(
    val images: ImmutableList<String> = persistentListOf(),
    /** Whether the pictures go up at their original size. */
    val originalImages: Boolean = false,
    val uploading: Boolean = false,
    val sending: Boolean = false,
    /** Looking among the account's threads for one whose sending got no answer. */
    val checking: Boolean = false,
    val error: NewThreadError? = null,
) {
    val busy: Boolean get() = uploading || sending || checking
}

/**
 * Starting a thread: uploads the pictures, then sends it once. A captcha the app can show is
 * answered and the same thread sent again; a send that got no answer is looked for among the
 * account's threads before it may be sent again, so it is not posted twice.
 */
@HiltViewModel
class NewThreadViewModel @Inject constructor(
    private val repository: PostRepository,
) : ViewModel() {
    private val actions = Actions(viewModelScope)
    private val _state = MutableStateFlow(NewThreadState())
    val state: StateFlow<NewThreadState> = _state.asStateFlow()

    private val _posted = Channel<PostedThread>(Channel.BUFFERED)

    /** The thread once it went through. */
    val posted: Flow<PostedThread> = _posted.receiveAsFlow()

    /** The thread as sent last, with its pictures in its content, and the tbs it went with. */
    private var last: Pair<NewThread, String?>? = null

    /** The captcha the last send ran into, while it waits on it. */
    private var waiting: Pair<String, VerificationChallenge.Captcha>? = null

    init {
        viewModelScope.launch {
            CaptchaResults.results.collect { passed ->
                val (request, captcha) = waiting?.takeIf { it.first == passed.request } ?: return@collect
                waiting = null
                val (thread, tbs) = last ?: return@collect
                post(thread, tbs, CaptchaAnswer(passed.vcode, captcha.vcodeMd5, captcha.vcodeType))
            }
        }
    }

    fun addImages(uris: List<String>) = _state.update { it.copy(images = (it.images + uris).toImmutableList()) }

    fun removeImage(index: Int) = _state.update { state ->
        state.copy(images = state.images.filterIndexed { i, _ -> i != index }.toImmutableList())
    }

    fun replaceImage(index: Int, uri: String) = _state.update { state ->
        state.copy(images = state.images.mapIndexed { i, old -> if (i == index) uri else old }.toImmutableList())
    }

    fun setOriginalImages(original: Boolean) = _state.update { it.copy(originalImages = original) }

    fun dismissError() = _state.update { it.copy(error = null) }

    /** The captcha the thread waits on, to open; null when it waits on none the app can show. */
    fun captcha(): CaptchaKey? = waiting?.let { (request, captcha) -> CaptchaKey(captcha.picUrl, request) }

    /** Uploads the pictures picked, if any, and sends [thread] with them, once. */
    fun send(thread: NewThread, tbs: String?) = actions.launch("send") {
        _state.update { it.copy(error = null) }
        val images = _state.value.images
        val content = if (images.isEmpty()) {
            thread.content
        } else {
            _state.update { it.copy(uploading = true) }
            val pictures = try {
                repository.uploadPictures(thread.forumName, images, original = _state.value.originalImages)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(error = NewThreadError.Upload(e.message.orEmpty())) }
                null
            } finally {
                _state.update { it.copy(uploading = false) }
            }
            pictures ?: return@launch
            listOf(thread.content, pictures.joinToString("\n")).filter { it.isNotBlank() }.joinToString("\n")
        }
        post(thread.copy(content = content), tbs, captcha = null)
    }

    private suspend fun post(thread: NewThread, tbs: String?, captcha: CaptchaAnswer?) {
        last = thread to tbs
        val since = System.currentTimeMillis() / 1000
        _state.update { it.copy(sending = true, error = null) }
        try {
            val posted = repository.startThread(thread, tbs, captcha)
            _state.update { it.copy(sending = false) }
            _posted.send(posted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: VerificationRequiredException) {
            val page = (e.challenge as? VerificationChallenge.Captcha)?.takeIf { it.inApp }
            waiting = page?.let { UUID.randomUUID().toString() to it }
            _state.update { it.copy(sending = false, error = NewThreadError.Verification(canVerify = page != null)) }
        } catch (e: PostResultUnknownException) {
            _state.update { it.copy(sending = false, checking = true) }
            val found = runCatching { repository.findPosted(thread, since) }.getOrNull()
            _state.update { it.copy(checking = false, error = if (found == null) NewThreadError.Unknown else null) }
            if (found != null) _posted.send(found)
        } catch (e: Throwable) {
            _state.update { it.copy(sending = false, error = NewThreadError.Send(e.getErrorCode(), e.message.orEmpty())) }
        }
    }
}
