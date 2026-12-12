package com.example.kulturizi

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.kulturizi.databinding.ItemPostBinding

class PostAdapter(
    private var postList: List<Post> = emptyList(),
    private val currentUserId: String? = null,
    private val onDeleteClick: (Post) -> Unit = {}
) : RecyclerView.Adapter<PostAdapter.PostViewHolder>() {

    inner class PostViewHolder(val binding: ItemPostBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PostViewHolder {
        val binding = ItemPostBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return PostViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PostViewHolder, position: Int) {
        val post = postList[position]
        holder.binding.apply {
            tvUsername.text = "@${post.username}"
            chipCategory.text = post.category
            tvPostTitle.text = post.title
            rbItemRating.rating = post.rating
            tvPostReview.text = post.review

            tvTimestamp.text = if (post.timestamp > 0L) {
                val relativeTime = DateUtils.getRelativeTimeSpanString(
                    post.timestamp,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE
                )
                "• $relativeTime"
            } else {
                ""
            }

            // Sadece kullanıcının kendi gönderisinde silme butonunu göster
            if (currentUserId != null && post.userId == currentUserId) {
                btnDeletePost.visibility = View.VISIBLE
                btnDeletePost.setOnClickListener { onDeleteClick(post) }
            } else {
                btnDeletePost.visibility = View.GONE
                btnDeletePost.setOnClickListener(null)
            }
        }
    }

    override fun getItemCount(): Int = postList.size

    fun updatePosts(newPosts: List<Post>) {
        postList = newPosts
        notifyDataSetChanged()
    }
}