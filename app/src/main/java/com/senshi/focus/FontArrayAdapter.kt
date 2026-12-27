package com.senshi.focus

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter

/** Dropdown popup rows live in a separate window, so they need their own font pass. */
class FontArrayAdapter(
    context: Context,
    resource: Int,
    items: List<String>,
) : ArrayAdapter<String>(context, resource, items) {
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
        super.getView(position, convertView, parent).also { FontManager.apply(it) }

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
        super.getDropDownView(position, convertView, parent).also { FontManager.apply(it) }
}
