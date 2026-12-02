package com.kirana.fefoguard.ui.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

object AppLanguage {
    /**
     * Hindi and Marathi texts use Latin digits (0-9) so prices, quantities and dates read the same
     * on every screen and match UPI amounts. The "-u-nu-latn" extension does not change which
     * translation is loaded.
     */
    private fun withLatinDigits(tag: String): String = if (tag == "hi" || tag == "mr") "$tag-u-nu-latn" else tag

    fun wrap(context: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return context
        val tag =
            context
                .getSharedPreferences(
                    "kirana_settings",
                    Context.MODE_PRIVATE,
                ).getString("language", "")
                .orEmpty()
        if (tag.isBlank()) return context
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocales(LocaleList(Locale.forLanguageTag(withLatinDigits(tag))))
        return context.createConfigurationContext(configuration)
    }

    fun set(
        context: Context,
        tag: String,
    ) {
        require(tag in listOf("", "en", "hi", "mr"))
        context
            .getSharedPreferences(
                "kirana_settings",
                Context.MODE_PRIVATE,
            ).edit()
            .putString("language", tag)
            .apply()
        if (Build.VERSION.SDK_INT >=
            33
        ) {
            context.getSystemService(android.app.LocaleManager::class.java).applicationLocales =
                LocaleList.forLanguageTags(withLatinDigits(tag))
        }
        (context as? Activity)?.recreate()
    }
}
