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

            if (title.isEmpty() || review.isEmpty()) {
                Toast.makeText(requireContext(), "Lütfen eser adını ve yorumunuzu yazın", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            savePostToFirestore(title, category, rating, review)
        }
    }

    private fun savePostToFirestore(title: String, category: String, rating: Float, review: String) {
        val currentUser = auth.currentUser ?: return
        binding.btnSharePost.isEnabled = false

        // Önce kullanıcının kullanıcı adını alalım
        db.collection("users").document(currentUser.uid).get()
            .addOnSuccessListener { document ->
                val username = document.getString("username") ?: "Okur"
                val postRef = db.collection("posts").document()

                val newPost = Post(
                    postId = postRef.id,
                    userId = currentUser.uid,
                    username = username,
                    title = title,
                    category = category,
                    rating = rating,
                    review = review,
                    timestamp = System.currentTimeMillis()
                )

                postRef.set(newPost)
                    .addOnSuccessListener {
                        Toast.makeText(requireContext(), "Paylaşıldı!", Toast.LENGTH_SHORT).show()
                        findNavController().navigate(R.id.homeFragment)
                    }
                    .addOnFailureListener { e ->
                        binding.btnSharePost.isEnabled = true
                        Toast.makeText(requireContext(), "Hata: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener {
                binding.btnSharePost.isEnabled = true
                Toast.makeText(requireContext(), "Kullanıcı bilgisi alınamadı", Toast.LENGTH_SHORT).show()
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}