package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppSettings
import com.example.data.BroadcastPost
import com.example.data.BroadcastReply
import com.example.data.MediaAttachment
import com.example.data.MediaHelper
import com.example.data.UiState
import com.example.ui.components.AttachmentPickerSheet
import com.example.ui.components.ChatMessageBubble
import com.example.ui.components.MultimediaComposerBar
import com.example.ui.components.formatRelativeDate
import com.example.ui.theme.AdminBadgeGold
import kotlinx.coroutines.delay

@Composable
fun BroadcastScreen(
    currentUserId: String,
    isAdmin: Boolean,
    settings: AppSettings,
    broadcastsState: UiState<List<BroadcastPost>>,
    repliesState: UiState<List<BroadcastReply>>,
    onSendReply: (broadcastId: String, text: String, attachment: MediaAttachment?) -> Unit,
    onDeleteBroadcast: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val voiceRecorder = remember(context) { MediaHelper.VoiceRecorder(context) }
    val voicePlayer = remember(context) { MediaHelper.VoicePlayer(context) }

    var selectedCategory by remember { mutableStateOf("all") }
    var selectedBroadcastId by remember { mutableStateOf<String?>(null) }
    var replyText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<MediaAttachment?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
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
            pendingAttachment = MediaHelper.uriImageToAttachment(context, uri)
                ?: run { onShowMessage("Could not process image."); null }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            pendingAttachment = MediaHelper.bitmapToAttachment(bitmap, isCamera = true)
                ?: run { onShowMessage("Photo too large."); null }
        }
    }
    val docLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingAttachment = MediaHelper.uriDocumentToAttachment(context, uri)
                ?: run { onShowMessage("Could not read document."); null }
        }
    }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (voiceRecorder.start()) isRecording = true
        } else {
            onShowMessage("Microphone permission needed for voice reply.")
        }
    }

    val toggleRecord: () -> Unit = {
        if (isRecording) {
            pendingAttachment = voiceRecorder.stop()
            isRecording = false
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                if (voiceRecorder.start()) isRecording = true
            } else {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val allBroadcasts = (broadcastsState as? UiState.Success)?.data.orEmpty()
    val filteredBroadcasts = if (selectedCategory == "all") allBroadcasts
    else allBroadcasts.filter { it.category == selectedCategory }

    val activeBroadcastId = selectedBroadcastId
        ?.takeIf { id -> allBroadcasts.any { it.id == id } }
        ?: allBroadcasts.firstOrNull()?.id

    val allReplies = (repliesState as? UiState.Success)?.data.orEmpty()
    val previewBanner = if (LocalInspectionMode.current) painterResource(R.drawable.img_broadcast_banner) else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            // Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.2f)
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    AsyncImage(
                        model = R.drawable.img_broadcast_banner,
                        contentDescription = "Broadcast Channel banner",
                        placeholder = previewBanner,
                        error = previewBanner,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xD9062822), Color(0x55062822))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(18.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = null,
                                tint = AdminBadgeGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "OFFICIAL BROADCAST",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = AdminBadgeGold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Updates & Media Replies",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Send voice notes, images, camera photos & documents below",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Category filter chips
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "All", "announcement" to "Alerts", "new_service" to "Services", "update" to "Updates").forEach { (key, label) ->
                        FilterChip(
                            selected = selectedCategory == key,
                            onClick = { selectedCategory = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("bc_filter_$key")
                        )
                    }
                }
            }

            when (broadcastsState) {
                UiState.Loading -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> item {
                    Text(broadcastsState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    if (filteredBroadcasts.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No broadcasts posted yet. Admins can send official announcements from Admin Management.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredBroadcasts, key = { it.id }) { post ->
                            val isSelected = post.id == activeBroadcastId
                            val replies = allReplies.filter { it.broadcastId == post.id }
                            val bitmap = remember(post.attachmentDataBase64) {
                                if (post.messageType in listOf("image", "camera") && post.attachmentDataBase64.isNotBlank()) {
                                    MediaHelper.decodeBase64Bitmap(post.attachmentDataBase64)
                                } else null
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                tonalElevation = if (isSelected) 4.dp else 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedBroadcastId = post.id }
                                    .testTag("broadcast_card_${post.id}")
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = if (post.category == "new_service") MaterialTheme.colorScheme.tertiaryContainer
                                            else MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = post.category.uppercase().replace("_", " "),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (post.pinned) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Filled.PushPin,
                                                contentDescription = "Pinned",
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Text(
                                            text = formatRelativeDate(post.createdAt?.toDate()),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (isAdmin && post.id.isNotBlank()) {
                                            IconButton(onClick = { onDeleteBroadcast(post.id) }) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "Delete broadcast",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(text = post.title, style = MaterialTheme.typography.titleLarge)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = post.body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (bitmap != null) {
                                        Spacer(Modifier.height(10.dp))
                                        Image(
                                            bitmap = bitmap.asImageBitmap(),
                                            contentDescription = "Broadcast attachment",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(RoundedCornerShape(14.dp))
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "By ${post.authorName} • ${replies.size} replies" + if (isSelected) " (Replying here)" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (isSelected && replies.isNotEmpty()) {
                                        Spacer(Modifier.height(10.dp))
                                        replies.forEach { reply ->
                                            ChatMessageBubble(
                                                id = reply.id,
                                                senderName = reply.senderName,
                                                senderRole = reply.senderRole,
                                                messageType = reply.messageType,
                                                text = reply.text,
                                                attachmentName = reply.attachmentName,
                                                attachmentSizeBytes = reply.attachmentSizeBytes,
                                                attachmentDataBase64 = reply.attachmentDataBase64,
                                                voiceDurationSec = reply.voiceDurationSec,
                                                timestamp = reply.createdAt?.toDate(),
                                                isMine = reply.senderId == currentUserId,
                                                isPlayingVoice = playingId == reply.id,
                                                canDelete = false,
                                                onPlayVoice = {
                                                    if (playingId == reply.id) {
                                                        voicePlayer.stop()
                                                        playingId = null
                                                    } else {
                                                        playingId = reply.id
                                                        voicePlayer.playBase64(reply.id, reply.attachmentDataBase64) {
                                                            playingId = null
                                                        }
                                                    }
                                                },
                                                onDelete = {}
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val canReply = activeBroadcastId != null && (settings.allowUserBroadcastMedia || isAdmin)
        MultimediaComposerBar(
            placeholder = if (activeBroadcastId == null) "Waiting for first broadcast..."
            else if (canReply) "Reply with text, voice, photo, doc..."
            else "Broadcast replies paused by Admin",
            textValue = replyText,
            onTextChange = { replyText = it },
            pendingAttachment = pendingAttachment,
            onClearAttachment = { pendingAttachment = null },
            isRecording = isRecording,
            recordingSeconds = recordingSec,
            enabled = canReply,
            onAttachClick = { showAttachSheet = true },
            onCameraClick = { cameraLauncher.launch(null) },
            onToggleRecord = toggleRecord,
            onSend = {
                val targetId = activeBroadcastId ?: return@MultimediaComposerBar
                onSendReply(targetId, replyText, pendingAttachment)
                replyText = ""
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
}
