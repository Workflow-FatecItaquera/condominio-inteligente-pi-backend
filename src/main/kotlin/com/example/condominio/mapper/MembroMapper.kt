package com.example.condominio.mapper

import com.example.condominio.dto.RegistroDTOResponse
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.VinculoApartamento
import com.example.condominio.model.VinculoCondominio
import org.springframework.stereotype.Component

@Component
class MembroMapper {

    fun toRegistro(
        vinculo: VinculoCondominio, papeis: List<PapelCondominio>, unidades: List<VinculoApartamento>,
        mostraEmail: Boolean, acoes: List<String>
    ): RegistroDTOResponse {
        val condominioId = vinculo.condominio.id ?: 0
        return RegistroDTOResponse(
            id = vinculo.id ?: 0,
            titulo = "${vinculo.usuario.nome} · ${vinculo.condominio.nome}",
            status = situacao(vinculo.status),
            campos = linkedMapOf(
                "condominioId" to condominioId,
                "usuario" to vinculo.usuario.nome,
                "telefone" to vinculo.usuario.telefone,
                "email" to vinculo.usuario.email.takeIf { mostraEmail },
                "papeis" to papeis.joinToString(",") { it.name },
                "unidades" to unidades.joinToString(", ") { it.apartamento.nomeDaUnidade() }
            ),
            referencias = mapOf("condominioId" to vinculo.condominio.nome),
            acoes = acoes,
            condominioId = condominioId
        )
    }

    fun toRegistro(ocupacao: VinculoApartamento): RegistroDTOResponse {
        val condominio = ocupacao.vinculo.condominio
        val unidade = ocupacao.apartamento.nomeDaUnidade()
        return RegistroDTOResponse(
            id = ocupacao.id ?: 0,
            titulo = "${ocupacao.vinculo.usuario.nome} · $unidade",
            status = if (ocupacao.fimEm == null) "Vigente" else "Encerrada",
            campos = linkedMapOf(
                "vinculoId" to ocupacao.vinculo.id,
                "apartamentoId" to ocupacao.apartamento.id,
                "tipo" to ocupacao.tipo.name,
                "responsavelFinanceiro" to ocupacao.responsavelFinanceiro.toString(),
                "inicio" to condominio.horarioLocal(ocupacao.inicioEm),
                "fim" to ocupacao.fimEm?.let(condominio::horarioLocal)
            ),
            referencias = mapOf("vinculoId" to ocupacao.vinculo.usuario.nome, "apartamentoId" to "$unidade · ${condominio.nome}"),
            acoes = if (ocupacao.fimEm == null) listOf("encerrar") else emptyList(),
            condominioId = condominio.id
        )
    }

    private fun situacao(status: StatusVinculo) = when (status) {
        StatusVinculo.ATIVO -> "Ativo"
        StatusVinculo.SUSPENSO -> "Suspenso"
        StatusVinculo.ENCERRADO -> "Encerrado"
    }
}
