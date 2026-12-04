package com.example.condominio.service

import com.example.condominio.model.*
import com.example.condominio.security.*
import org.springframework.stereotype.Component

@Component
class AcessoVisitas(private val autorizacao: AutorizacaoCondominioService) {
    fun exigir(cid: Long, permissao: Permissao): ContextoAcesso = autorizacao.exigir(cid, permissao)

    fun escopo() = autorizacao.escopoUnidades(Permissao.CONSULTAR_VISITAS)

    fun exigirUnidade(cid: Long, unidade: Apartamento, permissao: Permissao) =
        autorizacao.exigirNaUnidade(cid, unidade, permissao)

    fun unidadesProprias(contexto: ContextoAcesso): Set<Long> =
        if (PapelCondominio.MORADOR in contexto.papeis) autorizacao.unidadesDoUsuario()
            .filter { it.condominio.id == contexto.condominioId }.mapNotNull { it.id }.toSet()
        else emptySet()
}
