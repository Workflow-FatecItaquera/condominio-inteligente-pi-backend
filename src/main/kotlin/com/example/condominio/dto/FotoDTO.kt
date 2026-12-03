package com.example.condominio.dto

import java.time.Instant

/** Metadados de uma fotografia de cadastro. Os bytes só saem pela rota informada em [url]. */
data class FotoDTOResponse(
    val donoId: Long, val contentType: String, val tamanho: Int,
    val sha256: String, val atualizadaEm: Instant, val url: String
)

/** Caminhos relativos, sempre usados com o mesmo `Authorization`. */
fun caminhoFotoUsuario(usuarioId: Long) = "/api/usuarios/$usuarioId/foto"

const val CAMINHO_FOTO_DO_PERFIL = "/api/usuarios/me/foto"

fun caminhoFotoCondominio(condominioId: Long) = "/api/condominios/$condominioId/foto"

fun caminhoFotoArea(condominioId: Long, areaId: Long) = "/api/condominios/$condominioId/areascomuns/$areaId/foto"
