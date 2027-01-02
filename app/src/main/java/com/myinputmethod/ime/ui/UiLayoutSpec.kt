package com.myinputmethod.ime.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Global layout & bottom-safe-lift specification shared across EVERY screen and full-screen dialog.
 *
 * Why this guarantees 100% uniform bottom clearance:
 * 1. Material 3 [Scaffold] already includes system status + navigation bar insets in `innerPadding`.
 * 2. [appScaffoldContent] applies `padding(innerPadding)` + `consumeWindowInsets(innerPadding)` +
 *    `imePadding()` so navigation bar is never double-counted and IME smoothly lifts all pages.
 * 3. Every scrollable list/column uses [ListContentPadding] (uniform 48.dp bottom lift) with no
 *    ad-hoc per-page bottom Spacers.
 */
object UiLayoutSpec {
    val HorizontalPadding = 16.dp
    val TopPadding = 8.dp
    val BottomSafeLift = 48.dp
    val SectionSpacing = 14.dp

    val ListContentPadding = PaddingValues(
        start = HorizontalPadding,
        end = HorizontalPadding,
        top = TopPadding,
        bottom = BottomSafeLift
    )

    fun Modifier.appScaffoldContent(innerPadding: PaddingValues): Modifier =
        this
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
            .imePadding()
}
