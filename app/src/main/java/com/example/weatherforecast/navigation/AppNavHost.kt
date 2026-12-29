package com.example.weatherforecast.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.weatherforecast.ui.detail.DetailScreen
import com.example.weatherforecast.ui.edit.EditScreen
import com.example.weatherforecast.ui.list.ListScreen
import com.example.weatherforecast.ui.search.SearchScreen

/**
 * 单 Activity + Navigation Compose：返回栈是 list → detail → edit，
 * 保存/取消后回退，详情靠 Flow 自动刷新。
 */
@Composable
fun AppNavHost(navController: NavHostController = rememberNavController()) {

    NavHost(navController = navController, startDestination = Routes.LIST) {

        composable(Routes.LIST) {
            ListScreen(
                onCreate = { navController.navigate(Routes.edit()) },
                onOpenDiary = { id -> navController.navigate(Routes.detail(id)) },
                onOpenSearch = { navController.navigate(Routes.SEARCH) }
            )
        }

        composable(Routes.SEARCH) {
            SearchScreen(
                onBack = { navController.popBackStack() },
                onOpenDiary = { id -> navController.navigate(Routes.detail(id)) }
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong(Routes.ARG_ID) ?: 0L
            DetailScreen(
                diaryId = id,
                onBack = { navController.popBackStack() },
                onEdit = { editId -> navController.navigate(Routes.edit(editId)) },
                onDeleted = { navController.popBackStack(Routes.LIST, inclusive = false) }
            )
        }

        composable(
            route = Routes.EDIT,
            arguments = listOf(
                navArgument(Routes.ARG_ID) {
                    type = NavType.LongType
                    defaultValue = Routes.NEW_ID
                }
            )
        ) { entry ->
            val rawId = entry.arguments?.getLong(Routes.ARG_ID) ?: Routes.NEW_ID
            EditScreen(
                diaryId = rawId.takeIf { it > 0L },
                onDone = { navController.popBackStack() }
            )
        }
    }
}
