package com.kilas.ecolens.ui.home

import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.kilas.ecolens.R
import com.kilas.ecolens.data.local.SessionManager

/**
 * Manages the one-time Dashboard coach-marks tutorial.
 *
 * Call [showIfNeeded] from [HomeFragment.onViewCreated] (after a layout pass)
 * to start the walkthrough. The tutorial is never shown again once dismissed
 * or completed — the flag is persisted via [SessionManager].
 *
 * Step order:
 *  1. XP score badge   — explains the points system
 *  2. Belajar card     — learning materials
 *  3. Pindai AI card   — waste scanning
 *  4. Kuis Seru card   — quiz
 *  5. Hero banner      — main CTA shortcut
 */
class DashboardTutorialManager(
    private val fragment: Fragment,
    private val sessionManager: SessionManager
) {

    // ---------------------------------------------------------------------------
    // Step definitions
    // ---------------------------------------------------------------------------

    private data class TutorialStep(
        @IdRes val targetViewId: Int,
        @StringRes val textResId: Int
    )

    private val steps = listOf(
        TutorialStep(R.id.cardUserPoints, R.string.tutorial_points),
        TutorialStep(R.id.cardShortcutLearn, R.string.tutorial_learn),
        TutorialStep(R.id.cardShortcutScan, R.string.tutorial_scan),
        TutorialStep(R.id.cardShortcutQuiz, R.string.tutorial_quiz),
        TutorialStep(R.id.cardHeroBanner, R.string.tutorial_banner)
    )

    private var currentStepIndex = 0
    private var overlay: CoachMarkOverlay? = null

    // ---------------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------------

    /**
     * Attaches the overlay to the activity's DecorView and starts the tutorial,
     * but ONLY if the tutorial has not been completed yet.
     *
     * Must be called after the Fragment's views are fully laid out.
     */
    fun showIfNeeded() {
        if (sessionManager.hasTutorialCompleted()) return
        currentStepIndex = 0
        showCurrentStep()
    }

    /** Removes the overlay without marking the tutorial as seen. Call from onDestroyView. */
    fun removeOverlay() {
        overlay?.let { (it.parent as? ViewGroup)?.removeView(it) }
        overlay = null
    }

    // ---------------------------------------------------------------------------
    // Step navigation
    // ---------------------------------------------------------------------------

    private fun showCurrentStep() {
        val activity = fragment.activity ?: return
        val step = steps.getOrNull(currentStepIndex) ?: return finish()
        val targetView = fragment.view?.findViewById<View>(step.targetViewId) ?: return showNextStep()

        // On small phones, in landscape or with large fonts the target may be scrolled away
        targetView.requestRectangleOnScreen(Rect(0, 0, targetView.width, targetView.height), true)

        removeOverlay()
        val newOverlay = CoachMarkOverlay(activity, windowRectOf(targetView)).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            val isLast = currentStepIndex == steps.lastIndex
            card.tvCoachCounter.text =
                activity.getString(R.string.tutorial_step, currentStepIndex + 1, steps.size)
            card.tvCoachText.setText(step.textResId)
            card.btnCoachNext.setText(if (isLast) R.string.tutorial_finish else R.string.action_next)
            card.btnCoachNext.setOnClickListener { showNextStep() }
            card.btnCoachSkip.visibility = if (isLast) View.GONE else View.VISIBLE
            card.btnCoachSkip.setOnClickListener { finish() }
            alpha = 0f
        }

        overlay = newOverlay
        (activity.window.decorView as ViewGroup).addView(newOverlay)
        newOverlay.animate().alpha(1f).setDuration(250).start()
    }

    private fun showNextStep() {
        currentStepIndex++
        showCurrentStep()
    }

    private fun finish() {
        removeOverlay()
        sessionManager.setTutorialCompleted()
    }

    /** Window coordinates, not screen: the two differ in split-screen mode. */
    private fun windowRectOf(view: View): RectF {
        val location = IntArray(2)
        view.getLocationInWindow(location)
        return RectF(
            location[0].toFloat(),
            location[1].toFloat(),
            (location[0] + view.width).toFloat(),
            (location[1] + view.height).toFloat()
        )
    }
}
