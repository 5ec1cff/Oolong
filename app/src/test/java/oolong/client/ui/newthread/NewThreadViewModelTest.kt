package oolong.client.ui.newthread

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import oolong.client.data.post.NewThread
import oolong.client.data.post.PostRepository
import oolong.client.data.post.PostResultUnknownException
import oolong.client.data.post.PostedThread
import oolong.client.testing.MainDispatcherRule
import org.junit.Rule
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class NewThreadViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = mockk<PostRepository>()
    private val thread = NewThread(52, "测试", "标题", "正文")

    @Test
    fun `a thread that got no answer but went through is opened, not sent again`() = runTest {
        coEvery { repository.startThread(thread, null, null) } throws PostResultUnknownException(IOException())
        coEvery { repository.findPosted(thread, any()) } returns PostedThread(300, 0)
        val viewModel = NewThreadViewModel(repository)

        viewModel.send(thread, tbs = null)
        runCurrent()

        assertEquals(PostedThread(300, 0), viewModel.posted.first())
        coVerify(exactly = 1) { repository.startThread(any(), any(), any()) }
        assertEquals(null, viewModel.state.value.error)
    }

    @Test
    fun `a thread that got no answer and is not found may be sent again`() = runTest {
        coEvery { repository.startThread(thread, null, null) } throws PostResultUnknownException(IOException())
        coEvery { repository.findPosted(thread, any()) } returns null
        val viewModel = NewThreadViewModel(repository)

        viewModel.send(thread, tbs = null)
        runCurrent()

        assertEquals(NewThreadError.Unknown, viewModel.state.value.error)
        assertEquals(false, viewModel.state.value.busy)
        coVerify(exactly = 1) { repository.startThread(any(), any(), any()) }
    }
}
