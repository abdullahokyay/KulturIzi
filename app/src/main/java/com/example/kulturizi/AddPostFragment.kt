package com.example.kulturizi

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.kulturizi.databinding.FragmentAddPostBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

class AddPostFragment : Fragment(R.layout.fragment_add_post) {

    private var _binding: FragmentAddPostBinding? = null
    private val binding get() = _binding!!
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    private var encodedImageBase64: String = ""

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            if (uri != null) {
                processSelectedImage(uri)
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAddPostBinding.bind(view)

        binding.btnSelectImage.setOnClickListener {
            pickImageLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        binding.btnRemoveImage.setOnClickListener {
            encodedImageBase64 = ""
            binding.ivPostPreview.setImageDrawable(null)
            binding.cardPreviewImage.visibility = View.GONE
            binding.btnSelectImage.text = "Kapak / Afiş Fotoğrafı Ekle (Opsiyonel)"
        }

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

            savePostToFirestore(title, category, rating, review, encodedImageBase64)
        }
    }

    private fun processSelectedImage(uri: Uri) {
        try {
            val resolver = requireContext().contentResolver

            // 1. Önce sadece görsel boyutlarını oku (belleğe yüklemeden)
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOptions) }

            // 2. Büyük fotoğrafları bellek dostu şekilde küçülterek aç
            var sampleSize = 1
            val maxSide = max(boundsOptions.outWidth, boundsOptions.outHeight)
            while (maxSide / sampleSize > 1440) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val sampledBitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOptions)
            }

            if (sampledBitmap == null) {
                Toast.makeText(requireContext(), "Görsel okunamadı", Toast.LENGTH_SHORT).show()
                return
            }

            val scaledBitmap = scaleBitmapDown(sampledBitmap, 720)
            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 75, outputStream)
            val byteArray = outputStream.toByteArray()

            encodedImageBase64 = Base64.encodeToString(byteArray, Base64.DEFAULT)

            binding.ivPostPreview.setImageBitmap(scaledBitmap)
            binding.cardPreviewImage.visibility = View.VISIBLE
            binding.btnSelectImage.text = "Fotoğrafı Değiştir"
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Fotoğraf işlenemedi: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val originalWidth = bitmap.width
        val originalHeight = bitmap.height
        val longestSide = max(originalWidth, originalHeight)

        if (longestSide <= maxDimension) return bitmap

        val scale = maxDimension.toFloat() / longestSide.toFloat()
        val newWidth = (originalWidth * scale).roundToInt()
        val newHeight = (originalHeight * scale).roundToInt()
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    private fun savePostToFirestore(
        title: String,
        category: String,
        rating: Float,
        review: String,
        imageBase64: String
    ) {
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

                writePostDocument(currentUser.uid, username, title, category, rating, review, imageBase64)
            }
            .addOnFailureListener {
                val fallbackName = currentUser.email?.substringBefore("@") ?: "Okur"
                writePostDocument(currentUser.uid, fallbackName, title, category, rating, review, imageBase64)
            }
    }

    private fun writePostDocument(
        userId: String,
        username: String,
        title: String,
        category: String,
        rating: Float,
        review: String,
        imageBase64: String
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
            imageBase64 = imageBase64,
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