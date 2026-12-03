package com.example.condominio.service

import com.example.condominio.model.ImagemArmazenada
import com.example.condominio.model.TipoDonoImagem
import com.example.condominio.repository.VisitanteRepository
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.Permissao.CONSULTAR_VISITAS
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile

/**
 * Fotografia do visitante. A visibilidade segue a do próprio visitante (`VisitanteService.exigirVisivel`);
 * enviar, substituir e remover seguem a edição (`AUTORIZAR_VISITAS` + autor, portaria ou síndico).
 */
@Service
@Transactional(readOnly = true)
class FotoVisitanteService(
    private val pessoas: VisitanteRepository, private val cadastro: VisitanteService,
    private val imagens: ImagemService, private val acesso: AcessoVisitas
) {
    fun obter(cid: Long, id: Long): ImagemArmazenada {
        val ctx = acesso.exigir(cid, CONSULTAR_VISITAS)
        val p = pessoas.findByIdAndCondominioIdAndActiveTrue(id, cid) ?: throw naoEncontrado()
        cadastro.exigirVisivel(p, ctx, acesso.escopo())
        return imagens.buscar(cid, TipoDonoImagem.VISITANTE, id) ?: throw naoEncontrado("Visitante sem fotografia")
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun enviar(cid: Long, id: Long, arquivo: MultipartFile): ImagemService.Salva {
        // A permissão e o bloqueio do visitante vêm antes da leitura do arquivo.
        val p = cadastro.paraEdicao(cid, id)
        imagens.exigirTamanho(arquivo.size)
        return imagens.salvar(p.condominio, TipoDonoImagem.VISITANTE, id, arquivo.bytes)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun remover(cid: Long, id: Long) {
        cadastro.paraEdicao(cid, id)
        if (!imagens.remover(cid, TipoDonoImagem.VISITANTE, id)) throw naoEncontrado("Visitante sem fotografia")
    }
}
