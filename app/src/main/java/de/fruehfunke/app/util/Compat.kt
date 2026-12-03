package de.fruehfunke.app.util

import android.content.Intent
import android.net.Uri
import android.os.Build

/** Kleine Helfer, damit dieselbe Codebasis auch auf alten Geräten (ab Android 8.0) läuft. */
object Compat {
    fun uriExtra(intent: Intent, name: String): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(name, Uri::class.java)
        else @Suppress("DEPRECATION") (intent.getParcelableExtra(name) as? Uri)
}
