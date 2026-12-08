package oolong.client.ui.forum.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.MaterialTheme
import androidx.compose.material.ProvideTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import oolong.client.R
import oolong.client.arch.LoadState
import oolong.client.model.ForumLevel
import oolong.client.navigation.ForumLevelsKey
import oolong.client.navigation.LocalNavigator
import oolong.client.navigation.Navigator
import oolong.client.ui.components.LoadStateScreen
import oolong.client.ui.designsystem.BackNavigationIcon
import oolong.client.ui.designsystem.GlassScaffold
import oolong.client.ui.designsystem.GlassTopBar
import oolong.client.ui.designsystem.GlassTopBarTitle
import oolong.client.ui.designsystem.theme.ExtendedTheme
import oolong.client.ui.designsystem.verticalScrollUnderBar
import oolong.client.ui.thread.LevelBadge
import oolong.core.designsystem.theme.Corners

@Composable
fun ForumLevelsPage(
    key: ForumLevelsKey,
    navigator: Navigator = LocalNavigator.current,
    viewModel: ForumLevelsViewModel = hiltViewModel<ForumLevelsViewModel, ForumLevelsViewModel.Factory> { it.create(key) },
) {
    val state by viewModel.levels.state.collectAsStateWithLifecycle()
    ForumLevelsScreen(state, onRetry = viewModel.levels::retry, onBack = navigator::navigateUp)
}

@Composable
internal fun ForumLevelsScreen(
    state: LoadState<ImmutableList<ForumLevel>>,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassScaffold(
        modifier = modifier,
        topBar = {
            GlassTopBar(
                title = { GlassTopBarTitle(stringResource(R.string.title_forum_levels)) },
                navigationIcon = { BackNavigationIcon(onBackPressed = onBack) },
            )
        },
    ) { contentPadding ->
        LoadStateScreen(state, onRetry, modifier = Modifier.fillMaxSize(), isEmpty = { it.isEmpty() }) { levels ->
            Column(
                Modifier.fillMaxSize().verticalScrollUnderBar().padding(contentPadding).padding(16.dp),
            ) {
                ProvideTextStyle(MaterialTheme.typography.body2) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        // Large text can widen the table without splitting experience values across lines
                        val tableScroll = rememberScrollState()
                        Column(
                            Modifier.horizontalScroll(tableScroll, enabled = tableScroll.maxValue > 0).widthIn(min = maxWidth).width(IntrinsicSize.Max)
                                .clip(Corners.sm).background(ExtendedTheme.colors.card),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().background(ExtendedTheme.colors.chip).padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                repeat(2) {
                                    Text(
                                        stringResource(R.string.forum_level_title),
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1.2f),
                                    )
                                    Text(
                                        stringResource(R.string.forum_level_experience),
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(0.8f),
                                    )
                                }
                            }
                            // Read down the left half first, then down the right half
                            val half = (levels.size + 1) / 2
                            repeat(half) { index ->
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LevelCells(levels[index])
                                    LevelCells(levels.getOrNull(index + half))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.LevelCells(level: ForumLevel?) {
    Box(Modifier.weight(1.2f), contentAlignment = Alignment.Center) {
        if (level != null) LevelBadge(level.level, level.name)
    }
    Text(
        level?.experience?.toString().orEmpty(),
        textAlign = TextAlign.Center,
        color = ExtendedTheme.colors.text,
        modifier = Modifier.weight(0.8f),
    )
}
