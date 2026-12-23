package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.model.QuranReciter
import com.example.domain.model.QuranReciters
import com.example.domain.model.ReciterStyleCategory
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.arabicTermTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReciterPickerBottomSheet(
    selectedReciterId: String,
    onReciterSelected: (QuranReciter) -> Unit,
    onDismiss: () -> Unit,
    reciters: List<QuranReciter> = QuranReciters.all
) {
    val extended = MurshidThemeTokens.extended
    var selectedCategory by remember { mutableStateOf<ReciterStyleCategory?>(null) }

    val filteredReciters = remember(reciters, selectedCategory) {
        if (selectedCategory == null) reciters else reciters.filter { it.styleCategory == selectedCategory }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.RecordVoiceOver,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Kâri (Okuyucu) Seçin",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Seçiminiz 114 surenin tamamında ayet bazlı sesli tilavete uygulanır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Style Filter Chips (Tümü / Mücevved / Mürattel / Muallim)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("Tümü (${reciters.size})") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reciter_filter_all")
                )
                val mujawwadCount = reciters.count { it.styleCategory == ReciterStyleCategory.MUJAWWAD }
                FilterChip(
                    selected = selectedCategory == ReciterStyleCategory.MUJAWWAD,
                    onClick = { selectedCategory = ReciterStyleCategory.MUJAWWAD },
                    label = { Text("Mücevved ($mujawwadCount)") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reciter_filter_mujawwad")
                )
                val murattalCount = reciters.count { it.styleCategory == ReciterStyleCategory.MURATTAL }
                FilterChip(
                    selected = selectedCategory == ReciterStyleCategory.MURATTAL,
                    onClick = { selectedCategory = ReciterStyleCategory.MURATTAL },
                    label = { Text("Mürattel ($murattalCount)") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reciter_filter_murattal")
                )
                val muallimCount = reciters.count { it.styleCategory == ReciterStyleCategory.MUALLIM }
                FilterChip(
                    selected = selectedCategory == ReciterStyleCategory.MUALLIM,
                    onClick = { selectedCategory = ReciterStyleCategory.MUALLIM },
                    label = { Text("Muallim ($muallimCount)") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reciter_filter_muallim")
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(filteredReciters, key = { it.id }) { reciter ->
                    val selected = reciter.id == selectedReciterId
                    val isMujawwad = reciter.styleCategory == ReciterStyleCategory.MUJAWWAD
                    val isMuallim = reciter.styleCategory == ReciterStyleCategory.MUALLIM
                    val badgeBg = when {
                        selected -> MaterialTheme.colorScheme.primary
                        isMujawwad -> extended.goldSubtleBg
                        isMuallim -> extended.statusActiveBg
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val badgeFg = when {
                        selected -> MaterialTheme.colorScheme.onPrimary
                        isMujawwad -> extended.goldAccent
                        isMuallim -> extended.statusActiveText
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onReciterSelected(reciter) }
                            .testTag("reciter_option_${reciter.id}"),
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(
                            width = if (selected) 1.25.dp else 0.7.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = reciter.nameTr,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = badgeBg
                                        ) {
                                            Text(
                                                text = "${reciter.styleTr} • ${reciter.bitrateKbps} kbps",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeFg,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = reciter.nameArabic,
                                            style = arabicTermTextStyle(16f),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "Seçili",
                                            tint = extended.statusActiveText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = reciter.descriptionTr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
