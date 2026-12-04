package com.example.condominio.service

import com.example.condominio.model.Apartamento
import com.example.condominio.repository.ApartamentoRepository
import com.example.condominio.repository.VinculoApartamentoRepository
import com.example.condominio.security.Permissao.GERENCIAR_UNIDADES
import com.example.condominio.security.Permissao.VER_CONDOMINIO
import com.example.condominio.security.conflito
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service
import java.time.Instant

@Service
class ApartamentoService(
    private val repository: ApartamentoRepository,
    private val autorizacao: AutorizacaoCondominioService,
    private val ocupacoes: VinculoApartamentoRepository
) {

    /** Portaria e síndico veem o condomínio inteiro; o morador, as próprias unidades. */
    private fun consulta() = autorizacao.escopoUnidades(VER_CONDOMINIO)

    fun lerTodos(): List<Apartamento> {
        val escopo = consulta()
        return repository.findAllByCondominioIdInAndActiveTrue(autorizacao.escopo(VER_CONDOMINIO).condominios)
            .filter(escopo::inclui)
    }

    fun lerPorId(id: Long): Apartamento? {
        val escopo = consulta()
        return repository.findByIdAndActiveTrue(id)?.takeIf(escopo::inclui)
    }

    fun lerPorBloco(bloco: String): List<Apartamento> {
        val escopo = consulta()
        return repository.findByBlock(bloco).filter(escopo::inclui)
    }

    fun cadastrar(apartamento: Apartamento): Apartamento {
        val condominioId = autorizacao.exigir(apartamento.condominio.id, GERENCIAR_UNIDADES).condominioId
        val mesmaUnidade = repository.findByCondominioIdAndBlocoAndNumero(condominioId, apartamento.bloco, apartamento.numero)
        return when {
            mesmaUnidade == null -> repository.save(apartamento)
            mesmaUnidade.active -> throw conflito("Unidade já cadastrada neste condomínio")
            // A unidade arquivada é reativada, preservando o histórico ligado a ela.
            else -> repository.save(
                apartamento.copy(id = mesmaUnidade.id, dataCriacao = mesmaUnidade.dataCriacao, active = true)
            )
        }
    }

    fun apagar(id: Long): Boolean {
        val apartamento = lerPorId(id) ?: return false
        autorizacao.exigir(apartamento.condominio.id, GERENCIAR_UNIDADES)
        if (ocupacoes.findAllByApartamentoIdAndFimEmIsNull(id).isNotEmpty()) {
            throw conflito("A unidade tem moradores associados")
        }
        repository.save(apartamento.copy(active = false, atualizadoEm = Instant.now()))
        return true
    }

    fun atualizar(id: Long, apartamento: Apartamento): Boolean {
        val existente = repository.findById(id).orElse(null)
            ?.takeIf { autorizacao.pode(it.condominio.id, VER_CONDOMINIO) } ?: return false
        val condominioId = autorizacao.exigir(existente.condominio.id, GERENCIAR_UNIDADES).condominioId
        if (apartamento.condominio.id != condominioId) throw requisicaoInvalida("A unidade não pode mudar de condomínio")
        val mesmaUnidade = repository.findByCondominioIdAndBlocoAndNumero(condominioId, apartamento.bloco, apartamento.numero)
        if (mesmaUnidade != null && mesmaUnidade.id != id) throw conflito("Unidade já cadastrada neste condomínio")
        repository.save(apartamento.copy(id = id, dataCriacao = existente.dataCriacao, atualizadoEm = Instant.now()))
        return true
    }
}
