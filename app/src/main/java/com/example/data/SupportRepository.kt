package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SupportRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to continue.")
    }

    private fun isCurrentUserBootstrapAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        val email = user.email?.lowercase() ?: return false
        return user.isEmailVerified && email in BOOTSTRAP_ADMIN_EMAILS
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operation: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val ex = fsError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, operation, path)
        }
        throw error
    }

    // ---------- OBSERVE STREAMS ----------

    fun observeMyProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeMyAdminGrant(): Flow<AdminGrant?> = flow {
        val uid = requireUserId()
        val path = "admins/$uid"
        emitAll(
            db.collection("admins").document(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(AdminGrant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    fun observeAdminStatus(): Flow<Boolean> = flow {
        val uid = requireUserId()
        if (isCurrentUserBootstrapAdmin()) {
            emit(true)
            return@flow
        }
        emitAll(
            db.collection("admins").document(uid).snapshots()
                .map { it.exists() }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(false)
                }
        )
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users").snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeGlobalSettings(): Flow<AppSettings> = flow {
        val uid = requireUserId()
        val path = "appSettings/global"
        emitAll(
            db.collection("appSettings").document("global").snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: AppSettings()
                    } else {
                        AppSettings()
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        emit(AppSettings())
                    } else {
                        if (auth.currentUser?.uid == uid) {
                            handleFirestoreError(error, OperationType.GET, path)
                        }
                        throw error
                    }
                }
        )
    }

    fun observeSupportAdmins(): Flow<List<SupportAdminSlot>> = flow {
        val uid = requireUserId()
        val path = "supportAdmins"
        emitAll(
            db.collection("supportAdmins")
                .whereEqualTo("groupId", OFFICIAL_GROUP_ID)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportAdminSlot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.slotNumber }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeGroupMessages(): Flow<List<GroupMessage>> = flow {
        val uid = requireUserId()
        val path = "groupMessages"
        emitAll(
            db.collection("groupMessages")
                .whereEqualTo("groupId", OFFICIAL_GROUP_ID)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GroupMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeBroadcasts(): Flow<List<BroadcastPost>> = flow {
        val uid = requireUserId()
        val path = "broadcasts"
        emitAll(
            db.collection("broadcasts")
                .whereEqualTo("channelId", BROADCAST_CHANNEL_ID)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BroadcastPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<BroadcastPost> { it.pinned }
                                .thenByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                        )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeBroadcastReplies(): Flow<List<BroadcastReply>> = flow {
        val uid = requireUserId()
        val path = "broadcastReplies"
        emitAll(
            db.collection("broadcastReplies")
                .whereEqualTo("channelId", BROADCAST_CHANNEL_ID)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BroadcastReply::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeBlogPosts(isAdmin: Boolean): Flow<List<BlogPost>> = flow {
        val uid = requireUserId()
        val path = "blogPosts"
        val query = if (isAdmin) {
            db.collection("blogPosts").whereEqualTo("channelId", BLOG_CHANNEL_ID)
        } else {
            db.collection("blogPosts")
                .whereEqualTo("channelId", BLOG_CHANNEL_ID)
                .whereEqualTo("published", true)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(BlogPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<BlogPost> { it.featured }
                                .thenByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                        )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        val path = "notifications"
        emitAll(
            db.collection("notifications")
                .whereIn("targetUserId", listOf("ALL", uid))
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeServices(): Flow<List<ServiceItem>> = flow {
        val uid = requireUserId()
        val path = "serviceItems"
        emitAll(
            db.collection("serviceItems")
                .whereEqualTo("channelId", SERVICES_CHANNEL_ID)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ServiceItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    // ---------- AUTO-PROVISION PROFILE & GROUP JOIN ----------

    suspend fun ensureUserAndAutoJoinGroup(pending: PendingRegistration? = null): Result<Boolean> {
        var docPath = "users"
        return try {
            val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
            val uid = user.uid
            val isBootstrapAdmin = isCurrentUserBootstrapAdmin()
            val displayName = (pending?.fullName?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Support Member").take(80)
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val existingSnap = userRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "username" to pending?.username?.trim()?.take(40)?.takeIf { it.isNotBlank() },
                    "accountType" to (pending?.accountType?.takeIf { it in listOf("center_support", "member") } ?: "center_support"),
                    "email" to (user.email ?: pending?.email)?.take(160),
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "role" to if (isBootstrapAdmin) "admin" else "member",
                    "joinedGroup" to true,
                    "passcodeHash" to pending?.passcodeHash?.take(128)?.takeIf { it.isNotBlank() },
                    "accountStatus" to "active",
                    "passwordChangeAllowed" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(payload).await()
            } else if (pending != null) {
                val canEditPwd = existingSnap.getBoolean("passwordChangeAllowed") ?: true
                val updates = mutableMapOf<String, Any?>(
                    "displayName" to displayName,
                    "username" to pending.username.trim().take(40).takeIf { it.isNotBlank() },
                    "accountType" to pending.accountType.takeIf { it in listOf("center_support", "member") },
                    "passcodeHash" to if (canEditPwd && pending.passcodeHash.isNotBlank()) pending.passcodeHash.take(128) else null,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.update(updates).await()
            }

            // Auto-join official Center Support group
            val memberRef = db.collection("groups")
                .document(OFFICIAL_GROUP_ID)
                .collection("members")
                .document(uid)
            docPath = memberRef.path
            if (!memberRef.get().await().exists()) {
                val memberPayload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "role" to if (isBootstrapAdmin) "admin" else "member",
                    "muted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                memberRef.set(memberPayload).await()
            }

            if (isBootstrapAdmin) {
                seedInitialAdminDataIfEmpty(uid, displayName)
            }
            Result.success(isBootstrapAdmin)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun seedInitialAdminDataIfEmpty(uid: String, adminName: String) {
        try {
            val settingsRef = db.collection("appSettings").document("global")
            if (!settingsRef.get().await().exists()) {
                settingsRef.set(
                    mapOf(
                        "appTitle" to "Center Support Chat",
                        "adminAppTitle" to "Admin Management",
                        "groupName" to "Center Support Official Group",
                        "groupDescription" to "Auto-joined official group with 7 support admins, live broadcasts, and blogs.",
                        "allowUserPasswordChange" to true,
                        "allowUserBroadcastMedia" to true,
                        "allowUserGroupChat" to true,
                        "activeServiceNotice" to "7 support admins are active to assist you.",
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val groupRef = db.collection("groups").document(OFFICIAL_GROUP_ID)
            if (!groupRef.get().await().exists()) {
                groupRef.set(
                    mapOf(
                        "groupType" to "official",
                        "name" to "Center Support Official Group",
                        "description" to "Official community support group managed by 7 verified admins.",
                        "adminCount" to 7,
                        "allowMemberMessages" to true,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val adminsSnap = db.collection("supportAdmins")
                .whereEqualTo("groupId", OFFICIAL_GROUP_ID)
                .get()
                .await()
            if (adminsSnap.isEmpty) {
                val defaults = listOf(
                    Triple("Chief Admin", "Support Director", "Operations"),
                    Triple("Tariq Mehmood", "Senior Admin", "Technical Desk"),
                    Triple("Sana Fatima", "Broadcast Lead", "Announcements"),
                    Triple("Bilal Ahmed", "Security Admin", "Account & PIN"),
                    Triple("Hira Noor", "Community Lead", "Group Moderation"),
                    Triple("Usman Raza", "Service Specialist", "New Services"),
                    Triple("Ayesha Malik", "Blog Editor", "Guides & Help")
                )
                defaults.forEachIndexed { idx, (name, title, dept) ->
                    db.collection("supportAdmins").document("slot_${idx + 1}").set(
                        mapOf(
                            "groupId" to OFFICIAL_GROUP_ID,
                            "slotNumber" to (idx + 1),
                            "name" to if (idx == 0) adminName else name,
                            "title" to title,
                            "department" to dept,
                            "onlineStatus" to if (idx < 4) "online" else "away",
                            "bio" to "Official Center Support Admin #${idx + 1} for $dept.",
                            "updatedBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val bcSnap = db.collection("broadcasts")
                .whereEqualTo("channelId", BROADCAST_CHANNEL_ID)
                .get()
                .await()
            if (bcSnap.isEmpty) {
                db.collection("broadcasts").document("welcome_broadcast").set(
                    mapOf(
                        "channelId" to BROADCAST_CHANNEL_ID,
                        "authorId" to uid,
                        "authorName" to adminName,
                        "title" to "Welcome to Center Support Broadcast",
                        "body" to "Receive official service updates, alerts, and announcements here. You can reply with text, voice notes, images, camera photos, or documents.",
                        "category" to "announcement",
                        "messageType" to "text",
                        "pinned" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val blogSnap = db.collection("blogPosts")
                .whereEqualTo("channelId", BLOG_CHANNEL_ID)
                .get()
                .await()
            if (blogSnap.isEmpty) {
                db.collection("blogPosts").document("welcome_guide").set(
                    mapOf(
                        "channelId" to BLOG_CHANNEL_ID,
                        "authorId" to uid,
                        "authorName" to adminName,
                        "title" to "Getting Started with Center Support Chat",
                        "summary" to "Learn how the auto-joined group, 7 support admins, broadcasts, and real-time notifications keep everyone connected.",
                        "content" to "Welcome to Center Support Chat.\n\n1. Automatic Group Access: As soon as you sign in, you are added to the Center Support Official Group.\n2. 7 Support Admins: Tap the 7 Admins badge in the chat header to see every department admin, their live status, and role.\n3. Broadcast Hub: Pinned right at the top of your chat tab. Admins broadcast updates and new services, and members can send voice notes, photos, camera captures, documents, and messages.\n4. Notifications & Security: New services and broadcasts appear as alerts. Account PIN/passcode change permissions are centrally controlled by Admin Management.",
                        "category" to "Support Guide",
                        "coverKey" to "welcome",
                        "published" to true,
                        "featured" to true,
                        "readMinutes" to 3,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val srvSnap = db.collection("serviceItems")
                .whereEqualTo("channelId", SERVICES_CHANNEL_ID)
                .get()
                .await()
            if (srvSnap.isEmpty) {
                db.collection("serviceItems").document("service_helpdesk").set(
                    mapOf(
                        "channelId" to SERVICES_CHANNEL_ID,
                        "name" to "24/7 Group Support Desk",
                        "description" to "Direct chat assistance with all 7 assigned Center Support admins.",
                        "category" to "Live Support",
                        "status" to "active",
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "seed")
        }
    }

    // ---------- CHAT & BROADCAST MUTATIONS ----------

    suspend fun sendGroupMessage(
        senderName: String,
        isAdmin: Boolean,
        text: String,
        attachment: MediaAttachment? = null
    ): Result<Unit> {
        var docPath = "groupMessages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(2000)
            require(cleanText.isNotEmpty() || attachment != null) { "Message cannot be empty." }
            val ref = db.collection("groupMessages").document()
            docPath = ref.path
            val payload = mutableMapOf<String, Any?>(
                "groupId" to OFFICIAL_GROUP_ID,
                "senderId" to uid,
                "senderName" to senderName.take(80).ifBlank { "Member" },
                "senderRole" to if (isAdmin) "admin" else "member",
                "messageType" to (attachment?.messageType ?: "text"),
                "text" to cleanText.ifBlank {
                    when (attachment?.messageType) {
                        "voice" -> "Voice message (${attachment.voiceDurationSec}s)"
                        "camera" -> "Camera photo"
                        "image" -> "Shared image"
                        "document" -> attachment.fileName
                        else -> ""
                    }
                },
                "attachmentName" to attachment?.fileName?.take(200)?.takeIf { it.isNotBlank() },
                "attachmentMime" to attachment?.mimeType?.take(100)?.takeIf { it.isNotBlank() },
                "attachmentSizeBytes" to attachment?.sizeBytes?.takeIf { it > 0L },
                "attachmentDataBase64" to attachment?.base64Data?.take(180_000)?.takeIf { it.isNotBlank() },
                "voiceDurationSec" to attachment?.voiceDurationSec?.takeIf { it > 0L },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGroupMessage(messageId: String): Result<Unit> {
        val docPath = "groupMessages/$messageId"
        return try {
            requireUserId()
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendBroadcastReply(
        broadcastId: String,
        senderName: String,
        isAdmin: Boolean,
        text: String,
        attachment: MediaAttachment? = null
    ): Result<Unit> {
        var docPath = "broadcastReplies"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(2000)
            require(broadcastId.isNotBlank()) { "Select a broadcast first." }
            require(cleanText.isNotEmpty() || attachment != null) { "Reply cannot be empty." }
            val ref = db.collection("broadcastReplies").document()
            docPath = ref.path
            val payload = mutableMapOf<String, Any?>(
                "broadcastId" to broadcastId,
                "channelId" to BROADCAST_CHANNEL_ID,
                "senderId" to uid,
                "senderName" to senderName.take(80).ifBlank { "Member" },
                "senderRole" to if (isAdmin) "admin" else "member",
                "messageType" to (attachment?.messageType ?: "text"),
                "text" to cleanText.ifBlank {
                    when (attachment?.messageType) {
                        "voice" -> "Voice reply (${attachment.voiceDurationSec}s)"
                        "camera" -> "Camera photo"
                        "image" -> "Shared image"
                        "document" -> attachment.fileName
                        else -> ""
                    }
                },
                "attachmentName" to attachment?.fileName?.take(200)?.takeIf { it.isNotBlank() },
                "attachmentMime" to attachment?.mimeType?.take(100)?.takeIf { it.isNotBlank() },
                "attachmentSizeBytes" to attachment?.sizeBytes?.takeIf { it > 0L },
                "attachmentDataBase64" to attachment?.base64Data?.take(180_000)?.takeIf { it.isNotBlank() },
                "voiceDurationSec" to attachment?.voiceDurationSec?.takeIf { it > 0L },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // ---------- USER PASSCODE & PROFILE ----------

    suspend fun updateDisplayName(newName: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val clean = newName.trim().take(80)
            require(clean.isNotEmpty()) { "Name cannot be empty." }
            docPath = "users/$uid"
            db.document(docPath).update(
                mapOf(
                    "displayName" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMyPasscode(newPasscode: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val clean = newPasscode.trim()
            require(clean.length in 4..20) { "Passcode must be 4 to 20 characters." }
            docPath = "users/$uid"
            val hash = hashPasscodeSha256(clean)
            db.document(docPath).update(
                mapOf(
                    "passcodeHash" to hash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ---------- ADMIN MANAGEMENT MUTATIONS ----------

    suspend fun createBroadcastAndNotify(
        authorName: String,
        title: String,
        body: String,
        category: String,
        pinned: Boolean,
        attachment: MediaAttachment? = null
    ): Result<Unit> {
        var docPath = "broadcasts"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(140)
            val cleanBody = body.trim().take(3000)
            require(cleanTitle.isNotEmpty() && cleanBody.isNotEmpty()) { "Title and message are required." }
            val ref = db.collection("broadcasts").document()
            docPath = ref.path
            val payload = mutableMapOf<String, Any?>(
                "channelId" to BROADCAST_CHANNEL_ID,
                "authorId" to uid,
                "authorName" to authorName.take(80).ifBlank { "Admin" },
                "title" to cleanTitle,
                "body" to cleanBody,
                "category" to category.takeIf { it in listOf("announcement", "new_service", "alert", "update") }.orEmpty().ifBlank { "announcement" },
                "messageType" to (attachment?.messageType ?: "text"),
                "attachmentName" to attachment?.fileName?.take(200)?.takeIf { it.isNotBlank() },
                "attachmentMime" to attachment?.mimeType?.take(100)?.takeIf { it.isNotBlank() },
                "attachmentSizeBytes" to attachment?.sizeBytes?.takeIf { it > 0L },
                "attachmentDataBase64" to attachment?.base64Data?.take(180_000)?.takeIf { it.isNotBlank() },
                "voiceDurationSec" to attachment?.voiceDurationSec?.takeIf { it > 0L },
                "pinned" to pinned,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()

            sendNotification(
                targetUserId = "ALL",
                title = cleanTitle,
                body = cleanBody.take(500),
                type = if (category == "new_service") "new_service" else "broadcast"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBroadcast(broadcastId: String): Result<Unit> {
        val docPath = "broadcasts/$broadcastId"
        return try {
            requireUserId()
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addServiceAndNotify(
        name: String,
        description: String,
        category: String,
        status: String
    ): Result<Unit> {
        var docPath = "serviceItems"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            val cleanDesc = description.trim().take(400)
            require(cleanName.isNotEmpty() && cleanDesc.isNotEmpty()) { "Service name and description required." }
            val ref = db.collection("serviceItems").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "channelId" to SERVICES_CHANNEL_ID,
                    "name" to cleanName,
                    "description" to cleanDesc,
                    "category" to category.trim().take(60).ifBlank { "Support" },
                    "status" to if (status in listOf("active", "coming_soon", "paused")) status else "active",
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendNotification(
                targetUserId = "ALL",
                title = "New Service: $cleanName",
                body = cleanDesc.take(500),
                type = "new_service"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteService(serviceId: String): Result<Unit> {
        val docPath = "serviceItems/$serviceId"
        return try {
            requireUserId()
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createBlogPostAndNotify(
        authorName: String,
        title: String,
        summary: String,
        content: String,
        category: String,
        coverKey: String,
        featured: Boolean,
        readMinutes: Int
    ): Result<Unit> {
        var docPath = "blogPosts"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(140)
            val cleanSummary = summary.trim().take(300)
            val cleanContent = content.trim().take(8000)
            require(cleanTitle.isNotEmpty() && cleanSummary.isNotEmpty() && cleanContent.isNotEmpty()) {
                "Title, summary, and content are required."
            }
            val ref = db.collection("blogPosts").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "channelId" to BLOG_CHANNEL_ID,
                    "authorId" to uid,
                    "authorName" to authorName.take(80).ifBlank { "Admin" },
                    "title" to cleanTitle,
                    "summary" to cleanSummary,
                    "content" to cleanContent,
                    "category" to category.trim().take(60).ifBlank { "Support Guide" },
                    "coverKey" to if (coverKey in listOf("welcome", "broadcast", "hero")) coverKey else "welcome",
                    "published" to true,
                    "featured" to featured,
                    "readMinutes" to readMinutes.coerceIn(1, 60),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendNotification(
                targetUserId = "ALL",
                title = "New Blog: $cleanTitle",
                body = cleanSummary,
                type = "blog"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBlogPost(postId: String): Result<Unit> {
        val docPath = "blogPosts/$postId"
        return try {
            requireUserId()
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSupportAdminSlot(
        slotNumber: Long,
        name: String,
        title: String,
        department: String,
        onlineStatus: String,
        bio: String
    ): Result<Unit> {
        val slotId = "slot_$slotNumber"
        val docPath = "supportAdmins/$slotId"
        return try {
            val uid = requireUserId()
            val ref = db.document(docPath)
            val exists = ref.get().await().exists()
            val cleanStatus = if (onlineStatus in listOf("online", "away", "offline")) onlineStatus else "online"
            if (exists) {
                ref.update(
                    mapOf(
                        "name" to name.trim().take(80).ifBlank { "Admin #$slotNumber" },
                        "title" to title.trim().take(80).ifBlank { "Support Admin" },
                        "department" to department.trim().take(80).ifBlank { "General" },
                        "onlineStatus" to cleanStatus,
                        "bio" to bio.trim().take(240),
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "groupId" to OFFICIAL_GROUP_ID,
                        "slotNumber" to slotNumber.coerceIn(1L, 7L),
                        "name" to name.trim().take(80).ifBlank { "Admin #$slotNumber" },
                        "title" to title.trim().take(80).ifBlank { "Support Admin" },
                        "department" to department.trim().take(80).ifBlank { "General" },
                        "onlineStatus" to cleanStatus,
                        "bio" to bio.trim().take(240),
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleUserPasswordChangeAllowed(targetUid: String, allowed: Boolean): Result<Unit> {
        val docPath = "users/$targetUid"
        return try {
            requireUserId()
            db.document(docPath).update(
                mapOf(
                    "passwordChangeAllowed" to allowed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendNotification(
                targetUserId = targetUid,
                title = if (allowed) "Passcode Change Enabled" else "Passcode Change Locked",
                body = if (allowed) {
                    "Admin Management has enabled passcode/password changes for your account."
                } else {
                    "Admin Management has temporarily locked passcode/password changes for your account."
                },
                type = "password_policy"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleUserAccountStatus(targetUid: String, status: String): Result<Unit> {
        val docPath = "users/$targetUid"
        return try {
            requireUserId()
            val clean = if (status == "suspended") "suspended" else "active"
            db.document(docPath).update(
                mapOf(
                    "accountStatus" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateGlobalSettings(
        groupName: String,
        groupDescription: String,
        allowUserPasswordChange: Boolean,
        allowUserBroadcastMedia: Boolean,
        allowUserGroupChat: Boolean,
        activeServiceNotice: String
    ): Result<Unit> {
        val docPath = "appSettings/global"
        return try {
            val uid = requireUserId()
            val ref = db.document(docPath)
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(
                    mapOf(
                        "groupName" to groupName.trim().take(100).ifBlank { "Center Support Official Group" },
                        "groupDescription" to groupDescription.trim().take(400).ifBlank { "Official support hub." },
                        "allowUserPasswordChange" to allowUserPasswordChange,
                        "allowUserBroadcastMedia" to allowUserBroadcastMedia,
                        "allowUserGroupChat" to allowUserGroupChat,
                        "activeServiceNotice" to activeServiceNotice.trim().take(300),
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "appTitle" to "Center Support Chat",
                        "adminAppTitle" to "Admin Management",
                        "groupName" to groupName.trim().take(100).ifBlank { "Center Support Official Group" },
                        "groupDescription" to groupDescription.trim().take(400).ifBlank { "Official support hub." },
                        "allowUserPasswordChange" to allowUserPasswordChange,
                        "allowUserBroadcastMedia" to allowUserBroadcastMedia,
                        "allowUserGroupChat" to allowUserGroupChat,
                        "activeServiceNotice" to activeServiceNotice.trim().take(300),
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMyAdminCredentials(
        displayName: String,
        adminUsername: String,
        newPasscode: String
    ): Result<Unit> {
        var docPath = "admins"
        return try {
            val uid = requireUserId()
            val ref = db.collection("admins").document(uid)
            docPath = ref.path
            val cleanUser = adminUsername.trim().take(60)
            val cleanPass = newPasscode.trim()
            val exists = ref.get().await().exists()
            val hash = if (cleanPass.length >= 4) hashPasscodeSha256(cleanPass) else null
            if (exists) {
                val updates = mutableMapOf<String, Any?>(
                    "displayName" to displayName.trim().take(80).ifBlank { "Administrator" },
                    "adminUsername" to cleanUser.takeIf { it.isNotBlank() },
                    "adminPasscodeHash" to hash,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "adminUid" to uid,
                    "displayName" to displayName.trim().take(80).ifBlank { "Administrator" },
                    "title" to "Chief Administrator",
                    "adminUsername" to cleanUser.takeIf { it.isNotBlank() },
                    "adminPasscodeHash" to hash,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun grantOrRevokeAdmin(
        targetUid: String,
        displayName: String,
        makeAdmin: Boolean
    ): Result<Unit> {
        val docPath = "admins/$targetUid"
        return try {
            requireUserId()
            val ref = db.document(docPath)
            if (makeAdmin) {
                ref.set(
                    mapOf(
                        "adminUid" to targetUid,
                        "displayName" to displayName.trim().take(80).ifBlank { "Admin" },
                        "title" to "Support Administrator",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                db.collection("users").document(targetUid).update(
                    mapOf("role" to "admin", "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            } else {
                ref.delete().await()
                db.collection("users").document(targetUid).update(
                    mapOf("role" to "member", "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendNotification(
        targetUserId: String,
        title: String,
        body: String,
        type: String
    ): Result<Unit> {
        var docPath = "notifications"
        return try {
            val uid = requireUserId()
            val ref = db.collection("notifications").document()
            docPath = ref.path
            val safeType = if (type in listOf("broadcast", "new_service", "blog", "admin_chat", "password_policy")) {
                type
            } else {
                "broadcast"
            }
            ref.set(
                mapOf(
                    "channelId" to NOTIFICATIONS_CHANNEL_ID,
                    "targetUserId" to targetUserId.trim().take(128).ifBlank { "ALL" },
                    "title" to title.trim().take(140),
                    "body" to body.trim().take(600),
                    "notificationType" to safeType,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
