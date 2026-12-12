package com.github.kr328.clash.design.util

import android.animation.ValueAnimator
import androidx.recyclerview.widget.RecyclerView
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.view.ActivityBarLayout
import com.github.kr328.clash.design.view.ObservableScrollView

private class AppBarElevationController(
    private val activityBar: ActivityBarLayout
) {
    private var animator: ValueAnimator? = null

    var elevated: Boolean = false
        set(value) {
            if (field == value)
                return

            field = value

            animator?.end()

            val target = if (value) {
                activityBar.context.getPixels(R.dimen.toolbar_elevation).toFloat()
            } else {
                0f
            }
            animator = ValueAnimator.ofFloat(activityBar.elevation, target).apply {
                addUpdateListener {
                    activityBar.elevation = it.animatedValue as Float
                }

                start()
            }
        }
}

fun RecyclerView.bindAppBarElevation(activityBar: ActivityBarLayout) {
    addOnScrollListener(object : RecyclerView.OnScrollListener() {
        private val controller = AppBarElevationController(activityBar)

        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            controller.elevated = !recyclerView.isTop
        }
    })
}

fun ObservableScrollView.bindAppBarElevation(activityBar: ActivityBarLayout) {
    val controller = AppBarElevationController(activityBar)

    onScroll = { controller.elevated = scrollX != 0 || scrollY != 0 }
}
