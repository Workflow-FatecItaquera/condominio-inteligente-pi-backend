package com.example.condominio.mapper

import com.example.condominio.dto.ApartamentoDTORequest
import com.example.condominio.dto.ApartamentoDTOResponse
import com.example.condominio.dto.FormularioDTORequest
import com.example.condominio.dto.RegistroDTOResponse
import com.example.condominio.dto.UnidadeDTOResponse
import com.example.condominio.model.Apartamento
import com.example.condominio.model.Condominio
import org.springframework.stereotype.Component

@Component
class ApartamentoMapper {

    fun toModel(apartamentoDto: ApartamentoDTORequest): Apartamento {
        return Apartamento(
            id = null,
            condominio = Condominio(id = apartamentoDto.condominioId),
            bloco = apartamentoDto.bloco,
            numero = apartamentoDto.numero,
            andar = apartamentoDto.andar,
            interfone = apartamentoDto.interfone,
            active = apartamentoDto.active
        )
    }

    fun toResponse(apartamento: Apartamento): ApartamentoDTOResponse {
        return ApartamentoDTOResponse(
            id = apartamento.id ?: 0,
            condominioId = apartamento.condominio.id ?: 0,
            bloco = apartamento.bloco,
            numero = apartamento.numero,
            andar = apartamento.andar,
            interfone = apartamento.interfone,
            active = apartamento.active
        )
    }

    fun toDTORequest(dados: FormularioDTORequest) = ApartamentoDTORequest(
        condominioId = dados.numeroObrigatorio("condominioId"), bloco = dados.obrigatorio("bloco"),
        numero = dados.inteiro("numero"), andar = dados.obrigatorio("andar"), interfone = dados.texto("interfone").orEmpty()
    )

    fun toRegistro(apartamento: Apartamento, gerencia: Boolean) = RegistroDTOResponse(
        id = apartamento.id ?: 0,
        titulo = apartamento.nomeDaUnidade(),
        campos = linkedMapOf(
            "condominioId" to apartamento.condominio.id, "bloco" to apartamento.bloco, "numero" to apartamento.numero,
            "andar" to apartamento.andar, "interfone" to apartamento.interfone
        ),
        referencias = mapOf("condominioId" to apartamento.condominio.nome),
        podeEditar = gerencia,
        podeExcluir = gerencia,
        condominioId = apartamento.condominio.id
    )

    fun toUnidadeResponse(apartamento: Apartamento) =
        UnidadeDTOResponse(apartamento.id, apartamento.nomeDaUnidade(), apartamento.bloco, apartamento.numero)
}
