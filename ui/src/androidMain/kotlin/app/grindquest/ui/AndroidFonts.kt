package app.grindquest.ui

import android.content.res.AssetManager
import androidx.compose.ui.text.font.Font

fun fontsFrom(assets: AssetManager) = FontSource { file, weight -> Font("fonts/$file.ttf", assets, weight) }
