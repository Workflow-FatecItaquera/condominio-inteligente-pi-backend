package com.example.condominio.service

import com.example.condominio.dto.*
import com.example.condominio.mapper.VisitaMapper
import com.example.condominio.model.*
import com.example.condominio.model.PapelCondominio.*
import com.example.condominio.model.StatusVisita.*
import com.example.condominio.repository.*
import com.example.condominio.security.*
import com.example.condominio.security.Permissao.*
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.*
import java.security.SecureRandom
import java.time.*
import java.time.temporal.ChronoUnit

@Service
@Transactional(readOnly = true)
class VisitaService(
    private val repository: VisitaRepository, private val visitanteRepository: VisitanteRepository,
    private val apartamentoRepository: ApartamentoRepository, private val visitanteService: VisitanteService,
    private val acesso: AcessoVisitas, private val mapper: VisitaMapper,
    private val imagemRepository: ImagemArmazenadaRepository
) {
    private val sorteio = SecureRandom()
    private val alfabeto = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun lerTodos(cid: Long, status: StatusVisita?, apartamentoId: Long?, visitanteId: Long?,
                 de: Instant?, ate: Instant?): List<VisitaDTOResponse> {
        acesso.exigir(cid, CONSULTAR_VISITAS)
        if (de != null && ate != null && de >= ate) throw requisicaoInvalida("Período inválido")
        val escopo = acesso.escopo()
        val agora = Instant.now()
        val visitas = repository.listar(cid, cid in escopo.condominios, escopo.unidades, apartamentoId, visitanteId, de, ate)
            .filter { status == null || it.statusEm(agora) == status }
        return respostas(cid, visitas, agora)
    }

    fun buscarNoCondominio(condominioId: Long, visitaId: Long): Visita? {
        acesso.exigir(condominioId, CONSULTAR_VISITAS)
        val visita = repository.findByIdAndCondominioId(visitaId, condominioId) ?: return null
        acesso.exigirUnidade(condominioId, visita.apartamento, CONSULTAR_VISITAS)
        return visita
    }

    fun lerPorId(cid: Long, id: Long): VisitaDTOResponse =
        montarResposta(cid, buscarNoCondominio(cid, id) ?: throw naoEncontrado())

    private fun montarResposta(cid: Long, visita: Visita): VisitaDTOResponse {
        acesso.exigir(cid, CONSULTAR_VISITAS)
        acesso.exigirUnidade(cid, visita.apartamento, CONSULTAR_VISITAS)
        return resposta(cid, visita)
    }

    private fun versoesDasFotos(cid: Long, visitantes: List<Long>): Map<Long, String> =
        if (visitantes.isEmpty()) emptyMap()
        else imagemRepository.versoes(cid, TipoDonoImagem.VISITANTE, visitantes.distinct())
            .associate { it.donoId to it.sha256 }

    private fun respostas(cid: Long, visitas: List<Visita>, agora: Instant): List<VisitaDTOResponse> {
        val versoes = versoesDasFotos(cid, visitas.map { it.visitante.id!! })
        return visitas.map { mapper.toResponse(it, agora, versoes[it.visitante.id]) }
    }

    private fun resposta(cid: Long, visita: Visita, agora: Instant = Instant.now()) =
        respostas(cid, listOf(visita), agora).single()

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun autorizar(cid: Long, dto: VisitaDTORequest): VisitaDTOResponse {
        val contexto = acesso.exigir(cid, AUTORIZAR_VISITAS)
        val apartamento = apartamentoRepository.findByIdAndCondominioIdAndActiveTrue(dto.apartamentoId, cid)
            ?: throw naoEncontrado()
        acesso.exigirUnidade(cid, apartamento, AUTORIZAR_VISITAS)
        val visitante = visitanteRepository.bloquear(cid, dto.visitanteId) ?: throw naoEncontrado()
        visitanteService.exigirVisivel(visitante, contexto, acesso.escopo())
        val agora = Instant.now().truncatedTo(ChronoUnit.MICROS)
        val inicio = dto.inicioPrevisto?.truncatedTo(ChronoUnit.MICROS) ?: agora
        val fim = dto.fimPrevisto?.truncatedTo(ChronoUnit.MICROS) ?: inicio.plus(1, ChronoUnit.DAYS)
        if (fim <= inicio || fim <= agora) throw requisicaoInvalida("Fim deve ser futuro e posterior ao início")
        val codigo = buildString { repeat(20) { append(alfabeto[sorteio.nextInt(alfabeto.length)]) } }
        val visita = repository.save(
            mapper.toModel(contexto.vinculoObrigatorio(), visitante, apartamento, inicio, fim, codigo)
        )
        return resposta(cid, visita, agora)
    }

    fun esperadas(condominioId: Long, data: LocalDate): List<Visita> = agenda(condominioId, data)

    private fun agenda(cid: Long, data: LocalDate?): List<Visita> {
        val contexto = acesso.exigir(cid, CONSULTAR_AGENDA)
        val zona = ZoneId.of(contexto.vinculoObrigatorio().condominio.fusoHorario)
        val dia = data ?: LocalDate.now(zona)
        val agora = Instant.now()
        return repository.listar(cid, true, emptySet(), null, null,
            dia.atStartOfDay(zona).toInstant(), dia.plusDays(1).atStartOfDay(zona).toInstant())
            .filter { it.statusEm(agora) in setOf(AUTORIZADA, LIBERADA_PELA_PORTARIA, ENTRADA_REGISTRADA, FINALIZADA) }
    }

    fun consultarEsperadas(cid: Long, data: LocalDate?): List<VisitaEsperadaDTOResponse> {
        val visitas = agenda(cid, data)
        val versoes = versoesDasFotos(cid, visitas.map { it.visitante.id!! })
        return visitas.map { mapper.toEsperadaResponse(it, versoes[it.visitante.id]) }
    }

    private fun exigirEstado(visita: Visita, vararg esperados: StatusVisita, agora: Instant = Instant.now()) {
        if (visita.statusEm(agora) !in esperados) throw conflito("Estado da visita incompatível com esta operação")
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun liberar(cid: Long, id: Long): VisitaDTOResponse {
        acesso.exigir(cid, REGISTRAR_ACESSO)
        val visita = repository.bloquear(cid, id) ?: throw naoEncontrado()
        val agora = Instant.now()
        exigirEstado(visita, AUTORIZADA, agora = agora)
        if (agora < visita.inicioPrevisto) throw conflito("A visita ainda não começou: aguarde o horário marcado")
        visita.status = LIBERADA_PELA_PORTARIA
        return montarResposta(cid, visita)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun cancelar(cid: Long, id: Long, motivo: String?): VisitaDTOResponse {
        val contexto = acesso.exigir(cid, AUTORIZAR_VISITAS)
        val visita = repository.bloquear(cid, id) ?: throw naoEncontrado()
        val unidades = acesso.unidadesProprias(contexto)
        if (contexto.vinculoObrigatorio().id != visita.autorizadoPor.id && SINDICO !in contexto.papeis &&
            visita.apartamento.id !in unidades) throw acessoNegado()
        exigirEstado(visita, AUTORIZADA)
        visita.status = CANCELADA
        visita.motivo = motivo?.trim()?.takeIf { it.isNotEmpty() }
        return resposta(cid, visita)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun recusar(cid: Long, id: Long, motivo: String?): VisitaDTOResponse {
        acesso.exigir(cid, REGISTRAR_ACESSO)
        val visita = repository.bloquear(cid, id) ?: throw naoEncontrado()
        exigirEstado(visita, AUTORIZADA, LIBERADA_PELA_PORTARIA)
        if (motivo.isNullOrBlank()) throw requisicaoInvalida("Informe o motivo da recusa")
        visita.motivo = motivo.trim()
        visita.status = RECUSADA
        return montarResposta(cid, visita)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun entrada(cid: Long, id: Long): VisitaDTOResponse {
        val contexto = acesso.exigir(cid, REGISTRAR_ACESSO)
        val visita = repository.bloquear(cid, id) ?: throw naoEncontrado()
        val agora = Instant.now()
        if (visita.statusEm(agora) == AUTORIZADA) throw conflito("Autorize a entrada antes de registrá-la")
        exigirEstado(visita, LIBERADA_PELA_PORTARIA, agora = agora)
        visita.entradaRegistradaPor = contexto.vinculoObrigatorio()
        visita.entradaEm = agora
        visita.status = ENTRADA_REGISTRADA
        return montarResposta(cid, visita)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun saida(cid: Long, id: Long): VisitaDTOResponse {
        val contexto = acesso.exigir(cid, REGISTRAR_ACESSO)
        val visita = repository.bloquear(cid, id) ?: throw naoEncontrado()
        exigirEstado(visita, ENTRADA_REGISTRADA)
        visita.saidaRegistradaPor = contexto.vinculoObrigatorio()
        visita.saidaEm = Instant.now()
        visita.status = FINALIZADA
        return montarResposta(cid, visita)
    }
}
