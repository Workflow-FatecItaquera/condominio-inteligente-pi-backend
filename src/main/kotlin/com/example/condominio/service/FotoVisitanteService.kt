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

@Service
@Transactional(readOnly = true)
class FotoVisitanteService(
    private val visitanteRepository: VisitanteRepository, private val visitanteService: VisitanteService,
    private val imagens: ImagemService, private val acesso: AcessoVisitas
) {
    fun obter(cid: Long, id: Long): ImagemArmazenada {
        val contexto = acesso.exigir(cid, CONSULTAR_VISITAS)
        val visitante = visitanteRepository.findByIdAndCondominioIdAndActiveTrue(id, cid) ?: throw naoEncontrado()
        visitanteService.exigirVisivel(visitante, contexto, acesso.escopo())
        return imagens.buscar(cid, TipoDonoImagem.VISITANTE, id) ?: throw naoEncontrado("Visitante sem fotografia")
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun enviar(cid: Long, id: Long, arquivo: MultipartFile): ImagemService.Salva {
        val visitante = visitanteService.paraEdicao(cid, id)
        imagens.exigirTamanho(arquivo.size)
        return imagens.salvar(visitante.condominio, TipoDonoImagem.VISITANTE, id, arquivo.bytes)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun remover(cid: Long, id: Long) {
        visitanteService.paraEdicao(cid, id)
        if (!imagens.remover(cid, TipoDonoImagem.VISITANTE, id)) throw naoEncontrado("Visitante sem fotografia")
    }
}
