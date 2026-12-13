package com.example.kulturizi

data class Post(
    val postId: String = "",
    val userId: String = "",
    val username: String = "",
    val title: String = "",
    val category: String = "",
    val rating: Float = 0f,
    val review: String = "",
    val imageBase64: String = "",
    val timestamp: Long = 0L
)