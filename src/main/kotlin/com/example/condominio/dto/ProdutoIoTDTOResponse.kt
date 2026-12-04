package com.example.condominio.dto

data class ProdutoIoTDTOResponse(
    val id: Long,
    val codigo: String,
    val nome: String,
    val descricao: String,
    val disponivelParaVenda: Boolean
)
