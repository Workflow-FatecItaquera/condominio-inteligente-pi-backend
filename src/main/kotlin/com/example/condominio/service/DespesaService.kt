package com.example.condominio.service

import com.example.condominio.model.Despesa
import com.example.condominio.repository.DespesaRepository
import com.example.condominio.security.Permissao.GERENCIAR_FINANCEIRO
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service

@Service
class DespesaService(
    private val repository: DespesaRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    fun lerTodos(): List<Despesa> {
        val escopo = autorizacao.escopo(GERENCIAR_FINANCEIRO)
        return if (escopo.total) repository.findAllByActiveTrue()
        else repository.findAllByCondominioIdInAndActiveTrue(escopo.condominios)
    }

    fun lerPorId(id: Long): Despesa? =
        repository.findByIdAndActiveTrue(id)?.takeIf { autorizacao.pode(it.condominio.id, GERENCIAR_FINANCEIRO) }

    fun cadastrar(despesa: Despesa) {
        autorizacao.exigir(despesa.condominio.id, GERENCIAR_FINANCEIRO)
        repository.save(despesa)
    }

    fun apagar(id: Long): Boolean {
        val despesa = lerPorId(id) ?: return false
        repository.save(despesa.copy(active = false))
        return true
    }

    fun atualizar(id: Long, despesa: Despesa): Boolean {
        val existente = lerPorId(id) ?: return false
        if (despesa.condominio.id != existente.condominio.id) {
            throw requisicaoInvalida("A despesa não pode mudar de condomínio")
        }
        repository.save(despesa.copy(id = id, active = existente.active))
        return true
    }

    fun buscarPorCategoria(categoria: String): List<Despesa> {
        val escopo = autorizacao.escopo(GERENCIAR_FINANCEIRO)
        return repository.buscarPorCategoria(categoria).filter { escopo.inclui(it.condominio.id) }
    }
}
