package com.example.condominio.service

import com.example.condominio.model.Ocorrencia
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.VinculoCondominio
import com.example.condominio.model.VisibilidadeOcorrencia
import com.example.condominio.model.VisibilidadeOcorrencia.CONDOMINIO
import com.example.condominio.repository.OcorrenciaRepository
import com.example.condominio.security.Permissao.GERENCIAR_OCORRENCIAS
import com.example.condominio.security.Permissao.REGISTRAR_OCORRENCIAS
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service

const val STATUS_ABERTA = "Aberta"
const val STATUS_EM_ANDAMENTO = "Em andamento"
const val STATUS_RESOLVIDA = "Resolvida"

/** [alterar]: editar, mudar a visibilidade e apagar. [gerenciar]: administração (status e resposta). */
class AcessoOcorrencia(val alterar: Boolean, val gerenciar: Boolean)

/**
 * Ocorrências são privadas por padrão. Quem decide o acesso é o vínculo ativo do usuário no condomínio da
 * ocorrência (e não o papel global): o administrador da plataforma só age por um vínculo que tenha.
 *
 * - síndico: todas as ocorrências do próprio condomínio, e as gerencia;
 * - morador e portaria: as que escreveram e as que o autor liberou ([VisibilidadeOcorrencia]);
 * - autor: edita, muda a visibilidade e apaga a própria ocorrência enquanto estiver aberta, sem mexer em
 *   status nem resposta.
 */
@Service
class OcorrenciaService(
    private val repository: OcorrenciaRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    private class Alcance(val vinculo: VinculoCondominio, val papeis: Set<PapelCondominio>) {
        val gerencia = papeis.any { it in GERENCIAR_OCORRENCIAS.papeis }

        /** Níveis de visibilidade que este vínculo enxerga mesmo sem ser o autor. */
        val visibilidades: Set<VisibilidadeOcorrencia> =
            if (PORTARIA in papeis) setOf(CONDOMINIO, VisibilidadeOcorrencia.PORTARIA) else setOf(CONDOMINIO)

        fun ehAutor(o: Ocorrencia): Boolean {
            val autorId = o.autor?.id
            return autorId != null && autorId == vinculo.id
        }

        fun podeVer(o: Ocorrencia) = gerencia || ehAutor(o) || o.visibilidade in visibilidades

        fun podeAlterar(o: Ocorrencia) = gerencia || (ehAutor(o) && o.status.equals(STATUS_ABERTA, ignoreCase = true))
    }

    /** Vínculo ativo com algum papel que registra ocorrências. Administrador sem vínculo não tem alcance. */
    private fun alcanceEm(condominioId: Long?): Alcance? {
        if (condominioId == null) return null
        val vinculo = autorizacao.vinculoAtivo(condominioId) ?: return null
        val papeis = autorizacao.papeis(condominioId)
        return if (papeis.any { it in REGISTRAR_OCORRENCIAS.papeis }) Alcance(vinculo, papeis) else null
    }

    fun acesso(ocorrencia: Ocorrencia): AcessoOcorrencia {
        val alcance = alcanceEm(ocorrencia.condominio.id)
        return AcessoOcorrencia(alcance?.podeAlterar(ocorrencia) == true, alcance?.gerencia == true)
    }

    /** A permissão não dispensa vínculo: o administrador global só entra onde tem papel local. */
    fun lerTodos(): List<Ocorrencia> =
        autorizacao.escopo(REGISTRAR_OCORRENCIAS).condominios.flatMap { cid ->
            val alcance = alcanceEm(cid) ?: return@flatMap emptyList<Ocorrencia>()
            if (alcance.gerencia) repository.findAllByCondominioIdAndActiveTrue(cid)
            else repository.findVisiveis(cid, requireNotNull(alcance.vinculo.id), alcance.visibilidades)
        }.sortedBy { it.id }

    /** Nulo (404) quando não existe, é de outro condomínio ou o usuário não pode vê-la. */
    fun lerPorId(id: Long): Ocorrencia? =
        repository.findByIdAndActiveTrue(id)?.takeIf { alcanceEm(it.condominio.id)?.podeVer(it) == true }

    fun cadastrar(ocorrencia: Ocorrencia): Ocorrencia {
        val contexto = autorizacao.exigir(ocorrencia.condominio.id, REGISTRAR_OCORRENCIAS)
        val gerencia = contexto.papeis.any { it in GERENCIAR_OCORRENCIAS.papeis }
        return repository.save(
            ocorrencia.copy(
                id = null, autor = contexto.vinculoObrigatorio(), active = true, resposta = null,
                status = if (gerencia) ocorrencia.status else STATUS_ABERTA
            )
        )
    }

    fun apagar(id: Long): Boolean {
        val ocorrencia = lerPorId(id) ?: return false
        val alcance = alcanceEm(ocorrencia.condominio.id) ?: return false
        if (!alcance.podeAlterar(ocorrencia)) throw acessoNegado()
        repository.save(ocorrencia.copy(active = false))
        return true
    }

    /**
     * Autor, criação e atividade vêm sempre do registro gravado. [visibilidade] nula mantém a atual: quem
     * edita sem informar o campo não muda quem enxerga.
     */
    fun atualizar(id: Long, ocorrencia: Ocorrencia, visibilidade: VisibilidadeOcorrencia? = null): Boolean {
        val existente = lerPorId(id) ?: return false
        val alcance = alcanceEm(existente.condominio.id) ?: return false
        if (ocorrencia.condominio.id != existente.condominio.id) {
            throw requisicaoInvalida("A ocorrência não pode mudar de condomínio")
        }
        if (!alcance.podeAlterar(existente)) throw acessoNegado()
        if (!alcance.gerencia && !ocorrencia.status.equals(existente.status, ignoreCase = true)) {
            throw acessoNegado("Somente a administração altera o status")
        }
        repository.save(
            ocorrencia.copy(
                id = id, autor = existente.autor, criadaEm = existente.criadaEm, active = existente.active,
                visibilidade = visibilidade ?: existente.visibilidade,
                status = if (alcance.gerencia) ocorrencia.status else existente.status,
                resposta = if (alcance.gerencia) ocorrencia.resposta ?: existente.resposta else existente.resposta
            )
        )
        return true
    }

    fun buscaPorCategoria(categoria: String): List<Ocorrencia> =
        lerTodos().filter { it.categoria.contains(categoria.trim(), ignoreCase = true) }

    fun atender(id: Long, resposta: String?) = responder(id, STATUS_EM_ANDAMENTO, resposta)

    fun resolver(id: Long, resposta: String?) = responder(id, STATUS_RESOLVIDA, resposta)

    private fun responder(id: Long, status: String, resposta: String?) {
        val atual = lerPorId(id) ?: throw naoEncontrado()
        autorizacao.exigir(atual.condominio.id, GERENCIAR_OCORRENCIAS)
        if (atual.status == STATUS_RESOLVIDA) throw conflito("A ocorrência já foi resolvida")
        if (resposta != null && resposta.length > 255) throw requisicaoInvalida("A resposta aceita até 255 caracteres")
        if (status == STATUS_RESOLVIDA && resposta == null && atual.resposta == null) {
            throw requisicaoInvalida("Informe a resposta da administração")
        }
        atualizar(id, atual.copy(status = status, resposta = resposta ?: atual.resposta))
    }
}
