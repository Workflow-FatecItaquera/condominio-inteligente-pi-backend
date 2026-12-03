package com.example.condominio.portal

import com.example.condominio.dto.EncomendaDTORequest
import com.example.condominio.dto.OcorrenciaDTORequest
import com.example.condominio.mapper.EncomendaMapper
import com.example.condominio.mapper.OcorrenciaMapper
import com.example.condominio.model.Encomenda
import com.example.condominio.model.Ocorrencia
import com.example.condominio.model.VisibilidadeOcorrencia
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.security.Permissao.GERENCIAR_OCORRENCIAS
import com.example.condominio.security.Permissao.REGISTRAR_ENCOMENDAS
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import com.example.condominio.service.AutorizacaoCondominioService
import com.example.condominio.service.EncomendaService
import com.example.condominio.service.OcorrenciaService
import com.example.condominio.service.nomeDaUnidade
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

const val ENCOMENDA_NA_PORTARIA = "Na portaria"
const val ENCOMENDA_RETIRADA = "Retirada"

private fun agora(): LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)

private fun DadosPortal.dataHora(nome: String): LocalDateTime? = texto(nome)?.let {
    runCatching { LocalDateTime.parse(it.replace(' ', 'T')) }
        .getOrElse { throw requisicaoInvalida("Use o formato AAAA-MM-DD HH:mm no campo $nome") }
}

@Component
class RecursoOcorrencias(
    private val service: OcorrenciaService,
    private val mapper: OcorrenciaMapper,
    private val validador: ValidadorPortal,
    private val autorizacao: AutorizacaoCondominioService
) : RecursoPortal {
    override val id = "ocorrencias"
    override val ordem = 70

    private val campos = listOf(
        CampoPortal("condominioId", tipo = "Long", referencia = "condominios"), CampoPortal("categoria"),
        CampoPortal("descricao"), CampoPortal("visibilidade", false, opcoes = VisibilidadeOcorrencia.entries.map { it.name })
    )

    // Só papéis locais: o administrador global não opera ocorrências sem vínculo. Os ícones de editar e
    // excluir valem para quem participa, e cada registro diz se pode.
    override fun menu(contexto: ContextoMenu) =
        if (contexto.papeis.isEmpty()) null
        else ItemMenu(id, "Ocorrências", "flag", true, campos, true, true)

    private fun registro(o: Ocorrencia): RegistroPortal {
        val cid = requireNotNull(o.condominio.id)
        val acesso = service.acesso(o)
        val acoes = when {
            !acesso.gerenciar || o.status == "Resolvida" -> emptyList()
            o.status == "Em andamento" -> listOf("resolver")
            else -> listOf("atender", "resolver")
        }
        return RegistroPortal(
            requireNotNull(o.id), "${o.categoria} · ${o.descricao.take(60)}", o.status,
            campos = linkedMapOf(
                "condominioId" to cid, "categoria" to o.categoria, "descricao" to o.descricao,
                "visibilidade" to o.visibilidade.name, "resposta" to o.resposta, "criadaEm" to o.criadaEm.toString()
            ),
            referencias = mapOf("condominioId" to o.condominio.nome),
            acoes = acoes, podeEditar = acesso.alterar, podeExcluir = acesso.alterar, condominioId = cid
        )
    }

    override fun listar() = service.lerTodos().sortedByDescending { it.id }.map(::registro)

    override fun detalhar(id: Long) = service.lerPorId(id)?.let(::registro)

    /** Campo em branco: padrão na criação e visibilidade mantida na edição. */
    private fun visibilidade(dados: DadosPortal) = dados.texto("visibilidade")?.let { informada ->
        VisibilidadeOcorrencia.entries.find { it.name == informada }
            ?: throw requisicaoInvalida("Visibilidade desconhecida")
    }

    private fun modelo(dados: DadosPortal, status: String) = mapper.toModel(
        validador.validar(
            OcorrenciaDTORequest(
                dados.numeroObrigatorio("condominioId"), dados.obrigatorio("descricao"),
                dados.obrigatorio("categoria"), status, visibilidade(dados)
            )
        )
    )

    override fun criar(dados: DadosPortal): Long =
        requireNotNull(service.cadastrar(modelo(dados, "Aberta").copy(criadaEm = agora())).id)

    override fun atualizar(id: Long, dados: DadosPortal) {
        val atual = service.lerPorId(id) ?: throw naoEncontrado()
        if (!service.atualizar(id, modelo(dados, atual.status), visibilidade(dados))) throw naoEncontrado()
    }

    override fun excluir(id: Long) {
        if (!service.apagar(id)) throw naoEncontrado()
    }

    override fun agir(id: Long, operacao: String, dados: DadosPortal) {
        val atual = service.lerPorId(id) ?: throw naoEncontrado()
        autorizacao.exigir(atual.condominio.id, GERENCIAR_OCORRENCIAS)
        if (atual.status == "Resolvida") throw conflito("A ocorrência já foi resolvida")
        val resposta = dados.texto("resposta")
        if (resposta != null && resposta.length > 255) throw requisicaoInvalida("A resposta aceita até 255 caracteres")
        val novoStatus = when (operacao) {
            "atender" -> "Em andamento"
            "resolver" -> {
                if (resposta == null && atual.resposta == null) throw requisicaoInvalida("Informe a resposta da administração")
                "Resolvida"
            }
            else -> throw operacaoIndisponivel()
        }
        service.atualizar(id, atual.copy(status = novoStatus, resposta = resposta ?: atual.resposta))
    }
}

@Component
class RecursoEncomendas(
    private val service: EncomendaService,
    private val mapper: EncomendaMapper,
    private val validador: ValidadorPortal,
    private val autorizacao: AutorizacaoCondominioService
) : RecursoPortal {
    override val id = "encomendas"
    override val ordem = 80

    private val campos = listOf(
        CampoPortal("apartamentoId", tipo = "Long", referencia = "apartamentos"), CampoPortal("codigo"),
        CampoPortal("descricao"), CampoPortal("recebidaEm", false, "LocalDateTime")
    )

    override fun menu(contexto: ContextoMenu) =
        if (!contexto.participa) null
        else ItemMenu(id, "Encomendas", "box", contexto.eh(PORTARIA), campos, contexto.eh(PORTARIA), contexto.admin)

    private fun registro(e: Encomenda): RegistroPortal {
        val cid = requireNotNull(e.apartamento.condominio.id)
        val registra = autorizacao.pode(cid, REGISTRAR_ENCOMENDAS)
        return RegistroPortal(
            requireNotNull(e.id), "${e.codigo} · ${e.descricao.take(60)}", e.status,
            campos = linkedMapOf(
                "apartamentoId" to e.apartamento.id, "codigo" to e.codigo, "descricao" to e.descricao,
                "recebidaEm" to e.recebidaEm.toString(), "retiradaEm" to e.retiradaEm?.toString()
            ),
            referencias = mapOf("apartamentoId" to "${nomeDaUnidade(e.apartamento)} · ${e.apartamento.condominio.nome}"),
            acoes = if (registra && e.status != ENCOMENDA_RETIRADA) listOf("retirar") else emptyList(),
            podeEditar = registra, podeExcluir = autorizacao.ehAdminPlataforma(), condominioId = cid
        )
    }

    override fun listar() = service.lerTodos().sortedByDescending { it.id }.map(::registro)

    override fun detalhar(id: Long) = service.lerPorId(id)?.let(::registro)

    private fun modelo(dados: DadosPortal, atual: Encomenda?) = mapper.toModel(
        validador.validar(
            EncomendaDTORequest(
                apartamentoId = dados.numeroObrigatorio("apartamentoId"), descricao = dados.obrigatorio("descricao"),
                codigo = dados.obrigatorio("codigo"),
                recebidaEm = dados.dataHora("recebidaEm") ?: atual?.recebidaEm ?: agora(),
                retiradaEm = atual?.retiradaEm, status = atual?.status?.ifBlank { null } ?: ENCOMENDA_NA_PORTARIA
            )
        )
    )

    override fun criar(dados: DadosPortal): Long = requireNotNull(service.cadastrar(modelo(dados, null)).id)

    override fun atualizar(id: Long, dados: DadosPortal) {
        val atual = service.lerPorId(id) ?: throw naoEncontrado()
        if (!service.atualizar(id, modelo(dados, atual))) throw naoEncontrado()
    }

    override fun excluir(id: Long) {
        autorizacao.exigirAdminPlataforma()
        if (!service.apagar(id)) throw naoEncontrado()
    }

    override fun agir(id: Long, operacao: String, dados: DadosPortal) {
        val atual = service.lerPorId(id) ?: throw naoEncontrado()
        if (operacao != "retirar") throw operacaoIndisponivel()
        autorizacao.exigir(atual.apartamento.condominio.id, REGISTRAR_ENCOMENDAS)
        if (atual.status == ENCOMENDA_RETIRADA) throw conflito("A retirada já foi registrada")
        service.atualizar(id, atual.copy(status = ENCOMENDA_RETIRADA, retiradaEm = agora()))
    }
}
