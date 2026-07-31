package com.anhvu.loanpay.debugmenu

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.featurekit.contracts.DebugMenuSection

@Composable
internal fun DebugMenuScreen(
    sections: List<DebugMenuSection>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("debug_menu"),
    ) {
        Text(text = "Debug menu", style = MaterialTheme.typography.headlineSmall)
        sections.forEach { section ->
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Text(text = section.title, style = MaterialTheme.typography.titleMedium)
            section.Content()
        }
    }
}
