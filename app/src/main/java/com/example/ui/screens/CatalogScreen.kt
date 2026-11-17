package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.SatelliteCategory
import com.example.domain.SatelliteTelemetry
import com.example.ui.OrbitLinkUiState
import com.example.ui.components.FormatUtils
import com.example.ui.components.SatelliteDetailContent

@Composable
fun CatalogScreen(
    state: OrbitLinkUiState,
    onSelectSatellite: (Int) -> Unit,
    onOpenSatelliteInfo: (Int) -> Unit,
    onTogglePin: (Int) -> Unit,
    onAlignDish: (Int) -> Unit,
    onCreateAlert: (SatelliteTelemetry) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf<SatelliteCategory?>(null) }
    var pinnedOnly by remember { mutableStateOf(false) }

    val filtered = remember(state.telemetryList, searchQuery, categoryFilter, pinnedOnly, state.pinnedNoradIds) {
        state.telemetryList.filter { tel ->
            val sat = tel.satellite
            val matchesQuery = searchQuery.isBlank() ||
                sat.name.contains(searchQuery, ignoreCase = true) ||
                sat.noradId.toString().contains(searchQuery) ||
                sat.operator.contains(searchQuery, ignoreCase = true) ||
                sat.cosparId.contains(searchQuery, ignoreCase = true)
            val matchesCat = categoryFilter == null || sat.category == categoryFilter
            val matchesPin = !pinnedOnly || state.pinnedNoradIds.contains(sat.noradId)
            matchesQuery && matchesCat && matchesPin
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpandedLayout = maxWidth >= 720.dp

        if (isExpandedLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CatalogListColumn(
                    filtered = filtered,
                    selectedNoradId = state.selectedNoradId,
                    pinnedIds = state.pinnedNoradIds,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    categoryFilter = categoryFilter,
                    onCategoryChange = { categoryFilter = it },
                    pinnedOnly = pinnedOnly,
                    onPinnedOnlyChange = { pinnedOnly = it },
                    onCardClick = { onSelectSatellite(it) },
                    onTogglePin = onTogglePin,
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                ) {
                    state.selectedTelemetry?.let { detailTel ->
                        SatelliteDetailContent(
                            telemetry = detailTel,
                            passes = state.selectedPasses,
                            currentTimeMillis = state.currentTimeMillis,
                            isPinned = state.pinnedNoradIds.contains(detailTel.satellite.noradId),
                            showCloseButton = false,
                            onClose = {},
                            onTogglePin = onTogglePin,
                            onAlignDish = onAlignDish,
                            onCreateAlert = onCreateAlert,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        )
                    }
                }
            }
        } else {
            CatalogListColumn(
                filtered = filtered,
                selectedNoradId = state.selectedNoradId,
                pinnedIds = state.pinnedNoradIds,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                categoryFilter = categoryFilter,
                onCategoryChange = { categoryFilter = it },
                pinnedOnly = pinnedOnly,
                onPinnedOnlyChange = { pinnedOnly = it },
                onCardClick = { onOpenSatelliteInfo(it) },
                onTogglePin = onTogglePin,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun CatalogListColumn(
    filtered: List<SatelliteTelemetry>,
    selectedNoradId: Int,
    pinnedIds: Set<Int>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    categoryFilter: SatelliteCategory?,
    onCategoryChange: (SatelliteCategory?) -> Unit,
    pinnedOnly: Boolean,
    onPinnedOnlyChange: (Boolean) -> Unit,
    onCardClick: (Int) -> Unit,
    onTogglePin: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search satellite name, NORAD ID, operator...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search catalog",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = "Clear search"
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("catalog_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = pinnedOnly,
                onClick = { onPinnedOnlyChange(!pinnedOnly) },
                label = { Text("Pinned (${pinnedIds.size})", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary
                )
            )
            FilterChip(
                selected = categoryFilter == null,
                onClick = { onCategoryChange(null) },
                label = { Text("All", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary
                )
            )
            SatelliteCategory.entries.forEach { cat ->
                FilterChip(
                    selected = categoryFilter == cat,
                    onClick = { onCategoryChange(if (categoryFilter == cat) null else cat) },
                    label = { Text(cat.shortCode, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        if (filtered.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No matching satellites",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Try clearing your filter or searching another NORAD ID.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(filtered, key = { it.satellite.noradId }) { tel ->
                    val sat = tel.satellite
                    val isSelected = sat.noradId == selectedNoradId
                    val isPinned = pinnedIds.contains(sat.noradId)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("catalog_card_${sat.noradId}")
                            .clickable { onCardClick(sat.noradId) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (tel.isAboveHorizon) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Icon(
                                    imageVector = FormatUtils.categoryIcon(sat.category),
                                    contentDescription = sat.category.label,
                                    tint = if (tel.isAboveHorizon) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(20.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = sat.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(5.dp),
                                        color = if (tel.isAboveHorizon) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest
                                    ) {
                                        Text(
                                            text = if (tel.isAboveHorizon) "VISIBLE" else "MASKED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (tel.isAboveHorizon) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "#${sat.noradId} • ${sat.orbitalBand} • Alt ${"%.0f".format(tel.altitudeKm)} km • Az ${"%.0f".format(tel.azimuthDeg)}° El ${"%.0f".format(tel.elevationDeg)}°",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = { onTogglePin(sat.noradId) },
                                modifier = Modifier.testTag("pin_btn_${sat.noradId}")
                            ) {
                                Icon(
                                    imageVector = if (isPinned) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                    contentDescription = if (isPinned) "Unpin satellite" else "Pin satellite",
                                    tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
