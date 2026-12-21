package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsInputComponent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.domain.model.FeatureStatus
import com.example.ui.theme.MurshidThemeTokens

@Composable
fun FeatureStatusBadge(
    status: FeatureStatus,
    modifier: Modifier = Modifier
) {
    val extended = MurshidThemeTokens.extended
    val (bgColor, fgColor, icon) = when (status) {
        FeatureStatus.IMPLEMENTED -> Triple(
            extended.statusActiveBg,
            extended.statusActiveText,
            Icons.Outlined.CheckCircle
        )
        FeatureStatus.INFRASTRUCTURE_READY -> Triple(
            extended.statusInfraBg,
            extended.statusInfraText,
            Icons.Outlined.SettingsInputComponent
        )
        FeatureStatus.PLANNED -> Triple(
            extended.statusPlannedBg,
            extended.statusPlannedText,
            Icons.Outlined.Schedule
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(0.5.dp, fgColor.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = status.labelTr,
                style = MaterialTheme.typography.labelSmall,
                color = fgColor,
                maxLines = 1
            )
        }
    }
}
