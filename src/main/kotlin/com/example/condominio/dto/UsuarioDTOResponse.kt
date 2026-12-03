package com.example.condominio.dto

import java.time.LocalDateTime

data class UsuarioDTOResponse(
    val id: Long = 0,
    val nome: String = "",
    val cpf: String = "",
    val email: String = "",
    val telefone: String? = null,
    val papeis: String = "",
    val foto: String? = null,
    val active: Boolean = true,
    val dataRegistro: LocalDateTime? = null,

    val papelGlobal: String = "USUARIO",

    /** Fotografia armazenada: baixar em [fotoUrl] com Authorization; [fotoVersao] muda a cada troca. */
    val temFoto: Boolean = false,
    val fotoUrl: String? = null,
    val fotoVersao: String? = null
)
