package com.gmi.grokbot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gmi.grokbot.ui.ChatScreen
import com.gmi.grokbot.ui.ChatViewModel
import com.gmi.grokbot.ui.theme.GrokBoxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GrokBoxTheme {
                val vm: ChatViewModel = viewModel()
                ChatScreen(viewModel = vm)
            }
        }
    }
}
