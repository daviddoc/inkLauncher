package com.github.gezimos.inkos.ui.compose

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.gezimos.inkos.R
import com.github.gezimos.inkos.data.AppListItem
import com.github.gezimos.inkos.data.ShortcutSpaceConfig
import com.github.gezimos.inkos.data.ShortcutSpaceItem
import com.github.gezimos.inkos.helper.AppShortcutInfo
import com.github.gezimos.inkos.helper.IconPackUtility
import com.github.gezimos.inkos.helper.IconUtility
import com.github.gezimos.inkos.helper.ShortcutCreatorInfo
import com.github.gezimos.inkos.helper.ShortcutSpaceHelper
import com.github.gezimos.inkos.helper.getAllAppShortcuts
import com.github.gezimos.inkos.helper.getAppsList
import com.github.gezimos.inkos.style.SettingsTheme
import com.github.gezimos.inkos.style.Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SpaceAppPickerSheetContent(
    onAppPicked: (AppListItem) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val textColor = Theme.colors.text
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<AppListItem>>(emptyList()) }

    LaunchedEffect(Unit) {
        apps = getAppsList(
            context = context,
            includeRegularApps = true,
            includeHiddenApps = true,
            includeShortcuts = false
        )
    }

    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.activityPackage.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.shortcut_space_pick_app_title).uppercase(),
            style = SettingsTheme.typography.header,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        SheetSearchField(query = query, onQueryChange = { query = it })
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.height(380.dp)) {
            itemsIndexed(filtered, key = { idx, it -> "$idx|${it.activityPackage}|${it.activityClass}|${it.user}" }) { _, app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onAppPicked(app) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.label,
                        color = textColor,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        SheetCloseFooter(onClose = onClose)
    }
}

@Composable
fun SpaceAppShortcutPickerSheetContent(
    onShortcutPicked: (AppShortcutInfo) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val textColor = Theme.colors.text
    val pm = context.packageManager
    var query by remember { mutableStateOf("") }
    var shortcuts by remember { mutableStateOf<List<Pair<AppShortcutInfo, String>>>(emptyList()) }

    LaunchedEffect(Unit) {
        shortcuts = withContext(Dispatchers.IO) {
            getAllAppShortcuts(context).map { info ->
                val appLabel = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(info.packageName, 0)).toString()
                } catch (_: Exception) {
                    info.packageName
                }
                info to appLabel
            }
        }
    }

    val filtered = remember(shortcuts, query) {
        if (query.isBlank()) shortcuts
        else shortcuts.filter { (info, appLabel) ->
            info.label.contains(query, ignoreCase = true) ||
                appLabel.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.shortcut_space_pick_shortcut_title).uppercase(),
            style = SettingsTheme.typography.header,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        SheetSearchField(query = query, onQueryChange = { query = it })
        Spacer(modifier = Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.shortcut_space_no_shortcuts_found),
                    color = textColor.copy(alpha = 0.6f),
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(modifier = Modifier.height(380.dp)) {
                itemsIndexed(filtered, key = { idx, pair -> "$idx|${pair.first.key}" }) { _, (info, appLabel) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clickable { onShortcutPicked(info) }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Text(
                            text = info.label,
                            color = textColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = appLabel,
                            color = textColor.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        SheetCloseFooter(onClose = onClose)
    }
}

@Composable
fun SpaceShortcutCreatorPickerSheetContent(
    onCreatorPicked: (ShortcutCreatorInfo) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val textColor = Theme.colors.text
    var query by remember { mutableStateOf("") }
    var creators by remember { mutableStateOf<List<ShortcutCreatorInfo>>(emptyList()) }

    LaunchedEffect(Unit) {
        creators = withContext(Dispatchers.IO) {
            ShortcutSpaceHelper.getShortcutCreatorActivities(context)
        }
    }

    val filtered = remember(creators, query) {
        if (query.isBlank()) creators
        else creators.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.appLabel.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.shortcut_space_pick_creator_title).uppercase(),
            style = SettingsTheme.typography.header,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        SheetSearchField(query = query, onQueryChange = { query = it })
        Spacer(modifier = Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.shortcut_space_no_creators_found),
                    color = textColor.copy(alpha = 0.6f),
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(modifier = Modifier.height(380.dp)) {
                itemsIndexed(filtered, key = { idx, it -> "$idx|${it.packageName}/${it.activityClass}" }) { _, creator ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clickable { onCreatorPicked(creator) }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Text(
                            text = creator.label,
                            color = textColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = creator.appLabel,
                            color = textColor.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        SheetCloseFooter(onClose = onClose)
    }
}

@Composable
fun SpaceIconPackPickerSheetContent(
    selectedPackPackage: String,
    onPackSelected: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val textColor = Theme.colors.text
    var packs by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        packs = withContext(Dispatchers.IO) {
            try { IconPackUtility.getInstalledIconPacks(context) } catch (_: Exception) { emptyList() }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.shortcut_space_icon_pack).uppercase(),
            style = SettingsTheme.typography.header,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        LazyColumn(modifier = Modifier.height(340.dp)) {
            item {
                val isSelected = selectedPackPackage.isBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onPackSelected("") }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.shortcut_space_icon_pack_default),
                        color = textColor,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (isSelected) {
                        Text(text = "●", color = textColor, fontSize = 14.sp)
                    }
                }
            }
            if (packs.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.shortcut_space_no_icon_packs),
                        color = textColor.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                    )
                }
            } else {
                itemsIndexed(packs, key = { idx, it -> "$idx|${it.first}" }) { _, (pkg, label) ->
                    val isSelected = selectedPackPackage == pkg
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onPackSelected(pkg) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Text(text = "●", color = textColor, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
        SheetCloseFooter(onClose = onClose)
    }
}

@Composable
fun SpaceItemCustomizeSheetContent(
    item: ShortcutSpaceItem,
    spaceConfig: ShortcutSpaceConfig,
    onItemUpdated: (ShortcutSpaceItem) -> Unit,
    onPickCustomImage: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val textColor = Theme.colors.text
    val shape = RoundedCornerShape(10.dp)
    var label by remember(item.id) { mutableStateOf(item.label) }
    var browsingPackPackage by remember { mutableStateOf<String?>(null) }
    var showPackSelector by remember { mutableStateOf(false) }

    var installedPacks by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        installedPacks = withContext(Dispatchers.IO) {
            try { IconPackUtility.getInstalledIconPacks(context) } catch (_: Exception) { emptyList() }
        }
    }

    if (browsingPackPackage != null) {
        val packPkg = browsingPackPackage!!
        var query by remember { mutableStateOf("") }
        var iconNames by remember(packPkg) { mutableStateOf<List<String>>(emptyList()) }

        LaunchedEffect(packPkg) {
            iconNames = withContext(Dispatchers.IO) {
                IconPackUtility.getAllIconNamesFromPack(context, packPkg, limit = 300)
            }
        }

        val filteredNames = remember(iconNames, query) {
            if (query.isBlank()) iconNames
            else iconNames.filter { it.contains(query, ignoreCase = true) }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { browsingPackPackage = null }) {
                    Text("←", color = textColor, fontSize = 16.sp)
                }
                Text(
                    text = stringResource(R.string.shortcut_space_pick_icon_title).uppercase(),
                    style = SettingsTheme.typography.header,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
            }
            SheetSearchField(query = query, onQueryChange = { query = it })
            Spacer(modifier = Modifier.height(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredNames, key = { idx, it -> "$idx|$it" }) { _, drawableName ->
                    var bmp by remember(packPkg, drawableName) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(packPkg, drawableName) {
                        bmp = withContext(Dispatchers.IO) {
                            IconPackUtility.getDrawableByName(context, packPkg, drawableName)
                                ?.let { IconUtility.drawableToBitmap(it, 96) }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
                            .clip(shape)
                            .border(1.dp, textColor.copy(alpha = 0.2f), shape)
                            .clickable {
                                if (item.customImagePath.isNotBlank()) {
                                    ShortcutSpaceHelper.deleteCustomImage(item.customImagePath)
                                }
                                onItemUpdated(
                                    item.copy(
                                        label = label.trim().ifBlank { item.label },
                                        customIconPackPackage = packPkg,
                                        customIconDrawableName = drawableName,
                                        customImagePath = ""
                                    )
                                )
                                onClose()
                            }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val iconBmp = bmp
                        if (iconBmp != null) {
                            Image(
                                bitmap = iconBmp.asImageBitmap(),
                                contentDescription = drawableName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
            }
            SheetCloseFooter(onClose = onClose)
        }
        return
    }

    if (showPackSelector) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { showPackSelector = false }) {
                    Text("←", color = textColor, fontSize = 16.sp)
                }
                Text(
                    text = stringResource(R.string.shortcut_space_icon_pack).uppercase(),
                    style = SettingsTheme.typography.header,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
            }
            if (installedPacks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.shortcut_space_no_icon_packs),
                        color = textColor.copy(alpha = 0.6f),
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    itemsIndexed(installedPacks, key = { idx, it -> "$idx|${it.first}" }) { _, (pkg, packLabel) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { browsingPackPackage = pkg }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = packLabel,
                                color = textColor,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            SheetCloseFooter(onClose = onClose)
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.shortcut_space_item_edit_title).uppercase(),
            style = SettingsTheme.typography.header,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(top = 6.dp)
        )

        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text(stringResource(R.string.shortcut_space_item_label)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = textColor,
                unfocusedTextColor = textColor,
                focusedBorderColor = textColor,
                unfocusedBorderColor = textColor.copy(alpha = 0.4f),
                focusedLabelColor = textColor,
                unfocusedLabelColor = textColor.copy(alpha = 0.7f),
                cursorColor = textColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("space_item_label_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(shape)
                .border(1.dp, textColor.copy(alpha = 0.4f), shape)
                .clickable {
                    onItemUpdated(item.copy(label = label.trim().ifBlank { item.label }))
                    onPickCustomImage()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("space_item_pick_image_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Image, contentDescription = null, tint = textColor, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.shortcut_space_item_pick_image),
                color = textColor,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(shape)
                .border(1.dp, textColor.copy(alpha = 0.4f), shape)
                .clickable {
                    if (spaceConfig.iconPackPackage.isNotBlank() && installedPacks.any { it.first == spaceConfig.iconPackPackage }) {
                        showPackSelector = true
                    } else {
                        showPackSelector = true
                    }
                }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("space_item_pick_pack_icon_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Palette, contentDescription = null, tint = textColor, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.shortcut_space_item_pick_pack_icon),
                color = textColor,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
        }

        if (item.customImagePath.isNotBlank() || item.customIconDrawableName.isNotBlank() || item.customIconPackPackage.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(shape)
                    .border(1.dp, textColor.copy(alpha = 0.3f), shape)
                    .clickable {
                        if (item.customImagePath.isNotBlank()) {
                            ShortcutSpaceHelper.deleteCustomImage(item.customImagePath)
                        }
                        onItemUpdated(
                            item.copy(
                                label = label.trim().ifBlank { item.label },
                                customImagePath = "",
                                customIconPackPackage = "",
                                customIconDrawableName = ""
                            )
                        )
                        onClose()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("space_item_reset_icon_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = textColor, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.shortcut_space_item_reset_icon),
                    color = textColor,
                    fontSize = 14.sp
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onClose) {
                Text(stringResource(android.R.string.cancel), color = textColor.copy(alpha = 0.7f))
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = {
                    onItemUpdated(item.copy(label = label.trim().ifBlank { item.label }))
                    onClose()
                },
                modifier = Modifier.testTag("space_item_save_button")
            ) {
                Text(stringResource(android.R.string.ok), color = textColor, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SheetSearchField(
    query: String,
    onQueryChange: (String) -> Unit
) {
    val textColor = Theme.colors.text
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.shortcut_space_search_hint)) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = textColor,
            unfocusedTextColor = textColor,
            focusedBorderColor = textColor,
            unfocusedBorderColor = textColor.copy(alpha = 0.35f),
            cursorColor = textColor
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SheetCloseFooter(onClose: () -> Unit) {
    val textColor = Theme.colors.text
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.End
    ) {
        TextButton(onClick = onClose) {
            Text(stringResource(android.R.string.cancel), color = textColor)
        }
    }
}
