package com.example.condominio.dto

data class CondominioDTOResponse(
    val id: Long = 0,
    val nome: String = "",
    val rua: String = "",
    val numero: Int = 0,
    val bairro: String = "",
    val cidade: String = "",
    val cnpj: String = "",
    val foto: String? = null,
    val active: Boolean = true,

    val cep: String? = null,
    val uf: String? = null,
    val complemento: String? = null,
    val descricao: String? = null,
    val telefoneContato: String? = null,
    val emailContato: String? = null,
    val statusVerificacao: String = "PENDENTE",

    /** Fotografia armazenada: baixar em [fotoUrl] com Authorization; [fotoVersao] muda a cada troca. */
    val temFoto: Boolean = false,
    val fotoUrl: String? = null,
    val fotoVersao: String? = null
)
