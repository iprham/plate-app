package com.platelog.offline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.platelog.offline.ui.AboutScreen
import com.platelog.offline.ui.AppTheme
import com.platelog.offline.ui.ArchiveScreen
import com.platelog.offline.ui.AutoScreen
import com.platelog.offline.ui.DetailScreen
import com.platelog.offline.ui.ExportScreen
import com.platelog.offline.ui.HomeScreen
import com.platelog.offline.ui.Lang
import com.platelog.offline.ui.ManageScreen
import com.platelog.offline.ui.ManualScreen
import com.platelog.offline.ui.PreviewScreen
import com.platelog.offline.ui.SettingsScreen
import com.platelog.offline.ui.LiveCameraScreen
import com.platelog.offline.ui.VoiceScreen
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppRoot() }
    }
}

private fun resolveLang(pref: String): Lang = when (pref) {
    "fa" -> Lang.FA
    "en" -> Lang.EN
    else -> if (Locale.getDefault().language == "fa") Lang.FA else Lang.EN
}

@Composable
private fun AppRoot() {
    val vm: AppViewModel = viewModel()
    val pref by vm.language.collectAsState()
    AppTheme(lang = resolveLang(pref)) {
        AppNav(vm)
    }
}

@Composable
private fun AppNav(vm: AppViewModel) {
    val nav = rememberNavController()

    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(onNavigate = { route ->
                if (route == "auto") vm.resetAuto()
                nav.navigate(route)
            })
        }
        composable("manual") { ManualScreen(vm, onBack = { nav.popBackStack() }) }
        composable("auto") {
            AutoScreen(
                vm,
                onBack = { nav.popBackStack() },
                onCandidateChosen = { nav.navigate("preview") },
                onVoice = { nav.navigate("voice") },
                onLiveCamera = { nav.navigate("live") }
            )
        }
        composable("live") { LiveCameraScreen(vm, onBack = { nav.popBackStack() }) }
        composable("voice") { VoiceScreen(vm, onBack = { nav.popBackStack() }) }
        composable("preview") {
            PreviewScreen(
                vm,
                onBack = { nav.popBackStack() },
                onSaved = { nav.popBackStack("home", inclusive = false) }
            )
        }
        composable("archive") {
            ArchiveScreen(
                vm,
                onBack = { nav.popBackStack() },
                onOpen = { id -> nav.navigate("detail/$id") },
                onManage = { nav.navigate("manage") }
            )
        }
        composable(
            "detail/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) { entry ->
            DetailScreen(vm, entry.arguments?.getLong("id") ?: -1L, onBack = { nav.popBackStack() })
        }
        composable("export") { ExportScreen(vm, onBack = { nav.popBackStack() }) }
        composable("manage") {
            ManageScreen(vm, onBack = { nav.popBackStack() }, onExport = { nav.navigate("export") })
        }
        composable("settings") {
            SettingsScreen(vm, onBack = { nav.popBackStack() }, onManage = { nav.navigate("manage") })
        }
        composable("about") { AboutScreen(onBack = { nav.popBackStack() }) }
    }
}
