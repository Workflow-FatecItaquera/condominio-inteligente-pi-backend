package com.example.condominio.mapper

import com.example.condominio.dto.AreaComumDTORequest
import com.example.condominio.dto.AreaComumDTOResponse
import com.example.condominio.dto.FormularioDTORequest
import com.example.condominio.dto.RegistroDTOResponse
import com.example.condominio.dto.caminhoFotoArea
import com.example.condominio.model.AreaComum
import com.example.condominio.model.Condominio
import org.springframework.stereotype.Component

@Component
class AreaComumMapper {

    fun toModel(areaComumDto: AreaComumDTORequest): AreaComum {
        return AreaComum(
            id = null,
            condominio = Condominio(id = areaComumDto.condominioId),
            nome = areaComumDto.nome,
            tipo = areaComumDto.tipo,
            capacidade = areaComumDto.capacidade,
            active = areaComumDto.active,
            foto = areaComumDto.foto
        )
    }


    fun toResponse(areaComum: AreaComum, fotoVersao: String? = null): AreaComumDTOResponse {
        return AreaComumDTOResponse(
            id = areaComum.id ?: 0,
            condominioId = areaComum.condominio.id ?: 0,
            nome = areaComum.nome,
            tipo = areaComum.tipo,
            capacidade = areaComum.capacidade,
            active = areaComum.active,
            foto = areaComum.foto,
            temFoto = fotoVersao != null,
            fotoUrl = fotoVersao?.let { caminhoFotoArea(areaComum.condominio.id ?: 0, areaComum.id ?: 0) },
            fotoVersao = fotoVersao
        )
    }

    fun toDTORequest(dados: FormularioDTORequest, atual: AreaComum?) = AreaComumDTORequest(
        condominioId = dados.numeroObrigatorio("condominioId"), nome = dados.obrigatorio("nome"),
        tipo = dados.obrigatorio("tipo"), capacidade = dados.inteiro("capacidade"), foto = atual?.foto
    )

    fun toRegistro(areaComum: AreaComum, gerencia: Boolean) = RegistroDTOResponse(
        id = areaComum.id ?: 0,
        titulo = areaComum.nome,
        status = "Ativa",
        campos = linkedMapOf(
            "condominioId" to areaComum.condominio.id, "nome" to areaComum.nome, "tipo" to areaComum.tipo,
            "capacidade" to areaComum.capacidade
        ),
        referencias = mapOf("condominioId" to areaComum.condominio.nome),
        podeEditar = gerencia,
        podeExcluir = gerencia,
        condominioId = areaComum.condominio.id
    )
}
