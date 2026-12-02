package com.example.macronomocon.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.macronomocon.R
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.ui.account.AccountState
import com.example.macronomocon.ui.common.ViewState
import com.example.macronomocon.ui.components.ScreenHeading
import com.example.macronomocon.ui.components.StateFeedback

@Composable
fun ProfileScreen(
    state: ViewState<AccountState>,
    onNotifications: (Boolean) -> Unit,
    onSaved: () -> Unit,
    onDismiss: () -> Unit,
    liveAuth: Boolean = false,
    darkMode: Boolean = false,
    onDarkMode: (Boolean) -> Unit = {},
    onLogout: () -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onUpdateAccount: suspend (User) -> Boolean = { false },
    onChangeEmail: suspend (String) -> Boolean = { false },
    onChangePassword: suspend (String) -> Boolean = { false },
    onDismissNotice: () -> Unit = {}
) {
    val user = state.data.user
    var editProfile by rememberSaveable(user?.userId) { mutableStateOf(false) }
    var credential by rememberSaveable(user?.userId) { mutableStateOf<String?>(null) }
    var confirmDeletion by rememberSaveable(user?.userId) { mutableStateOf(false) }
    LazyColumn(
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            ScreenHeading(
                stringResource(R.string.profile_title),
                stringResource(R.string.profile_subtitle)
            )
        }
        item { StateFeedback(state, onDismiss) }
        state.data.notice?.let { notice ->
            item {
                Column {
                    Text(notice.resolve())
                    TextButton(onClick = onDismissNotice) {
                        Text(stringResource(R.string.dismiss))
                    }
                }
            }
        }
        if (user != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(user.displayName, style = MaterialTheme.typography.titleLarge)
                        Text(user.email)
                        Text(
                            pluralStringResource(
                                R.plurals.profile_saved,
                                user.favoriteRecipeIds.size,
                                user.favoriteRecipeIds.size
                            )
                        )
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.account_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            item {
                val enabled = !state.isLoading
                val error = MaterialTheme.colorScheme.error
                val actions = buildList {
                    add(
                        ProfileAction(
                            stringResource(R.string.browse_saved),
                            true,
                            onClick = onSaved
                        )
                    )
                    add(
                        ProfileAction(stringResource(R.string.edit_profile), enabled) {
                            onDismiss()
                            editProfile = true
                        }
                    )
                    if (liveAuth) {
                        add(
                            ProfileAction(stringResource(R.string.change_email), enabled) {
                                onDismiss()
                                onDismissNotice()
                                credential = "email"
                            }
                        )
                        add(
                            ProfileAction(stringResource(R.string.change_password), enabled) {
                                onDismiss()
                                onDismissNotice()
                                credential = "password"
                            }
                        )
                    }
                    add(
                        ProfileAction(
                            stringResource(R.string.dark_mode),
                            true,
                            checked = darkMode
                        ) {
                            onDarkMode(!darkMode)
                        }
                    )
                    if (liveAuth) {
                        add(
                            ProfileAction(
                                stringResource(R.string.auth_sign_out),
                                enabled,
                                onClick = onLogout
                            )
                        )
                        add(
                            ProfileAction(stringResource(R.string.delete_account), enabled, error) {
                                confirmDeletion = true
                            }
                        )
                    }
                }
                ProfileActionList(actions)
            }
            item {
                Text(
                    stringResource(R.string.preferences_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            item {
                ReminderPreference(
                    user.preferences.notificationsEnabled,
                    !state.isLoading,
                    onNotifications
                )
            }
        }
    }
    if (user != null) {
        if (editProfile) {
            EditProfileDialog(user, state, onUpdateAccount, onDismiss) { editProfile = false }
        }
        credential?.let { mode ->
            ChangeCredentialDialog(
                passwordMode = mode == "password",
                state = state,
                onSubmit = if (mode == "password") onChangePassword else onChangeEmail,
                onDismissError = onDismiss,
                onDismiss = { credential = null }
            )
        }
        if (confirmDeletion) {
            AlertDialog(
                onDismissRequest = { if (!state.isLoading) confirmDeletion = false },
                title = { Text(stringResource(R.string.delete_account_confirmation_title)) },
                text = { Text(stringResource(R.string.delete_account_confirmation_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeletion = false
                        onDeleteAccount()
                    }, enabled = !state.isLoading) {
                        Text(
                            stringResource(R.string.delete_account),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        confirmDeletion = false
                    }, enabled = !state.isLoading) { Text(stringResource(R.string.cancel)) }
                }
            )
        }
    }
}

private class ProfileAction(
    val text: String,
    val enabled: Boolean,
    val color: Color? = null,
    /** Non-null for an on/off setting: the row shows a switch instead of a chevron. */
    val checked: Boolean? = null,
    val onClick: () -> Unit
)

/** One grouped card of tappable rows, separated by dividers. */
@Composable
private fun ProfileActionList(actions: List<ProfileAction>) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            actions.forEachIndexed { index, action ->
                if (index > 0) {
                    HorizontalDivider(
                        Modifier.padding(horizontal = 20.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                ProfileActionRow(action)
            }
        }
    }
}

@Composable
private fun ProfileActionRow(action: ProfileAction) {
    val base = action.color ?: MaterialTheme.colorScheme.onSurface
    val tint = if (action.enabled) base else base.copy(alpha = 0.38f)
    val interaction = if (action.checked == null) {
        Modifier.clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
    } else {
        Modifier.toggleable(
            value = action.checked,
            enabled = action.enabled,
            role = Role.Switch,
            onValueChange = { action.onClick() }
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(interaction)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            action.text,
            Modifier.weight(1f),
            color = tint,
            style = MaterialTheme.typography.bodyLarge
        )
        if (action.checked == null) {
            Text("\u203A", Modifier.clearAndSetSemantics {}, color = tint.copy(alpha = 0.6f))
        } else {
            // The whole row is the toggle, so the switch itself is display-only.
            Switch(
                checked = action.checked,
                onCheckedChange = null,
                enabled = action.enabled,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

@Composable
private fun ReminderPreference(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.notifications_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.notifications_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val label = stringResource(R.string.notifications_title)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label }
        )
    }
}
