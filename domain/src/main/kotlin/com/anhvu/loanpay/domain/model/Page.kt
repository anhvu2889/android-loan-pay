package com.anhvu.loanpay.domain.model

/**
 * One page of a paginated collection. Pagination is modeled manually end-to-end
 * (repository → ViewModel → UI) to keep the whole mechanism inspectable.
 * // VS-IOS: mirrors the iOS twin's hand-rolled pagination one-to-one. On a
 * production Android app Paging3 is the platform library for this; it is
 * deliberately not used here so the dedupe guard, reset-on-refresh and
 * end-of-list logic stay visible instead of vanishing into a library.
 */
data class Page<T>(
    val items: List<T>,
    val index: Int,
    val isLast: Boolean,
)

data class PageRequest(
    val index: Int,
    val size: Int = DEFAULT_SIZE,
) {
    companion object {
        const val DEFAULT_SIZE = 20
        val first: PageRequest = PageRequest(index = 0)
    }
}
