package dev.wafiul.kasa.ui.components

import androidx.compose.ui.text.TextStyle

/** Angka dengan tabular figures agar nominal tidak bergeser saat nilai berubah. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
