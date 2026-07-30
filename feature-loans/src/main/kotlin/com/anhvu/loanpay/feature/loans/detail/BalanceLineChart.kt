package com.anhvu.loanpay.feature.loans.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.model.InstallmentStatus
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.featurekit.money.MoneyFormatter
import com.anhvu.loanpay.featurekit.preview.PreviewFixtures
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme
import java.math.BigDecimal

/**
 * Balance over time: principal at the start, stepping down at each PAID
 * installment — drawn with Canvas, the current recommended approach for a
 * chart this small (a charting library would be more code than the chart).
 * // VS-IOS: the iOS twin uses Swift Charts' LineMark; Compose has no bundled
 * chart DSL, so the primitive IS the API.
 *
 * FINTECH: the y-scale derives from BigDecimal amounts converted to Float
 * ONLY for pixel mapping — display geometry, never arithmetic. The numbers
 * users read still come from AmountText/MoneyFormatter.
 */
@Composable
fun BalanceLineChart(
    loan: Loan,
    modifier: Modifier = Modifier,
) {
    val points = balancePoints(loan)
    if (points.size < 2) return
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.surfaceVariant
    val description =
        "Balance declined from ${MoneyFormatter.spoken(loan.principal)} " +
            "to ${MoneyFormatter.spoken(loan.outstanding)}"

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(120.dp)
                .semantics { contentDescription = description },
    ) {
        val maxY =
            points
                .first()
                .second
                .toFloat()
                .coerceAtLeast(1f)
        val stepX = size.width / (points.size - 1)

        // Light horizontal gridlines at 0%, 50%, 100% of principal.
        listOf(0f, 0.5f, 1f).forEach { fraction ->
            val y = size.height * (1f - fraction)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
        }

        val path = Path()
        points.forEachIndexed { index, (_, balance) ->
            val x = index * stepX
            val y = size.height * (1f - balance.toFloat() / maxY)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 5f))
    }
}

/** (installment index, balance after it) — index 0 is the starting principal. */
private fun balancePoints(loan: Loan): List<Pair<Int, BigDecimal>> {
    var balance = loan.principal.amount
    val points = mutableListOf(0 to balance)
    loan.installments.forEachIndexed { index, installment ->
        if (installment.status == InstallmentStatus.PAID) {
            balance -= installment.amount.amount
        }
        points += (index + 1) to balance
    }
    return points
}

@Preview(showBackground = true)
@Composable
private fun BalanceLineChartPreview() {
    LoanPayTheme {
        BalanceLineChart(loan = PreviewFixtures.activeLoan)
    }
}
