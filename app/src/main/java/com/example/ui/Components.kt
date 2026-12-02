package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppMode
import com.example.data.PollChoice
import com.example.data.QuestionStatus
import com.example.ui.theme.LocalPollSignalColors
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ModeSwitcherPill(
    currentMode: AppMode,
    onModeSelected: (AppMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ModeTabItem(
                selected = currentMode == AppMode.SERVER,
                title = "Server Mode",
                subtitle = "Ask & Tally",
                icon = Icons.Rounded.CellTower,
                onClick = { onModeSelected(AppMode.SERVER) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_server_button")
            )
            ModeTabItem(
                selected = currentMode == AppMode.RESPONDER,
                title = "Responder",
                subtitle = "Slave / Vote",
                icon = Icons.Rounded.HowToVote,
                onClick = { onModeSelected(AppMode.RESPONDER) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_responder_button")
            )
        }
    }
}

@Composable
private fun ModeTabItem(
    selected: Boolean,
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "mode_tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "mode_tab_fg"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = if (selected) 0.85f else 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PollStatusPill(status: QuestionStatus) {
    val signalColors = LocalPollSignalColors.current
    val isOpen = status == QuestionStatus.OPEN
    val bgColor = if (isOpen) signalColors.yesContainer else MaterialTheme.colorScheme.surfaceVariant
    val fgColor = if (isOpen) signalColors.yesAccent else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fgColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isOpen) "LIVE" else "CLOSED",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fgColor
            )
        }
    }
}

@Composable
fun LiveBreakdownBar(
    yesCount: Int,
    noCount: Int,
    maybeCount: Int,
    modifier: Modifier = Modifier
) {
    val signalColors = LocalPollSignalColors.current
    val total = (yesCount + noCount + maybeCount).coerceAtLeast(1)
    val hasVotes = (yesCount + noCount + maybeCount) > 0

    val yesFraction by animateFloatAsState(
        targetValue = if (hasVotes) yesCount.toFloat() / total else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "yes_bar"
    )
    val noFraction by animateFloatAsState(
        targetValue = if (hasVotes) noCount.toFloat() / total else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "no_bar"
    )
    val maybeFraction by animateFloatAsState(
        targetValue = if (hasVotes) maybeCount.toFloat() / total else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "maybe_bar"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (hasVotes) {
            Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                if (yesFraction > 0.001f) {
                    Box(
                        modifier = Modifier
                            .weight(yesFraction)
                            .fillMaxHeight()
                            .background(signalColors.yesAccent)
                    )
                }
                if (maybeFraction > 0.001f) {
                    Box(
                        modifier = Modifier
                            .weight(maybeFraction)
                            .fillMaxHeight()
                            .background(signalColors.maybeAccent)
                    )
                }
                if (noFraction > 0.001f) {
                    Box(
                        modifier = Modifier
                            .weight(noFraction)
                            .fillMaxHeight()
                            .background(signalColors.noAccent)
                    )
                }
            }
        }
    }
}

@Composable
fun ChoiceBadge(choice: PollChoice) {
    val signalColors = LocalPollSignalColors.current
    val (bg, fg, icon) = when (choice) {
        PollChoice.YES -> Triple(signalColors.yesContainer, signalColors.yesAccent, Icons.Rounded.CheckCircle)
        PollChoice.NO -> Triple(signalColors.noContainer, signalColors.noAccent, Icons.Rounded.Close)
        PollChoice.MAYBE -> Triple(signalColors.maybeContainer, signalColors.maybeAccent, Icons.AutoMirrored.Rounded.Help)
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = choice.label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = choice.label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}

@Composable
fun ActionBannerCard(
    banner: ActionBanner,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (banner.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val fg = if (banner.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = banner.message,
                style = MaterialTheme.typography.bodyMedium,
                color = fg,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss message",
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

fun formatRelativeOrTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "Just now"
    val formatter = SimpleDateFormat("h:mm a", Locale.getDefault())
    return formatter.format(timestamp.toDate())
}
