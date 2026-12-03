package com.example.condominio.service

import com.example.condominio.model.Condominio
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.security.Permissao.ADMINISTRAR_CONDOMINIO
import com.example.condominio.security.Permissao.VER_CONDOMINIO
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class CondominioService(
    private val repository: CondominioRepository,
    private val autorizacao: AutorizacaoCondominioService,
    private val vinculos: VinculoService
) {

    fun lerTodos(): List<Condominio> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return if (escopo.total) repository.findAllByActiveTrue()
        else repository.findAllById(escopo.condominios).filter { it.active }
    }

    fun lerPorId(id: Long): Condominio? =
        repository.findById(id).orElse(null)?.takeIf { autorizacao.pode(it.id, VER_CONDOMINIO) }

    fun lerPorNome(nome: String): List<Condominio> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return repository.findByName(nome).filter { escopo.inclui(it.id) }
    }

    private val limiteEmVerificacao = 3

    /**
     * Cadastro autônomo: quem não é administrador vira síndico de um condomínio ainda não verificado,
     * que não aparece na busca nem aceita pedidos até a verificação. O administrador cadastra já verificado.
     */
    @Transactional
    fun cadastrar(condominio: Condominio): Condominio {
        val autor = autorizacao.usuarioAtual()
        val autorId = requireNotNull(autor.id)
        val admin = autorizacao.ehAdminPlataforma()
        if (repository.findByCnpj(condominio.cnpj) != null) throw conflito("CNPJ já cadastrado")
        if (!admin && repository.countByCriadoPorIdAndStatusVerificacaoAndActiveTrue(autorId, StatusVerificacao.PENDENTE) >= limiteEmVerificacao) {
            throw conflito("Aguarde a verificação dos condomínios já cadastrados")
        }
        val salvo = repository.save(
            condominio.copy(
                criadoPor = autor, active = true,
                statusVerificacao = if (admin) StatusVerificacao.VERIFICADO else StatusVerificacao.PENDENTE
            )
        )
        if (!admin) vinculos.vincular(autorId, requireNotNull(salvo.id), setOf(PapelCondominio.SINDICO))
        return salvo
    }

    /** Dados mínimos para quem procura um condomínio: somente verificados, ativos e visíveis. */
    fun buscarDisponiveis(termo: String): List<Condominio> {
        val busca = termo.trim()
        return repository.findAllByStatusVerificacaoAndActiveTrue(StatusVerificacao.VERIFICADO)
            .filter { it.visivelNaBusca }
            .filter { c -> busca.isEmpty() || listOf(c.nome, c.bairro, c.cidade).any { it.contains(busca, ignoreCase = true) } }
            .sortedBy { it.nome }
            .take(50)
    }

    fun aguardandoVerificacao(): List<Condominio> {
        autorizacao.exigirAdminPlataforma()
        return repository.findAllByStatusVerificacaoAndActiveTrue(StatusVerificacao.PENDENTE).sortedBy { it.id }
    }

    @Transactional
    fun verificar(id: Long, aprovado: Boolean) {
        autorizacao.exigirAdminPlataforma()
        val condominio = repository.findByIdAndActiveTrue(id) ?: throw naoEncontrado("Condomínio não encontrado")
        if (condominio.statusVerificacao != StatusVerificacao.PENDENTE) throw conflito("A verificação já foi concluída")
        repository.save(
            condominio.copy(
                statusVerificacao = if (aprovado) StatusVerificacao.VERIFICADO else StatusVerificacao.REJEITADO,
                atualizadoEm = Instant.now()
            )
        )
    }

    fun apagar(id: Long): Boolean {
        autorizacao.exigirAdminPlataforma()
        val condominio = repository.findByIdAndActiveTrue(id) ?: return false
        repository.save(condominio.copy(active = false, atualizadoEm = Instant.now()))
        return true
    }

    fun atualizar(id: Long, dados: Condominio): Boolean {
        val existente = lerPorId(id) ?: return false
        autorizacao.exigir(id, ADMINISTRAR_CONDOMINIO)
        if (dados.cnpj != existente.cnpj) {
            // Trocar a identidade de um condomínio já verificado dispensaria a verificação.
            if (!autorizacao.ehAdminPlataforma() && existente.statusVerificacao == StatusVerificacao.VERIFICADO) {
                throw acessoNegado("O CNPJ de um condomínio verificado só é alterado pela plataforma")
            }
            if (repository.findByCnpj(dados.cnpj) != null) throw conflito("CNPJ já cadastrado")
        }
        repository.save(
            existente.copy(
                nome = dados.nome,
                rua = dados.rua,
                numero = dados.numero,
                bairro = dados.bairro,
                cidade = dados.cidade,
                cnpj = dados.cnpj,
                foto = dados.foto,
                // Arquivar ou reativar é decisão da plataforma.
                active = if (autorizacao.ehAdminPlataforma()) dados.active else existente.active,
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
