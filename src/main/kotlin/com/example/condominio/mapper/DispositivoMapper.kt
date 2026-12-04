package com.example.condominio.mapper

import com.example.condominio.dto.DispositivoDTOResponse
import com.example.condominio.dto.ProdutoIoTDTOResponse
import com.example.condominio.model.Dispositivo
import com.example.condominio.model.LogMovimento
import com.example.condominio.model.ProdutoIoT
import org.springframework.stereotype.Component

@Component
class DispositivoMapper(private val eventos: LogMovimentoMapper) {

    /** Bases criadas antes da correção da marca guardam "Lumen"; a resposta usa o nome comercial sem alterar o registro. */
    fun toProdutoResponse(p: ProdutoIoT) = ProdutoIoTDTOResponse(
        requireNotNull(p.id), p.codigo, p.nome.replace("Lumen ", "Lume "), p.descricao, p.disponivelParaVenda
    )

    fun toResponse(d: Dispositivo, ultimoMovimento: LogMovimento? = null) = DispositivoDTOResponse(
        id = requireNotNull(d.id), deviceId = d.identificadorExterno, nome = d.nome, localizacao = d.localizacao,
        areaComumId = d.areaComum?.id, condominioId = d.condominio?.id, produto = d.produto?.let(::toProdutoResponse),
        numeroSerie = d.numeroSerie, statusAtivacao = d.statusAtivacao, ativadoEm = d.ativadoEm,
        macAddress = d.macAddress, ipAddress = d.ipAddress, ultimoContatoEm = d.ultimoContatoEm,
        ultimoMovimento = ultimoMovimento?.let(eventos::toEvento)
    )
}
