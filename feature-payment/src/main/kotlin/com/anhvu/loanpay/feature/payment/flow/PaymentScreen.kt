package com.anhvu.loanpay.feature.payment.flow

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.payment.PaymentContext
import com.anhvu.loanpay.featurekit.components.AmountText
import com.anhvu.loanpay.featurekit.components.PrimaryButton
import com.anhvu.loanpay.featurekit.components.ShimmerBlock
import com.anhvu.loanpay.featurekit.components.StateContainer
import com.anhvu.loanpay.featurekit.components.rememberReducedMotion
import com.anhvu.loanpay.featurekit.preview.PreviewFixtures
import com.anhvu.loanpay.featurekit.theme.LoanPayTheme

/**
 * Renders the payment state machine. Exhaustive over PaymentState — a new
 * state is a compile error here until the screen decides how to show it.
 */
@Composable
fun PaymentScreen(
    state: PaymentState,
    onAction: (PaymentAction) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        PaymentState.Loading ->
            Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
                ShimmerBlock(modifier = Modifier.fillMaxWidth().size(80.dp))
                ShimmerBlock(modifier = Modifier.fillMaxWidth().size(48.dp).padding(top = 8.dp))
            }
        is PaymentState.LoadFailed ->
            StateContainer(
                error = state.error,
                onRetry = { onAction(PaymentAction.RetryLoad) },
                modifier = modifier,
            ) {}
        is PaymentState.Ready ->
            PaymentForm(
                context = state.context,
                selectedMethod = state.selectedMethod,
                paying = false,
                error = null,
                onAction = onAction,
                modifier = modifier,
            )
        is PaymentState.Paying ->
            PaymentForm(
                context = state.context,
                selectedMethod = state.selectedMethod,
                paying = true,
                error = null,
                onAction = onAction,
                modifier = modifier,
            )
        is PaymentState.Failed ->
            PaymentForm(
                context = state.context,
                selectedMethod = state.selectedMethod,
                paying = false,
                error = state.error.userMessage,
                onAction = onAction,
                modifier = modifier,
            )
        PaymentState.SessionExpired -> SessionExpiredContent(onAction = onAction, modifier = modifier)
        PaymentState.Maintenance -> MaintenanceContent(modifier = modifier)
        is PaymentState.Success -> SuccessContent(state = state, onDone = onDone, modifier = modifier)
    }
}

@Composable
private fun PaymentForm(
    context: PaymentContext,
    selectedMethod: PaymentMethodId,
    paying: Boolean,
    error: String?,
    onAction: (PaymentAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp).testTag("payment_form")) {
        Text(text = "Pay installment", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = context.loan.deviceModel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SummaryRow(label = "Installment") { AmountText(amount = context.amountDue) }
        SummaryRow(label = "Processing fee") { AmountText(amount = context.fee) }
        SummaryRow(label = "Total") {
            AmountText(amount = context.total, style = MaterialTheme.typography.titleMedium)
        }

        Text(
            text = "Payment method",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
        )
        context.methods.forEach { method ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = method.id == selectedMethod,
                            enabled = !paying,
                            onClick = { onAction(PaymentAction.SelectMethod(method.id)) },
                        ).testTag("method_${method.id.value}"),
            ) {
                RadioButton(selected = method.id == selectedMethod, onClick = null)
                Text(
                    text = method.lastFourDigits?.let { "${method.label} ••$it" } ?: method.label,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }

        if (error != null) {
            // A11y: outcome changes are announced — liveRegion makes TalkBack
            // read the failure without focus having to move to it.
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                modifier =
                    Modifier
                        .padding(top = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("payment_error"),
            )
            Text(
                text = "You won't be charged twice — retrying resumes the same payment.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        PrimaryButton(
            text = if (error != null) "Try again" else "Pay now",
            onClick = { onAction(PaymentAction.Pay) },
            loading = paying,
            testTag = "pay_button",
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    modifier: Modifier = Modifier,
    amount: @Composable () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        amount()
    }
}

@Composable
private fun SessionExpiredContent(
    onAction: (PaymentAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("session_expired"),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Your session expired",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            text = "Sign in again to continue. Your payment was not taken.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        PrimaryButton(
            text = "Sign in and continue",
            onClick = { onAction(PaymentAction.Resume) },
            testTag = "resume_button",
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }
}

@Composable
private fun MaintenanceContent(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(24.dp)
                // A11y: the kill switch state is ANNOUNCED — a TalkBack user
                // hears why the pay button vanished instead of wondering.
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("payment_maintenance"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.Build,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Payments are briefly unavailable",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = "We're doing maintenance. Your loan is unaffected — please try again shortly.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun SuccessContent(
    state: PaymentState.Success,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    // The checkmark springs in — unless the user disabled animations, in
    // which case it simply appears.
    val scale = remember { Animatable(if (reducedMotion) 1f else 0.6f) }
    LaunchedEffect(Unit) {
        // Physical confirmation the moment the receipt exists.
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (!reducedMotion) {
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
    }
    // FINTECH: back from the confirmation must NOT return to the pay form —
    // a consumed confirmation is not re-visitable, because re-visiting reads
    // as "maybe I should pay again". Back means Done.
    BackHandler(onBack = onDone)
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("payment_success"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp).scale(scale.value),
        )
        Text(
            text = "Payment received",
            style = MaterialTheme.typography.headlineSmall,
            modifier =
                Modifier
                    .padding(top = 16.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
        AmountText(amount = state.receipt.amount, style = MaterialTheme.typography.titleLarge)
        Text(
            text = "Receipt ${state.receipt.receiptId}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        PrimaryButton(
            text = "Done",
            onClick = onDone,
            testTag = "success_done",
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PaymentReadyPreview() {
    LoanPayTheme {
        PaymentScreen(
            state =
                PaymentState.Ready(
                    context = previewContext(),
                    selectedMethod = PaymentMethodId("pm-1"),
                ),
            onAction = {},
            onDone = {},
        )
    }
}

@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun PaymentMaintenancePreview() {
    LoanPayTheme {
        PaymentScreen(state = PaymentState.Maintenance, onAction = {}, onDone = {})
    }
}

private fun previewContext(): PaymentContext =
    PaymentContext(
        loan = PreviewFixtures.activeLoan,
        methods =
            listOf(
                PaymentMethod(
                    id = PaymentMethodId("pm-1"),
                    label = "Visa card",
                    kind = PaymentMethod.Kind.CARD,
                    lastFourDigits = "4242",
                ),
            ),
        fee = Money.of("0.50", PreviewFixtures.usd),
    )
