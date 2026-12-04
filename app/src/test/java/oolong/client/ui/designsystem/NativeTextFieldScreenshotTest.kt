package oolong.client.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.captureScreenshot
import oolong.client.ui.components.SearchBox
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "+w393dp-h851dp-xxhdpi")
class NativeTextFieldScreenshotTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @Test
    fun fields() = capture()

    @Test
    fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture()
    }

    private fun capture() = captureScreenshot {
        Column(Modifier.width(320.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SearchBox("", {}, placeholder = { Text("搜索帖子、吧或用户") }, modifier = Modifier.height(48.dp))
            NativeTextField("搜索中文 English 123", {}, singleLine = true)
            NativeTextField("多行内容\n第二行 English", {}, textStyle = MaterialTheme.typography.body1)
            NativeOutlinedTextField("#12abef", {})
            NativeTextField(
                TextFieldValue("图片文字\n第二行"), {},
                textStyle = TextStyle(color = Color.White, fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                outlineColor = Color.Black,
                outlineWidth = 5f,
            )
            NativeTextField(
                TextFieldValue("底色文字"), {},
                modifier = Modifier.background(Color.Blue).padding(8.dp),
                textStyle = TextStyle(color = Color.White, fontSize = 22.sp, textAlign = TextAlign.Center),
            )
        }
    }
}
