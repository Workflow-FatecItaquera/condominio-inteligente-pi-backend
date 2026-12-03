package com.example.condominio.portal

import com.example.condominio.model.*
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import com.example.condominio.service.AutorizacaoCondominioService
import com.example.condominio.service.MembroService
import com.example.condominio.service.nomeDaUnidade
import org.springframework.stereotype.Component

@Component
class RecursoMembros(
    private val service: MembroService,
    private val autorizacao: AutorizacaoCondominioService
) : RecursoPortal {
    override val id = "membros"
    override val ordem = 30

    override fun menu(contexto: ContextoMenu) =
        if (contexto.eh(SINDICO, PORTARIA)) ItemMenu(id, "Membros", "person") else null

    private fun situacao(v: VinculoCondominio) = when (v.status) {
        StatusVinculo.ATIVO -> "Ativo"
        StatusVinculo.SUSPENSO -> "Suspenso"
        StatusVinculo.ENCERRADO -> "Encerrado"
    }

    private fun registro(v: VinculoCondominio): RegistroPortal {
        val vinculoId = requireNotNull(v.id)
        val cid = requireNotNull(v.condominio.id)
        val altera = v.status != StatusVinculo.ENCERRADO && service.podeAlterar(v)
        val acoes = when {
            !altera -> emptyList()
            v.status == StatusVinculo.SUSPENSO -> listOf("reativar", "encerrar")
            else -> listOf("suspender", "encerrar")
        }
        return RegistroPortal(
            vinculoId, "${v.usuario.nome} · ${v.condominio.nome}", situacao(v),
            // A portaria recebe só o necessário para operar; o e-mail fica com a administração.
            campos = linkedMapOf(
                "condominioId" to cid, "usuario" to v.usuario.nome, "telefone" to v.usuario.telefone,
                "email" to v.usuario.email.takeIf { autorizacao.pode(cid, GERENCIAR_MEMBROS) },
                "papeis" to service.papeisDe(vinculoId).joinToString(",") { it.name },
                "unidades" to service.unidadesDe(vinculoId).joinToString(", ") { nomeDaUnidade(it.apartamento) }
            ),
            referencias = mapOf("condominioId" to v.condominio.nome),
            acoes = acoes, condominioId = cid
        )
    }

    override fun listar() = service.listar().sortedBy { it.usuario.nome }.map(::registro)

    override fun detalhar(id: Long) = service.buscar(id)?.let(::registro)

    override fun agir(id: Long, operacao: String, dados: DadosPortal) {
        when (operacao) {
            "suspender" -> service.suspender(id)
            "reativar" -> service.reativar(id)
            "encerrar" -> service.encerrar(id, dados.texto("resposta"))
            else -> throw operacaoIndisponivel()
        }
    }
}

/** Associação de moradores a unidades. */
@Component
class RecursoOcupacoes(private val service: MembroService) : RecursoPortal {
    override val id = "ocupacoes"
    override val ordem = 40

    private val campos = listOf(
        CampoPortal("vinculoId", tipo = "Long", referencia = "membros"),
        CampoPortal("apartamentoId", tipo = "Long", referencia = "apartamentos"),
        CampoPortal("tipo", opcoes = TipoOcupacao.entries.map { it.name }),
        CampoPortal("responsavelFinanceiro", false, opcoes = listOf("true", "false"))
    )

    override fun menu(contexto: ContextoMenu) =
        if (contexto.eh(SINDICO)) ItemMenu(id, "Moradores por unidade", "home", true, campos) else null

    private fun registro(o: VinculoApartamento): RegistroPortal {
        val cid = requireNotNull(o.vinculo.condominio.id)
        val unidade = nomeDaUnidade(o.apartamento)
        return RegistroPortal(
            requireNotNull(o.id), "${o.vinculo.usuario.nome} · $unidade", if (o.fimEm == null) "Vigente" else "Encerrada",
            campos = linkedMapOf(
                "vinculoId" to o.vinculo.id, "apartamentoId" to o.apartamento.id, "tipo" to o.tipo.name,
                "responsavelFinanceiro" to o.responsavelFinanceiro.toString(),
                "inicio" to o.inicioEm.noHorarioDe(o.vinculo.condominio), "fim" to o.fimEm?.noHorarioDe(o.vinculo.condominio)
            ),
            referencias = mapOf("vinculoId" to o.vinculo.usuario.nome, "apartamentoId" to "$unidade · ${o.vinculo.condominio.nome}"),
            acoes = if (o.fimEm == null) listOf("encerrar") else emptyList(),
            condominioId = cid
        )
    }

    override fun listar() = service.ocupacoesAdministradas().sortedByDescending { it.id }.map(::registro)

    override fun detalhar(id: Long) = service.buscarOcupacao(id)?.let(::registro)

    override fun criar(dados: DadosPortal): Long {
        val tipo = dados.obrigatorio("tipo").let { nome ->
            TipoOcupacao.entries.find { it.name == nome } ?: throw requisicaoInvalida("Tipo de ocupação inválido")
        }
        return requireNotNull(
            service.associar(
                dados.numeroObrigatorio("vinculoId"), dados.numeroObrigatorio("apartamentoId"), tipo,
                dados.texto("responsavelFinanceiro")?.toBooleanStrictOrNull() ?: false
            ).id
        )
    }

    override fun agir(id: Long, operacao: String, dados: DadosPortal) {
        if (operacao != "encerrar") throw operacaoIndisponivel()
        if (service.buscarOcupacao(id) == null) throw naoEncontrado()
        service.desocupar(id)
    }
}
