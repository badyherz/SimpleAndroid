package com.simpleandroid.travellogcompanion.ui.screens

import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.simpleandroid.travellogcompanion.backup.SafBackupFolder
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.LocalTr

private const val REPOSITORY_URL = "https://github.com/badyherz/SimpleAndroid"

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ActionRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        )
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun NoteText(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val t = LocalTr.current
    // Reading the revision keeps the backup status below up to date after a change
    @Suppress("UNUSED_VARIABLE") val revision = vm.revision
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val version = remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0)).versionName ?: ""
        } catch (error: Exception) {
            ""
        }
    }
    val backup = vm.backup

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {

        SectionTitle(t("app.section_data"))
        ActionRow(t("menu.export_with_images")) { vm.startExportData(includeImages = true) }
        ActionRow(t("menu.export_without_images")) { vm.startExportData(includeImages = false) }
        ActionRow(t("menu.export_images")) { vm.startExportImages() }
        ActionRow(t("menu.import_data"), t("app.import_data_sub")) { vm.startImportData() }
        ActionRow(t("menu.import_images")) { vm.startImportImages() }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))

        SectionTitle(t("app.section_flags"))
        ActionRow(t("menu.import_icons"), t("app.import_icons_sub")) { vm.startImportFlags() }
        ActionRow(t("menu.icon_requirements")) { vm.showIconRequirements() }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))

        SectionTitle(t("menu.language"))
        ActionRow(
            t("menu.language"),
            if (vm.followsSystemLanguage) t("app.language_system", "language" to vm.language.current) else vm.language.current,
        ) { vm.chooseLanguage() }
        ActionRow(t("app.language_import"), t("app.language_import_sub")) { vm.startImportLanguage() }
        ActionRow(t("app.language_export"), t("app.language_export_sub")) { vm.startExportLanguage() }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))

        SectionTitle(t("app.section_display"))
        ActionRow(t("app.overview_columns"), t("app.columns_${vm.overviewColumns}")) { vm.chooseOverviewColumns() }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))

        SectionTitle(t("app.section_backup"))
        ActionRow(
            t("app.backup_folder"),
            if (backup.hasFolder) SafBackupFolder.describe(backup.folder) else t("app.backup_folder_none"),
        ) { vm.chooseBackupFolder() }
        SwitchRow(t("app.backup_auto"), backup.enabled, vm::setBackupEnabled, enabled = backup.hasFolder)
        ActionRow(t("app.backup_now"), vm.backupStatusText()) { vm.backupNow() }
        NoteText(t("app.backup_note"))
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))

        SectionTitle(t("app.section_about"))
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(t("app.about_app"), style = MaterialTheme.typography.bodyLarge)
            if (version.isNotEmpty()) {
                Text(
                    t("app.about_version", "version" to version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(t("app.about_part"), style = MaterialTheme.typography.bodyLarge)
            // Opens the repository in the browser
            Text(
                REPOSITORY_URL,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable(onClickLabel = t("app.about_open_repo")) {
                        try {
                            uriHandler.openUri(REPOSITORY_URL)
                        } catch (error: Exception) {
                            // no browser installed
                        }
                    }
                    .padding(vertical = 8.dp),
            )
        }
    }
}
