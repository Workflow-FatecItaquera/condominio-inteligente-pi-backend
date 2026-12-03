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
    private val acesso: AcessoVisitas, private val mapper: VisitaMapper
) {
    private val sorteio = SecureRandom()
    private val alfabeto = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun listar(cid: Long, status: StatusVisita?, apartamentoId: Long?, visitanteId: Long?,
               de: Instant?, ate: Instant?): List<VisitaDTOResponse> {
        val ctx = acesso.exigir(cid, CONSULTAR_VISITAS)
        if (de != null && ate != null && de >= ate) throw requisicaoInvalida("Período inválido")
        val escopo = acesso.escopo()
        val agora = Instant.now()
        val unidades = acesso.unidadesProprias(ctx)
        return visitas.listar(cid, cid in escopo.condominios, escopo.unidades, apartamentoId, visitanteId, de, ate)
            .filter { status == null || it.statusEm(agora) == status }
            .map { mapper.resposta(it, podeVerCodigo(ctx, it, unidades), agora) }
    }

    fun buscarNoCondominio(condominioId: Long, visitaId: Long): Visita? {
        acesso.exigir(condominioId, CONSULTAR_VISITAS)
        val v = visitas.findByIdAndCondominioId(visitaId, condominioId) ?: return null
        acesso.exigirUnidade(condominioId, v.apartamento, CONSULTAR_VISITAS)
        return v
    }

    fun obter(cid: Long, id: Long): VisitaDTOResponse =
        resposta(cid, buscarNoCondominio(cid, id) ?: throw naoEncontrado())

    private fun podeVerCodigo(ctx: ContextoAcesso, v: Visita, unidades: Set<Long>): Boolean =
        SINDICO in ctx.papeis || v.apartamento.id in unidades ||
            (PORTARIA !in ctx.papeis && v.autorizadoPor.id == ctx.vinculoObrigatorio().id)

    private fun resposta(cid: Long, visita: Visita): VisitaDTOResponse {
        val ctx = acesso.exigir(cid, CONSULTAR_VISITAS)
        acesso.exigirUnidade(cid, visita.apartamento, CONSULTAR_VISITAS)
        return mapper.resposta(visita, podeVerCodigo(ctx, visita, acesso.unidadesProprias(ctx)), Instant.now())
    }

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
        val codigo = buildString { repeat(20) { append(alfabeto[sorteio.nextInt(alfabeto.length)]) } }
        val v = visitas.save(Visita(autor.condominio, p, ap, autor, inicio, fim, codigo))
        return mapper.resposta(v, podeVerCodigo(ctx, v, acesso.unidadesProprias(ctx)), agora)
    }

    fun esperadas(condominioId: Long, data: LocalDate): List<Visita> = agenda(condominioId, data)

    private fun agenda(cid: Long, data: LocalDate?): List<Visita> {
        val ctx = acesso.exigir(cid, REGISTRAR_ACESSO)
        val zona = ZoneId.of(ctx.vinculoObrigatorio().condominio.fusoHorario)
        val dia = data ?: LocalDate.now(zona)
        val agora = Instant.now()
        return visitas.listar(cid, true, emptySet(), null, null,
            dia.atStartOfDay(zona).toInstant(), dia.plusDays(1).atStartOfDay(zona).toInstant())
            .filter { it.statusEm(agora) in setOf(AUTORIZADA, ENTRADA_REGISTRADA, FINALIZADA) }
    }

    fun consultarEsperadas(cid: Long, data: LocalDate?) = agenda(cid, data).map(mapper::esperada)

    private fun exigirEstado(v: Visita, esperado: StatusVisita, agora: Instant = Instant.now()) {
        if (v.statusEm(agora) != esperado) throw conflito("Estado da visita incompatível com esta operação")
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
        return mapper.resposta(v, podeVerCodigo(ctx, v, unidades), Instant.now())
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun recusar(cid: Long, id: Long, motivo: String?): VisitaDTOResponse {
        acesso.exigir(cid, REGISTRAR_ACESSO)
        val v = visitas.bloquear(cid, id) ?: throw naoEncontrado()
        exigirEstado(v, AUTORIZADA)
        if (motivo.isNullOrBlank()) throw requisicaoInvalida("Informe o motivo da recusa")
        v.motivo = motivo.trim()
        v.status = RECUSADA
        return resposta(cid, v)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun entrada(cid: Long, id: Long, codigo: String): VisitaDTOResponse {
        val ctx = acesso.exigir(cid, REGISTRAR_ACESSO)
        val v = visitas.bloquear(cid, id) ?: throw naoEncontrado()
        registrarEntrada(v, codigo, ctx)
        return resposta(cid, v)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun registrarEntradaPorCodigo(condominioId: Long, codigo: String): Visita {
        val ctx = acesso.exigir(condominioId, REGISTRAR_ACESSO)
        val v = visitas.bloquearPorCodigo(condominioId, codigo) ?: throw naoEncontrado()
        if (v.codigo != codigo) throw naoEncontrado()
        registrarEntrada(v, codigo, ctx)
        return v
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun validarCodigo(cid: Long, codigo: String) = resposta(cid, registrarEntradaPorCodigo(cid, codigo))

    private fun registrarEntrada(v: Visita, codigo: String, ctx: ContextoAcesso) {
        val agora = Instant.now()
        exigirEstado(v, AUTORIZADA, agora)
        if (agora < v.inicioPrevisto) throw conflito("Fora do período autorizado")
        if (codigo != v.codigo) throw requisicaoInvalida("Código incorreto")
        v.entradaRegistradaPor = ctx.vinculoObrigatorio()
        v.entradaEm = agora
        v.status = ENTRADA_REGISTRADA
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun saida(cid: Long, id: Long): VisitaDTOResponse {
        val ctx = acesso.exigir(cid, REGISTRAR_ACESSO)
        val v = visitas.bloquear(cid, id) ?: throw naoEncontrado()
        exigirEstado(v, ENTRADA_REGISTRADA)
        v.saidaRegistradaPor = ctx.vinculoObrigatorio()
        v.saidaEm = Instant.now()
        v.status = FINALIZADA
        return resposta(cid, v)
    }
}
