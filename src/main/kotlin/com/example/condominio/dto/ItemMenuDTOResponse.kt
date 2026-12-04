package com.example.condominio.dto

data class ItemMenuDTOResponse(
    val id: String,
    val titulo: String,
    val icone: String,
    val criar: Boolean = false,
    val campos: List<CampoMenuDTOResponse> = emptyList(),
    val editar: Boolean = false,
    val excluir: Boolean = false
)
