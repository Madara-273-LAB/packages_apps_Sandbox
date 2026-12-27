/*
 * Copyright (C) 2026 Lunaris AOSP
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.axion.sandbox.ui

import android.app.AxSandboxManager
import android.util.IconDrawableFactory
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.android.axion.compose.applist.AppEntry
import com.android.axion.compose.applist.AppFilter
import com.android.axion.compose.applist.rememberAppList
import com.android.axion.compose.dialog.AxAlertDialog
import com.android.axion.compose.preferences.BasePreference
import com.android.axion.compose.preferences.ClickablePreference
import com.android.axion.compose.preferences.PreferenceGroup
import com.android.axion.compose.preferences.PreferencePosition
import com.android.axion.compose.preferences.SwitchPreference
import com.android.axion.compose.preferences.preferencePosition
import com.android.axion.compose.scaffold.AxionScaffold
import com.android.axion.sandbox.R
import com.android.internal.app.AppListRule
import com.android.internal.app.AppListTemplate

private val PickerIconSize = 40.dp

private fun newRule(app: AppInfo) = AppListRule().apply {
    packageName = app.packageName
    userId = app.userId
}

private fun AppListRule.edit(change: AppListRule.() -> Unit): AppListRule {
    val source = this
    return AppListRule().apply {
        packageName = source.packageName
        userId = source.userId
        whitelist = source.whitelist
        excludeSystemApps = source.excludeSystemApps
        templates = source.templates
        packages = source.packages
        change()
    }
}

private fun Array<String>.toggle(item: String): Array<String> =
    if (item in this) filter { it != item }.toTypedArray() else this + item

@Composable
internal fun AppListRuleOptions(app: AppInfo, sandboxManager: AxSandboxManager?) {
    if (sandboxManager == null) return

    var rule by remember(app.packageName, app.userId) {
        mutableStateOf<AppListRule?>(sandboxManager.getAppListRule(app.packageName, app.userId))
    }
    var showAppPicker by remember { mutableStateOf(false) }
    var showTemplatePicker by remember { mutableStateOf(false) }

    fun save(newRule: AppListRule) {
        sandboxManager.setAppListRule(newRule)
        rule = newRule
    }

    fun update(change: AppListRule.() -> Unit) {
        rule?.let { save(it.edit(change)) }
    }

    val current = rule
    PreferenceGroup(
        title = stringResource(R.string.app_list_rule_title),
        collapsible = true,
        initiallyExpanded = current != null,
    ) {
        item {
            SwitchPreference(
                title = stringResource(R.string.app_list_rule_enable_title),
                summary = stringResource(R.string.app_list_rule_enable_description),
                checked = current != null,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        save(newRule(app))
                    } else {
                        sandboxManager.removeAppListRule(app.packageName, app.userId)
                        rule = null
                    }
                },
            )
        }
        if (current != null) {
            item {
                SwitchPreference(
                    title = stringResource(R.string.app_list_whitelist_title),
                    summary = stringResource(
                        if (current.whitelist) R.string.app_list_whitelist_description_on
                        else R.string.app_list_whitelist_description_off
                    ),
                    checked = current.whitelist,
                    onCheckedChange = { update { whitelist = it } },
                )
            }
            if (current.whitelist) {
                item {
                    SwitchPreference(
                        title = stringResource(R.string.app_list_keep_system_title),
                        summary = stringResource(R.string.app_list_keep_system_description),
                        checked = current.excludeSystemApps,
                        onCheckedChange = { update { excludeSystemApps = it } },
                    )
                }
            }
            item {
                ClickablePreference(
                    title = stringResource(
                        if (current.whitelist) R.string.app_list_visible_apps
                        else R.string.app_list_hidden_apps
                    ),
                    summary = appCount(current.packages.size),
                    onClick = { showAppPicker = true },
                )
            }
            item {
                ClickablePreference(
                    title = stringResource(R.string.app_list_templates_title),
                    summary = if (current.templates.isEmpty()) {
                        stringResource(R.string.app_list_templates_none_used)
                    } else {
                        current.templates.joinToString()
                    },
                    onClick = { showTemplatePicker = true },
                )
            }
        }
    }

    if (current != null && showAppPicker) {
        AppPickerDialog(
            title = stringResource(
                if (current.whitelist) R.string.app_list_visible_apps
                else R.string.app_list_hidden_apps
            ),
            selected = current.packages,
            excludedPackage = app.packageName,
            onToggle = { update { packages = packages.toggle(it) } },
            onDismiss = { showAppPicker = false },
        )
    }

    if (current != null && showTemplatePicker) {
        TemplatePickerDialog(
            sandboxManager = sandboxManager,
            selected = current.templates,
            onToggle = { update { templates = templates.toggle(it) } },
            onTemplatesEdited = {
                rule = sandboxManager.getAppListRule(app.packageName, app.userId)
            },
            onDismiss = { showTemplatePicker = false },
        )
    }
}

@Composable
internal fun AppListTemplatesPreference() {
    val context = LocalContext.current
    val sandboxManager = remember {
        context.getSystemService(AxSandboxManager::class.java)
    } ?: return
    var showManager by remember { mutableStateOf(false) }

    PreferenceGroup(title = stringResource(R.string.app_list_rule_title)) {
        item {
            ClickablePreference(
                title = stringResource(R.string.app_list_templates_title),
                summary = stringResource(R.string.app_list_templates_description),
                icon = Icons.Outlined.VisibilityOff,
                onClick = { showManager = true },
            )
        }
    }

    if (showManager) {
        TemplateManagerDialog(
            sandboxManager = sandboxManager,
            onDismiss = { showManager = false },
        )
    }
}

@Composable
private fun appCount(count: Int): String =
    pluralStringResource(R.plurals.app_list_app_count, count, count)

@Composable
private fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        val containerColor = MaterialTheme.colorScheme.surfaceContainer
        val lightBars = containerColor.luminance() > 0.5f
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            )
            window.setDimAmount(0f)
            window.attributes = window.attributes.also {
                it.fitInsetsSides = 0
                it.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = containerColor,
            content = content,
        )
    }
}

@Composable
private fun FullScreenList(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    FullScreenDialog(onDismiss) {
        AxionScaffold(title = title, onBackClick = onDismiss, actions = actions) { paddingValues ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(paddingValues),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppPickerDialog(
    title: String,
    selected: Array<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
    excludedPackage: String? = null,
) {
    val context = LocalContext.current
    val iconFactory = remember { IconDrawableFactory.newInstance(context) }
    val iconSizePx = with(LocalDensity.current) { PickerIconSize.roundToPx() }
    val installedApps by rememberAppList(AppFilter.ALL, AppFilter.NO_OVERLAYS)
    var query by remember { mutableStateOf("") }
    var showSystemApps by remember { mutableStateOf(false) }
    val selectedPackages = remember(selected) { selected.toSet() }
    val initiallySelected = remember { selectedPackages }

    val visibleApps = remember(installedApps, query, showSystemApps) {
        installedApps.filter {
            it.packageName != excludedPackage &&
                (showSystemApps || !it.isSystem || it.packageName in initiallySelected) &&
                (it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true))
        }.sortedByDescending { it.packageName in initiallySelected }
    }
    val missingPackages = remember(installedApps, query) {
        val installed = installedApps.mapTo(HashSet(), AppEntry::packageName)
        initiallySelected.filter { it !in installed && it.contains(query, ignoreCase = true) }
    }

    val rowCount = missingPackages.size + visibleApps.size

    FullScreenList(title = title, onDismiss = onDismiss) {
        if (installedApps.isEmpty()) {
            item(key = "loading", contentType = "loading") {
                Box(
                    modifier = Modifier.fillParentMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator()
                }
            }
            return@FullScreenList
        }
        item(key = "search", contentType = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
        item(key = "filter", contentType = "filter") {
            FilterChip(
                selected = showSystemApps,
                onClick = { showSystemApps = !showSystemApps },
                label = { Text(stringResource(R.string.show_system_apps)) },
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        itemsIndexed(
            missingPackages,
            key = { _, packageName -> "missing:$packageName" },
            contentType = { _, _ -> "missing" },
        ) { index, packageName ->
            SelectableRow(
                title = packageName,
                summary = stringResource(R.string.app_list_not_installed),
                checked = packageName in selectedPackages,
                position = preferencePosition(index, rowCount),
                onClick = { onToggle(packageName) },
            )
        }
        itemsIndexed(
            visibleApps,
            key = { _, app -> app.packageName },
            contentType = { _, _ -> "app" },
        ) { index, app ->
            SelectableRow(
                title = app.label,
                summary = app.packageName,
                checked = app.packageName in selectedPackages,
                position = preferencePosition(missingPackages.size + index, rowCount),
                onClick = { onToggle(app.packageName) },
                icon = {
                    val painter = remember(app.packageName, app.userId) {
                        AppIconCache.loadIconPainter(
                            packageName = app.packageName,
                            userId = app.userId,
                            icon = app.icon,
                            iconDrawableFactory = iconFactory,
                            targetPx = iconSizePx,
                        )
                    }
                    Image(
                        painter = painter,
                        contentDescription = null,
                        modifier = Modifier.size(PickerIconSize),
                    )
                },
            )
        }
        if (rowCount == 0) {
            item(key = "empty", contentType = "empty") {
                EmptyMessage(stringResource(R.string.no_apps_found))
            }
        }
    }
}

@Composable
private fun SelectableRow(
    title: String,
    summary: String,
    checked: Boolean,
    position: PreferencePosition,
    onClick: () -> Unit,
    icon: @Composable (() -> Unit)? = null,
) {
    BasePreference(
        title = title,
        summary = summary,
        customIcon = icon,
        position = position,
        modifier = Modifier.toggleable(
            value = checked,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        ),
        widget = { Checkbox(checked = checked, onCheckedChange = null) },
    )
}

@Composable
private fun TemplatePickerDialog(
    sandboxManager: AxSandboxManager,
    selected: Array<String>,
    onToggle: (String) -> Unit,
    onTemplatesEdited: () -> Unit,
    onDismiss: () -> Unit,
) {
    var templates by remember { mutableStateOf(sandboxManager.appListTemplates) }
    var showManager by remember { mutableStateOf(false) }

    FullScreenList(
        title = stringResource(R.string.app_list_templates_title),
        onDismiss = onDismiss,
        actions = {
            FilledTonalIconButton(onClick = { showManager = true }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.app_list_templates_manage),
                )
            }
        },
    ) {
        itemsIndexed(templates, key = { _, template -> template.name }) { index, template ->
            SelectableRow(
                title = template.name,
                summary = appCount(template.packages.size),
                checked = template.name in selected,
                position = preferencePosition(index, templates.size),
                onClick = { onToggle(template.name) },
            )
        }
        if (templates.isEmpty()) {
            item { EmptyMessage(stringResource(R.string.app_list_templates_empty)) }
        }
    }

    if (showManager) {
        TemplateManagerDialog(
            sandboxManager = sandboxManager,
            onDismiss = {
                showManager = false
                templates = sandboxManager.appListTemplates
                onTemplatesEdited()
            },
        )
    }
}

@Composable
private fun TemplateManagerDialog(sandboxManager: AxSandboxManager, onDismiss: () -> Unit) {
    var templates by remember { mutableStateOf(sandboxManager.appListTemplates) }
    var editedName by remember { mutableStateOf<String?>(null) }
    var deletedName by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    fun save(name: String, packages: Array<String>) {
        sandboxManager.setAppListTemplate(AppListTemplate().also {
            it.name = name
            it.packages = packages
        })
        templates = sandboxManager.appListTemplates
    }

    FullScreenList(
        title = stringResource(R.string.app_list_templates_manage),
        onDismiss = onDismiss,
        actions = {
            FilledTonalIconButton(onClick = { showCreate = true }) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.app_list_template_create),
                )
            }
        },
    ) {
        itemsIndexed(templates, key = { _, template -> template.name }) { index, template ->
            BasePreference(
                title = template.name,
                summary = appCount(template.packages.size),
                position = preferencePosition(index, templates.size),
                modifier = Modifier.clickable { editedName = template.name },
                widget = {
                    IconButton(onClick = { deletedName = template.name }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                        )
                    }
                },
            )
        }
        if (templates.isEmpty()) {
            item { EmptyMessage(stringResource(R.string.app_list_templates_empty)) }
        }
    }

    if (showCreate) {
        CreateTemplateDialog(
            existingNames = templates.map { it.name },
            onCreate = { name ->
                showCreate = false
                save(name, emptyArray())
                editedName = name
            },
            onDismiss = { showCreate = false },
        )
    }

    templates.find { it.name == editedName }?.let { template ->
        AppPickerDialog(
            title = template.name,
            selected = template.packages,
            onToggle = { item ->
                templates.find { it.name == template.name }?.let {
                    save(it.name, it.packages.toggle(item))
                }
            },
            onDismiss = { editedName = null },
        )
    }

    deletedName?.let { name ->
        AxAlertDialog(
            onDismissRequest = { deletedName = null },
            title = { Text(stringResource(R.string.app_list_template_delete_title, name)) },
            text = { Text(stringResource(R.string.app_list_template_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        sandboxManager.removeAppListTemplate(name)
                        templates = sandboxManager.appListTemplates
                        deletedName = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletedName = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun CreateTemplateDialog(
    existingNames: List<String>,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val name = text.trim()
    val isDuplicate = name in existingNames

    AxAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_list_template_create)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.app_list_template_name)) },
                singleLine = true,
                isError = isDuplicate,
                supportingText = if (isDuplicate) {
                    { Text(stringResource(R.string.app_list_template_name_exists)) }
                } else null,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name) },
                enabled = name.isNotEmpty() && !isDuplicate,
            ) {
                Text(stringResource(R.string.action_continue))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
