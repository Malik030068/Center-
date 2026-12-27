package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MiscellaneousServices
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AdminGrant
import com.example.data.AppSettings
import com.example.data.BlogPost
import com.example.data.BroadcastPost
import com.example.data.ServiceItem
import com.example.data.SupportAdminSlot
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.AdminLogo
import com.example.ui.theme.AdminBadgeGold
import com.example.ui.theme.AdminHeaderDark
import com.example.ui.theme.OnlineGreen

@Composable
fun AdminManagementScreen(
    adminName: String,
    myAdminGrant: AdminGrant?,
    settings: AppSettings,
    usersState: UiState<List<UserProfile>>,
    broadcastsState: UiState<List<BroadcastPost>>,
    blogsState: UiState<List<BlogPost>>,
    servicesState: UiState<List<ServiceItem>>,
    supportAdminsState: UiState<List<SupportAdminSlot>>,
    onCreateBroadcast: (title: String, body: String, category: String, pinned: Boolean) -> Unit,
    onAddService: (name: String, description: String, category: String, status: String) -> Unit,
    onDeleteService: (String) -> Unit,
    onCreateBlog: (title: String, summary: String, content: String, category: String, coverKey: String, featured: Boolean, readMinutes: Int) -> Unit,
    onUpdateSupportAdmin: (slot: Long, name: String, title: String, dept: String, status: String, bio: String) -> Unit,
    onToggleUserPasswordChange: (uid: String, allowed: Boolean) -> Unit,
    onToggleUserStatus: (uid: String, status: String) -> Unit,
    onToggleUserAdminRole: (uid: String, name: String, makeAdmin: Boolean) -> Unit,
    onUpdateMyAdminCredentials: (displayName: String, adminUsername: String, newPasscode: String) -> Unit,
    onSendNotification: (targetUid: String, title: String, body: String, type: String) -> Unit,
    onUpdateGlobalSettings: (String, String, Boolean, Boolean, Boolean, String) -> Unit,
    onBackToUserApp: () -> Unit
) {
    var activeSection by remember { mutableStateOf("broadcast") }

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val broadcasts = (broadcastsState as? UiState.Success)?.data.orEmpty()
    val blogs = (blogsState as? UiState.Success)?.data.orEmpty()
    val services = (servicesState as? UiState.Success)?.data.orEmpty()
    val supportAdmins = (supportAdminsState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Admin Management Midnight Header
        Surface(color = AdminHeaderDark, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AdminLogo(size = 42.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Admin Management",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Full Control • ${users.size} Users • ${broadcasts.size} Broadcasts • ${services.size} Services",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                    OutlinedButton(
                        onClick = onBackToUserApp,
                        modifier = Modifier.testTag("switch_to_user_app_button")
                    ) {
                        Text("User View", color = Color.White)
                    }
                }
            }
        }

        // Section Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val sections = listOf(
                Triple("broadcast", "Broadcast", Icons.Filled.Campaign),
                Triple("services", "Services", Icons.Filled.MiscellaneousServices),
                Triple("users", "Users & PIN", Icons.Filled.People),
                Triple("admins7", "7 Admins", Icons.Filled.AdminPanelSettings),
                Triple("blog", "Blog", Icons.Filled.Article),
                Triple("notify", "Notify", Icons.Filled.Notifications),
                Triple("settings", "Controls", Icons.Filled.Settings)
            )
            items(sections) { (key, label, icon) ->
                FilterChip(
                    selected = activeSection == key,
                    onClick = { activeSection = key },
                    leadingIcon = { Icon(icon, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("admin_tab_$key")
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            when (activeSection) {
                "broadcast" -> item {
                    AdminBroadcastForm(
                        onSubmit = onCreateBroadcast
                    )
                }

                "services" -> {
                    item { AdminServiceForm(onAddService = onAddService) }
                    items(services, key = { it.id }) { srv ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(srv.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${srv.category} • ${srv.status.uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnlineGreen
                                    )
                                    Text(srv.description, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onDeleteService(srv.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete service")
                                }
                            }
                        }
                    }
                }

                "users" -> {
                    if (users.isEmpty()) {
                        item {
                            Text("No users loaded yet.", modifier = Modifier.padding(16.dp))
                        }
                    } else {
                        items(users, key = { it.userId }) { user ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                user.email.ifBlank { user.userId },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            user.accountStatus.uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (user.accountStatus == "active") OnlineGreen else MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Allow User Password/PIN Change", style = MaterialTheme.typography.bodySmall)
                                        Switch(
                                            checked = user.passwordChangeAllowed,
                                            onCheckedChange = { onToggleUserPasswordChange(user.userId, it) },
                                            modifier = Modifier.testTag("toggle_pwd_${user.userId}")
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val next = if (user.accountStatus == "active") "suspended" else "active"
                                                onToggleUserStatus(user.userId, next)
                                            }
                                        ) {
                                            Text(if (user.accountStatus == "active") "Suspend" else "Activate")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val promote = user.role != "admin"
                                                onToggleUserAdminRole(user.userId, user.displayName, promote)
                                            }
                                        ) {
                                            Text(if (user.role == "admin") "Remove Admin" else "Make Admin")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onSendNotification(
                                                    user.userId,
                                                    "Message from $adminName",
                                                    "Please check the Center Support Official Group for your update.",
                                                    "admin_chat"
                                                )
                                            }
                                        ) {
                                            Text("Ping")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "admins7" -> {
                    val slots = (1L..7L).map { num ->
                        supportAdmins.firstOrNull { it.slotNumber == num }
                            ?: SupportAdminSlot(
                                slotNumber = num,
                                name = "Admin #$num",
                                title = "Support Admin",
                                department = "General Support",
                                onlineStatus = "online",
                                bio = "Official Center Support Admin"
                            )
                    }
                    items(slots, key = { it.slotNumber }) { slot ->
                        AdminSlotEditorCard(slot = slot, onSave = onUpdateSupportAdmin)
                    }
                }

                "blog" -> item {
                    AdminBlogForm(onCreateBlog = onCreateBlog)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${blogs.size} blog articles published",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                "notify" -> item {
                    AdminNotificationForm(onSend = onSendNotification)
                }

                "settings" -> item {
                    AdminCredentialsCard(
                        adminName = adminName,
                        grant = myAdminGrant,
                        onSave = onUpdateMyAdminCredentials
                    )
                    Spacer(Modifier.height(12.dp))
                    AdminGlobalSettingsForm(settings = settings, onSave = onUpdateGlobalSettings)
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun AdminBroadcastForm(onSubmit: (String, String, String, Boolean) -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("announcement") }
    var pinned by remember { mutableStateOf(true) }

    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Send Broadcast + Notification", style = MaterialTheme.typography.titleLarge)
            Text(
                "Posts to top Broadcast banner in Chat and notifies every user immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Headline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Broadcast Message") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("announcement", "new_service", "update").forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.replace("_", " ").replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Pin at top of Chat")
                Switch(checked = pinned, onCheckedChange = { pinned = it })
            }
            Button(
                onClick = {
                    onSubmit(title, body, category, pinned)
                    title = ""
                    body = ""
                },
                enabled = title.isNotBlank() && body.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("admin_send_broadcast_button")
            ) {
                Text("Publish Broadcast & Notify All")
            }
        }
    }
}

@Composable
private fun AdminServiceForm(onAddService: (String, String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Support") }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Add New Service (Auto-Notifies Users)", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = cat, onValueChange = { cat = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    onAddService(name, desc, cat, "active")
                    name = ""
                    desc = ""
                },
                enabled = name.isNotBlank() && desc.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("admin_add_service_button")
            ) {
                Text("Add Service & Send Alert")
            }
        }
    }
}

@Composable
private fun AdminBlogForm(onCreateBlog: (String, String, String, String, String, Boolean, Int) -> Unit) {
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Support Guide") }
    var coverKey by remember { mutableStateOf("welcome") }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Publish Blog Article", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Short Summary") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Full Content") }, minLines = 4, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("welcome" to "Guide Art", "broadcast" to "Broadcast Art", "hero" to "Support Art").forEach { (k, l) ->
                    FilterChip(selected = coverKey == k, onClick = { coverKey = k }, label = { Text(l) })
                }
            }
            Button(
                onClick = {
                    onCreateBlog(title, summary, content, category, coverKey, false, 3)
                    title = ""; summary = ""; content = ""
                },
                enabled = title.isNotBlank() && summary.isNotBlank() && content.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("admin_publish_blog_button")
            ) {
                Text("Publish Article")
            }
        }
    }
}

@Composable
private fun AdminSlotEditorCard(
    slot: SupportAdminSlot,
    onSave: (Long, String, String, String, String, String) -> Unit
) {
    var name by remember(slot.name) { mutableStateOf(slot.name) }
    var title by remember(slot.title) { mutableStateOf(slot.title) }
    var dept by remember(slot.department) { mutableStateOf(slot.department) }
    var status by remember(slot.onlineStatus) { mutableStateOf(slot.onlineStatus) }
    var bio by remember(slot.bio) { mutableStateOf(slot.bio) }

    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Admin Slot #${slot.slotNumber}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Admin Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Role") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = dept, onValueChange = { dept = it }, label = { Text("Department") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Short Bio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("online", "away", "offline").forEach { st ->
                    FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.uppercase()) })
                }
            }
            Button(
                onClick = { onSave(slot.slotNumber, name, title, dept, status, bio) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Admin #${slot.slotNumber}")
            }
        }
    }
}

@Composable
private fun AdminNotificationForm(onSend: (String, String, String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Push Custom Alert to All Users", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Notification Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Alert Body") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    onSend("ALL", title, body, "broadcast")
                    title = ""; body = ""
                },
                enabled = title.isNotBlank() && body.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("admin_send_notification_button")
            ) {
                Text("Send Notification Now")
            }
        }
    }
}

@Composable
private fun AdminGlobalSettingsForm(
    settings: AppSettings,
    onSave: (String, String, Boolean, Boolean, Boolean, String) -> Unit
) {
    var groupName by remember(settings.groupName) { mutableStateOf(settings.groupName) }
    var groupDesc by remember(settings.groupDescription) { mutableStateOf(settings.groupDescription) }
    var allowPwd by remember(settings.allowUserPasswordChange) { mutableStateOf(settings.allowUserPasswordChange) }
    var allowBcMedia by remember(settings.allowUserBroadcastMedia) { mutableStateOf(settings.allowUserBroadcastMedia) }
    var allowChat by remember(settings.allowUserGroupChat) { mutableStateOf(settings.allowUserGroupChat) }
    var notice by remember(settings.activeServiceNotice) { mutableStateOf(settings.activeServiceNotice) }

    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Global App Controls", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("Official Group Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = groupDesc, onValueChange = { groupDesc = it }, label = { Text("Group Description") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = notice, onValueChange = { notice = it }, label = { Text("Active Service Notice") }, modifier = Modifier.fillMaxWidth())
            ToggleRow("Allow Users to Change Passcode", allowPwd) { allowPwd = it }
            ToggleRow("Allow Broadcast Media Replies", allowBcMedia) { allowBcMedia = it }
            ToggleRow("Allow Group Chat Messaging", allowChat) { allowChat = it }
            Button(
                onClick = { onSave(groupName, groupDesc, allowPwd, allowBcMedia, allowChat, notice) },
                modifier = Modifier.fillMaxWidth().testTag("admin_save_controls_button")
            ) {
                Text("Save Global Controls")
            }
        }
    }
}

@Composable
private fun AdminCredentialsCard(
    adminName: String,
    grant: AdminGrant?,
    onSave: (String, String, String) -> Unit
) {
    var displayName by remember(grant?.displayName, adminName) { mutableStateOf(grant?.displayName?.ifBlank { adminName } ?: adminName) }
    var username by remember(grant?.adminUsername) { mutableStateOf(grant?.adminUsername.orEmpty()) }
    var newPass by remember { mutableStateOf("") }

    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdminLogo(size = 34.dp)
                Spacer(Modifier.width(8.dp))
                Text("Admin Login Credentials", style = MaterialTheme.typography.titleLarge)
            }
            Text(
                "Update your Admin Management username and console passcode (stored securely as SHA-256 hash).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Admin Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Admin Username") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("admin_cred_username_input"))
            OutlinedTextField(value = newPass, onValueChange = { newPass = it }, label = { Text("New Admin Password / PIN (4+ chars)") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("admin_cred_pass_input"))
            Button(
                onClick = {
                    onSave(displayName, username, newPass)
                    newPass = ""
                },
                enabled = displayName.isNotBlank() && (username.isNotBlank() || newPass.length >= 4),
                modifier = Modifier.fillMaxWidth().testTag("admin_cred_save_button")
            ) {
                Text("Save Admin Credentials")
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
