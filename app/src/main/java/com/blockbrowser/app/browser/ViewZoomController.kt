package com.blockbrowser.app.browser

import android.view.View
import android.view.ViewGroup

/**
 * Page zoom by view scaling: the page view is laid out at parent size / zoom
 * (which changes the CSS viewport) and then scaled by zoom, so it fills its parent.
 * Touch input is mapped back automatically by Android's view transform.
 */
class ViewZoomController(private val view: View, initialPercent: Int) {

    private var percent: Int = initialPercent.coerceIn(MIN_ZOOM, MAX_ZOOM)
    private var parentRef: ViewGroup? = null

    private val parentLayoutListener =
        View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateSize() }

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            attachParent()
            applyScale()
            updateSize()
        }

        override fun onViewDetachedFromWindow(v: View) {
            detachParent()
        }
    }

    init {
        view.addOnAttachStateChangeListener(attachListener)
    }

    fun setPercent(newPercent: Int) {
        percent = newPercent.coerceIn(MIN_ZOOM, MAX_ZOOM)
        attachParent()
        applyScale()
        updateSize()
    }

    private fun applyScale() {
        val factor = percent / 100f
        view.pivotX = 0f
        view.pivotY = 0f
        view.scaleX = factor
        view.scaleY = factor
    }

    private fun attachParent() {
        val parent = view.parent as? ViewGroup
        if (parent === parentRef) return
        detachParent()
        parentRef = parent
        parent?.addOnLayoutChangeListener(parentLayoutListener)
    }

    private fun detachParent() {
        parentRef?.removeOnLayoutChangeListener(parentLayoutListener)
        parentRef = null
    }

    private fun updateSize() {
        val parent = view.parent as? ViewGroup ?: return
        if (parent.width <= 0 || parent.height <= 0) return
        val lp = view.layoutParams ?: return
        val factor = percent / 100f
        val width: Int
        val height: Int
        if (percent == 100) {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = ViewGroup.LayoutParams.MATCH_PARENT
        } else {
            width = (parent.width / factor).toInt().coerceAtLeast(1)
            height = (parent.height / factor).toInt().coerceAtLeast(1)
        }
        if (lp.width != width || lp.height != height) {
            lp.width = width
            lp.height = height
            view.layoutParams = lp
        }
    }

    fun release() {
        detachParent()
        view.removeOnAttachStateChangeListener(attachListener)
    }

    companion object {
        const val MIN_ZOOM = 50
        const val MAX_ZOOM = 200
    }
}
