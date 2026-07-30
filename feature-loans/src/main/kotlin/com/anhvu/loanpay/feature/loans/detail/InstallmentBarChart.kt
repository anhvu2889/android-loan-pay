package com.anhvu.loanpay.feature.loans.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.model.Installment
import com.anhvu.loanpay.domain.model.InstallmentStatus
import com.anhvu.loanpay.featurekit.preview.PreviewFixtures
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Repayment progress: one bar per installment, colored by status, with a
 * dashed "today" rule overlaid at today's position in the schedule's date
 * range — the same chart the iOS twin draws.
 *
 * A11y: the whole chart is ONE semantic node ("8 of 12 installments paid,
 * 1 overdue") — bar-by-bar colors are never the only carrier of meaning.
 */
@Composable
fun InstallmentBarChart(
    installments: List<Installment>,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    if (installments.isEmpty()) return
    val paid = installments.count { it.status == InstallmentStatus.PAID }
    val overdue = installments.count { it.status == InstallmentStatus.OVERDUE }
    val description =
        buildString {
            append("$paid of ${installments.size} installments paid")
            if (overdue > 0) append(", $overdue overdue")
        }
    val todayFraction = todayFraction(installments, today)
    val ruleColor = MaterialTheme.colorScheme.onSurface

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(32.dp)
                .semantics { contentDescription = description }
                // KOTLIN: drawWithContent draws the bars (the content) first,
                // then the today-rule on top — Canvas layering without a Canvas
                // composable wrapping the layout.
                .drawWithContent {
                    drawContent()
                    todayFraction?.let { fraction ->
                        val x = size.width * fraction
                        drawLine(
                            color = ruleColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                        )
                    }
                },
    ) {
        installments.forEach { installment ->
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .padding(horizontal = 1.dp)
                        .background(installment.status.barColor()),
            )
        }
    }
}

/** Where "today" falls between the first and last due date, or null when outside. */
private fun todayFraction(
    installments: List<Installment>,
    today: LocalDate,
): Float? {
    val first = installments.first().dueDate
    val last = installments.last().dueDate
    val total = ChronoUnit.DAYS.between(first, last).toFloat()
    if (total <= 0f) return null
    val elapsed = ChronoUnit.DAYS.between(first, today).toFloat()
    return (elapsed / total).takeIf { it in 0f..1f }
}

@Composable
private fun InstallmentStatus.barColor(): Color =
    when (this) {
        InstallmentStatus.PAID -> MaterialTheme.colorScheme.primary
        InstallmentStatus.DUE -> MaterialTheme.colorScheme.tertiary
        InstallmentStatus.OVERDUE -> MaterialTheme.colorScheme.error
        InstallmentStatus.UPCOMING -> MaterialTheme.colorScheme.surfaceVariant
    }

@Preview(showBackground = true)
@Composable
private fun InstallmentBarChartPreview() {
    LoanPayTheme {
        InstallmentBarChart(
            installments = PreviewFixtures.activeLoan.installments,
            today = LocalDate.of(2026, 5, 20),
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InstallmentBarChartDarkPreview() {
    LoanPayTheme {
        Box(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
            InstallmentBarChart(
                installments = PreviewFixtures.overdueLoan.installments,
                today = LocalDate.of(2026, 5, 20),
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
