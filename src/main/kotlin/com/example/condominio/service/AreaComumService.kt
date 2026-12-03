package com.example.condominio.service

import com.example.condominio.model.AreaComum
import com.example.condominio.repository.AreaComumRepository
import com.example.condominio.security.Permissao.GERENCIAR_AREAS
import com.example.condominio.security.Permissao.VER_CONDOMINIO
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service

@Service
class AreaComumService(
    private val repository: AreaComumRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    fun lerTodos(): List<AreaComum> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return if (escopo.total) repository.findAllByActiveTrue()
        else repository.findAllByCondominioIdInAndActiveTrue(escopo.condominios)
    }

    fun lerPorId(id: Long): AreaComum? =
        repository.findByIdAndActiveTrue(id)?.takeIf { autorizacao.pode(it.condominio.id, VER_CONDOMINIO) }

    fun cadastrar(areaComum: AreaComum): AreaComum {
        autorizacao.exigir(areaComum.condominio.id, GERENCIAR_AREAS)
        return repository.save(areaComum)
    }

    fun apagar(id: Long): Boolean {
        val areaComum = lerPorId(id) ?: return false
        autorizacao.exigir(areaComum.condominio.id, GERENCIAR_AREAS)
        repository.save(areaComum.copy(active = false))
        return true
    }

    fun atualizar(id: Long, areaComum: AreaComum): Boolean {
        val existente = lerPorId(id) ?: return false
        autorizacao.exigir(existente.condominio.id, GERENCIAR_AREAS)
        if (areaComum.condominio.id != existente.condominio.id) {
            throw requisicaoInvalida("A área não pode mudar de condomínio")
        }
        repository.save(areaComum.copy(id = id, active = existente.active))
        return true
    }

    fun buscarPorNome(nome: String): List<AreaComum> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return repository.buscarPorNome(nome).filter { escopo.inclui(it.condominio.id) }
    }
}
