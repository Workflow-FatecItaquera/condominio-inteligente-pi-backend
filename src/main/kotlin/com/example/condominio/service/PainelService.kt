package com.example.condominio.service

import com.example.condominio.model.StatusSolicitacao
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.repository.SolicitacaoIngressoRepository
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.Permissao.REGISTRAR_OCORRENCIAS
import org.springframework.stereotype.Service

@Service
class PainelService(
    private val autorizacao: AutorizacaoCondominioService,
    private val usuarios: UsuarioRepository,
    private val condominios: CondominioRepository,
    private val solicitacoes: SolicitacaoIngressoRepository,
    private val apartamentos: ApartamentoService,
    private val encomendas: EncomendaService,
    private val ocorrencias: OcorrenciaService
) {

    fun indicadores(condominioId: Long?): Map<String, Any> {
        fun filtrado(id: Long?) = condominioId == null || id == condominioId
        val resultado = linkedMapOf<String, Any>()
        val visaoGeral = condominioId == null && autorizacao.ehAdminPlataforma()
        if (visaoGeral) {
            resultado["Contas ativas"] = usuarios.findAllByActiveTrue().size
            resultado["Condomínios"] = condominios.findAllByActiveTrue().size
        }
        val administrados = autorizacao.escopo(GERENCIAR_MEMBROS)
        if (administrados.total || administrados.condominios.any(::filtrado)) {
            val pedidos = solicitacoes.findAllByStatus(StatusSolicitacao.PENDENTE)
                .count { administrados.inclui(it.condominio.id) && filtrado(it.condominio.id) }
            val verificacoes =
                if (visaoGeral) condominios.findAllByStatusVerificacaoAndActiveTrue(StatusVerificacao.PENDENTE).size else 0
            resultado["Aprovações pendentes"] = pedidos + verificacoes
        }
        resultado["Unidades"] = apartamentos.lerTodos().count { filtrado(it.condominio.id) }
        resultado["Encomendas na portaria"] =
            encomendas.lerTodos().count { it.status != ENCOMENDA_RETIRADA && filtrado(it.apartamento.condominio.id) }
        // Sem acesso a ocorrências o indicador não aparece: um "0" pareceria ausência de problemas.
        if (autorizacao.escopo(REGISTRAR_OCORRENCIAS).condominios.any(::filtrado)) {
            resultado["Ocorrências abertas"] =
                ocorrencias.lerTodos().count { it.status != STATUS_RESOLVIDA && filtrado(it.condominio.id) }
        }
        return resultado
    }
}
