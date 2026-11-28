package com.nihongo.app.ui.screens.review

import androidx.compose.runtime.Composable
import com.nihongo.app.ui.components.ComingSoon
import com.nihongo.app.ui.components.NihongoScaffold

@Composable
fun ReviewScreen(onBack: () -> Unit) {
    NihongoScaffold(title = "Повторение", onBack = onBack) { modifier ->
        ComingSoon(
            kanji = "復習",
            title = "Интервальные повторения",
            text = "Алгоритм FSRS уже есть в приложении. Экран повторений с оценками " +
                "«Не помню / Трудно / Хорошо / Легко» появится на этапе 2.",
            modifier = modifier,
        )
    }
}
