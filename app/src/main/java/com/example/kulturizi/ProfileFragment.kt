package com.example.kulturizi

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.kulturizi.databinding.FragmentProfileBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale

class ProfileFragment : Fragment(R.layout.fragment_profile) {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var myPostsListener: ListenerRegistration? = null
    private lateinit var myPostsAdapter: PostAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentProfileBinding.bind(view)

        myPostsAdapter = PostAdapter(
            currentUserId = auth.currentUser?.uid,
            onDeleteClick = { post -> confirmDeletePost(post) },
            onEditClick = { post ->
                val bundle = Bundle().apply { putString("postId", post.postId) }
                findNavController().navigate(R.id.action_profileFragment_to_addPostFragment, bundle)
            },
            onLikeClick = { post -> toggleLikePost(post) },
            onPostClick = { post ->
                val bundle = Bundle().apply { putString("postId", post.postId) }
                findNavController().navigate(R.id.action_profileFragment_to_postDetailFragment, bundle)
            }
        )

        binding.rvMyPosts.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = myPostsAdapter
        }

        loadUserInfo()
        loadMyPosts()

        binding.btnLogout.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Çıkış Yap")
                .setMessage("Hesabından çıkış yapmak istediğine emin misin?")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Çıkış Yap") { _, _ ->
                    auth.signOut()
                    findNavController().navigate(R.id.action_profileFragment_to_authFragment)
                }
                .show()
        }
    }

    private fun loadUserInfo() {
        val currentUser = auth.currentUser ?: return
        binding.tvProfileEmail.text = currentUser.email

        db.collection("users").document(currentUser.uid).get()
            .addOnSuccessListener { doc ->
                if (!isAdded || _binding == null) return@addOnSuccessListener
                val fallbackName = currentUser.email?.substringBefore("@") ?: "Kullanıcı"
                val username = doc.getString("username")?.takeIf { it.isNotBlank() } ?: fallbackName
                binding.tvProfileUsername.text = "@$username"
            }
    }

    private fun loadMyPosts() {
        val uid = auth.currentUser?.uid ?: return

        myPostsListener = db.collection("posts")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                if (!isAdded || _binding == null) return@addSnapshotListener

                if (error != null) {
                    Toast.makeText(
                        requireContext(),
                        "Hata: ${error.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    val myPosts = snapshot.toObjects(Post::class.java)
                        .sortedByDescending { it.timestamp }

                    val bookCount = myPosts.count { it.category.equals("Kitap", ignoreCase = true) }
                    val movieCount = myPosts.count { it.category.equals("Film", ignoreCase = true) }
                    val totalLikes = myPosts.sumOf { it.likedBy.size }
                    val avgRating = if (myPosts.isNotEmpty()) {
                        myPosts.map { it.rating }.average()
                    } else {
                        0.0
                    }

                    binding.tvPostCount.text = "${myPosts.size} Paylaşım • $bookCount Kitap • $movieCount Film"
                    binding.tvAverageRating.text = if (myPosts.isNotEmpty()) {
                        String.format(
                            Locale.getDefault(),
                            "Ortalama Puan: %.1f / 5.0 • %d Beğeni",
                            avgRating,
                            totalLikes
                        )
                    } else {
                        "Ortalama Puan: - • 0 Beğeni"
                    }

                    myPostsAdapter.updatePosts(myPosts)
                    binding.tvEmptyProfilePosts.visibility =
                        if (myPosts.isEmpty()) View.VISIBLE else View.GONE
                }
            }
    }

    private fun toggleLikePost(post: Post) {
        val uid = auth.currentUser?.uid ?: return
        if (post.postId.isBlank()) return

        val postRef = db.collection("posts").document(post.postId)
        val updateAction = if (post.likedBy.contains(uid)) {
            FieldValue.arrayRemove(uid)
        } else {
            FieldValue.arrayUnion(uid)
        }

        postRef.update("likedBy", updateAction)
            .addOnFailureListener { e ->
                if (isAdded) {
                    Toast.makeText(
                        requireContext(),
                        "Beğeni güncellenemedi: ${e.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
    }

    private fun confirmDeletePost(post: Post) {
        if (post.postId.isBlank()) return

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("İncelemeyi Sil")
            .setMessage("\"${post.title}\" için yazdığın incelemeyi silmek istiyor musun?")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sil") { _, _ ->
                db.collection("posts").document(post.postId)
                    .delete()
                    .addOnSuccessListener {
                        if (isAdded) {
                            Toast.makeText(requireContext(), "İnceleme silindi", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .addOnFailureListener { e ->
                        if (isAdded) {
                            Toast.makeText(requireContext(), "Silinemedi: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                    }
            }
            .show()
    }

    override fun onDestroyView() {
        myPostsListener?.remove()
        myPostsListener = null
        super.onDestroyView()
        _binding = null
    }
}