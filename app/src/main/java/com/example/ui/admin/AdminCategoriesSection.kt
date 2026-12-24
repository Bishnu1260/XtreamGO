package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CategoryItem
import com.example.data.model.CategoryScope
import com.example.data.model.MediaType
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamSurfaceElevated
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary

@Composable
fun AdminManageCategoriesCard(
    categories: List<CategoryItem>,
    onSaveCategory: (name: String, scope: CategoryScope, existingId: String?) -> Unit,
    onDeleteCategory: (CategoryItem) -> Unit,
    onMoveCategory: (CategoryItem, moveUp: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onMoveCategoryToPosition: (CategoryItem, Int) -> Unit = { _, _ -> },
    onRestoreDefaultCategories: () -> Unit = {}
) {
    var expanded by remember { mutableStateOf(false) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryItem?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var scopeInput by remember { mutableStateOf(CategoryScope.ALL) }
    var filterTab by remember { mutableStateOf("ALL") }
    var positionTargetCategory by remember { mutableStateOf<CategoryItem?>(null) }
    var positionInput by remember { mutableStateOf("") }

    val displayedCategories = remember(categories, filterTab) {
        when (filterTab) {
            "HOME" -> categories.filter { it.scope != CategoryScope.LIVE_TV }
            "LIVE_TV" -> categories.filter { it.scope == CategoryScope.LIVE_TV }
            "CUSTOM" -> categories.filter { !it.id.startsWith("builtin_") }
            else -> categories
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, XtreamBorder, RoundedCornerShape(16.dp))
            .testTag("admin_manage_categories_card"),
        color = XtreamSurfaceCard
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Category,
                        contentDescription = null,
                        tint = XtreamAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Manage Categories (${categories.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = XtreamTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Create, rename, reorder or delete Home & Live TV rows",
                            style = MaterialTheme.typography.bodySmall,
                            color = XtreamTextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = {
                            editingCategory = null
                            nameInput = ""
                            scopeInput = CategoryScope.ALL
                            showEditorDialog = true
                        },
                        color = XtreamAmber,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("admin_create_category_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add Category",
                                tint = Color.Black,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Add",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_toggle_categories_btn")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Collapse Categories" else "Expand Categories",
                            tint = XtreamTextSecondary
                        )
                    }
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "All (${categories.size})",
                        "HOME" to "Home Rows (${categories.count { it.scope != CategoryScope.LIVE_TV }})",
                        "LIVE_TV" to "Live TV (${categories.count { it.scope == CategoryScope.LIVE_TV }})",
                        "CUSTOM" to "Custom (${categories.count { !it.id.startsWith("builtin_") }})"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = filterTab == key,
                            onClick = { filterTab = key },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = XtreamAmber.copy(alpha = 0.22f),
                                selectedLabelColor = XtreamAmber
                            ),
                            modifier = Modifier.testTag("admin_categories_filter_$key")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (displayedCategories.isEmpty()) {
                    Text(
                        text = "No categories in this view. Tap Add to create rows or Restore Defaults below.",
                        color = XtreamTextMuted,
                        fontSize = 12.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        displayedCategories.forEach { category ->
                            val globalIndex = categories.indexOfFirst { it.id == category.id }.coerceAtLeast(0)
                            Surface(
                                color = XtreamSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, XtreamBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_category_row_${category.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = category.name,
                                            color = XtreamTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "#${globalIndex + 1} • ${category.scope.label}" +
                                                if (category.id.startsWith("builtin_")) " • App Row" else " • Custom",
                                            color = XtreamGoldLight,
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            positionTargetCategory = category
                                            positionInput = (globalIndex + 1).toString()
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("admin_cat_pos_${category.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SwapVert,
                                            contentDescription = "Replace Category Position",
                                            tint = XtreamGoldLight,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveCategory(category, true) },
                                        enabled = globalIndex > 0,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("admin_cat_up_${category.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowUpward,
                                            contentDescription = "Move Category Up",
                                            tint = if (globalIndex > 0) XtreamAmber else XtreamTextMuted.copy(alpha = 0.4f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveCategory(category, false) },
                                        enabled = globalIndex < categories.lastIndex,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("admin_cat_down_${category.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = "Move Category Down",
                                            tint = if (globalIndex < categories.lastIndex) XtreamTextSecondary else XtreamTextMuted.copy(alpha = 0.4f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            editingCategory = category
                                            nameInput = category.name
                                            scopeInput = category.scope
                                            showEditorDialog = true
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("admin_cat_edit_${category.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Rename Category",
                                            tint = XtreamAmber,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCategory(category) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("admin_delete_category_${category.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete Category",
                                            tint = Color(0xFFFF6961),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRestoreDefaultCategories,
                    border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_restore_default_categories_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        tint = XtreamAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Restore Default App Categories",
                        color = XtreamAmber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    val posTarget = positionTargetCategory
    if (posTarget != null) {
        AlertDialog(
            onDismissRequest = { positionTargetCategory = null },
            containerColor = XtreamSurfaceCard,
            title = {
                Text(
                    text = "Set Position for '${posTarget.name}'",
                    color = XtreamTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter target position from 1 to ${categories.size.coerceAtLeast(1)} to move or replace this category's position.",
                        color = XtreamTextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = positionInput,
                        onValueChange = { next ->
                            positionInput = next.filter { it.isDigit() }
                        },
                        label = { Text("Position (1 - ${categories.size.coerceAtLeast(1)})") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_cat_pos_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = XtreamAmber,
                            unfocusedBorderColor = XtreamBorder,
                            focusedTextColor = XtreamTextPrimary,
                            unfocusedTextColor = XtreamTextPrimary
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = positionInput.toIntOrNull()
                        if (parsed != null && parsed >= 1) {
                            onMoveCategoryToPosition(posTarget, parsed.coerceIn(1, categories.size.coerceAtLeast(1)))
                            positionTargetCategory = null
                        }
                    },
                    enabled = (positionInput.toIntOrNull() ?: 0) >= 1,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = XtreamAmber,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.testTag("admin_cat_pos_confirm_btn")
                ) {
                    Text("Move Here", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { positionTargetCategory = null }) {
                    Text("Cancel", color = XtreamTextSecondary)
                }
            }
        )
    }

    if (showEditorDialog) {
        AlertDialog(
            onDismissRequest = { showEditorDialog = false },
            containerColor = XtreamSurfaceCard,
            title = {
                Text(
                    text = if (editingCategory != null) "Edit Category" else "Create Category",
                    color = XtreamTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Category Name") },
                        placeholder = { Text("e.g. Action Hits, South Cinema, Cricket Live") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_category_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = XtreamAmber,
                            unfocusedBorderColor = XtreamBorder,
                            focusedTextColor = XtreamTextPrimary,
                            unfocusedTextColor = XtreamTextPrimary
                        )
                    )
                    Text(
                        text = "Applies To",
                        color = XtreamTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CategoryScope.entries.forEach { scopeOption ->
                            FilterChip(
                                selected = scopeInput == scopeOption,
                                onClick = { scopeInput = scopeOption },
                                label = { Text(scopeOption.label, fontSize = 11.sp) },
                                modifier = Modifier.testTag("admin_category_scope_${scopeOption.name}")
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = nameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveCategory(trimmed, scopeInput, editingCategory?.id)
                            showEditorDialog = false
                        }
                    },
                    enabled = nameInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = XtreamAmber,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.testTag("admin_category_save_btn")
                ) {
                    Text(if (editingCategory != null) "Save" else "Create", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditorDialog = false }) {
                    Text("Cancel", color = XtreamTextSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminCategoryMultiSelectSection(
    availableCategories: List<CategoryItem>,
    selectedCategories: List<String>,
    selectedMediaType: MediaType,
    onToggleCategory: (String) -> Unit,
    onQuickCreateCategory: (String, CategoryScope) -> Unit,
    modifier: Modifier = Modifier
) {
    var showInlineCreate by remember { mutableStateOf(false) }
    var quickName by remember { mutableStateOf("") }

    val matchingCategories = remember(availableCategories, selectedMediaType) {
        availableCategories.filter { cat ->
            when (selectedMediaType) {
                MediaType.LIVE_TV -> cat.scope == CategoryScope.ALL || cat.scope == CategoryScope.LIVE_TV
                MediaType.SHORT_DRAMA -> cat.scope == CategoryScope.ALL || cat.scope == CategoryScope.SHORT_DRAMA
                MediaType.MOVIE -> cat.scope == CategoryScope.ALL || cat.scope == CategoryScope.MOVIE
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .testTag("admin_category_selector_section"),
        color = XtreamSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, XtreamBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Categories (${selectedCategories.size} selected)",
                        color = XtreamGoldLight,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Assign to one or more Home / Catalog categories",
                        color = XtreamTextMuted,
                        fontSize = 11.sp
                    )
                }
                Surface(
                    onClick = { showInlineCreate = !showInlineCreate },
                    color = XtreamAmber.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.8.dp, XtreamAmber.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("admin_quick_new_category_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Category",
                            tint = XtreamAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "+ New Category",
                            color = XtreamAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (showInlineCreate) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quickName,
                        onValueChange = { quickName = it },
                        label = { Text("New Category Name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_quick_category_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = XtreamAmber,
                            unfocusedBorderColor = XtreamBorder,
                            focusedTextColor = XtreamTextPrimary,
                            unfocusedTextColor = XtreamTextPrimary
                        )
                    )
                    Button(
                        onClick = {
                            val clean = quickName.trim()
                            if (clean.isNotEmpty()) {
                                val targetScope = when (selectedMediaType) {
                                    MediaType.LIVE_TV -> CategoryScope.LIVE_TV
                                    MediaType.SHORT_DRAMA -> CategoryScope.SHORT_DRAMA
                                    MediaType.MOVIE -> CategoryScope.ALL
                                }
                                onQuickCreateCategory(clean, targetScope)
                                quickName = ""
                                showInlineCreate = false
                            }
                        },
                        enabled = quickName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = XtreamAmber,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("admin_quick_category_save_btn")
                    ) {
                        Text("Create", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            if (matchingCategories.isEmpty()) {
                Text(
                    text = "Tap '+ New Category' to add a dynamic category and auto-assign this title.",
                    color = XtreamTextMuted,
                    fontSize = 11.sp
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    matchingCategories.forEach { cat ->
                        val isSelected = selectedCategories.any { it.equals(cat.name, ignoreCase = true) }
                        FilterChip(
                            selected = isSelected,
                            onClick = { onToggleCategory(cat.name) },
                            label = { Text(cat.name, fontSize = 12.sp) },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = XtreamAmber.copy(alpha = 0.22f),
                                selectedLabelColor = XtreamAmber,
                                selectedLeadingIconColor = XtreamAmber
                            ),
                            modifier = Modifier.testTag("admin_select_cat_${cat.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdminHomePinConfigCard(
    showFirstOnHome: Boolean,
    onToggleShowFirst: (Boolean) -> Unit,
    pinSection: String,
    onSelectPinSection: (String) -> Unit,
    pinOrder: Int,
    onChangePinOrder: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .testTag("admin_pin_config_card"),
        color = Color(0xFF1E1A0E),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (showFirstOnHome) XtreamAmber else XtreamBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleShowFirst(!showFirstOnHome) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (showFirstOnHome) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = null,
                        tint = if (showFirstOnHome) XtreamAmber else XtreamTextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Pin to Home",
                            color = XtreamTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Show in Top Hero Banner only, or in Pinned Spotlight Row",
                            color = XtreamTextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
                Switch(
                    checked = showFirstOnHome,
                    onCheckedChange = onToggleShowFirst,
                    modifier = Modifier.testTag("admin_show_first_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = XtreamAmber
                    )
                )
            }

            if (showFirstOnHome) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Pin Placement & Priority Order",
                    color = XtreamGoldLight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !pinSection.equals("SPOTLIGHT", ignoreCase = true),
                        onClick = { onSelectPinSection("HERO") },
                        label = { Text("Top Hero Banner", fontSize = 12.sp, maxLines = 1) },
                        leadingIcon = {
                            Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_pin_section_HERO")
                    )
                    FilterChip(
                        selected = pinSection.equals("SPOTLIGHT", ignoreCase = true),
                        onClick = { onSelectPinSection("SPOTLIGHT") },
                        label = { Text("Pinned Spotlight Row", fontSize = 12.sp, maxLines = 1) },
                        leadingIcon = {
                            Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_pin_section_SPOTLIGHT")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Pin Order (#1 shows first)",
                        color = XtreamTextSecondary,
                        fontSize = 12.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = { onChangePinOrder((pinOrder - 1).coerceIn(1, 20)) },
                            enabled = pinOrder > 1,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("admin_pin_order_minus")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "Higher Pin Priority",
                                tint = if (pinOrder > 1) XtreamAmber else XtreamTextMuted
                            )
                        }
                        Surface(
                            color = XtreamSurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, XtreamAmber.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "#${pinOrder.coerceIn(1, 20)}",
                                color = XtreamAmber,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("admin_pin_order_value")
                            )
                        }
                        IconButton(
                            onClick = { onChangePinOrder((pinOrder + 1).coerceIn(1, 20)) },
                            enabled = pinOrder < 20,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("admin_pin_order_plus")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Lower Pin Priority",
                                tint = if (pinOrder < 20) XtreamAmber else XtreamTextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
