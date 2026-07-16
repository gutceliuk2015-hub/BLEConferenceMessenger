package com.chipco.confmessenger.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chipco.confmessenger.data.Peer
import com.chipco.confmessenger.viewmodel.BOOTH_DISPLAY_NAME

@Composable
fun PeerListScreen(
    peers: List<Peer>,
    onPeerSelected: (Peer) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(BOOTH_DISPLAY_NAME) })
        }
    ) { padding ->
        if (peers.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Looking for nearby devices…", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                items(peers) { peer ->
                    PeerRow(peer, onClick = { onPeerSelected(peer) })
                    Divider()
                }
            }
        }
    }
}

@Composable
private fun PeerRow(peer: Peer, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(peer.displayName) },
        supportingContent = {
            Text(
                when {
                    peer.isSecured -> "Secure channel established"
                    peer.isConnected -> "Connected — securing…"
                    else -> "Nearby — tap to connect"
                }
            )
        },
        trailingContent = {
            Icon(
                imageVector = if (peer.isSecured) Icons.Filled.Lock else Icons.Filled.LockOpen,
                contentDescription = if (peer.isSecured) "Secured" else "Not yet secured"
            )
        },
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    )
}
