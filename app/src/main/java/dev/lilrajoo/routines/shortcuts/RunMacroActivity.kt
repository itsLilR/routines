package dev.lilrajoo.routines.shortcuts

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import dev.lilrajoo.routines.RoutinesApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Invisible activity behind a macro shortcut: runs the macro, shows a toast and closes straight away. */
class RunMacroActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = applicationContext as RoutinesApp
        val container = app.container
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        container.appScope.launch {
            val message = runMacroForShortcut(app, container, id)
            withContext(Dispatchers.Main) { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
        }
        finish()
    }

    companion object {
        const val EXTRA_ID = "macro_id"
    }
}
