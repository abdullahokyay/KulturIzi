package com.example.kulturizi

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.kulturizi.databinding.DialogFullscreenImageBinding
import com.example.kulturizi.databinding.ItemPostBinding

class PostAdapter(
    private var postList: List<Post> = emptyList(),
    private val currentUserId: String? = null,
    private val onDeleteClick: (Post) -> Unit = {},
    private val onEditClick: (Post) -> Unit = {},
    private val onLikeClick: (Post) -> Unit = {},
    private val onSaveClick: (Post) -> Unit = {},
    private val onPostClick: (Post) -> Unit = {}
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
        val context = holder.binding.root.context

        holder.binding.apply {
            root.setOnClickListener { onPostClick(post) }

            tvUsername.text = "@${post.username}"
            chipCategory.text = post.category
            tvPostTitle.text = post.title
            rbItemRating.rating = post.rating
            tvPostReview.text = post.review

            val isBook = post.category.equals("Kitap", ignoreCase = true)
            val bgColor = ContextCompat.getColor(
                context,
                if (isBook) R.color.badge_book_bg else R.color.badge_movie_bg
            )
            val textColor = ContextCompat.getColor(
                context,
                if (isBook) R.color.badge_book_text else R.color.badge_movie_text
            )
            chipCategory.chipBackgroundColor = ColorStateList.valueOf(bgColor)
            chipCategory.setTextColor(textColor)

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

            if (post.imageBase64.isNotBlank()) {
                val bitmap = decodeBase64ToBitmap(post.imageBase64)
                if (bitmap != null) {
                    ivPostImage.setImageBitmap(bitmap)
                    cardPostImage.visibility = View.VISIBLE
                    cardPostImage.setOnClickListener {
                        showFullscreenImage(context, bitmap)
                    }
                } else {
                    ivPostImage.setImageDrawable(null)
                    cardPostImage.visibility = View.GONE
                    cardPostImage.setOnClickListener(null)
                }
            } else {
                ivPostImage.setImageDrawable(null)
                cardPostImage.visibility = View.GONE
                cardPostImage.setOnClickListener(null)
            }

            val isLiked = currentUserId != null && post.likedBy.contains(currentUserId)
            ivLikeIcon.setImageResource(
                if (isLiked) R.drawable.ic_heart_filled
                else R.drawable.ic_heart_outline
            )
            tvLikeCount.text = post.likedBy.size.toString()
            layoutLikeAction.setOnClickListener { onLikeClick(post) }

            tvCommentCount.text = post.commentCount.toString()
            layoutCommentAction.setOnClickListener { onPostClick(post) }

            val isSaved = currentUserId != null && post.savedBy.contains(currentUserId)
            btnSavePost.setImageResource(
                if (isSaved) R.drawable.ic_bookmark_filled
                else R.drawable.ic_bookmark_outline
            )
            btnSavePost.setOnClickListener { onSaveClick(post) }

            if (currentUserId != null && post.userId == currentUserId) {
                btnDeletePost.visibility = View.VISIBLE
                btnEditPost.visibility = View.VISIBLE
                btnDeletePost.setOnClickListener { onDeleteClick(post) }
                btnEditPost.setOnClickListener { onEditClick(post) }
            } else {
                btnDeletePost.visibility = View.GONE
                btnEditPost.visibility = View.GONE
                btnDeletePost.setOnClickListener(null)
                btnEditPost.setOnClickListener(null)
            }
        }
    }

    private fun showFullscreenImage(context: Context, bitmap: Bitmap) {
        val dialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val dialogBinding = DialogFullscreenImageBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(dialogBinding.root)

        dialogBinding.ivFullscreenImage.setImageBitmap(bitmap)
        dialogBinding.btnCloseFullscreen.setOnClickListener { dialog.dismiss() }
        dialogBinding.root.setOnClickListener { dialog.dismiss() }

        dialog.show()
    }

    private fun decodeBase64ToBitmap(base64Str: String): Bitmap? = try {
        val decodedBytes = Base64.decode(base64Str, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
    } catch (e: Exception) {
        null
    }

    override fun getItemCount(): Int = postList.size

    fun updatePosts(newPosts: List<Post>) {
        postList = newPosts
        notifyDataSetChanged()
    }
}