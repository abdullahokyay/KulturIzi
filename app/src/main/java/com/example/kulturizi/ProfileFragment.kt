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
    private var savedPostsListener: ListenerRegistration? = null

    private lateinit var myPostsAdapter: PostAdapter
    private var myPostsList: List<Post> = emptyList()
    private var savedPostsList: List<Post> = emptyList()
    private var showSavedTab: Boolean = false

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
            onSaveClick = { post -> toggleSavePost(post) },
            onPostClick = { post ->
                val bundle = Bundle().apply { putString("postId", post.postId) }
                findNavController().navigate(R.id.action_profileFragment_to_postDetailFragment, bundle)
            }
        )

        binding.rvMyPosts.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = myPostsAdapter
        }

        binding.toggleProfileTab.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                showSavedTab = (checkedId == R.id.btnTabSavedPosts)
                renderCurrentTab()
            }
        }

        loadUserInfo()
        loadMyPosts()
        loadSavedPosts()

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
                    myPostsList = snapshot.toObjects(Post::class.java)
                        .sortedByDescending { it.timestamp }

                    val bookCount = myPostsList.count { it.category.equals("Kitap", ignoreCase = true) }
                    val movieCount = myPostsList.count { it.category.equals("Film", ignoreCase = true) }
                    val totalLikes = myPostsList.sumOf { it.likedBy.size }
                    val avgRating = if (myPostsList.isNotEmpty()) {
                        myPostsList.map { it.rating }.average()
                    } else {
                        0.0
                    }

                    binding.tvPostCount.text = "${myPostsList.size} Paylaşım • $bookCount Kitap • $movieCount Film"
                    binding.tvAverageRating.text = if (myPostsList.isNotEmpty()) {
                        String.format(
                            Locale.getDefault(),
                            "Ortalama Puan: %.1f / 5.0 • %d Beğeni",
                            avgRating,
                            totalLikes
                        )
                    } else {
                        "Ortalama Puan: - • 0 Beğeni"
                    }

                    renderCurrentTab()
                }
            }
    }

    private fun loadSavedPosts() {
        val uid = auth.currentUser?.uid ?: return

        savedPostsListener = db.collection("posts")
            .whereArrayContains("savedBy", uid)
            .addSnapshotListener { snapshot, error ->
                if (!isAdded || _binding == null) return@addSnapshotListener
                if (error != null || snapshot == null) return@addSnapshotListener

                savedPostsList = snapshot.toObjects(Post::class.java)
                    .sortedByDescending { it.timestamp }

                renderCurrentTab()
            }
    }

    private fun renderCurrentTab() {
        if (_binding == null) return

        val listToShow = if (showSavedTab) savedPostsList else myPostsList
        myPostsAdapter.updatePosts(listToShow)

        binding.tvEmptyProfilePosts.text = if (showSavedTab) {
            "Henüz kaydettiğin bir inceleme yok."
        } else {
            "Henüz bir inceleme paylaşmadın."
        }
        binding.tvEmptyProfilePosts.visibility = if (listToShow.isEmpty()) View.VISIBLE else View.GONE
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
        savedPostsListener?.remove()
        savedPostsListener = null
        super.onDestroyView()
        _binding = null
    }
}