package com.monettv.launcher.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.monettv.launcher.data.AppLanguage

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.EN }

fun tr(en: String, id: String, lang: AppLanguage): String =
    if (lang == AppLanguage.EN) en else id

@Composable
fun s(en: String, id: String): String =
    if (LocalAppLanguage.current == AppLanguage.EN) en else id
