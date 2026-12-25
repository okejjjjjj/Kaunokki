package fi.kaunokki.v2.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import fi.kaunokki.v2.R
import fi.kaunokki.v2.data.KaunokkiSiteHelper
import fi.kaunokki.v2.ui.theme.KaunokkiBanner
import fi.kaunokki.v2.ui.theme.KaunokkiCard
import fi.kaunokki.v2.ui.theme.KaunokkiDimens
import fi.kaunokki.v2.ui.theme.kaunokkiScreenBackdrop
import fi.kaunokki.v2.ui.theme.KaunokkiIcons
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import fi.kaunokki.v2.data.KaunokkiLinks
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.res.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    initialSite: String,
    initialUsername: String,
    initialError: String?,
    onLogin: (site: String, user: String, pass: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    onEnterDemoMode: () -> Unit
) {
    var siteInput by remember(initialSite) { mutableStateOf(initialSite) }
    var username by remember(initialUsername) { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember(initialError) { mutableStateOf(initialError) }
    var showAllPresets by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    fun submitLogin() {
        if (busy) return
        focusManager.clearFocus()
        busy = true
        errorText = null
        onLogin(siteInput, username, password) { ok, err ->
            busy = false
            if (!ok) errorText = err
        }
    }

    val resolvedPreview = remember(siteInput) {
        KaunokkiSiteHelper.resolve(siteInput)?.second ?: "https://kunta.daisyfamily.fi"
    }
    val filteredPresets = remember(siteInput, showAllPresets) {
        val q = siteInput.trim()
        when {
            q.isNotEmpty() -> KaunokkiSiteHelper.presets.filter {
                it.name.contains(q, ignoreCase = true) || it.subdomain.contains(q, ignoreCase = true)
            }.take(12)
            showAllPresets -> KaunokkiSiteHelper.presets
            else -> KaunokkiSiteHelper.presets.take(8)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .kaunokkiScreenBackdrop()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        Image(
            painter = painterResource(id = R.drawable.ic_kaunokki_mark),
            contentDescription = stringResource(R.string.brand_kaunokki),
            modifier = Modifier.size(68.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.brand_kaunokki),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = stringResource(R.string.login_subtitle_unofficial),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.login_subtitle_independent),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(22.dp))

        errorText?.takeIf { it.isNotBlank() }?.let { err ->
            KaunokkiBanner(
                text = err,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                cornerRadius = KaunokkiDimens.ControlRadius,
                fontWeight = FontWeight.SemiBold,
                horizontalPadding = 14.dp,
                verticalPadding = 14.dp,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            )
        }

        KaunokkiCard(
            cornerRadius = KaunokkiDimens.CardRadius,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = stringResource(R.string.login_step_municipality),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = siteInput,
                    onValueChange = { siteInput = it; errorText = null },
                    label = { Text(stringResource(R.string.login_municipality_label)) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = resolvedPreview,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (filteredPresets.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        filteredPresets.forEach { preset ->
                            SuggestionChip(
                                onClick = {
                                    if (!busy) {
                                        siteInput = preset.name
                                        showAllPresets = false
                                    }
                                },
                                label = { Text(preset.name, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                    if (siteInput.isBlank() && KaunokkiSiteHelper.presets.size > 8) {
                        TextButton(onClick = { showAllPresets = !showAllPresets }) {
                            Text(
                                text = if (showAllPresets) stringResource(R.string.login_show_less) else stringResource(R.string.login_show_all_count, KaunokkiSiteHelper.presets.size),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.login_step_credentials),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; errorText = null },
                    label = { Text(stringResource(R.string.login_username_label)) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; errorText = null },
                    label = { Text(stringResource(R.string.login_password_label)) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitLogin() }),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) KaunokkiIcons.VisibilityOff else KaunokkiIcons.Visibility,
                                contentDescription = if (showPassword) {
                                    stringResource(R.string.login_hide_password)
                                } else {
                                    stringResource(R.string.login_show_password)
                                }
                            )
                        }
                    },
                    shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { submitLogin() },
                    enabled = !busy,
                    shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (busy) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(stringResource(R.string.login_testing))
                        }
                    } else {
                        Text(stringResource(R.string.login_submit), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = onEnterDemoMode,
            enabled = !busy,
            shape = RoundedCornerShape(KaunokkiDimens.ControlRadius),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(46.dp)
        ) {
            Text(stringResource(R.string.login_try_demo), fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                if (!KaunokkiLinks.openExternalUrl(context, KaunokkiLinks.PRIVACY_URL)) {
                    Toast.makeText(context, context.getString(R.string.toast_browser_open_failed), Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(stringResource(R.string.login_privacy_policy), style = MaterialTheme.typography.labelMedium)
            }
            Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = {
                if (!KaunokkiLinks.openExternalUrl(context, KaunokkiLinks.SOURCE_REPO_URL)) {
                    Toast.makeText(context, context.getString(R.string.toast_browser_open_failed), Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(stringResource(R.string.login_source_code), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
