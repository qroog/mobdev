package lab3.svag.chat

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import lab3.svag.chat.ui.ChatApp
import lab3.svag.chat.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("CRASH", "Uncaught exception in ${thread.name}", throwable)
        }
        
        Log.e("!!!", "MainActivity: APP STARTED")
        setContent {
            MaterialTheme {
                ChatApp(vm)
            }
        }
    }
}
