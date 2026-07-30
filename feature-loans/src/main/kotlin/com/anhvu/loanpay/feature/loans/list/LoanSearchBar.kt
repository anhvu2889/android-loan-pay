package com.anhvu.loanpay.feature.loans.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anhvu.loanpay.domain.model.LoanId

/**
 * Material 3 SearchBar over the loan book, gated by the search feature flag
 * at the call site.
 *
 * WHY: the debounce lives in the ViewModel, not here — the UI reports every
 * keystroke and the flow operator decides what hits the repository, keeping
 * the policy testable on a virtual clock.
 * // VS-IOS: SwiftUI's .searchable owns presentation state internally; the
 * M3 SearchBar hands expansion state to the caller, which routes it through
 * the same onAction pipeline as everything else.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanSearchBar(
    search: SearchUiState,
    onAction: (LoanListAction) -> Unit,
    onOpenLoan: (LoanId) -> Unit,
    modifier: Modifier = Modifier,
) {
    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = search.query,
                onQueryChange = { onAction(LoanListAction.QueryChanged(it)) },
                onSearch = { onAction(LoanListAction.QueryChanged(it)) },
                expanded = search.active,
                onExpandedChange = { onAction(LoanListAction.SearchActiveChanged(it)) },
                placeholder = { Text("Search device or customer") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.testTag("loan_search_input"),
            )
        },
        expanded = search.active,
        onExpandedChange = { onAction(LoanListAction.SearchActiveChanged(it)) },
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp).testTag("loan_search_bar"),
    ) {
        if (search.searching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().testTag("search_progress"))
        }
        if (search.query.isBlank() && search.suggestions.isNotEmpty()) {
            LazyColumn {
                items(search.suggestions) { suggestion ->
                    ListItem(
                        headlineContent = { Text(suggestion) },
                        leadingContent = { Icon(Icons.Filled.History, contentDescription = null) },
                        modifier =
                            Modifier
                                .clickable { onAction(LoanListAction.SuggestionSelected(suggestion)) }
                                .testTag("search_suggestion"),
                    )
                }
            }
        } else {
            LazyColumn {
                items(search.results, key = { it.id.value }) { loan ->
                    LoanRow(
                        loan = loan,
                        onClick = { onOpenLoan(loan.id) },
                        onRequestCallback = { onAction(LoanListAction.RequestCallback(loan.id)) },
                    )
                }
            }
        }
    }
}
