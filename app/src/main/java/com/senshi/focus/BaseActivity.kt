package com.senshi.focus

import androidx.appcompat.app.AppCompatActivity

/** Shared font refresh for every page, including pages opened after changing the setting. */
abstract class BaseActivity : AppCompatActivity() {
    override fun onResume() {
        super.onResume()
        window.decorView.post { FontManager.apply(window.decorView) }
    }
}
