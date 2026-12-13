package dev.lilrajoo.routines

import android.app.Application

class RoutinesApp : Application() {
    val container by lazy { AppContainer(this) }
}
