package oolong.client.ui.thread

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.ProvideTextStyle
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import oolong.client.testing.LegacyAppRule
import oolong.client.testing.captureScreenshot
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
class LevelBadgeScreenshotTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun levels() = capture()

    @Test
    fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture()
    }

    private fun capture() {
        captureScreenshot {
            Column(Modifier.width(320.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ProvideTextStyle(MaterialTheme.typography.subtitle1.copy(fontSize = 15.sp)) {
                    for ((level, name) in listOf(3 to "下士", 8 to "高级粉丝", 12 to "荣耀元老", 18 to "名扬四海", 12 to "")) {
                        UserNameText(AnnotatedString("贴吧用户"), level, userLevelName = name)
                    }
                    UserNameText(AnnotatedString("这是一个很长的用户名"), 12, isLz = true, userLevelName = "荣耀元老")
                }
            }
        }
    }
}
