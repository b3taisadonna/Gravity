package com.blockbrowser.app.ui

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.appcompat.content.res.AppCompatResources
import com.blockbrowser.app.R

/**
 * Draws a clear focus frame on remote-control (D-pad) navigation for every clickable
 * and focusable view. It also applies to views that are added later, for example
 * Speed Dial tiles, tab pills or menu rows.
 */
object TvFocus {
    fun install(root: View) {
        attach(root)
    }

    private fun attach(view: View) {
        // Web content draws itself; a frame around the whole page is not wanted.
        if (view is org.mozilla.geckoview.GeckoView || view is WebView) return
        applyHighlight(view)
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) attach(view.getChildAt(index))
            view.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    child?.let { attach(it) }
                }

                override fun onChildViewRemoved(parent: View?, child: View?) = Unit
            })
        }
    }

    private fun applyHighlight(view: View) {
        if (!view.isFocusable && !view.isClickable) return
        if (view.foreground != null) return
        val drawable = AppCompatResources.getDrawable(view.context, R.drawable.focus_highlight) ?: return
        view.foreground = drawable
    }
}
