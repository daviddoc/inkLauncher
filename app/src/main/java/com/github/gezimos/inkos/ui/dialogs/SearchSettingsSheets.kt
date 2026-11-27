package com.github.gezimos.inkos.ui.dialogs

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.gezimos.inkos.MainViewModel
import com.github.gezimos.inkos.R
import com.github.gezimos.inkos.data.Prefs
import com.github.gezimos.inkos.helper.ShapeHelper
import com.github.gezimos.inkos.style.SettingsTheme
import com.github.gezimos.inkos.style.Theme
import com.github.gezimos.inkos.style.rememberScreenScale
import com.github.gezimos.inkos.style.scaled

@Composable
fun WebSearchEnginesSheet(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val screenScale = rememberScreenScale()
    val textColor = Theme.colors.text
    val bgColor = Theme.colors.background
    val islandsShape = remember { Prefs(context).textIslandsShape }
    val chipShape = remember(islandsShape) {
        ShapeHelper.getRoundedCornerShape(islandsShape, pillRadius = 12.dp, roundedRadius = 6.dp)
    }

    val homeState by viewModel.homeUiState.collectAsState()
    val engines = homeState.webSearchEngines
    val primaryEngineId = remember(engines) { engines.firstOrNull { it.enabled }?.id }

    var showAddForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        SheetTitle(stringResource(R.string.search_engines_title))

        engines.forEach { engine ->
            val isPrimary = engine.id == primaryEngineId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(chipShape)
                        .clickable {
                            viewModel.toggleWebSearchEngine(engine.id, !engine.enabled)
                        }
                        .testTag("engine_toggle_${engine.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (engine.enabled) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = engine.name,
                        tint = textColor,
                        modifier = Modifier.size(22.dp.scaled(screenScale))
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            viewModel.toggleWebSearchEngine(engine.id, !engine.enabled)
                        }
                        .padding(horizontal = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = engine.name,
                            style = SettingsTheme.typography.title,
                            color = if (engine.enabled) textColor else textColor.copy(alpha = 0.5f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isPrimary) {
                            Box(
                                modifier = Modifier
                                    .clip(chipShape)
                                    .background(textColor)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.search_engine_primary_badge),
                                    style = SettingsTheme.typography.item,
                                    color = bgColor,
                                    fontSize = (10 * screenScale).sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Text(
                        text = engine.urlTemplate,
                        style = SettingsTheme.typography.item,
                        color = textColor.copy(alpha = 0.55f),
                        fontSize = (11 * screenScale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (engine.enabled) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(chipShape)
                            .then(
                                if (!isPrimary) {
                                    Modifier.clickable {
                                        viewModel.setPrimaryWebSearchEngine(engine.id)
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("engine_primary_${engine.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPrimary) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            contentDescription = stringResource(R.string.cd_set_primary_engine),
                            tint = if (isPrimary) textColor else textColor.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp.scaled(screenScale))
                        )
                    }
                }

                if (engine.isCustom) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(chipShape)
                            .clickable {
                                viewModel.removeWebSearchEngine(engine.id)
                            }
                            .testTag("engine_delete_${engine.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.cd_remove),
                            tint = textColor,
                            modifier = Modifier.size(20.dp.scaled(screenScale))
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(thickness = 1.dp, color = textColor.copy(alpha = 0.2f))
        Spacer(modifier = Modifier.height(8.dp))

        if (!showAddForm) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(chipShape)
                    .clickable {
                        showAddForm = true
                        errorMessage = null
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("add_search_engine_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(20.dp.scaled(screenScale))
                )
                Text(
                    text = stringResource(R.string.search_engine_add),
                    style = SettingsTheme.typography.title,
                    color = textColor
                )
            }
        } else {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = textColor,
                unfocusedTextColor = textColor,
                focusedBorderColor = textColor,
                unfocusedBorderColor = textColor.copy(alpha = 0.5f),
                cursorColor = textColor,
                focusedPlaceholderColor = textColor.copy(alpha = 0.5f),
                unfocusedPlaceholderColor = textColor.copy(alpha = 0.5f)
            )

            val submitAction = {
                val added = viewModel.addCustomWebSearchEngine(newName, newUrl)
                if (added) {
                    newName = ""
                    newUrl = ""
                    errorMessage = null
                    showAddForm = false
                } else {
                    errorMessage = context.getString(R.string.search_engine_invalid)
                }
            }

            OutlinedTextField(
                value = newName,
                onValueChange = {
                    newName = it
                    errorMessage = null
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_engine_name_hint),
                        style = SettingsTheme.typography.item
                    )
                },
                singleLine = true,
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_engine_name_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = newUrl,
                onValueChange = {
                    newUrl = it
                    errorMessage = null
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_engine_url_hint),
                        style = SettingsTheme.typography.item
                    )
                },
                singleLine = true,
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitAction() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_engine_url_input")
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = errorMessage!!,
                    style = SettingsTheme.typography.item,
                    color = textColor,
                    fontSize = (12 * screenScale).sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 72.dp, minHeight = 48.dp)
                        .clip(chipShape)
                        .border(1.dp, textColor.copy(alpha = 0.6f), chipShape)
                        .clickable {
                            showAddForm = false
                            errorMessage = null
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("cancel_add_engine_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        style = SettingsTheme.typography.item,
                        color = textColor
                    )
                }

                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 72.dp, minHeight = 48.dp)
                        .clip(chipShape)
                        .background(textColor)
                        .clickable { submitAction() }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("confirm_add_engine_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.search_folders_add),
                        style = SettingsTheme.typography.item,
                        color = bgColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun SearchModulesQuickSheet(
    viewModel: MainViewModel,
    hasContactsPermission: Boolean,
    onRequestContactsPermission: () -> Unit,
    onManageWebEngines: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val screenScale = rememberScreenScale()
    val textColor = Theme.colors.text
    val bgColor = Theme.colors.background
    val islandsShape = remember { Prefs(context).textIslandsShape }
    val chipShape = remember(islandsShape) {
        ShapeHelper.getRoundedCornerShape(islandsShape, pillRadius = 12.dp, roundedRadius = 6.dp)
    }

    val drawerState by viewModel.appsDrawerUiState.collectAsState()
    val activeEngines = remember(drawerState.webSearchEngines) {
        drawerState.webSearchEngines.filter { it.enabled }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        SheetTitle(stringResource(R.string.search_modules_title))

        QuickModuleToggleRow(
            title = stringResource(R.string.search_apps),
            checked = drawerState.appDrawerSearchAppsEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_apps",
            onToggle = { viewModel.setAppDrawerSearchAppsEnabled(it) }
        )

        QuickModuleToggleRow(
            title = stringResource(R.string.search_contacts),
            subtitle = if (drawerState.appDrawerSearchContactsEnabled && !hasContactsPermission) {
                stringResource(R.string.contact_permission_prompt)
            } else null,
            checked = drawerState.appDrawerSearchContactsEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_contacts",
            onToggle = { enabled ->
                if (enabled && !hasContactsPermission) {
                    viewModel.setAppDrawerSearchContactsEnabled(true)
                    onRequestContactsPermission()
                } else {
                    viewModel.setAppDrawerSearchContactsEnabled(enabled)
                }
            }
        )

        QuickModuleToggleRow(
            title = stringResource(R.string.search_calculator),
            checked = drawerState.appDrawerSearchCalculatorEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_calculator",
            onToggle = { viewModel.setAppDrawerSearchCalculatorEnabled(it) }
        )

        QuickModuleToggleRow(
            title = stringResource(R.string.search_web),
            checked = drawerState.appDrawerSearchWebEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_web",
            onToggle = { viewModel.setAppDrawerSearchWebEnabled(it) }
        )

        if (drawerState.appDrawerSearchWebEnabled) {
            val primaryName = activeEngines.firstOrNull()?.name
            val activeSummary = if (primaryName != null) {
                "${stringResource(R.string.search_engines_active_fmt, activeEngines.size)} · $primaryName"
            } else {
                stringResource(R.string.search_engines_active_fmt, 0)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(start = 16.dp)
                    .clip(chipShape)
                    .clickable {
                        onManageWebEngines()
                    }
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("quick_manage_web_engines"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.search_web_engines),
                        style = SettingsTheme.typography.item,
                        color = textColor,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = activeSummary,
                        style = SettingsTheme.typography.item,
                        color = textColor.copy(alpha = 0.6f),
                        fontSize = (11 * screenScale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.search_web_engines),
                    tint = textColor,
                    modifier = Modifier.size(20.dp.scaled(screenScale))
                )
            }
        }

        QuickModuleToggleRow(
            title = stringResource(R.string.search_settings),
            checked = drawerState.appDrawerSearchSettingsEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_settings",
            onToggle = { viewModel.setAppDrawerSearchSettingsEnabled(it) }
        )

        QuickModuleToggleRow(
            title = stringResource(R.string.search_bookmarks),
            checked = drawerState.appDrawerSearchBookmarksEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_bookmarks",
            onToggle = { viewModel.setAppDrawerSearchBookmarksEnabled(it) }
        )

        QuickModuleToggleRow(
            title = stringResource(R.string.search_hidden_apps),
            checked = drawerState.appDrawerSearchHiddenAppsEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_hidden_apps",
            onToggle = { viewModel.setAppDrawerSearchHiddenAppsEnabled(it) }
        )

        QuickModuleToggleRow(
            title = stringResource(R.string.search_music),
            checked = drawerState.appDrawerSearchMusicEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_music",
            onToggle = { viewModel.setAppDrawerSearchMusicEnabled(it) }
        )

        QuickModuleToggleRow(
            title = stringResource(R.string.search_files),
            checked = drawerState.appDrawerSearchFilesEnabled,
            chipShape = chipShape,
            textColor = textColor,
            bgColor = bgColor,
            screenScale = screenScale,
            tag = "quick_toggle_files",
            onToggle = { viewModel.setAppDrawerSearchFilesEnabled(it) }
        )
    }
}

@Composable
private fun QuickModuleToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    chipShape: androidx.compose.ui.graphics.Shape,
    textColor: Color,
    bgColor: Color,
    screenScale: Float,
    tag: String,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(chipShape)
            .clickable { onToggle(!checked) }
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = SettingsTheme.typography.title,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = SettingsTheme.typography.item,
                    color = textColor.copy(alpha = 0.6f),
                    fontSize = (11 * screenScale).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .clip(chipShape)
                .border(1.5.dp, textColor, chipShape)
                .background(if (checked) textColor else Color.Transparent)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checked) stringResource(R.string.on) else stringResource(R.string.off),
                style = SettingsTheme.typography.item,
                color = if (checked) bgColor else textColor,
                fontSize = (11 * screenScale).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
