package com.senshi.focus

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.textfield.TextInputLayout

/** Applies the user's font choice to XML and dynamically-created controls alike. */
object FontManager {
    private const val PREFERENCES = "wish_machine_appearance"
    private const val CUTE_FONT = "cute_font"

    fun useCuteFont(context: Context): Boolean = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        .getBoolean(CUTE_FONT, true)

    fun setUseCuteFont(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit().putBoolean(CUTE_FONT, enabled).apply()
    }

    fun apply(root: View, context: Context = root.context) {
        val cute = useCuteFont(context)
        val cuteTypeface = if (cute) ResourcesCompat.getFont(context, R.font.zcool_kuaile) else null
        applyRecursively(root, cuteTypeface)
    }

    fun apply(dialog: AlertDialog) {
        dialog.window?.decorView?.let(::apply)
    }

    private fun applyRecursively(view: View, cuteTypeface: Typeface?) {
        if (view is TextInputLayout) {
            // TextInputLayout draws expanded and collapsed hints itself.
            view.setTypeface(cuteTypeface ?: Typeface.DEFAULT)
        }
        if (view is TextView) {
            val style = view.typeface?.style ?: Typeface.NORMAL
            view.typeface = if (cuteTypeface == null) {
                Typeface.create(Typeface.DEFAULT, style)
            } else {
                Typeface.create(cuteTypeface, style)
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) applyRecursively(view.getChildAt(index), cuteTypeface)
        }
    }
}
