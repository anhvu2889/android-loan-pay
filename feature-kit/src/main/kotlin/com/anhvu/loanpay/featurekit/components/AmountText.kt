package com.anhvu.loanpay.featurekit.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.featurekit.money.MoneyFormatter
import com.anhvu.loanpay.featurekit.preview.PreviewFixtures
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * THE way an amount reaches the screen. No feature formats Money by hand —
 * one component means one place where locale, minor units and the spoken
 * form are correct.
 *
 * A11y: the content description is the SPOKEN currency form ("412 US dollars
 * and 50 cents"), never the visual string, so TalkBack does not spell out
 * symbols or read digits one by one.
 */
@Composable
fun AmountText(
    amount: Money,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
) {
    // KOTLIN: remember(amount) — formatting is pure and Money is a stable
    // value type, so recomposition with an unchanged amount reuses both strings.
    val display = remember(amount) { MoneyFormatter.display(amount) }
    val spoken = remember(amount) { MoneyFormatter.spoken(amount) }
    Text(
        text = display,
        style = style,
        modifier = modifier.semantics { contentDescription = spoken },
    )
}

@Preview(showBackground = true)
@Composable
private fun AmountTextPreview() {
    LoanPayTheme {
        AmountText(amount = PreviewFixtures.activeLoan.outstanding)
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun AmountTextLargeFontPreview() {
    LoanPayTheme {
        AmountText(amount = PreviewFixtures.activeLoan.outstanding)
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AmountTextDarkPreview() {
    LoanPayTheme {
        AmountText(amount = PreviewFixtures.activeLoan.outstanding)
    }
}
