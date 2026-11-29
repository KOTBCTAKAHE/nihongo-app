package com.nihongo.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nihongo.app.ui.screens.about.AboutScreen
import com.nihongo.app.ui.screens.achievements.AchievementsScreen
import com.nihongo.app.ui.screens.dictionary.DictionaryScreen
import com.nihongo.app.ui.screens.exam.ExamScreen
import com.nihongo.app.ui.screens.home.HomeScreen
import com.nihongo.app.ui.screens.lesson.LessonScreen
import com.nihongo.app.ui.screens.path.PathScreen
import com.nihongo.app.ui.screens.review.ReviewScreen
import com.nihongo.app.ui.screens.settings.SettingsScreen
import com.nihongo.app.ui.screens.stats.StatsScreen

object Routes {
    const val HOME = "home"
    const val PATH = "path"
    const val DICTIONARY = "dictionary"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val REVIEW = "review"
    const val ABOUT = "about"
    const val ACHIEVEMENTS = "achievements"
    const val GAMES = "games"
    const val LEAGUE = "league"
    const val PROFILE = "profile"
    const val ALBUM = "album"
    const val LIGHTNING = "lightning"
    const val PAIRS = "pairs"
    const val CATCH = "catch"
    const val LESSON = "lesson/{lessonId}"
    const val EXAM = "exam/{lessonId}"
    fun lesson(id: String) = "lesson/$id"
    fun exam(id: String) = "exam/$id"
}

private data class TopDestination(val route: String, val label: String, val emoji: String)

private val topDestinations = listOf(
    TopDestination(Routes.HOME, "Главная", "🏠"),
    TopDestination(Routes.PATH, "Путь", "🗺️"),
    TopDestination(Routes.GAMES, "Игры", "🎮"),
    TopDestination(Routes.LEAGUE, "Лига", "🏆"),
    TopDestination(Routes.PROFILE, "Профиль", "🍙"),
)

@Composable
fun NihongoNavHost(navController: NavHostController = rememberNavController()) {
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = topDestinations.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer) {
                    topDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route
                        val scale by androidx.compose.animation.core.animateFloatAsState(if (selected) 1.25f else 1f, label = "nav")
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateTopLevel(dest.route) },
                            icon = {
                                Text(dest.emoji, fontSize = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp),
                                    modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
                            },
                            label = { Text(dest.label, style = androidx.compose.material3.MaterialTheme.typography.labelMedium) },
                            colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenLesson = { navController.navigate(Routes.lesson(it)) },
                    onOpenReview = { navController.navigate(Routes.REVIEW) },
                    onOpenPath = { navController.navigateTopLevel(Routes.PATH) },
                    onOpenAchievements = { navController.navigate(Routes.ACHIEVEMENTS) },
                )
            }
            composable(Routes.PATH) {
                PathScreen(onOpenLesson = { navController.navigate(Routes.lesson(it)) }, onOpenReview = { navController.navigate(Routes.REVIEW) })
            }
            composable(Routes.DICTIONARY) { DictionaryScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.GAMES) { com.nihongo.app.ui.screens.games.GamesScreen(onOpen = { navController.navigate(it) }) }
            composable(Routes.LIGHTNING) { com.nihongo.app.ui.screens.games.LightningScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.PAIRS) { com.nihongo.app.ui.screens.games.PairsScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.CATCH) { com.nihongo.app.ui.screens.games.CatchScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.ALBUM) { com.nihongo.app.ui.screens.games.KanjiAlbumScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.LEAGUE) { com.nihongo.app.ui.screens.league.LeagueScreen() }
            composable(Routes.PROFILE) {
                com.nihongo.app.ui.screens.profile.ProfileScreen(
                    onOpenStats = { navController.navigate(Routes.STATS) },
                    onOpenAchievements = { navController.navigate(Routes.ACHIEVEMENTS) },
                    onOpenDictionary = { navController.navigate(Routes.DICTIONARY) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenAlbum = { navController.navigate(Routes.ALBUM) },
                )
            }
            composable(Routes.STATS) { StatsScreen(onOpenAchievements = { navController.navigate(Routes.ACHIEVEMENTS) }, onBack = { navController.popBackStack() }) }
            composable(Routes.ACHIEVEMENTS) { AchievementsScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.SETTINGS) {
                SettingsScreen(onOpenAbout = { navController.navigate(Routes.ABOUT) }, onBack = { navController.popBackStack() })
            }
            composable(Routes.REVIEW) { ReviewScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.ABOUT) { AboutScreen(onBack = { navController.popBackStack() }) }
            composable(
                Routes.LESSON,
                arguments = listOf(navArgument("lessonId") { type = NavType.StringType }),
            ) {
                LessonScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExam = { id ->
                        navController.navigate(Routes.exam(id)) { popUpTo(Routes.LESSON) { inclusive = true } }
                    },
                )
            }
            composable(
                Routes.EXAM,
                arguments = listOf(navArgument("lessonId") { type = NavType.StringType }),
            ) {
                ExamScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
