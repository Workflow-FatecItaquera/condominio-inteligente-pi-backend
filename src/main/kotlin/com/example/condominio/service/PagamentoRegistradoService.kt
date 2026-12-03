package com.example.condominio.service

import com.example.condominio.model.CobrancaCondominial
import com.example.condominio.model.PagamentoRegistrado
import com.example.condominio.model.Usuario
import com.example.condominio.repository.CobrancaCondominialRepository
import com.example.condominio.repository.PagamentoRegistradoRepository
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.security.Permissao.GERENCIAR_FINANCEIRO
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service

@Service
class PagamentoRegistradoService(
    private val repository: PagamentoRegistradoRepository,
    private val cobrancas: CobrancaCondominialRepository,
    private val usuarios: UsuarioRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    private fun condominioDe(pagamento: PagamentoRegistrado) = pagamento.cobranca.apartamento.condominio.id

    fun lerTodos(): List<PagamentoRegistrado> {
        val escopo = autorizacao.escopo(GERENCIAR_FINANCEIRO)
        return if (escopo.total) repository.findAllByActiveTrue()
        else repository.findAllByCobrancaApartamentoCondominioIdInAndActiveTrue(escopo.condominios)
    }

    fun lerPorId(id: Long): PagamentoRegistrado? =
        repository.findByIdAndActiveTrue(id)?.takeIf { autorizacao.pode(condominioDe(it), GERENCIAR_FINANCEIRO) }

    private fun cobranca(pagamento: PagamentoRegistrado): CobrancaCondominial =
        pagamento.cobranca.id?.let(cobrancas::findByIdAndActiveTrue) ?: throw naoEncontrado("Cobrança não encontrada")

    /** O responsável pela conferência é a própria sessão; só o administrador global pode indicar outro. */
    private fun conferente(informado: Long?, jaRegistrado: Usuario? = null): Usuario {
        val atual = autorizacao.usuarioAtual()
        return when {
            informado == atual.id -> atual
            jaRegistrado != null && informado == jaRegistrado.id -> jaRegistrado
            autorizacao.ehAdminPlataforma() ->
                informado?.let(usuarios::findByIdAndActiveTrue) ?: throw naoEncontrado("Usuário não encontrado")
            else -> throw acessoNegado("Não é possível registrar o pagamento em nome de outra pessoa")
        }
    }

    fun cadastrar(pagamento: PagamentoRegistrado) {
        val cobranca = cobranca(pagamento)
        autorizacao.exigir(cobranca.apartamento.condominio.id, GERENCIAR_FINANCEIRO)
        repository.save(pagamento.copy(cobranca = cobranca, confirmadoPor = conferente(pagamento.confirmadoPor.id)))
    }

    fun apagar(id: Long): Boolean {
        val pagamento = lerPorId(id) ?: return false
        repository.save(pagamento.copy(active = false))
        return true
    }

    fun atualizar(id: Long, pagamento: PagamentoRegistrado): Boolean {
        val existente = lerPorId(id) ?: return false
        val cobranca = cobranca(pagamento)
        if (cobranca.apartamento.condominio.id != condominioDe(existente)) {
            throw requisicaoInvalida("A cobrança pertence a outro condomínio")
        }
        repository.save(
            pagamento.copy(
                id = id,
                cobranca = cobranca,
                confirmadoPor = conferente(pagamento.confirmadoPor.id, existente.confirmadoPor),
                active = existente.active
            )
        )
        return true
    }

    fun buscarPorFormaPagamento(formaPagamento: String): List<PagamentoRegistrado> {
        val escopo = autorizacao.escopo(GERENCIAR_FINANCEIRO)
        return repository.buscarPorFormaPagamento(formaPagamento).filter { escopo.inclui(condominioDe(it)) }
    }
}
