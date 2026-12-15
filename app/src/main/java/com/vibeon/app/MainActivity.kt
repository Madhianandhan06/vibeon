package com.vibeon.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibeon.app.ui.PlayerViewModel

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val playerViewModel: PlayerViewModel = viewModel()
            val error by playerViewModel.error.collectAsState()
            val uiState by playerViewModel.uiState.collectAsState()

            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (error != null) {
                            Text(text = error.orEmpty())
                            Button(
                                onClick = playerViewModel::retry,
                                modifier = Modifier.padding(top = 16.dp)
                            ) {
                                Text(text = getString(R.string.retry))
                            }
                        } else if (!uiState.isLoaded) {
                            Text(text = getString(R.string.loading_songs))
                        } else {
                            Text(
                                text = uiState.title,
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = uiState.artist,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Row(
                                modifier = Modifier.padding(top = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Button(onClick = playerViewModel::previous) {
                                    Text(text = getString(R.string.previous))
                                }
                                Button(onClick = playerViewModel::togglePlayback) {
                                    Text(
                                        text = getString(
                                            if (uiState.isPlaying) R.string.pause else R.string.play
                                        )
                                    )
                                }
                                Button(onClick = playerViewModel::next) {
                                    Text(text = getString(R.string.next))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
