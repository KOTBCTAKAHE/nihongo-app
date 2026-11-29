package com.nihongo.app.ui.screens.dictionary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.nihongo.app.domain.repository.StudyRepository
import com.nihongo.app.ui.screens.lesson.ItemCard
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.nihongo.app.domain.model.ItemType
import com.nihongo.app.domain.model.StudyItem
import com.nihongo.app.domain.repository.DictionaryRepository
import com.nihongo.app.ui.components.NihongoScaffold
import com.nihongo.app.ui.theme.JpText
import com.nihongo.app.util.RomajiConverter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class DictionaryViewModel @Inject constructor(
    private val repository: DictionaryRepository,
    private val study: StudyRepository,
) : ViewModel() {

    val selected = MutableStateFlow<StudyItem?>(null)

    fun open(id: String) {
        viewModelScope.launch { selected.value = study.itemDetails(id) }
    }

    fun close() {
        selected.value = null
    }

    val query = MutableStateFlow("")
    val onlyLearned = MutableStateFlow(false)

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val results: StateFlow<List<StudyItem>> =
        combine(query.debounce(200), onlyLearned) { q, learned -> q.trim() to learned }
            .flatMapLatest { (q, learned) ->
                if (q.isEmpty() && !learned) {
                    flowOf(emptyList())
                } else {
                    // Ищем и по исходной строке, и по её кана-версии (ромадзи → кана).
                    val kana = RomajiConverter.toHiragana(q)
                    if (kana != q && kana.isNotEmpty() && RomajiConverter.isAllKana(kana)) {
                        combine(repository.search(q, learned), repository.search(kana, learned)) { a, b ->
                            (a + b).distinctBy { it.id }
                        }
                    } else {
                        repository.search(q, learned)
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totals: StateFlow<Map<ItemType, Int>> =
        combine(ItemType.entries.map { t -> repository.observeTotalCount(t).map { t to it } }) { pairs -> pairs.toMap() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

@Composable
fun DictionaryScreen(onBack: (() -> Unit)? = null, viewModel: DictionaryViewModel = hiltViewModel()) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val onlyLearned by viewModel.onlyLearned.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val totals by viewModel.totals.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()

    selected?.let { item ->
        AlertDialog(
            onDismissRequest = viewModel::close,
            confirmButton = { TextButton(onClick = viewModel::close) { Text("Закрыть") } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ItemCard(item, showRomaji = true)
                }
            },
        )
    }

    NihongoScaffold(title = "Словарь", onBack = onBack) { modifier ->
        Column(modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Кана, кандзи, ромадзи или по-русски") },
            )
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = onlyLearned,
                    onClick = { viewModel.onlyLearned.value = !onlyLearned },
                    label = { Text("Только изученное") },
                )
                AssistChip(onClick = {}, label = { Text("Всего: ${totals.values.sum()}") })
            }
            if (results.isEmpty()) {
                Text(
                    if (query.isBlank()) "Введите запрос: например, «a», «か» или «вода»." else "Ничего не найдено",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                items(results, key = { it.id }) { item ->
                    DictionaryRow(item, onClick = { viewModel.open(item.id) })
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun DictionaryRow(item: StudyItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(item.japanese, style = JpText.title(), modifier = Modifier.widthIn(min = 56.dp, max = 140.dp))
        Column(Modifier.weight(1f)) {
            val sub = listOf(item.reading, item.romaji).filter { it.isNotBlank() && it != item.japanese }.joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = JpText.small(), color = MaterialTheme.colorScheme.secondary)
            if (item.meaning.isNotBlank()) Text(item.meaning, style = MaterialTheme.typography.bodyMedium)
        }
        if (item.learned) Text("✓", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.titleMedium)
    }
}
