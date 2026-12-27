package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AppSettings
import com.example.data.BroadcastPost
import com.example.data.GroupMessage
import com.example.data.MediaAttachment
import com.example.data.MediaHelper
import com.example.data.SupportAdminSlot
import com.example.data.UiState
import com.example.ui.components.AttachmentPickerSheet
import com.example.ui.components.ChatMessageBubble
import com.example.ui.components.MultimediaComposerBar
import com.example.ui.components.SupportAdminsSheet
import com.example.ui.theme.AdminBadgeGold
import com.example.ui.theme.OnlineGreen
import kotlinx.coroutines.delay

@Composable
fun ChatScreen(
    currentUserId: String,
    currentUserName: String,
    isAdmin: Boolean,
    settings: AppSettings,
    messagesState: UiState<List<GroupMessage>>,
    broadcastsState: UiState<List<BroadcastPost>>,
    supportAdminsState: UiState<List<SupportAdminSlot>>,
    onSendMessage: (String, MediaAttachment?) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onOpenBroadcastTab: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val voiceRecorder = remember(context) { MediaHelper.VoiceRecorder(context) }
    val voicePlayer = remember(context) { MediaHelper.VoicePlayer(context) }

    var messageText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<MediaAttachment?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showAdminsSheet by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSec by remember { mutableIntStateOf(0) }
    var playingId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
            voicePlayer.stop()
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingSec = 0
            while (isRecording && recordingSec < 60) {
                delay(1000L)
                recordingSec++
            }
            if (isRecording) {
                pendingAttachment = voiceRecorder.stop()
                isRecording = false
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val att = MediaHelper.uriImageToAttachment(context, uri)
            if (att != null) pendingAttachment = att
            else onShowMessage("Could not process selected image.")
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            val att = MediaHelper.bitmapToAttachment(bitmap, isCamera = true)
            if (att != null) pendingAttachment = att
            else onShowMessage("Captured photo is too large.")
        }
    }

    val docLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val att = MediaHelper.uriDocumentToAttachment(context, uri)
            if (att != null) pendingAttachment = att
            else onShowMessage("Could not read selected document.")
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (voiceRecorder.start()) isRecording = true
            else onShowMessage("Voice recorder unavailable on this device.")
        } else {
            onShowMessage("Microphone permission is needed for voice messages.")
        }
    }

    val toggleRecord: () -> Unit = {
        if (isRecording) {
            pendingAttachment = voiceRecorder.stop()
            isRecording = false
        } else {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                if (voiceRecorder.start()) isRecording = true
                else onShowMessage("Voice recorder unavailable.")
            } else {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val adminsList = (supportAdminsState as? UiState.Success)?.data.orEmpty()
    val topBroadcast = (broadcastsState as? UiState.Success)?.data?.firstOrNull()
    val onlineCount = if (adminsList.isNotEmpty()) {
        adminsList.count { it.onlineStatus == "online" }
    } else 4

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Prominent Pinned Broadcast Banner at the VERY TOP of Chat screen
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clickable(onClick = onOpenBroadcastTab)
                .testTag("top_broadcast_banner")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AdminBadgeGold.copy(alpha = 0.25f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Campaign,
                        contentDescription = "Broadcast Channel",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BROADCAST • ${topBroadcast?.category?.uppercase()?.replace("_", " ") ?: "OFFICIAL"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = topBroadcast?.title ?: "Tap to open Broadcasts & send voice, image, or documents",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Broadcasts",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Official Auto-Joined Group + 7 Admins Strip (WhatsApp style)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showAdminsSheet = true }
                .testTag("group_admins_header")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = "Official Group",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.groupName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(OnlineGreen)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "7 Admins ($onlineCount online) • Auto-joined • Tap to view",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "7 Admins",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Messages List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (messagesState) {
                UiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                is UiState.Error -> {
                    Text(
                        text = messagesState.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }
                is UiState.Success -> {
                    val messages = messagesState.data
                    LaunchedEffect(messages.size) {
                        if (messages.isNotEmpty()) {
                            listState.animateScrollToItem(messages.lastIndex)
                        }
                    }
                    if (messages.isEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "You're in the Official Group!",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Send a message, voice note, camera photo, gallery image, or document to reach all 7 support admins.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(messages, key = { it.id.ifBlank { "${it.senderId}_${it.text.hashCode()}" } }) { msg ->
                                ChatMessageBubble(
                                    id = msg.id,
                                    senderName = msg.senderName,
                                    senderRole = msg.senderRole,
                                    messageType = msg.messageType,
                                    text = msg.text,
                                    attachmentName = msg.attachmentName,
                                    attachmentSizeBytes = msg.attachmentSizeBytes,
                                    attachmentDataBase64 = msg.attachmentDataBase64,
                                    voiceDurationSec = msg.voiceDurationSec,
                                    timestamp = msg.createdAt?.toDate(),
                                    isMine = msg.senderId == currentUserId,
                                    isPlayingVoice = playingId == msg.id,
                                    canDelete = isAdmin || msg.senderId == currentUserId,
                                    onPlayVoice = {
                                        if (playingId == msg.id) {
                                            voicePlayer.stop()
                                            playingId = null
                                        } else {
                                            playingId = msg.id
                                            voicePlayer.playBase64(msg.id, msg.attachmentDataBase64) {
                                                playingId = null
                                            }
                                        }
                                    },
                                    onDelete = { if (msg.id.isNotBlank()) onDeleteMessage(msg.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        val chatEnabled = settings.allowUserGroupChat || isAdmin
        MultimediaComposerBar(
            placeholder = if (chatEnabled) "Message group or admins..." else "Chat paused by Admin Management",
            textValue = messageText,
            onTextChange = { messageText = it },
            pendingAttachment = pendingAttachment,
            onClearAttachment = { pendingAttachment = null },
            isRecording = isRecording,
            recordingSeconds = recordingSec,
            enabled = chatEnabled,
            onAttachClick = { showAttachSheet = true },
            onCameraClick = { cameraLauncher.launch(null) },
            onToggleRecord = toggleRecord,
            onSend = {
                onSendMessage(messageText, pendingAttachment)
                messageText = ""
                pendingAttachment = null
            }
        )
    }

    if (showAttachSheet) {
        AttachmentPickerSheet(
            onDismiss = { showAttachSheet = false },
            onPickImage = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onTakePhoto = { cameraLauncher.launch(null) },
            onPickDocument = { docLauncher.launch(arrayOf("*/*")) },
            onRecordVoice = toggleRecord
        )
    }

    if (showAdminsSheet) {
        SupportAdminsSheet(
            admins = adminsList,
            groupName = settings.groupName,
            onDismiss = { showAdminsSheet = false }
        )
    }
}
