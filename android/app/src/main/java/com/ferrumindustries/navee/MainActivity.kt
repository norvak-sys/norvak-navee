package com.ferrumindustries.navee

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.ferrumindustries.navee.ui.AppRoot
import com.ferrumindustries.navee.ui.theme.FerrumTheme

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FerrumTheme {
                AppRoot(vm)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Rotation keeps the session; leaving the app aborts it safely.
        if (!isChangingConfigurations) vm.onAppBackgrounded()
    }
}
