package com.example.condominio.dto

data class CampoMenuDTOResponse(
    val nome: String,
    val obrigatorio: Boolean = true,
    val tipo: String = "String",
    val referencia: String? = null,
    val opcoes: List<String>? = null
)
