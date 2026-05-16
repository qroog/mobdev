package lab3.svag.chat.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("session")

data class Session(
    val user: String? = null,
    val password: String? = null
)

class SessionStore(private val context: Context) {
    private val USER = stringPreferencesKey("user")
    private val PASSWORD = stringPreferencesKey("password")

    val session: Flow<Session> = context.dataStore.data.map { prefs ->
        Session(
            user = prefs[USER],
            password = prefs[PASSWORD]
        )
    }

    suspend fun saveCredentials(user: String, password: String) {
        context.dataStore.edit { prefs ->
            prefs[USER] = user
            prefs[PASSWORD] = password
        }
    }

    suspend fun clear() {
        context.dataStore.edit { prefs ->
            prefs.remove(USER)
            prefs.remove(PASSWORD)
        }
    }
}