package com.chipco.confmessenger

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.chipco.confmessenger.data.Peer
import com.chipco.confmessenger.ui.ChatScreen
import com.chipco.confmessenger.ui.PeerListScreen
import com.chipco.confmessenger.ui.theme.ConfMessengerTheme
import com.chipco.confmessenger.viewmodel.MessengerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MessengerViewModel by viewModels()

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            viewModel.startMessenger()
        }
        permissionsResolved = true
        allGranted = grants.values.all { it }
    }

    private var permissionsResolved by mutableStateOf(false)
    private var allGranted by mutableStateOf(false)

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }

    private fun hasAllPermissions(): Boolean =
        requiredPermissions().all {
            checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (hasAllPermissions()) {
            permissionsResolved = true
            allGranted = true
            viewModel.startMessenger()
        } else {
            requestPermissionsLauncher.launch(requiredPermissions())
        }

        setContent {
            ConfMessengerTheme {
                Surface {
                    when {
                        !permissionsResolved -> LoadingScreen()
                        !allGranted -> PermissionDeniedScreen()
                        else -> AppNavigation(viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun PermissionDeniedScreen() {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            "Bluetooth permissions are required to discover and message nearby " +
                "attendees at the booth. Please enable them in Settings and relaunch the app.",
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun AppNavigation(viewModel: MessengerViewModel) {
    val peers by viewModel.peers.collectAsState()
    val allMessages by viewModel.messages.collectAsState()
    var selectedPeer by remember { mutableStateOf<Peer?>(null) }

    // Keep the selected peer's connection/security state fresh as it updates.
    val currentSelection = selectedPeer?.let { sel -> peers.find { it.deviceAddress == sel.deviceAddress } ?: sel }

    if (currentSelection == null) {
        PeerListScreen(
            peers = peers,
            onPeerSelected = { peer ->
                selectedPeer = peer
                if (!peer.isConnected) viewModel.connectToPeer(peer.deviceAddress)
            }
        )
    } else {
        ChatScreen(
            peer = currentSelection,
            messages = allMessages.filter { it.peerAddress == currentSelection.deviceAddress },
            onSend = { text -> viewModel.sendMessage(currentSelection.deviceAddress, text) },
            onBack = { selectedPeer = null }
        )
    }
}
