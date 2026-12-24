package app.grindquest.ui

import androidx.compose.ui.text.platform.Font

val BundledFonts = FontSource { file, weight -> Font("fonts/$file.ttf", weight) }
