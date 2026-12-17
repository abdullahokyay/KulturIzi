package com.example.kulturizi

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.kulturizi.databinding.FragmentHomeBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class HomeFragment : Fragment(R.layout.fragment_home) {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var postsListener: ListenerRegistration? = null

    private lateinit var postAdapter: PostAdapter
    private var allPosts: List<Post> = emptyList()
    private var selectedCategory: String = "Tümü"
    private var searchQuery: String = ""

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHomeBinding.bind(view)

        postAdapter = PostAdapter(
            currentUserId = auth.currentUser?.uid,
            onDeleteClick = { post -> confirmDeletePost(post) },
            onEditClick = { post ->
                val bundle = Bundle().apply { putString("postId", post.postId) }
                findNavController().navigate(R.id.action_homeFragment_to_addPostFragment, bundle)
            },
            onLikeClick = { post -> toggleLikePost(post) },
            onSaveClick = { post -> toggleSavePost(post) },
            onPostClick = { post ->
                val bundle = Bundle().apply { putString("postId", post.postId) }
                findNavController().navigate(R.id.action_homeFragment_to_postDetailFragment, bundle)
            }
        )

        binding.rvPosts.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = postAdapter
        }

        setupFilters()
        listenToPosts()
    }

    private fun setupFilters() {
        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedCategory = when (checkedIds.firstOrNull()) {
                R.id.chipBook -> "Kitap"
                R.id.chipMovie -> "Film"
                else -> "Tümü"
            }
            applyFilters()
        }

        binding.etSearch.doAfterTextChanged { text ->
            searchQuery = text?.toString()?.trim().orEmpty()
            applyFilters()
        }
    }

    private fun listenToPosts() {
        postsListener = db.collection("posts")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (!isAdded || _binding == null) return@addSnapshotListener

                if (error != null) {
                    Toast.makeText(
                        requireContext(),
                        "Akış yüklenemedi: ${error.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    allPosts = snapshot.toObjects(Post::class.java)
                    applyFilters()
                }
            }
    }

    private fun applyFilters() {
        if (_binding == null) return

        val filtered = allPosts.filter { post ->
            val matchesCategory = selectedCategory == "Tümü" ||
                    post.category.equals(selectedCategory, ignoreCase = true)

            val matchesSearch = searchQuery.isEmpty() ||
                    post.title.contains(searchQuery, ignoreCase = true) ||
                    post.review.contains(searchQuery, ignoreCase = true) ||
                    post.username.contains(searchQuery, ignoreCase = true)

            matchesCategory && matchesSearch
        }

        postAdapter.updatePosts(filtered)
        binding.tvEmptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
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

    private fun toggleSavePost(post: Post) {
        val uid = auth.currentUser?.uid ?: return
        if (post.postId.isBlank()) return

        val postRef = db.collection("posts").document(post.postId)
        val isSaved = post.savedBy.contains(uid)
        val updateAction = if (isSaved) {
            FieldValue.arrayRemove(uid)
        } else {
            FieldValue.arrayUnion(uid)
        }

        postRef.update("savedBy", updateAction)
            .addOnSuccessListener {
                if (isAdded) {
                    val message = if (isSaved) "Kaydedilenlerden çıkarıldı" else "Listene kaydedildi"
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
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

    private fun confirmDeletePost(post: Post) {
        if (post.postId.isBlank()) return

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("İncelemeyi Sil")
            .setMessage("\"${post.title}\" için yazdığın incelemeyi kalıcı olarak silmek istiyor musun?")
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
        postsListener?.remove()
        postsListener = null
        super.onDestroyView()
        _binding = null
    }
}