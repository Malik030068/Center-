package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminGrant
import com.example.data.AppNotification
import com.example.data.AppSettings
import com.example.data.BlogPost
import com.example.data.BroadcastPost
import com.example.data.BroadcastReply
import com.example.data.GroupMessage
import com.example.data.MediaAttachment
import com.example.data.PendingRegistration
import com.example.data.ServiceItem
import com.example.data.SupportAdminSlot
import com.example.data.SupportRepository
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: SupportRepository,
    val currentUserId: String,
    pendingRegistration: PendingRegistration? = null,
    openAdminInitially: Boolean = false
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _adminModeActive = MutableStateFlow(false)
    val adminModeActive: StateFlow<Boolean> = _adminModeActive.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _newNotificationAlert = MutableSharedFlow<AppNotification>(extraBufferCapacity = 4)
    val newNotificationAlert: SharedFlow<AppNotification> = _newNotificationAlert.asSharedFlow()

    private var seenNotificationIds: Set<String> = emptySet()
    private var initialNotificationsLoaded = false

    init {
        viewModelScope.launch {
            repository.ensureUserAndAutoJoinGroup(pendingRegistration)
                .onSuccess { isBootstrapAdmin ->
                    if (openAdminInitially && isBootstrapAdmin) {
                        _adminModeActive.value = true
                    }
                }
                .onFailure {
                    _toastMessage.tryEmit(it.localizedMessage ?: "Failed to sync account")
                }
        }
    }

    private fun <T> Flow<T>.asUiState(fallbackMsg: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                emit(UiState.Error(root.message ?: fallbackMsg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val isAdmin: StateFlow<Boolean> = repository.observeAdminStatus()
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val myAdminGrant: StateFlow<AdminGrant?> = isAdmin
        .flatMapLatest { admin ->
            if (admin) repository.observeMyAdminGrant()
            else flowOf(null)
        }
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val myProfile: StateFlow<UiState<UserProfile?>> = repository.observeMyProfile()
        .asUiState("Unable to load profile")

    val settings: StateFlow<AppSettings> = repository.observeGlobalSettings()
        .catch { emit(AppSettings()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettings())

    val supportAdmins: StateFlow<UiState<List<SupportAdminSlot>>> = repository.observeSupportAdmins()
        .asUiState("Unable to load support admins")

    val groupMessages: StateFlow<UiState<List<GroupMessage>>> = repository.observeGroupMessages()
        .asUiState("Unable to load group chat")

    val broadcasts: StateFlow<UiState<List<BroadcastPost>>> = repository.observeBroadcasts()
        .asUiState("Unable to load broadcasts")

    val broadcastReplies: StateFlow<UiState<List<BroadcastReply>>> = repository.observeBroadcastReplies()
        .asUiState("Unable to load broadcast replies")

    val blogPosts: StateFlow<UiState<List<BlogPost>>> = isAdmin
        .flatMapLatest { admin -> repository.observeBlogPosts(admin) }
        .asUiState("Unable to load blog posts")

    val services: StateFlow<UiState<List<ServiceItem>>> = repository.observeServices()
        .asUiState("Unable to load services")

    val allUsers: StateFlow<UiState<List<UserProfile>>> = isAdmin
        .flatMapLatest { admin ->
            if (admin) repository.observeAllUsers()
            else flowOf(emptyList())
        }
        .asUiState("Unable to load users")

    val notifications: StateFlow<UiState<List<AppNotification>>> = repository.observeNotifications()
        .map<List<AppNotification>, UiState<List<AppNotification>>> { list ->
            if (!initialNotificationsLoaded) {
                seenNotificationIds = list.map { it.id }.toSet()
                initialNotificationsLoaded = true
            } else {
                list.firstOrNull { it.id.isNotBlank() && it.id !in seenNotificationIds }?.let { fresh ->
                    _newNotificationAlert.tryEmit(fresh)
                }
                seenNotificationIds = list.map { it.id }.toSet()
            }
            UiState.Success(list)
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Unable to load notifications"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    fun setAdminMode(enabled: Boolean) {
        if (enabled && !isAdmin.value) {
            _toastMessage.tryEmit("Admin Management requires an authorized admin account.")
            return
        }
        _adminModeActive.value = enabled
    }

    fun showMessage(message: String) {
        _toastMessage.tryEmit(message)
    }

    private fun runMutation(successMessage: String? = null, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = block()
                res.onSuccess {
                    if (!successMessage.isNullOrBlank()) _toastMessage.tryEmit(successMessage)
                }.onFailure { err ->
                    _toastMessage.tryEmit(err.localizedMessage ?: "Operation failed")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun sendGroupMessage(senderName: String, text: String, attachment: MediaAttachment? = null) {
        runMutation {
            repository.sendGroupMessage(senderName, isAdmin.value, text, attachment)
        }
    }

    fun deleteGroupMessage(messageId: String) {
        runMutation("Message removed") {
            repository.deleteGroupMessage(messageId)
        }
    }

    fun sendBroadcastReply(
        broadcastId: String,
        senderName: String,
        text: String,
        attachment: MediaAttachment? = null
    ) {
        runMutation("Sent to broadcast") {
            repository.sendBroadcastReply(broadcastId, senderName, isAdmin.value, text, attachment)
        }
    }

    fun updateMyName(name: String) {
        runMutation("Display name updated") { repository.updateDisplayName(name) }
    }

    fun updateMyPasscode(newPasscode: String) {
        runMutation("Support passcode updated") { repository.updateMyPasscode(newPasscode) }
    }

    // Admin actions
    fun createBroadcast(
        authorName: String,
        title: String,
        body: String,
        category: String,
        pinned: Boolean,
        attachment: MediaAttachment? = null
    ) {
        runMutation("Broadcast published & users notified") {
            repository.createBroadcastAndNotify(authorName, title, body, category, pinned, attachment)
        }
    }

    fun deleteBroadcast(id: String) {
        runMutation("Broadcast deleted") { repository.deleteBroadcast(id) }
    }

    fun addService(name: String, description: String, category: String, status: String) {
        runMutation("Service added & notification sent") {
            repository.addServiceAndNotify(name, description, category, status)
        }
    }

    fun deleteService(id: String) {
        runMutation("Service removed") { repository.deleteService(id) }
    }

    fun createBlog(
        authorName: String,
        title: String,
        summary: String,
        content: String,
        category: String,
        coverKey: String,
        featured: Boolean,
        readMinutes: Int
    ) {
        runMutation("Blog article published & notified") {
            repository.createBlogPostAndNotify(
                authorName, title, summary, content, category, coverKey, featured, readMinutes
            )
        }
    }

    fun deleteBlog(id: String) {
        runMutation("Blog deleted") { repository.deleteBlogPost(id) }
    }

    fun updateSupportAdmin(
        slotNumber: Long,
        name: String,
        title: String,
        department: String,
        onlineStatus: String,
        bio: String
    ) {
        runMutation("Admin #$slotNumber updated") {
            repository.updateSupportAdminSlot(slotNumber, name, title, department, onlineStatus, bio)
        }
    }

    fun toggleUserPasswordChange(targetUid: String, allowed: Boolean) {
        runMutation(if (allowed) "Password change unlocked" else "Password change locked") {
            repository.toggleUserPasswordChangeAllowed(targetUid, allowed)
        }
    }

    fun toggleUserStatus(targetUid: String, newStatus: String) {
        runMutation("User status updated") {
            repository.toggleUserAccountStatus(targetUid, newStatus)
        }
    }

    fun sendCustomNotification(targetUid: String, title: String, body: String, type: String) {
        runMutation("Notification dispatched") {
            repository.sendNotification(targetUid, title, body, type)
        }
    }

    fun updateAdminCredentials(displayName: String, adminUsername: String, newPasscode: String) {
        runMutation("Admin console credentials updated") {
            repository.updateMyAdminCredentials(displayName, adminUsername, newPasscode)
        }
    }

    fun grantOrRevokeAdmin(targetUid: String, displayName: String, makeAdmin: Boolean) {
        runMutation(if (makeAdmin) "Promoted to Admin" else "Admin access removed") {
            repository.grantOrRevokeAdmin(targetUid, displayName, makeAdmin)
        }
    }

    fun updateGlobalSettings(
        groupName: String,
        groupDescription: String,
        allowUserPasswordChange: Boolean,
        allowUserBroadcastMedia: Boolean,
        allowUserGroupChat: Boolean,
        activeServiceNotice: String
    ) {
        runMutation("App controls saved") {
            repository.updateGlobalSettings(
                groupName,
                groupDescription,
                allowUserPasswordChange,
                allowUserBroadcastMedia,
                allowUserGroupChat,
                activeServiceNotice
            )
        }
    }
}
