package com.example.solocloud

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.solocloud.identity.AndroidDeviceIdentity
import com.example.solocloud.network.AndroidReceiver
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val receiver = AndroidReceiver()
    private val host = "192.168.1.146"
    private val status = mutableStateOf("Starting receiver...")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(status.value)
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    val identity = AndroidDeviceIdentity(
                        this@MainActivity
                    ).getIdentity()

                    receiver.start(
                        identity = identity,
                        host = host
                    )
                    status.value = "Running at\nhttp://$host:8080/health"

                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) {
                        receiver.stop()
                    }
                }
            }
        }
    }
}