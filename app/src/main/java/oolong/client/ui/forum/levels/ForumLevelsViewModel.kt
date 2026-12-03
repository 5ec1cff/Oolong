package oolong.client.ui.forum.levels

import androidx.lifecycle.ViewModel
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import oolong.client.arch.loadable
import oolong.client.data.forum.ForumRepository
import oolong.client.navigation.ForumLevelsKey

@HiltViewModel(assistedFactory = ForumLevelsViewModel.Factory::class)
class ForumLevelsViewModel @AssistedInject constructor(
    @Assisted key: ForumLevelsKey,
    repository: ForumRepository,
) : ViewModel() {
    val levels = loadable { repository.levels(key.forumId) }

    @AssistedFactory
    interface Factory {
        fun create(key: ForumLevelsKey): ForumLevelsViewModel
    }
}
