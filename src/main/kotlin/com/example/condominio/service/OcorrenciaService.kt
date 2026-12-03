package com.example.condominio.service

import com.example.condominio.model.Ocorrencia
import com.example.condominio.repository.OcorrenciaRepository
import com.example.condominio.security.Permissao.GERENCIAR_OCORRENCIAS
import com.example.condominio.security.Permissao.REGISTRAR_OCORRENCIAS
import com.example.condominio.security.Permissao.VER_CONDOMINIO
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service

@Service
class OcorrenciaService(
    private val repository: OcorrenciaRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    fun lerTodos(): List<Ocorrencia> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return if (escopo.total) repository.findAllByActiveTrue()
        else repository.findAllByCondominioIdInAndActiveTrue(escopo.condominios)
    }

    fun lerPorId(id: Long): Ocorrencia? =
        repository.findByIdAndActiveTrue(id)?.takeIf { autorizacao.pode(it.condominio.id, VER_CONDOMINIO) }

    fun cadastrar(ocorrencia: Ocorrencia): Ocorrencia {
        autorizacao.exigir(ocorrencia.condominio.id, REGISTRAR_OCORRENCIAS)
        return repository.save(ocorrencia)
    }

    fun apagar(id: Long): Boolean {
        val ocorrencia = lerPorId(id) ?: return false
        autorizacao.exigir(ocorrencia.condominio.id, GERENCIAR_OCORRENCIAS)
        repository.save(ocorrencia.copy(active = false))
        return true
    }

    fun atualizar(id: Long, ocorrencia: Ocorrencia): Boolean {
        val existente = lerPorId(id) ?: return false
        autorizacao.exigir(existente.condominio.id, GERENCIAR_OCORRENCIAS)
        if (ocorrencia.condominio.id != existente.condominio.id) {
            throw requisicaoInvalida("A ocorrência não pode mudar de condomínio")
        }
        repository.save(
            ocorrencia.copy(
                id = id, criadaEm = existente.criadaEm, active = existente.active,
                resposta = ocorrencia.resposta ?: existente.resposta
            )
        )
        return true
    }

    fun buscaPorCategoria(categoria: String): List<Ocorrencia> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return repository.buscarPorCategoria(categoria.trim()).filter { escopo.inclui(it.condominio.id) }
    }
}
