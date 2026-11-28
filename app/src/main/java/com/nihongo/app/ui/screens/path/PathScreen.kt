package com.nihongo.app.ui.screens.path

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nihongo.app.domain.model.CourseUnit
import com.nihongo.app.domain.model.LessonKind
import com.nihongo.app.domain.model.LessonState
import com.nihongo.app.domain.model.LessonWithState
import com.nihongo.app.domain.model.Stage
import com.nihongo.app.domain.repository.CurriculumRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.components.SectionCard
import com.nihongo.app.ui.theme.JpText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class PathViewModel @Inject constructor(curriculum: CurriculumRepository) : ViewModel() {
    val units: StateFlow<Map<Stage, List<CourseUnit>>> = curriculum.observeUnits()
        .map { list -> list.groupBy { it.stage }.toSortedMap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

@Composable
fun PathScreen(onOpenLesson: (String) -> Unit, viewModel: PathViewModel = hiltViewModel()) {
    val byStage by viewModel.units.collectAsStateWithLifecycle()

    NihongoScaffold(title = "Учебный путь") { modifier ->
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            byStage.forEach { (stage, units) ->
                item(key = "stage_${stage.name}") {
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                        Text(stage.titleRu, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        Text(stage.shortRu, style = JpText.title(), color = MaterialTheme.colorScheme.secondary)
                    }
                }
                items(units, key = { it.id }) { unit -> UnitCard(unit, onOpenLesson) }
            }
        }
    }
}

@Composable
private fun UnitCard(unit: CourseUnit, onOpenLesson: (String) -> Unit) {
    SectionCard {
        Text(unit.title, style = MaterialTheme.typography.titleMedium)
        if (unit.description.isNotBlank()) {
            Text(unit.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (unit.lessons.isEmpty()) {
            Text("Уроки появятся в следующих обновлениях", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        } else {
            Text(
                "Пройдено ${unit.completedCount} из ${unit.lessons.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Column {
                unit.lessons.forEachIndexed { i, l ->
                    if (i > 0) HorizontalDivider()
                    LessonRow(l, onOpenLesson)
                }
            }
        }
    }
}

@Composable
private fun LessonRow(item: LessonWithState, onOpenLesson: (String) -> Unit) {
    val enabled = item.state != LessonState.LOCKED
    val color = when (item.state) {
        LessonState.LOCKED -> MaterialTheme.colorScheme.outline
        LessonState.AVAILABLE -> MaterialTheme.colorScheme.secondary
        LessonState.COMPLETED -> MaterialTheme.colorScheme.tertiary
    }
    val icon = when {
        item.state == LessonState.LOCKED -> Icons.Filled.Lock
        item.state == LessonState.COMPLETED -> Icons.Filled.CheckCircle
        item.lesson.kind == LessonKind.EXAM -> Icons.Filled.Star
        else -> Icons.Filled.PlayArrow
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onOpenLesson(item.lesson.id) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.lesson.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            )
            val subtitle = when (item.lesson.kind) {
                LessonKind.EXAM -> "Пробный тест"
                LessonKind.REVIEW -> "Повторение блока"
                LessonKind.READING -> "Чтение · ${item.lesson.itemCount} вопросов"
                LessonKind.LESSON -> "${item.lesson.itemCount} новых элементов"
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item.bestScore?.let { Text("$it%", style = MaterialTheme.typography.labelLarge, color = color) }
    }
}
