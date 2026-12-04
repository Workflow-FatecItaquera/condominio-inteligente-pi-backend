package com.example.condominio.service

import com.example.condominio.dto.PessoaDoCondominioDTORequest
import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.security.Permissao
import com.example.condominio.security.Permissao.CONSULTAR_MEMBROS
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** O que as telas mostram de um vínculo, com o que o usuário atual pode fazer sobre ele. */
class MembroDetalhado(
    val vinculo: VinculoCondominio,
    val papeis: List<PapelCondominio>,
    val unidades: List<VinculoApartamento>,
    val gerenciavel: Boolean,
    val alteravel: Boolean
)

/** Gestão de membros e unidades com autorização. As regras de integridade ficam no [VinculoService]. */
@Service
@Transactional
class MembroService(
    private val vinculos: VinculoCondominioRepository,
    private val papeis: VinculoPapelRepository,
    private val ocupacoes: VinculoApartamentoRepository,
    private val regras: VinculoService,
    private val autorizacao: AutorizacaoCondominioService,
    private val usuarios: UsuarioService,
    private val apartamentos: ApartamentoRepository
) {

    private fun alcancados(permissao: Permissao): List<VinculoCondominio> =
        vinculos.findAllByCondominioIdIn(autorizacao.escopo(permissao).condominios)

    fun listar(): List<VinculoCondominio> = alcancados(CONSULTAR_MEMBROS)

    fun buscar(id: Long): VinculoCondominio? =
        vinculos.findById(id).orElse(null)?.takeIf { autorizacao.pode(it.condominio.id, CONSULTAR_MEMBROS) }

    fun papeisDe(vinculoId: Long): List<PapelCondominio> = papeis.findAllByVinculoId(vinculoId).map { it.papel }.sorted()

    /** Papéis e unidades vêm em lote e a permissão é conferida uma vez por condomínio: sem consultas por pessoa. */
    fun detalhar(lista: List<VinculoCondominio>): List<MembroDetalhado> {
        val ids = lista.map { requireNotNull(it.id) }
        val papeisPorVinculo = papeis.findAllByVinculoIdIn(ids).groupBy({ it.vinculo.id }, { it.papel })
        val unidadesPorVinculo = ocupacoes.findAllByVinculoIdInAndFimEmIsNull(ids).groupBy { it.vinculo.id }
        val gerenciados = lista.mapNotNull { it.condominio.id }.toSet()
            .filter { autorizacao.pode(it, GERENCIAR_MEMBROS) }.toSet()
        return lista.map { vinculo ->
            val doVinculo = papeisPorVinculo[vinculo.id].orEmpty().sorted()
            val gerenciavel = vinculo.condominio.id in gerenciados
            MembroDetalhado(
                vinculo, doVinculo, unidadesPorVinculo[vinculo.id].orEmpty(), gerenciavel,
                gerenciavel && impedimento(vinculo) { doVinculo } == null
            )
        }
    }

    /** Ninguém altera o próprio vínculo; o de um síndico, só quem criou o condomínio. */
    private fun impedimento(
        vinculo: VinculoCondominio,
        papeisDoVinculo: () -> List<PapelCondominio> = { papeisDe(requireNotNull(vinculo.id)) }
    ): String? {
        val eu = autorizacao.usuarioAtual().id
        return when {
            vinculo.usuario.id == eu -> "Você não pode alterar o próprio vínculo"
            vinculo.condominio.criadoPor?.id != eu && PapelCondominio.SINDICO in papeisDoVinculo() ->
                "Somente quem criou o condomínio altera o vínculo de outro síndico"
            else -> null
        }
    }

    private fun exigirAlteracao(vinculo: VinculoCondominio) {
        impedimento(vinculo)?.let { throw acessoNegado(it) }
    }

    private fun alteravel(id: Long): VinculoCondominio {
        val vinculo = buscar(id) ?: throw naoEncontrado("Membro não encontrado")
        autorizacao.exigir(vinculo.condominio.id, GERENCIAR_MEMBROS)
        exigirAlteracao(vinculo)
        return vinculo
    }

    /** Troca o papel de quem já é membro. Quem não tem acesso ao condomínio precisa pedir. */
    fun definirPapel(usuarioId: Long, condominioId: Long, papel: PapelCondominio) {
        autorizacao.exigir(condominioId, GERENCIAR_MEMBROS)
        val vinculo = vinculos.findByUsuarioIdAndCondominioId(usuarioId, condominioId)
            ?.takeIf { it.status == StatusVinculo.ATIVO }
            ?: throw conflito("A pessoa precisa ter acesso ativo ao condomínio antes de mudar de papel")
        exigirAlteracao(vinculo)
        regras.definirPapel(usuarioId, condominioId, papel)
    }

    /** O síndico cadastra a conta já com acesso ao próprio condomínio. */
    fun cadastrarPessoa(condominioId: Long, dados: PessoaDoCondominioDTORequest): Long {
        val contexto = autorizacao.exigir(condominioId, GERENCIAR_MEMBROS)
        val papel = requireNotNull(dados.papel)
        if (papel == PapelCondominio.SINDICO) throw requisicaoInvalida("Cadastre a pessoa como morador ou porteiro")
        if (papel == PapelCondominio.PORTARIA && dados.apartamentoId != null) {
            throw requisicaoInvalida("Porteiros não são associados a unidades")
        }
        val cpf = dados.cpf?.ifBlank { null }
        usuarios.motivoDeDuplicidade(dados.email, cpf)?.let { throw conflito(it) }
        usuarios.cadastrar(
            Usuario(
                nome = dados.nome, cpf = cpf, email = dados.email, senha = dados.senha,
                telefone = dados.telefone?.ifBlank { null }
            )
        )
        val pessoa = requireNotNull(usuarios.porEmail(dados.email)?.id)
        val vinculo = requireNotNull(regras.vincular(pessoa, condominioId, setOf(papel), contexto.vinculo).id)
        dados.apartamentoId?.let { unidade ->
            if (apartamentos.findByIdAndActiveTrue(unidade) == null) throw naoEncontrado("Unidade não encontrada")
            val semResponsavel = ocupacoes.findAllByApartamentoIdAndFimEmIsNull(unidade).none { it.responsavelFinanceiro }
            regras.associarApartamento(vinculo, unidade, TipoOcupacao.PROPRIETARIO, semResponsavel)
        }
        return pessoa
    }

    fun suspender(id: Long) {
        regras.suspender(requireNotNull(alteravel(id).id))
    }

    fun reativar(id: Long) {
        regras.reativar(requireNotNull(alteravel(id).id))
    }

    fun encerrar(id: Long, motivo: String?) {
        val vinculo = alteravel(id)
        if (vinculo.status == StatusVinculo.ENCERRADO) throw conflito("O vínculo já foi encerrado")
        regras.encerrar(requireNotNull(vinculo.id), motivo?.take(255))
    }

    fun ocupacoesAdministradas(): List<VinculoApartamento> =
        alcancados(GERENCIAR_MEMBROS).flatMap { ocupacoes.findAllByVinculoId(requireNotNull(it.id)) }

    fun buscarOcupacao(id: Long): VinculoApartamento? =
        ocupacoes.findById(id).orElse(null)?.takeIf { autorizacao.pode(it.vinculo.condominio.id, GERENCIAR_MEMBROS) }

    fun associar(vinculoId: Long, apartamentoId: Long, tipo: TipoOcupacao, responsavelFinanceiro: Boolean): VinculoApartamento {
        val vinculo = buscar(vinculoId) ?: throw naoEncontrado("Membro não encontrado")
        val contexto = autorizacao.exigir(vinculo.condominio.id, GERENCIAR_MEMBROS)
        val ocupacao = regras.associarApartamento(vinculoId, apartamentoId, tipo, responsavelFinanceiro)
        regras.concederPapel(vinculoId, PapelCondominio.MORADOR, contexto.vinculo)
        return ocupacao
    }

    /** Sem nenhuma unidade, o papel de morador deixa de valer; sem papel algum, o vínculo termina. */
    fun desocupar(ocupacaoId: Long) {
        val ocupacao = buscarOcupacao(ocupacaoId) ?: throw naoEncontrado("Ocupação não encontrada")
        autorizacao.exigir(ocupacao.vinculo.condominio.id, GERENCIAR_MEMBROS)
        if (ocupacao.fimEm != null) throw conflito("A ocupação já foi encerrada")
        val vinculoId = requireNotNull(ocupacao.vinculo.id)
        regras.encerrarOcupacao(ocupacaoId)
        if (ocupacoes.findAllByVinculoIdAndFimEmIsNull(vinculoId).isNotEmpty()) return
        val atuais = papeisDe(vinculoId)
        if (atuais == listOf(PapelCondominio.MORADOR)) regras.encerrar(vinculoId, "Sem unidade associada")
        else regras.revogarPapel(vinculoId, PapelCondominio.MORADOR)
    }
}
