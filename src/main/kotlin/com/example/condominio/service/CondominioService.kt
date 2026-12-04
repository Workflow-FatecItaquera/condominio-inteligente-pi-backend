package com.example.condominio.service

import com.example.condominio.model.Condominio
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.security.Permissao.ADMINISTRAR_CONDOMINIO
import com.example.condominio.security.Permissao.VER_CONDOMINIO
import com.example.condominio.security.conflito
import java.time.Instant
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class CondominioService(
    private val repository: CondominioRepository,
    private val autorizacao: AutorizacaoCondominioService,
    private val vinculos: VinculoService
) {

    fun lerTodos(): List<Condominio> =
        repository.findAllById(autorizacao.escopo(VER_CONDOMINIO).condominios).filter { it.active }

    fun lerPorId(id: Long): Condominio? =
        repository.findById(id).orElse(null)?.takeIf { autorizacao.pode(it.id, VER_CONDOMINIO) }

    fun lerPorNome(nome: String): List<Condominio> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return repository.findByName(nome).filter { escopo.inclui(it.id) }
    }

    /** Quem cadastra vira síndico, e o condomínio já aparece na busca e aceita pedidos. */
    @Transactional
    fun cadastrar(condominio: Condominio): Condominio {
        val autor = autorizacao.usuarioAtual()
        if (repository.findByCnpj(condominio.cnpj) != null) throw conflito("CNPJ já cadastrado")
        val salvo = repository.save(
            condominio.copy(criadoPor = autor, active = true, statusVerificacao = StatusVerificacao.VERIFICADO)
        )
        vinculos.vincular(requireNotNull(autor.id), requireNotNull(salvo.id), setOf(PapelCondominio.SINDICO))
        return salvo
    }

    fun buscarDisponiveis(termo: String): List<Condominio> {
        val busca = termo.trim()
        return repository.findAllByActiveTrue()
            .filter { it.habilitado() && it.visivelNaBusca }
            .filter { c -> busca.isEmpty() || listOf(c.nome, c.bairro, c.cidade).any { it.contains(busca, ignoreCase = true) } }
            .sortedBy { it.nome }
            .take(50)
    }

    /** Arquiva o próprio condomínio: o histórico continua no banco. */
    fun apagar(id: Long): Boolean {
        val condominio = lerPorId(id) ?: return false
        autorizacao.exigir(id, ADMINISTRAR_CONDOMINIO)
        repository.save(condominio.copy(active = false, atualizadoEm = Instant.now()))
        return true
    }

    fun atualizar(id: Long, dados: Condominio): Boolean {
        val existente = lerPorId(id) ?: return false
        autorizacao.exigir(id, ADMINISTRAR_CONDOMINIO)
        if (dados.cnpj != existente.cnpj && repository.findByCnpj(dados.cnpj) != null) throw conflito("CNPJ já cadastrado")
        repository.save(
            existente.copy(
                nome = dados.nome,
                rua = dados.rua,
                numero = dados.numero,
                bairro = dados.bairro,
                cidade = dados.cidade,
                cnpj = dados.cnpj,
                foto = dados.foto,
                // Campos novos ausentes no corpo (clientes antigos) mantêm o valor atual.
                cep = dados.cep ?: existente.cep,
                uf = dados.uf ?: existente.uf,
                complemento = dados.complemento ?: existente.complemento,
                descricao = dados.descricao ?: existente.descricao,
                telefoneContato = dados.telefoneContato ?: existente.telefoneContato,
                emailContato = dados.emailContato ?: existente.emailContato,
                atualizadoEm = Instant.now()
            )
        )
        return true
    }
}
