package org.nicknero.fobulous

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.nicknero.fobulous.ui.BackupScreen
import org.nicknero.fobulous.ui.CardScreen
import org.nicknero.fobulous.ui.DeletedScreen
import org.nicknero.fobulous.ui.EditScreen
import org.nicknero.fobulous.ui.FobTheme
import org.nicknero.fobulous.ui.HomeScreen
import org.nicknero.fobulous.ui.HowItWorksScreen
import org.nicknero.fobulous.ui.WhatsNewScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent) else vm.refreshShortcuts()
        setContent {
            FobTheme { FobApp(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val id = intent?.getStringExtra(EXTRA_CARD_ID)
        if (id != null) vm.openFromShortcut(id) else vm.refreshShortcuts()
    }

    companion object {
        const val EXTRA_CARD_ID = "card_id"
    }
}

/** All the screens. Home stays drawn underneath while a card flies in or out. */
@Composable
fun FobApp(vm: AppViewModel) {
    BackHandler(enabled = vm.stack.size > 1) { vm.back() }
    val s = vm.screen
    val homeUnder = s is Screen.Show && vm.cardTransition &&
        vm.stack.getOrNull(vm.stack.lastIndex - 1) == Screen.Home
    Box(Modifier.fillMaxSize()) {
        if (s == Screen.Home || homeUnder) HomeScreen(vm)
        when (s) {
            Screen.Home -> Unit
            is Screen.Show -> CardScreen(vm, s.id)
            is Screen.Edit -> EditScreen(vm, s.id, s.draft)
            Screen.Deleted -> DeletedScreen(vm)
            Screen.HowItWorks -> HowItWorksScreen(vm)
            Screen.WhatsNew -> WhatsNewScreen(vm)
            Screen.Backup -> BackupScreen(vm)
        }
    }
}
