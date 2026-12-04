package com.example.condominio.service

import com.example.condominio.model.Apartamento
import com.example.condominio.model.Encomenda
import com.example.condominio.repository.ApartamentoRepository
import com.example.condominio.repository.EncomendaRepository
import com.example.condominio.security.Permissao.CONSULTAR_ENCOMENDAS
import com.example.condominio.security.Permissao.EXCLUIR_ENCOMENDAS
import com.example.condominio.security.Permissao.REGISTRAR_ENCOMENDAS
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import org.springframework.stereotype.Service

const val ENCOMENDA_NA_PORTARIA = "Na portaria"
const val ENCOMENDA_RETIRADA = "Retirada"

@Service
class EncomendaService(
    private val repository: EncomendaRepository,
    private val apartamentos: ApartamentoRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    private fun escopo() = autorizacao.escopoUnidades(CONSULTAR_ENCOMENDAS)

    fun lerTodos(): List<Encomenda> {
        val escopo = escopo()
        return repository.buscarVisiveis(escopo.condominios, escopo.unidades)
    }

    fun lerPorId(id: Long): Encomenda? {
        val escopo = escopo()
        return repository.findByIdAndActiveTrue(id)?.takeIf { escopo.inclui(it.apartamento) }
    }

    private fun unidade(encomenda: Encomenda): Apartamento =
        encomenda.apartamento.id?.let(apartamentos::findByIdAndActiveTrue) ?: throw naoEncontrado("Unidade não encontrada")

    fun cadastrar(encomenda: Encomenda): Encomenda {
        val apartamento = unidade(encomenda)
        autorizacao.exigir(apartamento.condominio.id, REGISTRAR_ENCOMENDAS)
        return repository.save(encomenda.copy(apartamento = apartamento))
    }

    fun apagar(id: Long): Boolean {
        val encomenda = lerPorId(id) ?: return false
        autorizacao.exigir(encomenda.apartamento.condominio.id, EXCLUIR_ENCOMENDAS)
        repository.save(encomenda.copy(active = false))
        return true
    }

    fun atualizar(id: Long, encomenda: Encomenda): Boolean {
        val existente = lerPorId(id) ?: return false
        val condominioId = autorizacao.exigir(existente.apartamento.condominio.id, REGISTRAR_ENCOMENDAS).condominioId
        val apartamento = unidade(encomenda)
        if (apartamento.condominio.id != condominioId) throw requisicaoInvalida("A unidade pertence a outro condomínio")
        repository.save(encomenda.copy(id = id, apartamento = apartamento, active = existente.active))
        return true
    }

    fun buscaPorCodigo(codigo: String): List<Encomenda> {
        val escopo = escopo()
        return repository.buscarPorCodigo(codigo.trim()).filter { escopo.inclui(it.apartamento) }
    }

    fun registrarRetirada(id: Long) {
        val atual = lerPorId(id) ?: throw naoEncontrado()
        autorizacao.exigir(atual.apartamento.condominio.id, REGISTRAR_ENCOMENDAS)
        if (atual.status == ENCOMENDA_RETIRADA) throw conflito("A retirada já foi registrada")
        repository.save(
            atual.copy(status = ENCOMENDA_RETIRADA, retiradaEm = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
        )
    }
}
