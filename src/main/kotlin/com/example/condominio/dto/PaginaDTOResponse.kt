package com.example.condominio.dto

data class PaginaDTOResponse<T>(
    val content: List<T>,
    val total: Long
)
