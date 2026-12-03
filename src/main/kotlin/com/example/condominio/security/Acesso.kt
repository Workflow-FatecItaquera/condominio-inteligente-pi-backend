package com.example.condominio.security

import com.example.condominio.model.Apartamento
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.Usuario
import com.example.condominio.model.VinculoCondominio
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

/** Resultado de uma autorização aprovada. [vinculo] é nulo quando o acesso vem só do papel global. */
data class ContextoAcesso(
    val usuario: Usuario,
    val condominioId: Long,
    val vinculo: VinculoCondominio?,
    val papeis: Set<PapelCondominio>,
    val adminPlataforma: Boolean
) {
    /** Use para registrar autoria. Nunca receba o autor no corpo da requisição. */
    fun vinculoObrigatorio(): VinculoCondominio = vinculo ?: throw acessoNegado("Ação exige vínculo com o condomínio")
}

/** Condomínios alcançados por uma permissão. [total] indica acesso global. */
data class Escopo(val total: Boolean, val condominios: Set<Long>) {
    fun inclui(condominioId: Long?) = total || condominioId in condominios
}

/** Alcance por unidade: condomínios inteiros mais as unidades próprias do morador. */
data class EscopoUnidades(val total: Boolean, val condominios: Set<Long>, val unidades: Set<Long>) {
    fun inclui(apartamento: Apartamento) =
        total || apartamento.condominio.id in condominios || apartamento.id in unidades
}

fun acessoNegado(motivo: String = "Acesso negado") = ResponseStatusException(HttpStatus.FORBIDDEN, motivo)
fun naoEncontrado(motivo: String = "Registro não encontrado") = ResponseStatusException(HttpStatus.NOT_FOUND, motivo)
fun conflito(motivo: String) = ResponseStatusException(HttpStatus.CONFLICT, motivo)
fun requisicaoInvalida(motivo: String) = ResponseStatusException(HttpStatus.BAD_REQUEST, motivo)
