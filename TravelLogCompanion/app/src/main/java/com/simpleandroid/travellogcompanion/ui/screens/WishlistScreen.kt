package com.simpleandroid.travellogcompanion.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.simpleandroid.travellogcompanion.data.WISHLIST_SORT_KEYS
import com.simpleandroid.travellogcompanion.data.sortWishlist
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.LocalTr
import com.simpleandroid.travellogcompanion.ui.components.AppCard
import com.simpleandroid.travellogcompanion.ui.components.ButtonLabel
import com.simpleandroid.travellogcompanion.ui.components.DropdownChip
import com.simpleandroid.travellogcompanion.ui.components.HintText
import com.simpleandroid.travellogcompanion.ui.components.plainLabel
import com.simpleandroid.travellogcompanion.ui.theme.AppTheme

@Composable
fun WishlistScreen(vm: AppViewModel) {
    val t = LocalTr.current
    val revision = vm.revision
    var text by remember { mutableStateOf("") }
    val names = remember(revision, vm.wishlistSort) { sortWishlist(vm.store.wishlist.toList(), vm.wishlistSort) }
    val selected = vm.wishlistSelected

    fun add() {
        if (vm.addWishlistItem(text)) text = ""
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("wishlist.box"), style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { add() }) { ButtonLabel(t("wishlist.add")) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            DropdownChip(
                label = plainLabel(t("common.sort_by")) + ":",
                value = t("wishlist_sort.${vm.wishlistSort}"),
                options = WISHLIST_SORT_KEYS.map { it to t("wishlist_sort.$it") },
                onSelect = vm::changeWishlistSort,
            )
        }
        HintText(t("wishlist.hint"))

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(names, key = { it }) { name ->
                val isSelected = name == selected
                AppCard(
                    Modifier.fillMaxWidth(),
                    onClick = { vm.wishlistSelected = if (isSelected) null else name },
                    container = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                ) {
                    Text(name, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = vm::createEntryFromWishlist,
                enabled = selected != null,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = AppTheme.colors.go, contentColor = MaterialTheme.colorScheme.surface),
            ) { ButtonLabel(t("wishlist.create_entry")) }
            OutlinedButton(
                onClick = vm::removeWishlistItem,
                enabled = selected != null,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppTheme.colors.danger),
            ) { ButtonLabel(t("wishlist.remove")) }
        }
    }
}
