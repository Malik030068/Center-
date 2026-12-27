package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val OFFICIAL_GROUP_ID = "center_support_main"
const val BROADCAST_CHANNEL_ID = "center_broadcast"
const val BLOG_CHANNEL_ID = "center_blog"
const val NOTIFICATIONS_CHANNEL_ID = "center_notifications"
const val SERVICES_CHANNEL_ID = "center_services"
val BOOTSTRAP_ADMIN_EMAILS = setOf(
    "technicalofficial001@gmail.com",
    "malikasadmod@gmail.com"
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val accountType: String = "center_support",
    val email: String = "",
    val photoUrl: String = "",
    val role: String = "member",
    val joinedGroup: Boolean = true,
    val passcodeHash: String = "",
    val accountStatus: String = "active",
    val passwordChangeAllowed: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminGrant(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val displayName: String = "",
    val title: String = "Administrator",
    val adminUsername: String = "",
    val adminPasscodeHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PendingRegistration(
    val fullName: String,
    val username: String,
    val email: String,
    val accountType: String = "center_support",
    val passcodeHash: String
)

@Keep
@IgnoreExtraProperties
data class SupportAdminSlot(
    @DocumentId val id: String = "",
    val groupId: String = OFFICIAL_GROUP_ID,
    val slotNumber: Long = 1L,
    val name: String = "",
    val title: String = "",
    val department: String = "",
    val onlineStatus: String = "online",
    val bio: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportGroup(
    @DocumentId val id: String = "",
    val groupType: String = "official",
    val name: String = "Center Support Official Group",
    val description: String = "Official community support group with 7 dedicated admins and broadcast updates.",
    val adminCount: Long = 7L,
    val allowMemberMessages: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupMessage(
    @DocumentId val id: String = "",
    val groupId: String = OFFICIAL_GROUP_ID,
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "member",
    val messageType: String = "text", // text, voice, image, document, camera
    val text: String = "",
    val attachmentName: String = "",
    val attachmentMime: String = "",
    val attachmentSizeBytes: Long = 0L,
    val attachmentDataBase64: String = "",
    val voiceDurationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BroadcastPost(
    @DocumentId val id: String = "",
    val channelId: String = BROADCAST_CHANNEL_ID,
    val authorId: String = "",
    val authorName: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "announcement", // announcement, new_service, alert, update
    val messageType: String = "text",
    val attachmentName: String = "",
    val attachmentMime: String = "",
    val attachmentSizeBytes: Long = 0L,
    val attachmentDataBase64: String = "",
    val voiceDurationSec: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BroadcastReply(
    @DocumentId val id: String = "",
    val broadcastId: String = "",
    val channelId: String = BROADCAST_CHANNEL_ID,
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "member",
    val messageType: String = "text",
    val text: String = "",
    val attachmentName: String = "",
    val attachmentMime: String = "",
    val attachmentSizeBytes: Long = 0L,
    val attachmentDataBase64: String = "",
    val voiceDurationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlogPost(
    @DocumentId val id: String = "",
    val channelId: String = BLOG_CHANNEL_ID,
    val authorId: String = "",
    val authorName: String = "",
    val title: String = "",
    val summary: String = "",
    val content: String = "",
    val category: String = "Support Guide",
    val coverKey: String = "welcome", // welcome, broadcast, hero
    val published: Boolean = true,
    val featured: Boolean = false,
    val readMinutes: Long = 3L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val channelId: String = NOTIFICATIONS_CHANNEL_ID,
    val targetUserId: String = "ALL",
    val title: String = "",
    val body: String = "",
    val notificationType: String = "broadcast", // broadcast, new_service, blog, admin_chat, password_policy
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppSettings(
    @DocumentId val id: String = "",
    val appTitle: String = "Center Support Chat",
    val adminAppTitle: String = "Admin Management",
    val groupName: String = "Center Support Official Group",
    val groupDescription: String = "Auto-joined community group managed by 7 verified support admins.",
    val allowUserPasswordChange: Boolean = true,
    val allowUserBroadcastMedia: Boolean = true,
    val allowUserGroupChat: Boolean = true,
    val activeServiceNotice: String = "All 7 support admins are ready to help.",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServiceItem(
    @DocumentId val id: String = "",
    val channelId: String = SERVICES_CHANNEL_ID,
    val name: String = "",
    val description: String = "",
    val category: String = "Support",
    val status: String = "active", // active, coming_soon, paused
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MediaAttachment(
    val messageType: String,
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val base64Data: String = "",
    val voiceDurationSec: Long = 0L
)
