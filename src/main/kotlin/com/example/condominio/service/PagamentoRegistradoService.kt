package com.example.condominio.service

import com.example.condominio.model.CobrancaCondominial
import com.example.condominio.model.PagamentoRegistrado
import com.example.condominio.model.Usuario
import com.example.condominio.repository.CobrancaCondominialRepository
import com.example.condominio.repository.PagamentoRegistradoRepository
import com.example.condominio.security.Permissao.CONSULTAR_COBRANCAS
import com.example.condominio.security.Permissao.GERENCIAR_FINANCEIRO
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service

@Service
class PagamentoRegistradoService(
    private val repository: PagamentoRegistradoRepository,
    private val cobrancas: CobrancaCondominialRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    private fun condominioDe(pagamento: PagamentoRegistrado) = pagamento.cobranca.apartamento.condominio.id

    /** O síndico vê os do condomínio; o morador, os das cobranças sob sua responsabilidade. */
    private fun consulta() = autorizacao.escopoUnidades(CONSULTAR_COBRANCAS, somenteFinanceiras = true)

    fun lerTodos(): List<PagamentoRegistrado> {
        val escopo = consulta()
        return repository.buscarVisiveis(escopo.condominios, escopo.unidades)
    }

    fun lerPorId(id: Long): PagamentoRegistrado? {
        val escopo = consulta()
        return repository.findByIdAndActiveTrue(id)?.takeIf { escopo.inclui(it.cobranca.apartamento) }
    }

    private fun cobranca(pagamento: PagamentoRegistrado): CobrancaCondominial =
        pagamento.cobranca.id?.let(cobrancas::findByIdAndActiveTrue) ?: throw naoEncontrado("Cobrança não encontrada")

    /** Quem confere é a própria sessão; numa alteração, também pode permanecer quem já tinha conferido. */
    private fun conferente(informado: Long?, jaRegistrado: Usuario? = null): Usuario {
        val atual = autorizacao.usuarioAtual()
        if (informado == atual.id) return atual
        if (jaRegistrado != null && informado == jaRegistrado.id) return jaRegistrado
        throw acessoNegado("Não é possível registrar o pagamento em nome de outra pessoa")
    }

    fun cadastrar(pagamento: PagamentoRegistrado) {
        val cobranca = cobranca(pagamento)
        autorizacao.exigir(cobranca.apartamento.condominio.id, GERENCIAR_FINANCEIRO)
        repository.save(pagamento.copy(cobranca = cobranca, confirmadoPor = conferente(pagamento.confirmadoPor.id)))
    }

    fun apagar(id: Long): Boolean {
        val pagamento = lerPorId(id) ?: return false
        autorizacao.exigir(condominioDe(pagamento), GERENCIAR_FINANCEIRO)
        repository.save(pagamento.copy(active = false))
        return true
    }

    fun atualizar(id: Long, pagamento: PagamentoRegistrado): Boolean {
        val existente = lerPorId(id) ?: return false
        autorizacao.exigir(condominioDe(existente), GERENCIAR_FINANCEIRO)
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
        val escopo = consulta()
        return repository.buscarPorFormaPagamento(formaPagamento).filter { escopo.inclui(it.cobranca.apartamento) }
    }
}
