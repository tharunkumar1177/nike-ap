// SettingsActivity.kt: separate full-screen window for all PadLink settings.
package dev.padlink

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dev.padlink.ui.MainViewModel
import dev.padlink.ui.SettingsScreen
import dev.padlink.ui.theme.PadLinkTheme

/** Hosts the settings page; system back and the app bar arrow both close it. */
class SettingsActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    /** Sets up the edge-to-edge window and shows the settings page on the requested tab. */
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val tab = intent.getIntExtra(EXTRA_TAB, 0)
        setContent {
            PadLinkTheme {
                SettingsScreen(viewModel = viewModel, initialTab = tab, onBack = ::finish)
            }
        }
    }

    companion object {
        private const val EXTRA_TAB = "tab"

        /** Opens settings on [tab] (0 Mouse, 1 Pen, 2 Connection, 3 Display). */
        fun start(context: Context, tab: Int = 0) {
            context.startActivity(Intent(context, SettingsActivity::class.java).putExtra(EXTRA_TAB, tab))
        }
    }
}
