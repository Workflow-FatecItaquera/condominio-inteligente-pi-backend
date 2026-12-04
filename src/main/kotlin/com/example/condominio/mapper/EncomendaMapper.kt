package com.example.condominio.mapper

import com.example.condominio.dto.EncomendaDTORequest
import com.example.condominio.dto.EncomendaDTOResponse
import com.example.condominio.dto.FormularioDTORequest
import com.example.condominio.dto.RegistroDTOResponse
import com.example.condominio.model.Apartamento
import com.example.condominio.model.Encomenda
import com.example.condominio.service.ENCOMENDA_NA_PORTARIA
import com.example.condominio.service.ENCOMENDA_RETIRADA
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import org.springframework.stereotype.Component

@Component
class EncomendaMapper {

    fun toModel(encomendaDto: EncomendaDTORequest): Encomenda {
        return Encomenda(
            id = null,
            apartamento = Apartamento(id = encomendaDto.apartamentoId),
            descricao = encomendaDto.descricao,
            codigo = encomendaDto.codigo,
            recebidaEm = encomendaDto.recebidaEm,
            retiradaEm = encomendaDto.retiradaEm,
            status = encomendaDto.status
        )
    }

    fun toResponse(encomenda: Encomenda): EncomendaDTOResponse {
        return EncomendaDTOResponse(
            id = encomenda.id ?: 0,
            apartamentoId = encomenda.apartamento.id ?: 0,
            descricao = encomenda.descricao,
            codigo = encomenda.codigo,
            recebidaEm = encomenda.recebidaEm,
            retiradaEm = encomenda.retiradaEm,
            status = encomenda.status,
            active = encomenda.active
        )
    }

    fun toDTORequest(dados: FormularioDTORequest, atual: Encomenda?) = EncomendaDTORequest(
        apartamentoId = dados.numeroObrigatorio("apartamentoId"), descricao = dados.obrigatorio("descricao"),
        codigo = dados.obrigatorio("codigo"),
        recebidaEm = dados.dataHora("recebidaEm") ?: atual?.recebidaEm
            ?: LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS),
        retiradaEm = atual?.retiradaEm, status = atual?.status?.ifBlank { null } ?: ENCOMENDA_NA_PORTARIA
    )

    fun toRegistro(encomenda: Encomenda, registra: Boolean, exclui: Boolean): RegistroDTOResponse {
        val apartamento = encomenda.apartamento
        return RegistroDTOResponse(
            id = encomenda.id ?: 0,
            titulo = "${encomenda.codigo} · ${encomenda.descricao.take(60)}",
            status = encomenda.status,
            campos = linkedMapOf(
                "apartamentoId" to apartamento.id, "codigo" to encomenda.codigo, "descricao" to encomenda.descricao,
                "recebidaEm" to encomenda.recebidaEm.toString(), "retiradaEm" to encomenda.retiradaEm?.toString()
            ),
            referencias = mapOf("apartamentoId" to "${apartamento.nomeDaUnidade()} · ${apartamento.condominio.nome}"),
            acoes = if (registra && encomenda.status != ENCOMENDA_RETIRADA) listOf("retirar") else emptyList(),
            podeEditar = registra,
            podeExcluir = exclui,
            condominioId = apartamento.condominio.id
        )
    }
}
