package oolong.client.ui.user

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import oolong.client.model.ForumSummary
import oolong.client.model.UserProfile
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
class UserModeratorScreenshotTest {
    @get:Rule
    val legacyApp = LegacyAppRule()

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun single() = capture(ModeratorProfileTestData.single)

    @Test
    fun multiple() = capture(ModeratorProfileTestData.multiple)

    @Test
    fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture(ModeratorProfileTestData.multiple)
    }

    private fun capture(user: UserProfile) = captureScreenshot {
        Box(Modifier.width(360.dp)) {
            UserProfileHeader(user, isSelf = false, onButton = null, onCopyId = {}, docking = false)
        }
    }
}

internal object ModeratorProfileTestData {
    val single = UserProfile(
        id = 6_955_042_885, name = "油条配艇仔粥", nameShow = "油条什么时候配艇仔粥", portrait = "", tiebaUid = "5497788438",
        bazhuTitle = "明日方舟重岳大...吧吧主", moderatedForums = persistentListOf(ForumSummary(28_217_374, "明日方舟重岳大哥", "")),
    )
    val multiple = UserProfile(
        id = 3_891_983_710, name = "经济帝国主义者", nameShow = "笑傲江湖2333", portrait = "", tiebaUid = "298582515",
        bazhuTitle = "千早爱音抗压吧/mygo千早爱...吧吧主",
        moderatedForums = persistentListOf(ForumSummary(28_168_335, "千早爱音抗压", ""), ForumSummary(28_169_523, "mygo千早爱音抗压", "")),
    )
}
