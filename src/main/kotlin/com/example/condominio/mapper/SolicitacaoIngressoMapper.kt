package com.example.condominio.mapper

import com.example.condominio.dto.AprovacaoDTOResponse
import com.example.condominio.dto.RegistroDTOResponse
import com.example.condominio.model.SolicitacaoIngresso
import org.springframework.stereotype.Component

@Component
class SolicitacaoIngressoMapper {

    fun toRegistro(solicitacao: SolicitacaoIngresso, situacao: String, minha: Boolean, acoes: List<String>): RegistroDTOResponse {
        val condominio = solicitacao.condominio
        val unidade = solicitacao.apartamento?.nomeDaUnidade()
        return RegistroDTOResponse(
            id = solicitacao.id ?: 0,
            titulo = "${solicitacao.usuario.nome} · ${unidade ?: "Portaria"}",
            status = situacao,
            campos = linkedMapOf(
                "usuario" to solicitacao.usuario.nome,
                "email" to solicitacao.usuario.email,
                "condominioId" to condominio.id,
                "apartamentoId" to solicitacao.apartamento?.id,
                "papeis" to solicitacao.papel.name,
                "criadaEm" to condominio.horarioLocal(solicitacao.criadaEm),
                "motivo" to solicitacao.motivo
            ),
            referencias = buildMap {
                put("condominioId", condominio.nome)
                unidade?.let { put("apartamentoId", it) }
            },
            acoes = acoes,
            podeExcluir = minha && situacao == "Aguardando",
            // Os próprios pedidos aparecem mesmo com outro condomínio selecionado.
            condominioId = if (minha) null else condominio.id
        )
    }

    fun toAprovacaoResponse(solicitacao: SolicitacaoIngresso): AprovacaoDTOResponse {
        val unidade = solicitacao.apartamento?.nomeDaUnidade() ?: "Portaria"
        return AprovacaoDTOResponse(
            solicitacao.id, "vinculos", "${solicitacao.usuario.nome} · $unidade · ${solicitacao.condominio.nome}"
        )
    }
}
