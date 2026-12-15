package com.example.kulturizi

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.kulturizi.databinding.ItemCommentBinding

class CommentAdapter(
    private var commentList: List<Comment> = emptyList(),
    private val currentUserId: String? = null,
    private val onDeleteComment: (Comment) -> Unit = {}
) : RecyclerView.Adapter<CommentAdapter.CommentViewHolder>() {

    inner class CommentViewHolder(val binding: ItemCommentBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CommentViewHolder {
        val binding = ItemCommentBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return CommentViewHolder(binding)
    }

    override fun onBindViewHolder(holder: CommentViewHolder, position: Int) {
        val comment = commentList[position]
        holder.binding.apply {
            tvCommentUsername.text = "@${comment.username}"
            tvCommentText.text = comment.text

            tvCommentTime.text = if (comment.timestamp > 0L) {
                val rel = DateUtils.getRelativeTimeSpanString(
                    comment.timestamp,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE
                )
                "• $rel"
            } else {
                ""
            }

            if (currentUserId != null && comment.userId == currentUserId) {
                btnDeleteComment.visibility = View.VISIBLE
                btnDeleteComment.setOnClickListener { onDeleteComment(comment) }
            } else {
                btnDeleteComment.visibility = View.GONE
                btnDeleteComment.setOnClickListener(null)
            }
        }
    }

    override fun getItemCount(): Int = commentList.size

    fun updateComments(newComments: List<Comment>) {
        commentList = newComments
        notifyDataSetChanged()
    }
}