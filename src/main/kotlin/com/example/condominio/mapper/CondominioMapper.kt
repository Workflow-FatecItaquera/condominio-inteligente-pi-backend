package com.example.condominio.mapper

import com.example.condominio.dto.CondominioDTORequest
import com.example.condominio.dto.CondominioDTOResponse
import com.example.condominio.dto.caminhoFotoCondominio
import com.example.condominio.model.Condominio
import org.springframework.stereotype.Component

@Component
class CondominioMapper {

    fun toModel(condominioDto: CondominioDTORequest): Condominio {
        return Condominio(
            id = null,
            nome = condominioDto.nome,
            rua = condominioDto.rua,
            numero = condominioDto.numero,
            bairro = condominioDto.bairro,
            cidade = condominioDto.cidade,
            cnpj = condominioDto.cnpj,
            foto = condominioDto.foto,
            active = condominioDto.active,
            cep = condominioDto.cep,
            uf = condominioDto.uf,
            complemento = condominioDto.complemento,
            descricao = condominioDto.descricao,
            telefoneContato = condominioDto.telefoneContato,
            emailContato = condominioDto.emailContato
        )
    }

    fun toResponse(condominio: Condominio, fotoVersao: String? = null): CondominioDTOResponse {
        return CondominioDTOResponse(
            id = condominio.id ?: 0,
            nome = condominio.nome,
            rua = condominio.rua,
            numero = condominio.numero,
            bairro = condominio.bairro,
            cidade = condominio.cidade,
            cnpj = condominio.cnpj,
            foto = condominio.foto,
            active = condominio.active,
            cep = condominio.cep,
            uf = condominio.uf,
            complemento = condominio.complemento,
            descricao = condominio.descricao,
            telefoneContato = condominio.telefoneContato,
            emailContato = condominio.emailContato,
            statusVerificacao = condominio.statusVerificacao.name,
            temFoto = fotoVersao != null,
            fotoUrl = fotoVersao?.let { caminhoFotoCondominio(condominio.id ?: 0) },
            fotoVersao = fotoVersao
        )
    }
}