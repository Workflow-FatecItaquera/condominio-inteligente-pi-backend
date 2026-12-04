package com.example.condominio.mapper

import com.example.condominio.dto.FormularioDTORequest
import com.example.condominio.dto.OcorrenciaDTORequest
import com.example.condominio.dto.OcorrenciaDTOResponse
import com.example.condominio.dto.RegistroDTOResponse
import com.example.condominio.model.Condominio
import com.example.condominio.model.Ocorrencia
import com.example.condominio.model.VisibilidadeOcorrencia
import com.example.condominio.security.requisicaoInvalida
import com.example.condominio.service.AcessoOcorrencia
import com.example.condominio.service.STATUS_EM_ANDAMENTO
import com.example.condominio.service.STATUS_RESOLVIDA
import org.springframework.stereotype.Component

@Component
class OcorrenciaMapper {

    fun toModel(ocorrenciaDto: OcorrenciaDTORequest): Ocorrencia {
        return Ocorrencia(
            id = null,
            condominio = Condominio(id = ocorrenciaDto.condominioId),
            descricao = ocorrenciaDto.descricao,
            categoria = ocorrenciaDto.categoria,
            status = ocorrenciaDto.status,
            visibilidade = ocorrenciaDto.visibilidade ?: VisibilidadeOcorrencia.RESTRITA
        )
    }

    fun toResponse(ocorrencia: Ocorrencia, acesso: AcessoOcorrencia): OcorrenciaDTOResponse {
        return OcorrenciaDTOResponse(
            id = ocorrencia.id ?: 0,
            condominioId = ocorrencia.condominio.id ?: 0,
            descricao = ocorrencia.descricao,
            categoria = ocorrencia.categoria,
            status = ocorrencia.status,
            criadaEm = ocorrencia.criadaEm,
            active = ocorrencia.active,
            visibilidade = ocorrencia.visibilidade,
            podeEditar = acesso.alterar,
            podeExcluir = acesso.alterar,
            podeGerenciar = acesso.gerenciar
        )
    }

    fun toDTORequest(dados: FormularioDTORequest, status: String) = OcorrenciaDTORequest(
        dados.numeroObrigatorio("condominioId"), dados.obrigatorio("descricao"),
        dados.obrigatorio("categoria"), status, visibilidade(dados)
    )

    /** Campo em branco: padrão na criação e visibilidade mantida na edição. */
    fun visibilidade(dados: FormularioDTORequest) = dados.texto("visibilidade")?.let { informada ->
        VisibilidadeOcorrencia.entries.find { it.name == informada }
            ?: throw requisicaoInvalida("Visibilidade desconhecida")
    }

    fun toRegistro(ocorrencia: Ocorrencia, acesso: AcessoOcorrencia): RegistroDTOResponse {
        val acoes = when {
            !acesso.gerenciar || ocorrencia.status == STATUS_RESOLVIDA -> emptyList()
            ocorrencia.status == STATUS_EM_ANDAMENTO -> listOf("resolver")
            else -> listOf("atender", "resolver")
        }
        return RegistroDTOResponse(
            id = ocorrencia.id ?: 0,
            titulo = "${ocorrencia.categoria} · ${ocorrencia.descricao.take(60)}",
            status = ocorrencia.status,
            campos = linkedMapOf(
                "condominioId" to ocorrencia.condominio.id, "categoria" to ocorrencia.categoria,
                "descricao" to ocorrencia.descricao, "visibilidade" to ocorrencia.visibilidade.name,
                "resposta" to ocorrencia.resposta, "criadaEm" to ocorrencia.criadaEm.toString()
            ),
            referencias = mapOf("condominioId" to ocorrencia.condominio.nome),
            acoes = acoes,
            podeEditar = acesso.alterar,
            podeExcluir = acesso.alterar,
            condominioId = ocorrencia.condominio.id
        )
    }
}
