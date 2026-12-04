package com.example.echobox.data.local

import android.content.Context
import android.content.SharedPreferences

class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME = "echobox_session"
        private const val KEY_USERNAME = "KEY_USERNAME"
    }

    fun saveLoggedInUser(username: String) {
        prefs.edit().putString(KEY_USERNAME, username).apply()
    }

    fun getLoggedInUser(): String? {
        return prefs.getString(KEY_USERNAME, null)
    }

    fun isLoggedIn(): Boolean {
        return !getLoggedInUser().isNullOrEmpty()
    }

    fun logout() {
        prefs.edit().remove(KEY_USERNAME).apply()
    }
}
