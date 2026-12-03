package com.example.condominio.service

import com.example.condominio.model.Apartamento
import com.example.condominio.model.CobrancaCondominial
import com.example.condominio.repository.ApartamentoRepository
import com.example.condominio.repository.CobrancaCondominialRepository
import com.example.condominio.security.Permissao.CONSULTAR_COBRANCAS
import com.example.condominio.security.Permissao.GERENCIAR_FINANCEIRO
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service

@Service
class CobrancaCondominialService(
    private val repository: CobrancaCondominialRepository,
    private val apartamentos: ApartamentoRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    private fun escopo() = autorizacao.escopoUnidades(CONSULTAR_COBRANCAS, somenteFinanceiras = true)

    fun lerTodos(): List<CobrancaCondominial> {
        val escopo = escopo()
        return if (escopo.total) repository.findAllByActiveTrue()
        else repository.buscarVisiveis(escopo.condominios, escopo.unidades)
    }

    fun lerPorId(id: Long): CobrancaCondominial? {
        val escopo = escopo()
        return repository.findByIdAndActiveTrue(id)?.takeIf { escopo.inclui(it.apartamento) }
    }

    private fun unidade(cobranca: CobrancaCondominial): Apartamento =
        cobranca.apartamento.id?.let(apartamentos::findByIdAndActiveTrue) ?: throw naoEncontrado("Unidade não encontrada")

    fun cadastrar(cobranca: CobrancaCondominial) {
        val apartamento = unidade(cobranca)
        autorizacao.exigir(apartamento.condominio.id, GERENCIAR_FINANCEIRO)
        repository.save(cobranca.copy(apartamento = apartamento))
    }

    fun apagar(id: Long): Boolean {
        val cobranca = lerPorId(id) ?: return false
        autorizacao.exigir(cobranca.apartamento.condominio.id, GERENCIAR_FINANCEIRO)
        repository.save(cobranca.copy(active = false))
        return true
    }

    fun atualizar(id: Long, cobranca: CobrancaCondominial): Boolean {
        val existente = lerPorId(id) ?: return false
        val condominioId = autorizacao.exigir(existente.apartamento.condominio.id, GERENCIAR_FINANCEIRO).condominioId
        val apartamento = unidade(cobranca)
        if (apartamento.condominio.id != condominioId) throw requisicaoInvalida("A unidade pertence a outro condomínio")
        repository.save(cobranca.copy(id = id, apartamento = apartamento, active = existente.active))
        return true
    }

    fun buscarPorDescricao(descricao: String): List<CobrancaCondominial> {
        val escopo = escopo()
        return repository.buscarPorDescricao(descricao).filter { escopo.inclui(it.apartamento) }
    }
}
