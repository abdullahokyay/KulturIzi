package com.example.kulturizi

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.kulturizi.databinding.FragmentProfileBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class ProfileFragment : Fragment(R.layout.fragment_profile) {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val myPostsAdapter = PostAdapter()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentProfileBinding.bind(view)

        binding.rvMyPosts.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = myPostsAdapter
        }

        loadUserInfo()
        loadMyPosts()

        binding.btnLogout.setOnClickListener {
            auth.signOut()
            findNavController().navigate(R.id.action_profileFragment_to_authFragment)
        }
    }

    private fun loadUserInfo() {
        val currentUser = auth.currentUser ?: return
        binding.tvProfileEmail.text = currentUser.email

        db.collection("users").document(currentUser.uid).get()
            .addOnSuccessListener { doc ->
                val username = doc.getString("username") ?: "Kullanıcı"
                binding.tvProfileUsername.text = "@$username"
            }
    }

    private fun loadMyPosts() {
        val uid = auth.currentUser?.uid ?: return

        // Sadece giriş yapan kullanıcının paylaşımlarını çekip tarihe göre sıralıyoruz
        db.collection("posts")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Toast.makeText(requireContext(), "Hata: ${error.localizedMessage}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    val myPosts = snapshot.toObjects(Post::class.java)
                        .sortedByDescending { it.timestamp }
                    binding.tvPostCount.text = "Toplam Paylaşım: ${myPosts.size}"
                    myPostsAdapter.updatePosts(myPosts)
                }
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}