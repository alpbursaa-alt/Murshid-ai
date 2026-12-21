package com.example.ui.screens.tajweed

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.repository.ArabicLettersCatalog
import com.example.domain.model.ArabicLetterInfo
import com.example.domain.model.MakhrajZone
import com.example.ui.theme.MurshidThemeTokens
import com.example.ui.theme.arabicTermTextStyle
import java.util.Locale

/**
 * Interactive schematic diagram illustrating the 5 classical Makharij zones
 * (al-Jawf, al-Halq, al-Lisan, ash-Shafatan, al-Khayshum) paired with a selectable
 * 28-letter Arabic phonetic explorer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InteractiveMakharijExplorerCard(
    selectedZone: MakhrajZone,
    selectedLetter: ArabicLetterInfo?,
    onSelectZone: (MakhrajZone) -> Unit,
    onSelectLetter: (ArabicLetterInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extended = MurshidThemeTokens.extended
    var ttsReady by remember { mutableStateOf(false) }
    var ttsNoteTr by remember { mutableStateOf<String?>(null) }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = instance?.setLanguage(Locale.forLanguageTag("ar"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
        instance
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    val lettersInZone = remember(selectedZone) { ArabicLettersCatalog.lettersForZone(selectedZone) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, extended.goldAccent.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Etkileşimli Mahreç Diyagramı ve Harf Gezgini",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Temel şematik eğitim görseli (el-Mukaddimetü'l-Cezeriyye — 5 ana bölge).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Schematic Sagittal Articulation Canvas
            MakharijSchematicCanvas(
                selectedZone = selectedZone,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
            )

            // 5 Zone Selector Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MakhrajZone.entries.forEach { zone ->
                    FilterChip(
                        selected = zone == selectedZone,
                        onClick = { onSelectZone(zone) },
                        label = { Text(zone.titleTr.substringBefore(" ("), style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("makhraj_zone_${zone.name.lowercase()}")
                    )
                }
            }

            // Active Zone Summary
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(selectedZone.titleTr, style = MaterialTheme.typography.titleSmall)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = selectedZone.titleArabic,
                                style = arabicTermTextStyle(18f),
                                color = extended.goldAccent
                            )
                        }
                    }
                    Text(
                        text = selectedZone.shortExplanationTr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Selectable Letters in Zone
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    lettersInZone.forEach { letter ->
                        val isSelected = selectedLetter?.glyph == letter.glyph
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectLetter(letter)
                                    ttsNoteTr = null
                                }
                                .testTag("letter_chip_${letter.nameTr}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (isSelected) 1.dp else 0.75.dp,
                                color = if (letter.isHeavy) extended.goldAccent
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            )
                        ) {
                            Text(
                                text = letter.glyph,
                                style = arabicTermTextStyle(24f),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Selected Letter Detail Panel
            selectedLetter?.let { letter ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = extended.statusActiveBg.copy(alpha = 0.35f),
                    border = BorderStroke(0.75.dp, extended.statusActiveText.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${letter.nameTr} (${if (letter.isHeavy) "Kalın / İsti'lâ" else "İnce / İstifâl"})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = letter.sifatSummaryTr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.goldAccent
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = letter.sampleWordArabic,
                                    style = arabicTermTextStyle(24f),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Text(
                            text = "Çıkış noktası: ${letter.articulationDetailTr}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedButton(
                            onClick = {
                                if (ttsReady) {
                                    tts.speak(letter.sampleWordArabic, TextToSpeech.QUEUE_FLUSH, null, "letter_${letter.nameTr}")
                                    ttsNoteTr = "Yardımcı cihaz sesi (TTS) oynatıldı — otoriter kâri kaydı değildir; kıraat için doğrulanmış hoca/kâri kaydını esas alın."
                                } else {
                                    ttsNoteTr = "Bu cihazda Arapça yardımcı ses paketi yüklü değil. Doğrulanmış Fâtiha kâri kayıtlarını ders içinden dinleyebilirsiniz."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Harfi Dinle (Yardımcı Önizleme)", style = MaterialTheme.typography.labelMedium)
                        }

                        if (!ttsNoteTr.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = extended.statusPlannedText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = ttsNoteTr.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MakharijSchematicCanvas(
    selectedZone: MakhrajZone,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val baseLine = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    val surfaceFill = MaterialTheme.colorScheme.surfaceContainerLow
    val inactiveZone = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val activeZone = extended.goldAccent.copy(alpha = 0.72f)
    val activeStroke = extended.goldAccent

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawRoundRect(
            color = surfaceFill,
            cornerRadius = CornerRadius(24f, 24f),
            size = size
        )

        // Outer stylized vocal tract silhouette (nose -> palate -> lips -> tongue -> throat)
        val outlinePath = Path().apply {
            moveTo(w * 0.16f, h * 0.30f) // nose tip
            lineTo(w * 0.42f, h * 0.16f) // nasal bridge / cavity top
            cubicTo(w * 0.66f, h * 0.16f, w * 0.76f, h * 0.35f, w * 0.76f, h * 0.88f) // back throat
            lineTo(w * 0.60f, h * 0.88f) // front throat wall
            lineTo(w * 0.56f, h * 0.64f) // lower mouth
            lineTo(w * 0.24f, h * 0.62f) // lower lip
            lineTo(w * 0.24f, h * 0.50f) // mouth opening
            lineTo(w * 0.30f, h * 0.42f) // upper lip
            close()
        }
        drawPath(outlinePath, color = baseLine, style = Stroke(width = 3.5f))

        // 1. Al-Khayshum (Nasal cavity)
        drawRoundRect(
            color = if (selectedZone == MakhrajZone.AL_KHAYSHUM) activeZone else inactiveZone,
            topLeft = Offset(w * 0.28f, h * 0.22f),
            size = Size(w * 0.30f, h * 0.13f),
            cornerRadius = CornerRadius(18f, 18f)
        )
        if (selectedZone == MakhrajZone.AL_KHAYSHUM) {
            drawRoundRect(
                color = activeStroke,
                topLeft = Offset(w * 0.28f, h * 0.22f),
                size = Size(w * 0.30f, h * 0.13f),
                cornerRadius = CornerRadius(18f, 18f),
                style = Stroke(width = 3f)
            )
        }

        // 2. Ash-Shafatan (Lips)
        drawCircle(
            color = if (selectedZone == MakhrajZone.ASH_SHAFATAN) activeZone else inactiveZone,
            radius = h * 0.12f,
            center = Offset(w * 0.23f, h * 0.55f)
        )
        if (selectedZone == MakhrajZone.ASH_SHAFATAN) {
            drawCircle(
                color = activeStroke,
                radius = h * 0.12f,
                center = Offset(w * 0.23f, h * 0.55f),
                style = Stroke(width = 3f)
            )
        }

        // 3. Al-Lisan (Tongue)
        drawRoundRect(
            color = if (selectedZone == MakhrajZone.AL_LISAN) activeZone else inactiveZone,
            topLeft = Offset(w * 0.33f, h * 0.46f),
            size = Size(w * 0.26f, h * 0.15f),
            cornerRadius = CornerRadius(24f, 24f)
        )
        if (selectedZone == MakhrajZone.AL_LISAN) {
            drawRoundRect(
                color = activeStroke,
                topLeft = Offset(w * 0.33f, h * 0.46f),
                size = Size(w * 0.26f, h * 0.15f),
                cornerRadius = CornerRadius(24f, 24f),
                style = Stroke(width = 3f)
            )
        }

        // 4. Al-Jawf (Oral/Throat empty space)
        drawRoundRect(
            color = if (selectedZone == MakhrajZone.AL_JAWF) activeZone else inactiveZone,
            topLeft = Offset(w * 0.36f, h * 0.36f),
            size = Size(w * 0.28f, h * 0.08f),
            cornerRadius = CornerRadius(14f, 14f)
        )
        if (selectedZone == MakhrajZone.AL_JAWF) {
            drawRoundRect(
                color = activeStroke,
                topLeft = Offset(w * 0.36f, h * 0.36f),
                size = Size(w * 0.28f, h * 0.08f),
                cornerRadius = CornerRadius(14f, 14f),
                style = Stroke(width = 3f)
            )
        }

        // 5. Al-Halq (Throat)
        drawRoundRect(
            color = if (selectedZone == MakhrajZone.AL_HALQ) activeZone else inactiveZone,
            topLeft = Offset(w * 0.62f, h * 0.48f),
            size = Size(w * 0.12f, h * 0.36f),
            cornerRadius = CornerRadius(18f, 18f)
        )
        if (selectedZone == MakhrajZone.AL_HALQ) {
            drawRoundRect(
                color = activeStroke,
                topLeft = Offset(w * 0.62f, h * 0.48f),
                size = Size(w * 0.12f, h * 0.36f),
                cornerRadius = CornerRadius(18f, 18f),
                style = Stroke(width = 3f)
            )
        }
    }
}
