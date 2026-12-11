package id.aminahjaya.cms.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The logged-in admin. Observable from Compose: clearing it returns the app to the login screen. */
class Session(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    var token: String? by mutableStateOf(prefs.getString(KEY_TOKEN, null))
        private set
    var user: AdminUser? by mutableStateOf(
        prefs.getString(KEY_NAME, null)?.let { AdminUser(it, prefs.getString(KEY_EMAIL, "").orEmpty()) }
    )
        private set
    /** Why the last session ended, shown once on the login screen. */
    var endedReason: String? by mutableStateOf(null)

    fun start(token: String, user: AdminUser) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_NAME, user.name)
            .putString(KEY_EMAIL, user.email)
            .apply()
        this.token = token
        this.user = user
        endedReason = null
    }

    fun end(reason: String? = null) {
        prefs.edit().clear().apply()
        token = null
        user = null
        endedReason = reason
    }

    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_NAME = "name"
        const val KEY_EMAIL = "email"
    }
}
