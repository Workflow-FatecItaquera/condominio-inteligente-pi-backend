package com.example.condominio.portal

import com.example.condominio.model.*
import com.example.condominio.repository.VinculoApartamentoRepository
import com.example.condominio.repository.VinculoCondominioRepository
import com.example.condominio.repository.VinculoPapelRepository
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.requisicaoInvalida
import com.example.condominio.service.AutorizacaoCondominioService
import com.example.condominio.service.SolicitacaoIngressoService
import com.example.condominio.service.nomeDaUnidade
import org.springframework.stereotype.Component

/**
 * Os "vínculos" do portal são os pedidos de ingresso: Aguardando, Aprovado, Recusado e Encerrado.
 * Quem pede vê os próprios; quem administra o condomínio vê os recebidos.
 */
@Component
class RecursoVinculos(
    private val service: SolicitacaoIngressoService,
    private val vinculos: VinculoCondominioRepository,
    private val papeis: VinculoPapelRepository,
    private val ocupacoes: VinculoApartamentoRepository,
    private val autorizacao: AutorizacaoCondominioService
) : RecursoPortal {
    override val id = "vinculos"
    override val ordem = 50

    override fun menu(contexto: ContextoMenu) = ItemMenu(id, "Pedidos de acesso", "link", true)

    /** Um pedido aprovado passa a "Encerrado" quando o acesso que ele gerou deixa de existir. */
    private fun situacao(s: SolicitacaoIngresso): String = when (s.status) {
        StatusSolicitacao.PENDENTE -> "Aguardando"
        StatusSolicitacao.RECUSADA -> "Recusado"
        StatusSolicitacao.CANCELADA -> "Encerrado"
        StatusSolicitacao.APROVADA -> {
            val vinculo = vinculos.findByUsuarioIdAndCondominioId(
                requireNotNull(s.usuario.id), requireNotNull(s.condominio.id)
            )?.takeIf { it.status != StatusVinculo.ENCERRADO }
            val unidadeId = s.apartamento?.id
            val vigente = vinculo != null && if (unidadeId != null) {
                ocupacoes.findByVinculoIdAndApartamentoIdAndFimEmIsNull(requireNotNull(vinculo.id), unidadeId) != null
            } else papeis.findByVinculoIdAndPapel(requireNotNull(vinculo.id), s.papel) != null
            if (vigente) "Aprovado" else "Encerrado"
        }
    }

    private fun registro(s: SolicitacaoIngresso): RegistroPortal {
        val minha = s.usuario.id == autorizacao.usuarioAtual().id
        val unidade = s.apartamento?.let(::nomeDaUnidade)
        return RegistroPortal(
            requireNotNull(s.id), "${s.usuario.nome} · ${unidade ?: "Portaria"}", situacao(s),
            campos = linkedMapOf(
                "usuario" to s.usuario.nome, "email" to s.usuario.email, "condominioId" to s.condominio.id,
                "apartamentoId" to s.apartamento?.id, "papeis" to s.papel.name,
                "criadaEm" to s.criadaEm.noHorarioDe(s.condominio), "motivo" to s.motivo
            ),
            referencias = buildMap {
                put("condominioId", s.condominio.nome)
                unidade?.let { put("apartamentoId", it) }
            },
            acoes = if (s.status == StatusSolicitacao.PENDENTE && autorizacao.pode(s.condominio.id, GERENCIAR_MEMBROS)) {
                listOf("aprovar", "recusar")
            } else emptyList(),
            podeExcluir = minha && s.status == StatusSolicitacao.PENDENTE,
            // Os próprios pedidos aparecem mesmo com outro condomínio selecionado.
            condominioId = if (minha) null else s.condominio.id
        )
    }

    override fun listar() = service.visiveis().map(::registro)

    override fun detalhar(id: Long) = service.buscarVisivel(id)?.let(::registro)

    /** Corpo enviado pelo portal: `{apartamentoId}` (morador) ou `{condominioId, papel: "PORTARIA"}`. */
    override fun criar(dados: DadosPortal): Long {
        val papel = dados.texto("papel")?.let { nome ->
            PapelCondominio.entries.find { it.name == nome } ?: throw requisicaoInvalida("Papel inválido")
        } ?: PapelCondominio.MORADOR
        return requireNotNull(service.solicitar(papel, dados.numero("condominioId"), dados.numero("apartamentoId")).id)
    }

    override fun excluir(id: Long) = service.cancelar(id)

    override fun agir(id: Long, operacao: String, dados: DadosPortal) {
        when (operacao) {
            "aprovar" -> service.aprovar(
                id,
                dados.texto("tipo")?.let { nome ->
                    TipoOcupacao.entries.find { it.name == nome } ?: throw requisicaoInvalida("Tipo de ocupação inválido")
                } ?: TipoOcupacao.PROPRIETARIO,
                dados.texto("responsavelFinanceiro")?.toBooleanStrictOrNull()
            )
            // O portal envia o texto do diálogo no campo "resposta".
            "recusar" -> service.recusar(id, dados.texto("resposta"))
            else -> throw operacaoIndisponivel()
        }
    }
}
