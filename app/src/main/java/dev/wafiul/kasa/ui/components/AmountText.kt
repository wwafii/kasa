package dev.wafiul.kasa.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import dev.wafiul.kasa.util.MoneyFormatter

@Composable
fun AmountText(
    amount: Long,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = MaterialTheme.typography.titleMedium
) {
    Text(
        text = MoneyFormatter.formatRupiah(amount),
        modifier = modifier,
        color = color,
        style = style.copy(fontFeatureSettings = "tnum")
    )
}
