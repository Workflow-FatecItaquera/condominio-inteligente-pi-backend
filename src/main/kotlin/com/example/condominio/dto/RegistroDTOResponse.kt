package com.example.condominio.dto

/** Formato comum das listagens do portal: os campos de cada cadastro ficam na raiz do JSON. */
data class RegistroDTOResponse(
    val id: Long,
    val titulo: String,
    val status: String = "",
    val campos: Map<String, Any?> = emptyMap(),
    val referencias: Map<String, String> = emptyMap(),
    val acoes: List<String> = emptyList(),
    val podeEditar: Boolean = false,
    val podeExcluir: Boolean = false,
    val condominioId: Long? = null
) {
    fun corresponde(busca: String) = busca.isBlank() ||
        (listOf(titulo, status) + campos.values.map { it?.toString().orEmpty() } + referencias.values)
            .any { it.contains(busca.trim(), ignoreCase = true) }

    fun json(): Map<String, Any?> = linkedMapOf<String, Any?>("id" to id, "tituloExibicao" to titulo, "status" to status).apply {
        putAll(campos)
        put("referenciasExibicao", referencias)
        put("acoes", acoes)
        put("podeEditar", podeEditar)
        put("podeExcluir", podeExcluir)
    }
}
