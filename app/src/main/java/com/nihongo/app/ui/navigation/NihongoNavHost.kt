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
    const val LESSON = "lesson/{lessonId}"
    const val EXAM = "exam/{lessonId}"
    fun lesson(id: String) = "lesson/$id"
    fun exam(id: String) = "exam/$id"
}

private data class TopDestination(val route: String, val label: String, val icon: ImageVector)

private val topDestinations = listOf(
    TopDestination(Routes.HOME, "Главная", Icons.Filled.Home),
    TopDestination(Routes.PATH, "Путь", Icons.AutoMirrored.Filled.List),
    TopDestination(Routes.DICTIONARY, "Словарь", Icons.Filled.Search),
    TopDestination(Routes.STATS, "Прогресс", Icons.Filled.Star),
    TopDestination(Routes.SETTINGS, "Настройки", Icons.Filled.Settings),
)

@Composable
fun NihongoNavHost(navController: NavHostController = rememberNavController()) {
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = topDestinations.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topDestinations.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = { navController.navigateTopLevel(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(dest.label) },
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
                PathScreen(onOpenLesson = { navController.navigate(Routes.lesson(it)) })
            }
            composable(Routes.DICTIONARY) { DictionaryScreen() }
            composable(Routes.STATS) { StatsScreen(onOpenAchievements = { navController.navigate(Routes.ACHIEVEMENTS) }) }
            composable(Routes.ACHIEVEMENTS) { AchievementsScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.SETTINGS) {
                SettingsScreen(onOpenAbout = { navController.navigate(Routes.ABOUT) })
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
