@file:OptIn(ExperimentalMaterial3Api::class)

package com.simpleandroid.travellogcompanion.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simpleandroid.travellogcompanion.data.extensionOf
import com.simpleandroid.travellogcompanion.ui.components.AppDialogHost
import com.simpleandroid.travellogcompanion.ui.screens.DetailScreen
import com.simpleandroid.travellogcompanion.ui.screens.FormScreen
import com.simpleandroid.travellogcompanion.ui.screens.OverviewScreen
import com.simpleandroid.travellogcompanion.ui.screens.ProfileScreen
import com.simpleandroid.travellogcompanion.ui.screens.RankingScreen
import com.simpleandroid.travellogcompanion.ui.screens.SettingsScreen
import com.simpleandroid.travellogcompanion.ui.screens.WishlistScreen

private fun tabIcon(tab: TopTab): ImageVector = when (tab) {
    TopTab.OVERVIEW -> Icons.AutoMirrored.Filled.List
    TopTab.NEW_ENTRY -> Icons.Filled.Add
    TopTab.PROFILE -> Icons.Filled.Person
}

private fun tabLabel(t: Tr, tab: TopTab): String = when (tab) {
    TopTab.OVERVIEW -> t("nav.overview")
    TopTab.NEW_ENTRY -> t("nav.new_entry")
    TopTab.PROFILE -> t("nav.profile")
}

/** Opens the system "save as" dialog for a file of the given type and suggested name. */
private class CreateAnyDocument : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.first)
            .putExtra(Intent.EXTRA_TITLE, input.second)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

private fun mimeOfImage(name: String): String = when (extensionOf(name)) {
    ".jpg", ".jpeg" -> "image/jpeg"
    ".png" -> "image/png"
    ".gif" -> "image/gif"
    ".webp" -> "image/webp"
    ".bmp" -> "image/bmp"
    else -> "application/octet-stream"
}

/**
 * One entry of the navigation bar or rail. The highlight behind the icon is a slightly rounded
 * rectangle (the standard Material highlight is a full pill).
 */
@Composable
private fun NavItem(selected: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .background(if (selected) colors.secondaryContainer else Color.Transparent)
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) { icon() }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun BottomNavigation(vm: AppViewModel, current: TopTab) {
    val t = vm.tr
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (tab in TopTab.entries) {
                NavItem(current == tab, tabLabel(t, tab), { vm.selectTab(tab) }, Modifier.weight(1f)) {
                    Icon(tabIcon(tab), contentDescription = tabLabel(t, tab))
                }
            }
        }
    }
}

@Composable
private fun SideNavigation(vm: AppViewModel, current: TopTab) {
    val t = vm.tr
    Column(
        Modifier
            .width(88.dp)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (tab in TopTab.entries) {
            NavItem(current == tab, tabLabel(t, tab), { vm.selectTab(tab) }, Modifier.fillMaxWidth()) {
                Icon(tabIcon(tab), contentDescription = tabLabel(t, tab))
            }
        }
    }
}

@Composable
fun AppRoot(vm: AppViewModel) {
    val t = vm.tr
    CompositionLocalProvider(LocalTr provides t) {
        AppContent(vm, t)
        AppDialogHost(vm.dialog) { vm.dismissDialog() }
    }
}

@Composable
private fun AppContent(vm: AppViewModel, t: Tr) {
    // --- System file dialogs (no storage permission needed) ---
    val createDocument = rememberLauncherForActivityResult(CreateAnyDocument()) { vm.onCreateResult(it) }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.onOpenResult(it) }
    // Flag icons are chosen by file name, so the file chooser is the right tool for them
    val openDocuments = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.onOpenManyResult(it) }
    // Pictures for an entry: the system asks which app to use (a gallery app, Google Photos, the photo picker, the
    // file manager, ...), so pictures can be found by browsing albums instead of folders
    val pickPictures = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { vm.onOpenManyResult(it) }
    val openTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.onBackupFolder(it) }

    // The view model asks for a file dialog (for example from the settings page)
    LaunchedEffect(vm.fileRequest) {
        when (val request = vm.takeFileRequest()) {
            null -> Unit
            is FileRequest.ExportData -> createDocument.launch("application/zip" to request.suggestedName)
            is FileRequest.ExportImages -> createDocument.launch("application/zip" to request.suggestedName)
            is FileRequest.ExportLanguage -> createDocument.launch("application/json" to request.suggestedName)
            is FileRequest.SaveImage -> createDocument.launch(mimeOfImage(request.file.name) to request.file.name)
            FileRequest.ImportData, FileRequest.ImportImages, FileRequest.ImportLanguage -> openDocument.launch(arrayOf("*/*"))
            FileRequest.ImportFlags -> openDocuments.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
            FileRequest.PickFormImages -> pickPictures.launch("image/*")
            FileRequest.ChooseBackupFolder -> openTree.launch(null)
        }
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.status) {
        vm.status?.let { snackbar.showSnackbar(it.text) }
    }

    BackHandler(enabled = vm.stack.isNotEmpty() || vm.tab != TopTab.OVERVIEW) { vm.goBack() }

    // Reading the revision keeps titles that depend on the data up to date
    @Suppress("UNUSED_VARIABLE") val revision = vm.revision
    val page = vm.stack.lastOrNull()
    val title = when (page) {
        is SubPage.Detail -> vm.store.getEntry(page.entryId)?.city ?: ""
        is SubPage.Edit -> vm.store.getEntry(page.entryId)?.let { t("form.title_edit", "city" to it.city) } ?: ""
        SubPage.Wishlist -> t("wishlist.title")
        SubPage.Ranking -> t("ranking.title")
        SubPage.Settings -> t("nav.settings")
        null -> when (vm.tab) {
            TopTab.OVERVIEW -> t("nav.overview")
            TopTab.NEW_ENTRY -> t("form.title_new")
            TopTab.PROFILE -> t("nav.profile")
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp // tablets, folded-out phones and phones in landscape get a side rail
        val showNavigation = page != SubPage.Settings

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column {
                    TopAppBar(
                        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = {
                            if (page != null) {
                                IconButton(onClick = { vm.goBack() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("common.back"))
                                }
                            }
                        },
                        actions = {
                            if (page != SubPage.Settings) {
                                IconButton(onClick = vm::openSettings) {
                                    Icon(Icons.Filled.Settings, contentDescription = t("nav.settings"))
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    )
                    if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (showNavigation && !wide) BottomNavigation(vm, vm.tab)
            },
        ) { padding ->
            Row(
                Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .imePadding()
                    .fillMaxSize(),
            ) {
                if (showNavigation && wide) SideNavigation(vm, vm.tab)
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (page) {
                        is SubPage.Detail -> DetailScreen(vm, page.entryId)
                        is SubPage.Edit -> vm.editForm?.let { FormScreen(vm, it) }
                        SubPage.Wishlist -> WishlistScreen(vm)
                        SubPage.Ranking -> RankingScreen(vm)
                        SubPage.Settings -> SettingsScreen(vm)
                        null -> when (vm.tab) {
                            TopTab.OVERVIEW -> OverviewScreen(vm)
                            TopTab.NEW_ENTRY -> vm.newForm?.let { FormScreen(vm, it) }
                            TopTab.PROFILE -> ProfileScreen(vm)
                        }
                    }
                }
            }
        }
    }
}
