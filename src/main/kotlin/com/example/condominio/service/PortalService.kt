package com.example.condominio.service

import com.example.condominio.dto.FormularioDTORequest
import com.example.condominio.dto.RegistroDTOResponse
import com.example.condominio.mapper.ApartamentoMapper
import com.example.condominio.mapper.AreaComumMapper
import com.example.condominio.mapper.CondominioMapper
import com.example.condominio.mapper.EncomendaMapper
import com.example.condominio.mapper.MembroMapper
import com.example.condominio.mapper.OcorrenciaMapper
import com.example.condominio.mapper.SolicitacaoIngressoMapper
import com.example.condominio.model.Apartamento
import com.example.condominio.model.AreaComum
import com.example.condominio.model.Condominio
import com.example.condominio.model.Encomenda
import com.example.condominio.model.Ocorrencia
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.SolicitacaoIngresso
import com.example.condominio.model.StatusSolicitacao
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.TipoOcupacao
import com.example.condominio.model.VinculoApartamento
import com.example.condominio.model.VinculoCondominio
import com.example.condominio.security.Permissao.ADMINISTRAR_CONDOMINIO
import com.example.condominio.security.Permissao.GERENCIAR_AREAS
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.Permissao.GERENCIAR_UNIDADES
import com.example.condominio.security.Permissao.REGISTRAR_ENCOMENDAS
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import jakarta.validation.ConstraintViolationException
import jakarta.validation.Validator
import org.springframework.stereotype.Service
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Cadastros das telas genéricas do portal. Permissões e isolamento continuam no serviço de cada cadastro. */
@Service
class PortalService(
    private val condominios: CondominioService,
    private val apartamentos: ApartamentoService,
    private val areas: AreaComumService,
    private val ocorrencias: OcorrenciaService,
    private val encomendas: EncomendaService,
    private val membros: MembroService,
    private val pedidos: SolicitacaoIngressoService,
    private val condominioMapper: CondominioMapper,
    private val apartamentoMapper: ApartamentoMapper,
    private val areaMapper: AreaComumMapper,
    private val ocorrenciaMapper: OcorrenciaMapper,
    private val encomendaMapper: EncomendaMapper,
    private val membroMapper: MembroMapper,
    private val pedidoMapper: SolicitacaoIngressoMapper,
    private val autorizacao: AutorizacaoCondominioService,
    private val validador: Validator
) {

    fun lerTodos(recurso: String): List<RegistroDTOResponse> = when (existente(recurso)) {
        "condominios" -> condominios.lerTodos().sortedBy { it.nome }.map { registro(it) }
        "apartamentos" -> apartamentos.lerTodos()
            .sortedWith(compareBy({ it.condominio.nome }, { it.bloco }, { it.numero })).map { registro(it) }
        "areascomuns" -> areas.lerTodos().sortedBy { it.nome }.map { registro(it) }
        "ocorrencias" -> ocorrencias.lerTodos().sortedByDescending { it.id }.map { registro(it) }
        "encomendas" -> encomendas.lerTodos().sortedByDescending { it.id }.map { registro(it) }
        "membros" -> membros.listar().sortedBy { it.usuario.nome }.map { registro(it) }
        "ocupacoes" -> membros.ocupacoesAdministradas().sortedByDescending { it.id }.map { registro(it) }
        else -> pedidos.visiveis().map { registro(it) }
    }

    fun lerPorId(recurso: String, id: Long): RegistroDTOResponse? = when (existente(recurso)) {
        "condominios" -> condominios.lerPorId(id)?.takeIf { it.active }?.let { registro(it) }
        "apartamentos" -> apartamentos.lerPorId(id)?.let { registro(it) }
        "areascomuns" -> areas.lerPorId(id)?.let { registro(it) }
        "ocorrencias" -> ocorrencias.lerPorId(id)?.let { registro(it) }
        "encomendas" -> encomendas.lerPorId(id)?.let { registro(it) }
        "membros" -> membros.buscar(id)?.let { registro(it) }
        "ocupacoes" -> membros.buscarOcupacao(id)?.let { registro(it) }
        else -> pedidos.buscarVisivel(id)?.let { registro(it) }
    }

    fun cadastrar(recurso: String, dados: FormularioDTORequest): Long {
        val id = when (existente(recurso)) {
            "condominios" -> condominios.cadastrar(
                condominioMapper.toModel(validar(condominioMapper.toDTORequest(dados, null)))
            ).id
            "apartamentos" -> apartamentos.cadastrar(
                apartamentoMapper.toModel(validar(apartamentoMapper.toDTORequest(dados)))
            ).id
            "areascomuns" -> areas.cadastrar(areaMapper.toModel(validar(areaMapper.toDTORequest(dados, null)))).id
            "ocorrencias" -> ocorrencias.cadastrar(
                ocorrenciaMapper.toModel(validar(ocorrenciaMapper.toDTORequest(dados, STATUS_ABERTA)))
                    .copy(criadaEm = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS))
            ).id
            "encomendas" -> encomendas.cadastrar(
                encomendaMapper.toModel(validar(encomendaMapper.toDTORequest(dados, null)))
            ).id
            "ocupacoes" -> membros.associar(
                dados.numeroObrigatorio("vinculoId"), dados.numeroObrigatorio("apartamentoId"),
                tipoDeOcupacao(dados.obrigatorio("tipo")),
                dados.texto("responsavelFinanceiro")?.toBooleanStrictOrNull() ?: false
            ).id
            // Corpo do aplicativo: {apartamentoId} para morador ou {condominioId, papel: "PORTARIA"}.
            "vinculos" -> pedidos.solicitar(
                dados.texto("papel")?.let { papel(it) } ?: PapelCondominio.MORADOR,
                dados.numero("condominioId"), dados.numero("apartamentoId")
            ).id
            else -> throw operacaoIndisponivel()
        }
        return requireNotNull(id)
    }

    fun atualizar(recurso: String, id: Long, dados: FormularioDTORequest) {
        val atualizado = when (existente(recurso)) {
            "condominios" -> {
                val atual = condominios.lerPorId(id) ?: throw naoEncontrado()
                condominios.atualizar(id, condominioMapper.toModel(validar(condominioMapper.toDTORequest(dados, atual))))
            }
            "apartamentos" -> apartamentos.atualizar(
                id, apartamentoMapper.toModel(validar(apartamentoMapper.toDTORequest(dados)))
            )
            "areascomuns" -> {
                val atual = areas.lerPorId(id) ?: throw naoEncontrado()
                areas.atualizar(id, areaMapper.toModel(validar(areaMapper.toDTORequest(dados, atual))))
            }
            "ocorrencias" -> {
                val atual = ocorrencias.lerPorId(id) ?: throw naoEncontrado()
                val ocorrencia = ocorrenciaMapper.toModel(validar(ocorrenciaMapper.toDTORequest(dados, atual.status)))
                ocorrencias.atualizar(id, ocorrencia, ocorrenciaMapper.visibilidade(dados))
            }
            "encomendas" -> {
                val atual = encomendas.lerPorId(id) ?: throw naoEncontrado()
                encomendas.atualizar(id, encomendaMapper.toModel(validar(encomendaMapper.toDTORequest(dados, atual))))
            }
            else -> throw operacaoIndisponivel()
        }
        if (!atualizado) throw naoEncontrado()
    }

    fun apagar(recurso: String, id: Long) {
        val apagado = when (existente(recurso)) {
            "condominios" -> condominios.apagar(id)
            "apartamentos" -> apartamentos.apagar(id)
            "areascomuns" -> areas.apagar(id)
            "ocorrencias" -> ocorrencias.apagar(id)
            "encomendas" -> {
                autorizacao.exigirAdminPlataforma()
                encomendas.apagar(id)
            }
            "vinculos" -> {
                pedidos.cancelar(id)
                true
            }
            else -> throw operacaoIndisponivel()
        }
        if (!apagado) throw naoEncontrado()
    }

    /** O aplicativo envia o texto digitado no diálogo de confirmação no campo "resposta". */
    fun executar(recurso: String, id: Long, operacao: String, dados: FormularioDTORequest) {
        when (existente(recurso) to operacao) {
            "condominios" to "aprovar" -> condominios.verificar(id, true)
            "condominios" to "recusar" -> condominios.verificar(id, false)
            "ocorrencias" to "atender" -> ocorrencias.atender(id, dados.texto("resposta"))
            "ocorrencias" to "resolver" -> ocorrencias.resolver(id, dados.texto("resposta"))
            "encomendas" to "retirar" -> encomendas.registrarRetirada(id)
            "membros" to "suspender" -> membros.suspender(id)
            "membros" to "reativar" -> membros.reativar(id)
            "membros" to "encerrar" -> membros.encerrar(id, dados.texto("resposta"))
            "ocupacoes" to "encerrar" -> membros.desocupar(id)
            "vinculos" to "aprovar" -> pedidos.aprovar(
                id, dados.texto("tipo")?.let { tipoDeOcupacao(it) } ?: TipoOcupacao.PROPRIETARIO,
                dados.texto("responsavelFinanceiro")?.toBooleanStrictOrNull()
            )
            "vinculos" to "recusar" -> pedidos.recusar(id, dados.texto("resposta"))
            else -> throw operacaoIndisponivel()
        }
    }

    private fun existente(recurso: String): String =
        recurso.takeIf { it in RECURSOS } ?: throw naoEncontrado("Serviço não disponível")

    private fun operacaoIndisponivel() = requisicaoInvalida("Operação não disponível para este registro")

    private fun <T : Any> validar(dto: T): T {
        val falhas = validador.validate(dto)
        if (falhas.isNotEmpty()) throw ConstraintViolationException(falhas)
        return dto
    }

    private fun papel(nome: String) =
        PapelCondominio.entries.find { it.name == nome } ?: throw requisicaoInvalida("Papel inválido")

    private fun tipoDeOcupacao(nome: String) =
        TipoOcupacao.entries.find { it.name == nome } ?: throw requisicaoInvalida("Tipo de ocupação inválido")

    private fun registro(condominio: Condominio): RegistroDTOResponse {
        val admin = autorizacao.ehAdminPlataforma()
        val decide = admin && condominio.statusVerificacao == StatusVerificacao.PENDENTE
        return condominioMapper.toRegistro(
            condominio, if (decide) listOf("aprovar", "recusar") else emptyList(),
            autorizacao.pode(condominio.id, ADMINISTRAR_CONDOMINIO), admin
        )
    }

    private fun registro(apartamento: Apartamento) =
        apartamentoMapper.toRegistro(apartamento, autorizacao.pode(apartamento.condominio.id, GERENCIAR_UNIDADES))

    private fun registro(area: AreaComum) =
        areaMapper.toRegistro(area, autorizacao.pode(area.condominio.id, GERENCIAR_AREAS))

    private fun registro(ocorrencia: Ocorrencia) =
        ocorrenciaMapper.toRegistro(ocorrencia, ocorrencias.acesso(ocorrencia))

    private fun registro(encomenda: Encomenda) = encomendaMapper.toRegistro(
        encomenda, autorizacao.pode(encomenda.apartamento.condominio.id, REGISTRAR_ENCOMENDAS),
        autorizacao.ehAdminPlataforma()
    )

    private fun registro(vinculo: VinculoCondominio): RegistroDTOResponse {
        val vinculoId = requireNotNull(vinculo.id)
        val acoes = when {
            vinculo.status == StatusVinculo.ENCERRADO || !membros.podeAlterar(vinculo) -> emptyList()
            vinculo.status == StatusVinculo.SUSPENSO -> listOf("reativar", "encerrar")
            else -> listOf("suspender", "encerrar")
        }
        // A portaria recebe só o necessário para operar; o e-mail fica com a administração.
        return membroMapper.toRegistro(
            vinculo, membros.papeisDe(vinculoId), membros.unidadesDe(vinculoId),
            autorizacao.pode(vinculo.condominio.id, GERENCIAR_MEMBROS), acoes
        )
    }

    private fun registro(ocupacao: VinculoApartamento) = membroMapper.toRegistro(ocupacao)

    private fun registro(solicitacao: SolicitacaoIngresso): RegistroDTOResponse {
        val decide = solicitacao.status == StatusSolicitacao.PENDENTE &&
            autorizacao.pode(solicitacao.condominio.id, GERENCIAR_MEMBROS)
        return pedidoMapper.toRegistro(
            solicitacao, pedidos.situacao(solicitacao), solicitacao.usuario.id == autorizacao.usuarioAtual().id,
            if (decide) listOf("aprovar", "recusar") else emptyList()
        )
    }

    private companion object {
        val RECURSOS = setOf(
            "condominios", "apartamentos", "areascomuns", "ocorrencias", "encomendas", "membros", "ocupacoes", "vinculos"
        )
    }
}
