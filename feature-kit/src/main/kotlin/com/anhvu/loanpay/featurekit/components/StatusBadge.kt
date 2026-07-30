package com.anhvu.loanpay.featurekit.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.featurekit.theme.DangerRed
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme
import com.anhvu.loanpay.featurekit.theme.NeutralSlate
import com.anhvu.loanpay.featurekit.theme.SuccessGreen
import com.anhvu.loanpay.featurekit.theme.WarningAmber

/**
 * Loan status as icon + text on a tinted surface.
 *
 * A11y: NEVER color-only. The icon shape and the label carry the same
 * information as the tint, so the badge survives color-blindness, grayscale
 * mode and monochrome e-ink displays. The row merges into one spoken unit.
 */
@Composable
fun StatusBadge(
    status: LoanStatus,
    modifier: Modifier = Modifier,
) {
    val visual = status.visual()
    Surface(
        color = visual.tint.copy(alpha = 0.12f),
        contentColor = visual.tint,
        shape = MaterialTheme.shapes.small,
        // KOTLIN: semantics(mergeDescendants = true) — TalkBack reads
        // "Overdue" once, not an unlabeled icon followed by a text node.
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = visual.icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp).padding(end = 2.dp),
            )
            Text(
                text = visual.label,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

private data class StatusVisual(
    val label: String,
    val icon: ImageVector,
    val tint: Color,
)

private fun LoanStatus.visual(): StatusVisual =
    when (this) {
        LoanStatus.ACTIVE -> StatusVisual("Active", Icons.Filled.Schedule, SuccessGreen)
        LoanStatus.OVERDUE -> StatusVisual("Overdue", Icons.Filled.Warning, WarningAmber)
        LoanStatus.PAID_OFF -> StatusVisual("Paid off", Icons.Filled.CheckCircle, NeutralSlate)
        LoanStatus.DEFAULTED -> StatusVisual("Defaulted", Icons.Filled.Error, DangerRed)
    }

@Preview(showBackground = true)
@Composable
private fun StatusBadgePreview() {
    LoanPayTheme {
        Row {
            LoanStatus.entries.forEach { StatusBadge(status = it, modifier = Modifier.padding(2.dp)) }
        }
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun StatusBadgeLargeFontPreview() {
    LoanPayTheme {
        StatusBadge(status = LoanStatus.OVERDUE)
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StatusBadgeDarkPreview() {
    LoanPayTheme {
        StatusBadge(status = LoanStatus.ACTIVE)
    }
}
