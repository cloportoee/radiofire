package de.loporto.radiofire.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object RF {
    val Bg = Color(0xFF09090C)
    val Panel = Color(0xFF15151B)
    val PanelHi = Color(0xFF23232C)
    val Text = Color(0xFFF4F4F6)
    val Dim = Color(0xFFA3A3AE)
    val Faint = Color(0xFF64646F)
    val Accent = Color(0xFFFF5A5F)
    val Live = Color(0xFFFF3B30)
    val LogoBg = Color(0xFFF3F3F5)
}

@Composable
fun RadioFireTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = RF.Accent,
            background = RF.Bg,
            onBackground = RF.Text,
            surface = RF.Panel,
            onSurface = RF.Text,
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides RF.Text) { content() }
    }
}
