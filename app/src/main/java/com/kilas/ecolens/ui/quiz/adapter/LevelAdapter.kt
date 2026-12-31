package com.kilas.ecolens.ui.quiz.adapter

import android.content.Context
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.kilas.ecolens.R
import com.kilas.ecolens.data.model.QuizLevel
import com.kilas.ecolens.databinding.ItemQuizLevelBinding
import com.kilas.ecolens.util.formatNumber

class LevelAdapter(
    private var levels: List<QuizLevel> = emptyList(),
    private val onLevelClick: (QuizLevel) -> Unit
) : RecyclerView.Adapter<LevelAdapter.ViewHolder>() {

    fun submitList(newLevels: List<QuizLevel>) {
        levels = newLevels
        notifyDataSetChanged()
    }

    inner class ViewHolder(val binding: ItemQuizLevelBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemQuizLevelBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val level = levels[position]

        holder.binding.tvLevelTitle.text = level.title
        holder.binding.tvLevelSubtitle.text = level.subtitle

        if (level.isUnlocked) {
            holder.binding.tvLevelBadge.text = holder.itemView.context.formatNumber(level.levelId.toLong())
            holder.binding.tvLevelBadge.visibility = View.VISIBLE
            holder.binding.imgLockIcon.visibility = View.GONE
            holder.binding.cardLevel.alpha = 1.0f

            // Dynamic stars: one star per question, filled (gold) if answered correctly,
            // empty (gray) otherwise. Never attempted -> show nothing.
            val total = level.totalQuestionsAttempted
            val correct = level.correctCount.coerceIn(0, total.coerceAtLeast(0))
            holder.binding.tvStars.text = if (total > 0) {
                buildStarSpannable(holder.itemView.context, correct, total)
            } else {
                ""
            }
            holder.binding.tvStars.contentDescription = if (total > 0) {
                holder.itemView.context.getString(R.string.stars_description, correct, total)
            } else {
                null
            }

            holder.binding.cardLevel.setOnClickListener {
                onLevelClick(level)
            }
        } else {
            holder.binding.tvLevelBadge.visibility = View.INVISIBLE
            holder.binding.imgLockIcon.visibility = View.VISIBLE
            holder.binding.cardLevel.alpha = 0.6f
            holder.binding.tvStars.text = ""
            holder.binding.cardLevel.setOnClickListener {
                Toast.makeText(it.context, R.string.level_locked, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun getItemCount(): Int = levels.size

    /**
     * Builds a SpannableString of [total] star characters where the first [correct]
     * stars are filled (★, colored gold via R.color.star_active) and the rest are
     * empty (☆, colored gray via R.color.star_inactive).
     */
    private fun buildStarSpannable(context: Context, correct: Int, total: Int): SpannableString {
        val starsText = "★".repeat(correct) + "☆".repeat(total - correct)
        val spannable = SpannableString(starsText)

        val activeColor = ContextCompat.getColor(context, R.color.star_active)
        val inactiveColor = ContextCompat.getColor(context, R.color.star_inactive)

        for (i in starsText.indices) {
            val color = if (i < correct) activeColor else inactiveColor
            spannable.setSpan(
                ForegroundColorSpan(color),
                i,
                i + 1,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return spannable
    }
}