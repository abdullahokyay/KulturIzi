package com.example.kulturizi

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.kulturizi.databinding.FragmentAddPostBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class AddPostFragment : Fragment(R.layout.fragment_add_post) {

    private var _binding: FragmentAddPostBinding? = null
    private val binding get() = _binding!!
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAddPostBinding.bind(view)

        binding.btnSharePost.setOnClickListener {
            val title = binding.etTitle.text.toString().trim()
            val review = binding.etReview.text.toString().trim()
            val rating = binding.ratingBar.rating
            val category = if (binding.toggleCategory.checkedButtonId == R.id.btnCatBook) {
                "Kitap"
            } else {
                "Film"
            }

            if (title.isEmpty()) {
                binding.etTitle.error = "Eser adı boş bırakılamaz"
                return@setOnClickListener
            }

            if (review.isEmpty()) {
                binding.etReview.error = "Lütfen kısa bir yorum yazın"
                return@setOnClickListener
            }

            if (rating == 0f) {
                Toast.makeText(requireContext(), "Lütfen 1 ile 5 arasında bir puan verin", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            savePostToFirestore(title, category, rating, review)
        }
    }

    private fun savePostToFirestore(title: String, category: String, rating: Float, review: String) {
        val currentUser = auth.currentUser
        if (currentUser == null) {
            Toast.makeText(requireContext(), "Oturum bulunamadı, lütfen tekrar giriş yapın", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnSharePost.isEnabled = false
        binding.btnSharePost.text = "Paylaşılıyor..."

        db.collection("users").document(currentUser.uid).get()
            .addOnSuccessListener { document ->
                val fallbackName = currentUser.displayName?.takeIf { it.isNotBlank() }
                    ?: currentUser.email?.substringBefore("@")
                    ?: "Okur"
                val username = document.getString("username")?.takeIf { it.isNotBlank() } ?: fallbackName

                writePostDocument(currentUser.uid, username, title, category, rating, review)
            }
            .addOnFailureListener {
                // Kullanıcı belgesi okunamazsa bile e-posta/varsayılan isimle paylaşımı tamamla
                val fallbackName = currentUser.email?.substringBefore("@") ?: "Okur"
                writePostDocument(currentUser.uid, fallbackName, title, category, rating, review)
            }
    }

    private fun writePostDocument(
        userId: String,
        username: String,
        title: String,
        category: String,
        rating: Float,
        review: String
    ) {
        val postRef = db.collection("posts").document()

        val newPost = Post(
            postId = postRef.id,
            userId = userId,
            username = username,
            title = title,
            category = category,
            rating = rating,
            review = review,
            timestamp = System.currentTimeMillis()
        )

        postRef.set(newPost)
            .addOnSuccessListener {
                if (!isAdded || _binding == null) return@addOnSuccessListener
                Toast.makeText(requireContext(), "İncelemen paylaşıldı!", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
            }
            .addOnFailureListener { e ->
                if (!isAdded || _binding == null) return@addOnFailureListener
                binding.btnSharePost.isEnabled = true
                binding.btnSharePost.text = "Paylaş"
                Toast.makeText(requireContext(), "Paylaşım hatası: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}