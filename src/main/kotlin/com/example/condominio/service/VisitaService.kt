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
    private val visitas: VisitaRepository, private val pessoas: VisitanteRepository,
    private val apartamentos: ApartamentoRepository, private val cadastro: VisitanteService,
    private val acesso: AcessoVisitas, private val mapper: VisitaMapper,
    private val fotos: ImagemArmazenadaRepository
) {
    private val sorteio = SecureRandom()
    private val alfabeto = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun listar(cid: Long, status: StatusVisita?, apartamentoId: Long?, visitanteId: Long?,
               de: Instant?, ate: Instant?): List<VisitaDTOResponse> {
        acesso.exigir(cid, CONSULTAR_VISITAS)
        if (de != null && ate != null && de >= ate) throw requisicaoInvalida("Período inválido")
        val escopo = acesso.escopo()
        val agora = Instant.now()
        return comFotos(cid, visitas.listar(cid, cid in escopo.condominios, escopo.unidades, apartamentoId, visitanteId, de, ate)
            .filter { status == null || it.statusEm(agora) == status }
            .map { mapper.toResponse(it, agora) })
    }

    fun buscarNoCondominio(condominioId: Long, visitaId: Long): Visita? {
        acesso.exigir(condominioId, CONSULTAR_VISITAS)
        val v = visitas.findByIdAndCondominioId(visitaId, condominioId) ?: return null
        acesso.exigirUnidade(condominioId, v.apartamento, CONSULTAR_VISITAS)
        return v
    }

    fun obter(cid: Long, id: Long): VisitaDTOResponse =
        montarResposta(cid, buscarNoCondominio(cid, id) ?: throw naoEncontrado())

    private fun montarResposta(cid: Long, visita: Visita): VisitaDTOResponse {
        acesso.exigir(cid, CONSULTAR_VISITAS)
        acesso.exigirUnidade(cid, visita.apartamento, CONSULTAR_VISITAS)
        return comFoto(cid, mapper.toResponse(visita, Instant.now()))
    }

    private fun versoesDasFotos(cid: Long, visitantes: List<Long>): Map<Long, String> =
        if (visitantes.isEmpty()) emptyMap()
        else fotos.versoes(cid, TipoDonoImagem.VISITANTE, visitantes.distinct()).associate { it.donoId to it.sha256 }

    private fun comFotos(cid: Long, lista: List<VisitaDTOResponse>): List<VisitaDTOResponse> {
        val versoes = versoesDasFotos(cid, lista.map { it.visitante.id })
        return lista.map {
            val versao = versoes[it.visitante.id] ?: return@map it
            it.copy(visitante = it.visitante.copy(
                temFoto = true, fotoUrl = caminhoFotoVisitante(cid, it.visitante.id), fotoVersao = versao))
        }
    }

    private fun comFoto(cid: Long, visita: VisitaDTOResponse) = comFotos(cid, listOf(visita)).single()

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun autorizar(cid: Long, dto: VisitaDTORequest): VisitaDTOResponse {
        val ctx = acesso.exigir(cid, AUTORIZAR_VISITAS)
        val ap = apartamentos.findByIdAndCondominioIdAndActiveTrue(dto.apartamentoId, cid) ?: throw naoEncontrado()
        acesso.exigirUnidade(cid, ap, AUTORIZAR_VISITAS)
        val p = pessoas.bloquear(cid, dto.visitanteId) ?: throw naoEncontrado()
        cadastro.exigirVisivel(p, ctx, acesso.escopo())
        val agora = Instant.now().truncatedTo(ChronoUnit.MICROS)
        val inicio = dto.inicioPrevisto?.truncatedTo(ChronoUnit.MICROS) ?: agora
        val fim = dto.fimPrevisto?.truncatedTo(ChronoUnit.MICROS) ?: inicio.plus(1, ChronoUnit.DAYS)
        if (fim <= inicio || fim <= agora) throw requisicaoInvalida("Fim deve ser futuro e posterior ao início")
        val autor = ctx.vinculoObrigatorio()
        // A coluna é obrigatória e única no banco existente; o valor é interno e não sai em nenhuma resposta.
        val codigo = buildString { repeat(20) { append(alfabeto[sorteio.nextInt(alfabeto.length)]) } }
        val v = visitas.save(
            Visita(
                condominio = autor.condominio, visitante = p, apartamento = ap, autorizadoPor = autor,
                inicioPrevisto = inicio, fimPrevisto = fim, codigo = codigo
            )
        )
        return comFoto(cid, mapper.toResponse(v, agora))
    }

    fun esperadas(condominioId: Long, data: LocalDate): List<Visita> = agenda(condominioId, data)

    private fun agenda(cid: Long, data: LocalDate?): List<Visita> {
        val ctx = acesso.exigir(cid, CONSULTAR_AGENDA)
        val zona = ZoneId.of(ctx.vinculoObrigatorio().condominio.fusoHorario)
        val dia = data ?: LocalDate.now(zona)
        val agora = Instant.now()
        return visitas.listar(cid, true, emptySet(), null, null,
            dia.atStartOfDay(zona).toInstant(), dia.plusDays(1).atStartOfDay(zona).toInstant())
            .filter { it.statusEm(agora) in setOf(AUTORIZADA, LIBERADA_PELA_PORTARIA, ENTRADA_REGISTRADA, FINALIZADA) }
    }

    fun consultarEsperadas(cid: Long, data: LocalDate?): List<VisitaEsperadaDTOResponse> {
        val lista = agenda(cid, data)
        val versoes = versoesDasFotos(cid, lista.map { it.visitante.id!! })
        return lista.map {
            val e = mapper.toEsperadaResponse(it)
            val pid = it.visitante.id!!
            val versao = versoes[pid] ?: return@map e
            e.copy(temFoto = true, fotoUrl = caminhoFotoVisitante(cid, pid), fotoVersao = versao)
        }
    }

    private fun exigirEstado(v: Visita, vararg esperados: StatusVisita, agora: Instant = Instant.now()) {
        if (v.statusEm(agora) !in esperados) throw conflito("Estado da visita incompatível com esta operação")
    }

    /** Decisão do porteiro depois de conferir a fotografia. Não registra entrada nem aciona equipamento. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun liberar(cid: Long, id: Long): VisitaDTOResponse {
        acesso.exigir(cid, REGISTRAR_ACESSO)
        val v = visitas.bloquear(cid, id) ?: throw naoEncontrado()
        val agora = Instant.now()
        exigirEstado(v, AUTORIZADA, agora = agora)
        if (agora < v.inicioPrevisto) throw conflito("A visita ainda não começou: aguarde o horário marcado")
        v.status = LIBERADA_PELA_PORTARIA
        return montarResposta(cid, v)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun cancelar(cid: Long, id: Long, motivo: String?): VisitaDTOResponse {
        val ctx = acesso.exigir(cid, AUTORIZAR_VISITAS)
        val v = visitas.bloquear(cid, id) ?: throw naoEncontrado()
        val unidades = acesso.unidadesProprias(ctx)
        if (ctx.vinculoObrigatorio().id != v.autorizadoPor.id && SINDICO !in ctx.papeis &&
            v.apartamento.id !in unidades) throw acessoNegado()
        exigirEstado(v, AUTORIZADA)
        v.status = CANCELADA
        v.motivo = motivo?.trim()?.takeIf { it.isNotEmpty() }
        return comFoto(cid, mapper.toResponse(v, Instant.now()))
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun recusar(cid: Long, id: Long, motivo: String?): VisitaDTOResponse {
        acesso.exigir(cid, REGISTRAR_ACESSO)
        val v = visitas.bloquear(cid, id) ?: throw naoEncontrado()
        exigirEstado(v, AUTORIZADA, LIBERADA_PELA_PORTARIA)
        if (motivo.isNullOrBlank()) throw requisicaoInvalida("Informe o motivo da recusa")
        v.motivo = motivo.trim()
        v.status = RECUSADA
        return montarResposta(cid, v)
    }

    /** Sem código: quem decide é o porteiro, comparando a fotografia da visita esperada. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun entrada(cid: Long, id: Long): VisitaDTOResponse {
        val ctx = acesso.exigir(cid, REGISTRAR_ACESSO)
        val v = visitas.bloquear(cid, id) ?: throw naoEncontrado()
        val agora = Instant.now()
        if (v.statusEm(agora) == AUTORIZADA) throw conflito("Autorize a entrada antes de registrá-la")
        exigirEstado(v, LIBERADA_PELA_PORTARIA, agora = agora)
        v.entradaRegistradaPor = ctx.vinculoObrigatorio()
        v.entradaEm = agora
        v.status = ENTRADA_REGISTRADA
        return montarResposta(cid, v)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun saida(cid: Long, id: Long): VisitaDTOResponse {
        val ctx = acesso.exigir(cid, REGISTRAR_ACESSO)
        val v = visitas.bloquear(cid, id) ?: throw naoEncontrado()
        exigirEstado(v, ENTRADA_REGISTRADA)
        v.saidaRegistradaPor = ctx.vinculoObrigatorio()
        v.saidaEm = Instant.now()
        v.status = FINALIZADA
        return montarResposta(cid, v)
    }
}
