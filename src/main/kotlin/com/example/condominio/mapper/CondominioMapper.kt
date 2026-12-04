package com.example.condominio.mapper

import com.example.condominio.dto.AprovacaoDTOResponse
import com.example.condominio.dto.CondominioDTORequest
import com.example.condominio.dto.CondominioDTOResponse
import com.example.condominio.dto.CondominioPublicoDTOResponse
import com.example.condominio.dto.CondominioVerificacaoDTOResponse
import com.example.condominio.dto.FormularioDTORequest
import com.example.condominio.dto.RegistroDTOResponse
import com.example.condominio.dto.caminhoFotoCondominio
import com.example.condominio.model.Condominio
import com.example.condominio.model.StatusVerificacao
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

    fun toDTORequest(dados: FormularioDTORequest, atual: Condominio?) = CondominioDTORequest(
        nome = dados.obrigatorio("nome"), rua = dados.obrigatorio("rua"), numero = dados.inteiro("numero"),
        bairro = dados.obrigatorio("bairro"), cidade = dados.obrigatorio("cidade"),
        cnpj = dados.digitos("cnpj").orEmpty(), foto = atual?.foto, active = atual?.active ?: true,
        cep = dados.digitos("cep")?.ifEmpty { null }, uf = dados.texto("uf")?.uppercase(),
        complemento = dados.texto("complemento"), descricao = dados.texto("descricao"),
        telefoneContato = dados.texto("telefoneContato"), emailContato = dados.texto("emailContato")
    )

    fun toRegistro(condominio: Condominio, acoes: List<String>, podeEditar: Boolean, podeExcluir: Boolean) =
        RegistroDTOResponse(
            id = condominio.id ?: 0,
            titulo = condominio.nome,
            status = situacao(condominio),
            campos = linkedMapOf(
                "nome" to condominio.nome, "cnpj" to condominio.cnpj, "rua" to condominio.rua,
                "numero" to condominio.numero, "bairro" to condominio.bairro, "cidade" to condominio.cidade,
                "uf" to condominio.uf, "cep" to condominio.cep, "descricao" to condominio.descricao
            ),
            acoes = acoes,
            podeEditar = podeEditar,
            podeExcluir = podeExcluir
        )

    private fun situacao(condominio: Condominio) = when {
        !condominio.active -> "Arquivado"
        condominio.statusVerificacao == StatusVerificacao.PENDENTE -> "Aguardando verificação"
        condominio.statusVerificacao == StatusVerificacao.VERIFICADO -> "Verificado"
        condominio.statusVerificacao == StatusVerificacao.REJEITADO -> "Recusado"
        else -> "Suspenso"
    }

    fun toPublicoResponse(condominio: Condominio) = CondominioPublicoDTOResponse(
        condominio.id, condominio.nome, condominio.bairro, condominio.cidade, condominio.uf
    )

    fun toVerificacaoResponse(condominio: Condominio) = CondominioVerificacaoDTOResponse(
        condominio.id, condominio.nome, condominio.bairro, condominio.cidade, condominio.uf,
        condominio.cnpj, condominio.criadoPor?.nome
    )

    fun toAprovacaoResponse(condominio: Condominio) =
        AprovacaoDTOResponse(condominio.id, "condominios", "Verificar · ${condominio.nome}")
}
