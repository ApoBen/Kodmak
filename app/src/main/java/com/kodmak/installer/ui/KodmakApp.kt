package com.kodmak.installer.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kodmak.installer.R
import com.kodmak.installer.model.ApkInfo
import com.kodmak.installer.model.InstallOptions
import com.kodmak.installer.model.InstallRelation
import com.kodmak.installer.model.InstallState
import com.kodmak.installer.model.ShizukuStatus
import com.kodmak.installer.shizuku.ShizukuManager
import com.kodmak.installer.util.ApkMetadataReader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KodmakApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val shizukuStatus by viewModel.shizukuStatus.collectAsState()
    val privilegeLabel by viewModel.privilegeLabel.collectAsState()
    val selectedApk by viewModel.selectedApk.collectAsState()
    val isLoadingApk by viewModel.isLoadingApk.collectAsState()
    val apkLoadError by viewModel.apkLoadError.collectAsState()
    val options by viewModel.options.collectAsState()
    val installState by viewModel.installState.collectAsState()
    val isInstalling = installState is InstallState.Installing

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.loadApk(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshShizuku() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh_shizuku)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ShizukuStatusCard(
                status = shizukuStatus,
                privilegeLabel = privilegeLabel,
                onRequestPermission = { viewModel.requestShizukuPermission() },
                onRefresh = { viewModel.refreshShizuku() },
                onOpenShizuku = { openShizukuAppOrDownload(context) }
            )

            ApkPickerCard(
                selectedApk = selectedApk,
                isLoading = isLoadingApk,
                isInstalling = isInstalling,
                error = apkLoadError,
                onPickApk = {
                    apkPickerLauncher.launch(
                        arrayOf(
                            "application/vnd.android.package-archive",
                            "application/octet-stream"
                        )
                    )
                },
                onClearApk = { viewModel.clearSelectedApk() }
            )

            DeveloperOptionsCard(
                options = options,
                enabled = !isInstalling,
                onOptionsChange = { viewModel.updateOptions { _ -> it } }
            )

            InstallActionSection(
                shizukuReady = shizukuStatus == ShizukuStatus.READY,
                selectedApk = selectedApk,
                installState = installState,
                onInstall = { viewModel.installSelectedApk() },
                onLaunchApp = { pkg -> launchInstalledApp(context, pkg) }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ShizukuStatusCard(
    status: ShizukuStatus,
    privilegeLabel: String?,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    val containerColor = when (status) {
        ShizukuStatus.READY -> MaterialTheme.colorScheme.primaryContainer
        ShizukuStatus.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.secondaryContainer
        ShizukuStatus.NOT_RUNNING, ShizukuStatus.NOT_INSTALLED ->
            MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = when (status) {
        ShizukuStatus.READY -> MaterialTheme.colorScheme.onPrimaryContainer
        ShizukuStatus.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.onSecondaryContainer
        ShizukuStatus.NOT_RUNNING, ShizukuStatus.NOT_INSTALLED ->
            MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (status) {
                    ShizukuStatus.READY -> Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    ShizukuStatus.PERMISSION_REQUIRED -> Icon(Icons.Rounded.Security, contentDescription = null)
                    ShizukuStatus.NOT_RUNNING, ShizukuStatus.NOT_INSTALLED ->
                        Icon(Icons.Rounded.Warning, contentDescription = null)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (status) {
                            ShizukuStatus.READY -> stringResource(R.string.shizuku_ready_title)
                            ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.shizuku_permission_title)
                            ShizukuStatus.NOT_RUNNING -> stringResource(R.string.shizuku_not_running_title)
                            ShizukuStatus.NOT_INSTALLED -> stringResource(R.string.shizuku_not_installed_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when (status) {
                            ShizukuStatus.READY ->
                                stringResource(R.string.shizuku_ready_desc, privilegeLabel ?: "Shizuku")
                            ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.shizuku_permission_desc)
                            ShizukuStatus.NOT_RUNNING -> stringResource(R.string.shizuku_not_running_desc)
                            ShizukuStatus.NOT_INSTALLED -> stringResource(R.string.shizuku_not_installed_desc)
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            when (status) {
                ShizukuStatus.PERMISSION_REQUIRED -> {
                    Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.btn_grant_shizuku))
                    }
                }
                ShizukuStatus.NOT_RUNNING -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenShizuku, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.btn_open_shizuku))
                        }
                        OutlinedButton(onClick = onRefresh) {
                            Text(stringResource(R.string.btn_refresh))
                        }
                    }
                }
                ShizukuStatus.NOT_INSTALLED -> {
                    Button(onClick = onOpenShizuku, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.btn_download_shizuku))
                    }
                }
                else -> Unit
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApkPickerCard(
    selectedApk: ApkInfo?,
    isLoading: Boolean,
    isInstalling: Boolean,
    error: String?,
    onPickApk: () -> Unit,
    onClearApk: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Text(stringResource(R.string.apk_analyzing), style = MaterialTheme.typography.bodyMedium)
                }
            } else if (selectedApk == null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Android,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.apk_select_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.apk_select_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = onPickApk,
                        enabled = !isInstalling,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.btn_select_apk))
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectedApk.icon != null) {
                        Image(
                            bitmap = selectedApk.icon.asImageBitmap(),
                            contentDescription = selectedApk.appName,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Android, contentDescription = null)
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedApk.appName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedApk.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "v${selectedApk.versionName} (${selectedApk.versionCode}) • ${
                                ApkMetadataReader.formatBytes(selectedApk.fileSizeBytes)
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(onClick = onClearApk, enabled = !isInstalling) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_clear_selection)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val relationText = when (selectedApk.relation) {
                        InstallRelation.NEW_INSTALL -> stringResource(R.string.relation_new_install)
                        InstallRelation.UPDATE -> stringResource(
                            R.string.relation_update,
                            selectedApk.installedVersionName ?: "?",
                            selectedApk.versionName
                        )
                        InstallRelation.REINSTALL -> stringResource(R.string.relation_reinstall)
                        InstallRelation.DOWNGRADE -> stringResource(R.string.relation_downgrade)
                    }
                    AssistChip(onClick = {}, label = { Text(relationText) })
                    selectedApk.minSdk?.let {
                        AssistChip(onClick = {}, label = { Text(stringResource(R.string.chip_min_sdk, it)) })
                    }
                    selectedApk.targetSdk?.let {
                        AssistChip(onClick = {}, label = { Text(stringResource(R.string.chip_target_sdk, it)) })
                    }
                }

                selectedApk.signingSha256?.let { sha ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = stringResource(R.string.label_signing_sha256),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = sha,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onPickApk,
                    enabled = !isInstalling,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_select_another_apk))
                }
            }

            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun DeveloperOptionsCard(
    options: InstallOptions,
    enabled: Boolean,
    onOptionsChange: (InstallOptions) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dev_options_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val activeFlags = options.toPmFlags().joinToString(" ")
                        .ifBlank { stringResource(R.string.dev_options_default) }
                    Text(
                        text = activeFlags,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider()
                    OptionSwitchRow(
                        title = stringResource(R.string.opt_replace_title),
                        subtitle = stringResource(R.string.opt_replace_desc),
                        checked = options.replaceExisting,
                        enabled = enabled,
                        onCheckedChange = { onOptionsChange(options.copy(replaceExisting = it)) }
                    )
                    OptionSwitchRow(
                        title = stringResource(R.string.opt_test_title),
                        subtitle = stringResource(R.string.opt_test_desc),
                        checked = options.allowTestPackages,
                        enabled = enabled,
                        onCheckedChange = { onOptionsChange(options.copy(allowTestPackages = it)) }
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        OptionSwitchRow(
                            title = stringResource(R.string.opt_bypass_sdk_title),
                            subtitle = stringResource(R.string.opt_bypass_sdk_desc),
                            checked = options.bypassLowTargetSdkBlock,
                            enabled = enabled,
                            onCheckedChange = { onOptionsChange(options.copy(bypassLowTargetSdkBlock = it)) }
                        )
                    }
                    OptionSwitchRow(
                        title = stringResource(R.string.opt_downgrade_title),
                        subtitle = stringResource(R.string.opt_downgrade_desc),
                        checked = options.allowDowngrade,
                        enabled = enabled,
                        onCheckedChange = { onOptionsChange(options.copy(allowDowngrade = it)) }
                    )
                    OptionSwitchRow(
                        title = stringResource(R.string.opt_grant_perms_title),
                        subtitle = stringResource(R.string.opt_grant_perms_desc),
                        checked = options.grantAllPermissions,
                        enabled = enabled,
                        onCheckedChange = { onOptionsChange(options.copy(grantAllPermissions = it)) }
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = options.customInstallerPackage,
                        onValueChange = { onOptionsChange(options.copy(customInstallerPackage = it)) },
                        enabled = enabled,
                        label = { Text(stringResource(R.string.opt_installer_pkg_label)) },
                        placeholder = { Text(stringResource(R.string.opt_installer_pkg_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun InstallActionSection(
    shizukuReady: Boolean,
    selectedApk: ApkInfo?,
    installState: InstallState,
    onInstall: () -> Unit,
    onLaunchApp: (String) -> Unit
) {
    val isInstalling = installState is InstallState.Installing

    Button(
        onClick = onInstall,
        enabled = shizukuReady && selectedApk != null && !isInstalling,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(Icons.Rounded.Download, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(if (isInstalling) R.string.btn_installing else R.string.btn_fast_install),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }

    when (installState) {
        InstallState.Idle -> Unit

        is InstallState.Installing -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = installState.phase,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val progress = installState.progress
                    if (progress != null && installState.bytesWritten < installState.totalBytes) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${ApkMetadataReader.formatBytes(installState.bytesWritten)} / ${
                                ApkMetadataReader.formatBytes(installState.totalBytes)
                            } (${(progress * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        is InstallState.Success -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Column {
                            Text(
                                text = stringResource(R.string.install_success_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(
                                    R.string.install_duration,
                                    installState.durationMs / 1000.0
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Button(
                        onClick = { onLaunchApp(installState.packageName) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Launch, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.btn_launch_app))
                    }
                }
            }
        }

        is InstallState.Error -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Error, contentDescription = null)
                        Text(
                            text = stringResource(R.string.install_error_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = installState.summary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (installState.rawOutput.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Terminal,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.label_technical_output),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = installState.rawOutput,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun openShizukuAppOrDownload(context: Context) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(ShizukuManager.SHIZUKU_PACKAGE)
    if (launchIntent != null) {
        context.startActivity(launchIntent)
    } else {
        val urlIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
        runCatching { context.startActivity(urlIntent) }
    }
}

private fun launchInstalledApp(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
