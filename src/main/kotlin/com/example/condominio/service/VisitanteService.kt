package com.example.condominio.service

import com.example.condominio.dto.*
import com.example.condominio.mapper.VisitanteMapper
import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.security.*
import com.example.condominio.security.Permissao.*
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.*
import java.time.Instant

@Service
@Transactional(readOnly = true)
class VisitanteService(
    private val repository: VisitanteRepository, private val visitaRepository: VisitaRepository,
    private val acesso: AcessoVisitas, private val mapper: VisitanteMapper,
    private val imagemRepository: ImagemArmazenadaRepository
) {
    fun lerTodos(cid: Long, q: String): List<VisitanteDTOResponse> {
        val contexto = acesso.exigir(cid, CONSULTAR_VISITAS)
        val escopo = acesso.escopo()
        val visitantes = repository.listar(
            cid, q.trim(), cid in escopo.condominios, contexto.vinculoObrigatorio().id!!, escopo.unidades)
        return respostas(contexto, visitantes, escopo)
    }

    fun lerPorId(cid: Long, id: Long): VisitanteDTOResponse {
        val contexto = acesso.exigir(cid, CONSULTAR_VISITAS)
        val visitante = repository.findByIdAndCondominioIdAndActiveTrue(id, cid) ?: throw naoEncontrado()
        val escopo = acesso.escopo()
        exigirVisivel(visitante, contexto, escopo)
        return respostas(contexto, listOf(visitante), escopo).single()
    }

    private fun podeEditar(visitante: Visitante, contexto: ContextoAcesso) =
        visitante.cadastradoPor?.id == contexto.vinculoObrigatorio().id ||
            PapelCondominio.PORTARIA in contexto.papeis || PapelCondominio.SINDICO in contexto.papeis

    private fun respostas(
        contexto: ContextoAcesso, visitantes: List<Visitante>, escopo: EscopoUnidades
    ): List<VisitanteDTOResponse> {
        if (visitantes.isEmpty()) return emptyList()
        val cid = contexto.condominioId
        val ids = visitantes.map { it.id!! }
        val historicos = visitaRepository.historico(cid, ids, cid in escopo.condominios, escopo.unidades)
            .groupBy { it.visitante.id }
        val agora = Instant.now()
        val versoes = imagemRepository.versoes(cid, TipoDonoImagem.VISITANTE, ids).associate { it.donoId to it.sha256 }
        return visitantes.map {
            mapper.toResponse(it, historicos[it.id].orEmpty(), agora, podeEditar(it, contexto), versoes[it.id])
        }
    }

    internal fun exigirVisivel(visitante: Visitante, contexto: ContextoAcesso, escopo: EscopoUnidades) {
        if (contexto.condominioId in escopo.condominios ||
            visitante.cadastradoPor?.id == contexto.vinculoObrigatorio().id) return
        if (escopo.unidades.isEmpty() || !visitaRepository.existsByCondominioIdAndVisitanteIdAndApartamentoIdIn(
                contexto.condominioId, visitante.id!!, escopo.unidades)) throw acessoNegado()
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun cadastrar(cid: Long, dto: VisitanteDTORequest): VisitanteDTOResponse {
        val autor = acesso.exigir(cid, AUTORIZAR_VISITAS).vinculoObrigatorio()
        val visitante = salvar(cid, mapper.toModel(dto, autor))
        return mapper.toResponse(visitante, emptyList(), Instant.now(), true)
    }

    private fun salvar(cid: Long, visitante: Visitante): Visitante {
        if (visitante.nome.length < 3 || visitante.documento.length < 5)
            throw requisicaoInvalida("Nome ou documento muito curto")
        try {
            val outro = repository.findByCondominioIdAndDocumento(cid, visitante.documento)
            if (outro != null && outro.id != visitante.id) throw conflito("Documento já cadastrado")
            return repository.saveAndFlush(visitante)
        } catch (e: DataIntegrityViolationException) {
            if (generateSequence<Throwable>(e) { it.cause }.any { it.message.orEmpty().contains("uk_visitante_documento", true) })
                throw conflito("Documento já cadastrado")
            throw e
        }
    }

    internal fun paraEdicao(cid: Long, id: Long): Visitante {
        val contexto = acesso.exigir(cid, AUTORIZAR_VISITAS)
        val visitante = repository.bloquear(cid, id) ?: throw naoEncontrado()
        if (!podeEditar(visitante, contexto)) throw acessoNegado()
        return visitante
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun atualizar(cid: Long, id: Long, dto: VisitanteDTORequest): VisitanteDTOResponse {
        val visitante = salvar(cid, mapper.toModel(dto, paraEdicao(cid, id)))
        return respostas(acesso.exigir(cid, AUTORIZAR_VISITAS), listOf(visitante), acesso.escopo()).single()
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun apagar(cid: Long, id: Long) {
        val visitante = paraEdicao(cid, id)
        val agora = Instant.now()
        if (visitaRepository.historico(cid, listOf(id), true, emptySet()).any {
                it.statusEm(agora) in StatusVisita.ANTES_DA_ENTRADA + StatusVisita.ENTRADA_REGISTRADA
            }) throw conflito("Visitante possui visita em aberto")
        repository.save(visitante.copy(active = false))
        imagemRepository.findByCondominioIdAndTipoDonoAndDonoId(cid, TipoDonoImagem.VISITANTE, id)
            ?.let(imagemRepository::delete)
    }
}
