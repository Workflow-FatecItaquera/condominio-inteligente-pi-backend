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
    private val pessoas: VisitanteRepository, private val visitas: VisitaRepository,
    private val acesso: AcessoVisitas, private val mapper: VisitanteMapper,
    private val fotos: ImagemArmazenadaRepository
) {
    fun listar(cid: Long, q: String): List<VisitanteDTOResponse> {
        val ctx = acesso.exigir(cid, CONSULTAR_VISITAS)
        val escopo = acesso.escopo()
        val lista = pessoas.listar(cid, q.trim(), cid in escopo.condominios, ctx.vinculoObrigatorio().id!!, escopo.unidades)
        return respostas(ctx, lista, escopo)
    }

    fun obter(cid: Long, id: Long): VisitanteDTOResponse {
        val ctx = acesso.exigir(cid, CONSULTAR_VISITAS)
        val p = pessoas.findByIdAndCondominioIdAndActiveTrue(id, cid) ?: throw naoEncontrado()
        val escopo = acesso.escopo()
        exigirVisivel(p, ctx, escopo)
        return respostas(ctx, listOf(p), escopo).single()
    }

    private fun podeEditar(p: Visitante, ctx: ContextoAcesso) =
        p.cadastradoPor?.id == ctx.vinculoObrigatorio().id ||
            PapelCondominio.PORTARIA in ctx.papeis || PapelCondominio.SINDICO in ctx.papeis

    private fun respostas(ctx: ContextoAcesso, lista: List<Visitante>, escopo: EscopoUnidades): List<VisitanteDTOResponse> {
        if (lista.isEmpty()) return emptyList()
        val cid = ctx.condominioId
        val historicos = visitas.historico(cid, lista.map { it.id!! }, cid in escopo.condominios, escopo.unidades)
            .groupBy { it.visitante.id }
        val agora = Instant.now()
        val versoes = fotos.versoes(cid, TipoDonoImagem.VISITANTE, lista.map { it.id!! }).associate { it.donoId to it.sha256 }
        return lista.map {
            val r = mapper.toResponse(it, historicos[it.id].orEmpty(), agora, podeEditar(it, ctx))
            val versao = versoes[it.id] ?: return@map r
            r.copy(temFoto = true, fotoUrl = caminhoFotoVisitante(cid, it.id!!), fotoVersao = versao)
        }
    }

    internal fun exigirVisivel(p: Visitante, ctx: ContextoAcesso, escopo: EscopoUnidades) {
        if (ctx.condominioId in escopo.condominios || p.cadastradoPor?.id == ctx.vinculoObrigatorio().id) return
        if (escopo.unidades.isEmpty() || !visitas.existsByCondominioIdAndVisitanteIdAndApartamentoIdIn(
                ctx.condominioId, p.id!!, escopo.unidades)) throw acessoNegado()
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun cadastrar(cid: Long, dto: VisitanteDTORequest): VisitanteDTOResponse {
        val autor = acesso.exigir(cid, AUTORIZAR_VISITAS).vinculoObrigatorio()
        val p = Visitante(
            condominio = autor.condominio, cadastradoPor = autor, nome = dto.nome.trim(),
            documento = dto.documento.trim(), telefone = dto.telefone, email = dto.email, foto = dto.foto
        )
        salvar(cid, p)
        return mapper.toResponse(p, emptyList(), Instant.now(), true)
    }

    private fun salvar(cid: Long, p: Visitante) {
        if (p.nome.length < 3 || p.documento.length < 5) throw requisicaoInvalida("Nome ou documento muito curto")
        try {
            val outro = pessoas.findByCondominioIdAndDocumento(cid, p.documento)
            if (outro != null && outro.id != p.id) throw conflito("Documento já cadastrado")
            pessoas.saveAndFlush(p)
        } catch (e: DataIntegrityViolationException) {
            // A restrição única também protege cadastros simultâneos.
            if (generateSequence<Throwable>(e) { it.cause }.any { it.message.orEmpty().contains("uk_visitante_documento", true) })
                throw conflito("Documento já cadastrado")
            throw e
        }
    }

    internal fun paraEdicao(cid: Long, id: Long): Visitante {
        val ctx = acesso.exigir(cid, AUTORIZAR_VISITAS)
        val p = pessoas.bloquear(cid, id) ?: throw naoEncontrado()
        if (!podeEditar(p, ctx)) throw acessoNegado()
        return p
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun atualizar(cid: Long, id: Long, dto: VisitanteDTORequest): VisitanteDTOResponse {
        val p = paraEdicao(cid, id)
        p.nome = dto.nome.trim()
        p.documento = dto.documento.trim()
        p.telefone = dto.telefone
        p.email = dto.email
        p.foto = dto.foto
        salvar(cid, p)
        return respostas(acesso.exigir(cid, AUTORIZAR_VISITAS), listOf(p), acesso.escopo()).single()
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun arquivar(cid: Long, id: Long) {
        val p = paraEdicao(cid, id)
        val agora = Instant.now()
        if (visitas.historico(cid, listOf(id), true, emptySet()).any {
                it.statusEm(agora) in StatusVisita.ANTES_DA_ENTRADA + StatusVisita.ENTRADA_REGISTRADA
            }) throw conflito("Visitante possui visita em aberto")
        p.active = false
        // A fotografia ficaria inacessível: é apagada junto com o arquivamento.
        fotos.findByCondominioIdAndTipoDonoAndDonoId(cid, TipoDonoImagem.VISITANTE, id)?.let(fotos::delete)
    }
}
