package hu.szemes.tars

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Súgó képernyő: mit tud a társ, példamondatokkal. A Beállításokból nyílik, Vissza oda visz. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BasicText(
            "← Vissza a beállításokhoz",
            style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
            modifier = Modifier.clickable { onBack() }.padding(vertical = 6.dp),
        )
        BasicText(
            "Súgó — mit tud a társ?",
            style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 20.sp),
        )
        BasicText(
            "A társad ennyit tud — mondd ki a példamondatok bármelyikét.",
            style = TextStyle(color = Color.White, fontSize = 15.sp),
        )
        HelpContent.groups.forEach { group ->
            BasicText(
                group.title,
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 17.sp),
            )
            group.items.forEach { item ->
                BasicText(
                    "• " + item.title + ": " + item.text,
                    style = TextStyle(color = Color.White, fontSize = 15.sp),
                )
                if (item.example.isNotBlank()) BasicText(
                    item.example,
                    style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp),
                )
                if (item.offline) BasicText(
                    "Internet nélkül is működik",
                    style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 13.sp),
                )
            }
        }
        BasicText(
            "Hogyan beszélj hozzá",
            style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 17.sp),
        )
        HelpContent.howTo.forEach { item ->
            BasicText(
                "• " + item.title + ": " + item.text,
                style = TextStyle(color = Color.White, fontSize = 15.sp),
            )
            if (item.example.isNotBlank()) BasicText(
                item.example,
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp),
            )
        }
        BasicText(
            "Amit nem tud",
            style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 17.sp),
        )
        HelpContent.cannotDo.forEach { line ->
            BasicText(
                "• " + line,
                style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp),
            )
        }
        BasicText(
            "← Vissza a beállításokhoz",
            style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
            modifier = Modifier.clickable { onBack() }.padding(vertical = 6.dp),
        )
    }
}
