# Нихонго — японский с нуля до JLPT N4

Android-приложение для изучения японского языка: хирагана → катакана → JLPT N5 → JLPT N4.
Интерфейс на русском, полностью офлайн.

**Стек:** Kotlin · Jetpack Compose · Material 3 · MVVM + Clean Architecture · Room · DataStore · Hilt · WorkManager · kotlinx.serialization
**minSdk** 26 · **targetSdk** 36

## Сборка

```bash
./gradlew testDebugUnitTest assembleDebug
```

CI (GitHub Actions, `.github/workflows/android.yml`) на каждый push в `main` прогоняет юнит-тесты и собирает debug-APK —
его можно скачать во вкладке **Actions → последний запуск → Artifacts → nihongo-debug-apk**.

## Архитектура

```
ui/            Compose-экраны + ViewModel (MVVM), навигация, тема
  navigation/  NavHost + нижняя панель
  screens/     home, path, lesson, review, dictionary, stats, settings, about
domain/        чистый Kotlin без Android
  model/       Stage, Lesson, StudyItem, UserSettings…
  repository/  интерфейсы репозиториев
  srs/         FSRS-5 (интервальные повторения)
  usecase/     LessonUnlockPolicy, StreakCalculator
data/          реализация
  db/          Room: сущности, DAO, AppDatabase
  content/     DTO JSON-контента, ContentMapper (валидация), ContentImporter (assets → Room)
  prefs/       DataStore-настройки
  repository/  реализации интерфейсов domain
di/            Hilt-модули
util/          RomajiConverter, TimeProvider
```

Поток данных: `Room/DataStore → Repository (Flow) → ViewModel (StateFlow) → Compose`.

## Схема базы данных

Учебный контент (пересоздаётся при смене версии `assets/content/index.json`):

| Таблица | Назначение | Ключевые поля |
|---|---|---|
| `units` | Разделы внутри блока | id, stage, orderIndex, title |
| `lessons` | Уроки, повторения, экзамены | id, unitId, stage, globalOrder, kind (LESSON/REVIEW/EXAM), explanation, itemCount |
| `items` | Кана, слова, кандзи, грамматика | id, type, stage, lessonId, japanese, reading, romaji, meaning, extraJson, searchText |
| `examples` | Примеры с фуриганой | itemId, japanese, furigana (`{漢字\|かんじ}`), translation |
| `content_meta` | Версия импортированного контента | key, value |

Прогресс пользователя (импорт контента его не трогает — связь по строковым id):

| Таблица | Назначение | Ключевые поля |
|---|---|---|
| `lesson_progress` | Пройденные уроки | lessonId, completed, bestScore, completedAt |
| `review_cards` | Карточки FSRS | itemId, state, due, stability, difficulty, reps, lapses, lastReview |
| `review_logs` | История ответов (для статистики и оптимизации) | itemId, rating, stateBefore, reviewedAt, elapsedDays |
| `daily_activity` | Активность по дням (цель, стрик) | date, studySeconds, reviews, newItems, correct, answered |
| `mock_exam_results` | Пробные тесты JLPT | level, vocabulary, grammar, reading, listening, passed |

Учебный путь строго последовательный: `LessonUnlockPolicy` открывает урок, только если пройден предыдущий по `globalOrder`.

## Контент

JSON-файлы в `app/src/main/assets/content/` (`index.json` + по файлу на блок). Хирагана и катакана генерируются
скриптом `tools/generate_kana.py`. Источники и лицензии — на экране «Об источниках» в приложении.

## Этапы

- [x] 1. Структура проекта, база данных, навигация, экраны
- [ ] 2. Хирагана и катакана полностью (уроки + упражнения + SRS)
- [ ] 3. Движок уроков и упражнений, первые 10 уроков N5
- [ ] 4. Весь контент N5 и пробный тест N5
- [ ] 5. Контент N4 и пробный тест N4
- [ ] 6. Статистика, уведомления, полировка интерфейса, тесты

## Лицензии данных

- JMdict, KANJIDIC2 — © EDRDG, CC BY-SA 4.0
- KanjiVG — © Ulrich Apel, CC BY-SA 3.0
- Noto Sans JP — SIL Open Font License 1.1 (`app/src/main/assets/licenses/`)
