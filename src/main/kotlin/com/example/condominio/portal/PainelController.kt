package com.example.condominio.portal

import com.example.condominio.model.StatusSolicitacao
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.repository.SolicitacaoIngressoRepository
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.Permissao.REGISTRAR_OCORRENCIAS
import com.example.condominio.service.ApartamentoService
import com.example.condominio.service.AutorizacaoCondominioService
import com.example.condominio.service.EncomendaService
import com.example.condominio.service.OcorrenciaService
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Portal", description = "Menu e recursos no formato genérico do portal autenticado")
@SecurityRequirement(name = "bearerAuth")
class PainelController(
    private val autorizacao: AutorizacaoCondominioService,
    private val usuarios: UsuarioRepository,
    private val condominios: CondominioRepository,
    private val solicitacoes: SolicitacaoIngressoRepository,
    private val apartamentos: ApartamentoService,
    private val encomendas: EncomendaService,
    private val ocorrencias: OcorrenciaService
) {

    /** Contadores da tela inicial, calculados somente sobre o que a sessão alcança. */
    @GetMapping("/api/indicadores")
    fun indicadores(@RequestParam(name = "condominioId", required = false) condominioId: Long?): Map<String, Any> {
        fun filtrado(id: Long?) = condominioId == null || id == condominioId
        val resultado = linkedMapOf<String, Any>()
        if (autorizacao.ehAdminPlataforma() && condominioId == null) {
            resultado["Contas ativas"] = usuarios.findAllByActiveTrue().size
            resultado["Condomínios"] = condominios.findAllByActiveTrue().size
        }
        val administrados = autorizacao.escopo(GERENCIAR_MEMBROS)
        if (administrados.total || administrados.condominios.any(::filtrado)) {
            val pedidos = solicitacoes.findAllByStatus(StatusSolicitacao.PENDENTE)
                .count { administrados.inclui(it.condominio.id) && filtrado(it.condominio.id) }
            // O mesmo que a tela de aprovações lista: o administrador também decide as verificações.
            val verificacoes = if (autorizacao.ehAdminPlataforma() && condominioId == null) {
                condominios.findAllByStatusVerificacaoAndActiveTrue(StatusVerificacao.PENDENTE).size
            } else 0
            resultado["Aprovações pendentes"] = pedidos + verificacoes
        }
        resultado["Unidades"] = apartamentos.lerTodos().count { filtrado(it.condominio.id) }
        resultado["Encomendas na portaria"] =
            encomendas.lerTodos().count { it.status != ENCOMENDA_RETIRADA && filtrado(it.apartamento.condominio.id) }
        // Sem acesso a ocorrências o indicador não aparece: um "0" pareceria ausência de problemas.
        if (autorizacao.escopo(REGISTRAR_OCORRENCIAS).condominios.any(::filtrado)) {
            resultado["Ocorrências abertas"] =
                ocorrencias.lerTodos().count { it.status != "Resolvida" && filtrado(it.condominio.id) }
        }
        return resultado
    }

    /** Ainda não há geração de notificações: a lista é sempre vazia. */
    @GetMapping("/api/notificacoes")
    fun notificacoes(): List<Any> = emptyList()
}
