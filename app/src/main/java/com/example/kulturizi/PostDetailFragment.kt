package com.example.kulturizi

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.text.format.DateUtils
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.kulturizi.databinding.DialogFullscreenImageBinding
import com.example.kulturizi.databinding.FragmentPostDetailBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class PostDetailFragment : Fragment(R.layout.fragment_post_detail) {

    private var _binding: FragmentPostDetailBinding? = null
    private val binding get() = _binding!!

    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    private var postListener: ListenerRegistration? = null
    private var commentsListener: ListenerRegistration? = null
    private lateinit var commentAdapter: CommentAdapter
    private var currentPost: Post? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPostDetailBinding.bind(view)

        val postId = arguments?.getString("postId").orEmpty()
        if (postId.isBlank()) {
            Toast.makeText(requireContext(), "Gönderi bulunamadı", Toast.LENGTH_SHORT).show()
            return
        }

        commentAdapter = CommentAdapter(
            currentUserId = auth.currentUser?.uid,
            onDeleteComment = { comment -> confirmDeleteComment(postId, comment) }
        )

        binding.rvComments.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = commentAdapter
        }

        binding.btnSendComment.setOnClickListener {
            val text = binding.etComment.text.toString().trim()
            if (text.isEmpty()) {
                binding.etComment.error = "Yorum boş olamaz"
                return@setOnClickListener
            }
            sendComment(postId, text)
        }

        binding.layoutDetailLike.setOnClickListener {
            currentPost?.let { toggleLikePost(it) }
        }

        binding.btnSaveDetailPost.setOnClickListener {
            currentPost?.let { toggleSavePost(it) }
        }

        listenToPost(postId)
        listenToComments(postId)
    }

    private fun listenToPost(postId: String) {
        postListener = db.collection("posts").document(postId)
            .addSnapshotListener { snapshot, error ->
                if (!isAdded || _binding == null) return@addSnapshotListener
                if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener

                val post = snapshot.toObject(Post::class.java) ?: return@addSnapshotListener
                currentPost = post
                bindPostDetail(post)
            }
    }

    private fun bindPostDetail(post: Post) {
        val context = requireContext()
        binding.apply {
            tvDetailUsername.text = "@${post.username}"
            chipDetailCategory.text = post.category
            tvDetailTitle.text = post.title
            rbDetailRating.rating = post.rating
            tvDetailReview.text = post.review

            val isBook = post.category.equals("Kitap", ignoreCase = true)
            val bgColor = ContextCompat.getColor(
                context,
                if (isBook) R.color.badge_book_bg else R.color.badge_movie_bg
            )
            val textColor = ContextCompat.getColor(
                context,
                if (isBook) R.color.badge_book_text else R.color.badge_movie_text
            )
            chipDetailCategory.chipBackgroundColor = ColorStateList.valueOf(bgColor)
            chipDetailCategory.setTextColor(textColor)

            tvDetailTimestamp.text = if (post.timestamp > 0L) {
                val rel = DateUtils.getRelativeTimeSpanString(
                    post.timestamp,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE
                )
                "• $rel"
            } else {
                ""
            }

            if (post.imageBase64.isNotBlank()) {
                val bitmap = decodeBase64ToBitmap(post.imageBase64)
                if (bitmap != null) {
                    ivDetailImage.setImageBitmap(bitmap)
                    cardDetailImage.visibility = View.VISIBLE
                    cardDetailImage.setOnClickListener { showFullscreenImage(context, bitmap) }
                } else {
                    cardDetailImage.visibility = View.GONE
                }
            } else {
                cardDetailImage.visibility = View.GONE
            }

            val uid = auth.currentUser?.uid
            val isLiked = uid != null && post.likedBy.contains(uid)
            ivDetailLikeIcon.setImageResource(
                if (isLiked) R.drawable.ic_heart_filled
                else R.drawable.ic_heart_outline
            )
            tvDetailLikeCount.text = post.likedBy.size.toString()

            val isSaved = uid != null && post.savedBy.contains(uid)
            btnSaveDetailPost.setImageResource(
                if (isSaved) R.drawable.ic_bookmark_filled
                else R.drawable.ic_bookmark_outline
            )

            if (uid != null && post.userId == uid) {
                btnEditDetailPost.visibility = View.VISIBLE
                btnEditDetailPost.setOnClickListener {
                    val bundle = Bundle().apply { putString("postId", post.postId) }
                    findNavController().navigate(
                        R.id.action_postDetailFragment_to_addPostFragment,
                        bundle
                    )
                }
            } else {
                btnEditDetailPost.visibility = View.GONE
                btnEditDetailPost.setOnClickListener(null)
            }
        }
    }

    private fun listenToComments(postId: String) {
        commentsListener = db.collection("posts").document(postId)
            .collection("comments")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (!isAdded || _binding == null) return@addSnapshotListener
                if (error != null || snapshot == null) return@addSnapshotListener

                val comments = snapshot.toObjects(Comment::class.java)
                commentAdapter.updateComments(comments)
                binding.tvCommentsHeader.text = "Yorumlar (${comments.size})"
                binding.tvEmptyComments.visibility = if (comments.isEmpty()) View.VISIBLE else View.GONE
            }
    }

    private fun sendComment(postId: String, text: String) {
        val currentUser = auth.currentUser ?: return
        binding.btnSendComment.isEnabled = false

        db.collection("users").document(currentUser.uid).get()
            .addOnSuccessListener { doc ->
                val fallbackName = currentUser.email?.substringBefore("@") ?: "Okur"
                val username = doc.getString("username")?.takeIf { it.isNotBlank() } ?: fallbackName
                writeCommentDocument(postId, currentUser.uid, username, text)
            }
            .addOnFailureListener {
                val fallbackName = currentUser.email?.substringBefore("@") ?: "Okur"
                writeCommentDocument(postId, currentUser.uid, fallbackName, text)
            }
    }

    private fun writeCommentDocument(postId: String, userId: String, username: String, text: String) {
        val commentRef = db.collection("posts").document(postId)
            .collection("comments").document()

        val newComment = Comment(
            commentId = commentRef.id,
            postId = postId,
            userId = userId,
            username = username,
            text = text,
            timestamp = System.currentTimeMillis()
        )

        commentRef.set(newComment)
            .addOnSuccessListener {
                db.collection("posts").document(postId)
                    .update("commentCount", FieldValue.increment(1))

                if (!isAdded || _binding == null) return@addOnSuccessListener
                binding.btnSendComment.isEnabled = true
                binding.etComment.text?.clear()
            }
            .addOnFailureListener { e ->
                if (!isAdded || _binding == null) return@addOnFailureListener
                binding.btnSendComment.isEnabled = true
                Toast.makeText(requireContext(), "Yorum gönderilemedi: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun confirmDeleteComment(postId: String, comment: Comment) {
        if (comment.commentId.isBlank()) return

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Yorumu Sil")
            .setMessage("Bu yorumu silmek istediğine emin misin?")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sil") { _, _ ->
                db.collection("posts").document(postId)
                    .collection("comments").document(comment.commentId)
                    .delete()
                    .addOnSuccessListener {
                        db.collection("posts").document(postId)
                            .update("commentCount", FieldValue.increment(-1))
                    }
            }
            .show()
    }

    private fun toggleLikePost(post: Post) {
        val uid = auth.currentUser?.uid ?: return
        if (post.postId.isBlank()) return

        val postRef = db.collection("posts").document(post.postId)
        val action = if (post.likedBy.contains(uid)) {
            FieldValue.arrayRemove(uid)
        } else {
            FieldValue.arrayUnion(uid)
        }
        postRef.update("likedBy", action)
    }

    private fun toggleSavePost(post: Post) {
        val uid = auth.currentUser?.uid ?: return
        if (post.postId.isBlank()) return

        val postRef = db.collection("posts").document(post.postId)
        val isSaved = post.savedBy.contains(uid)
        val action = if (isSaved) {
            FieldValue.arrayRemove(uid)
        } else {
            FieldValue.arrayUnion(uid)
        }

        postRef.update("savedBy", action)
            .addOnSuccessListener {
                if (isAdded) {
                    val msg = if (isSaved) "Kaydedilenlerden çıkarıldı" else "Listene kaydedildi"
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { e ->
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        "Kaydetme işlemi başarısız: ${e.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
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

    override fun onDestroyView() {
        postListener?.remove()
        commentsListener?.remove()
        super.onDestroyView()
        _binding = null
    }
}