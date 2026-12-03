package com.example.condominio.mapper

import com.example.condominio.dto.ComandoDTOResponse
import com.example.condominio.dto.PaginaDTOResponse
import com.example.condominio.model.ComandoDispositivo
import com.example.condominio.model.ModoTransporte
import com.example.condominio.model.StatusComando
import org.springframework.data.domain.Page
import org.springframework.stereotype.Component

@Component
class ComandoDispositivoMapper {

    fun toResponse(c: ComandoDispositivo) = ComandoDTOResponse(
        id = c.id!!,
        dispositivoId = c.dispositivo.id!!,
        deviceId = c.dispositivo.identificadorExterno,
        condominioId = c.condominio.id!!,
        tipo = c.tipo,
        status = c.status,
        solicitadoPor = c.solicitadoPor.usuario.nome,
        solicitadoPorVinculoId = c.solicitadoPor.id!!,
        visitaId = c.visitaId,
        solicitadoEm = c.solicitadoEm,
        enviadoEm = c.enviadoEm,
        expiraEm = c.expiraEm,
        motivoFalha = c.motivoFalha,
        transporte = c.transporte,
        simulado = c.transporte == ModoTransporte.SIMULADO,
        mensagem = mensagem(c)
    )

    fun toPagina(pagina: Page<ComandoDispositivo>) =
        PaginaDTOResponse(pagina.content.map(::toResponse), pagina.totalElements)

    private fun mensagem(c: ComandoDispositivo) = when (c.status) {
        StatusComando.SOLICITADO -> "Comando registrado, ainda sem resultado de envio"
        StatusComando.ENVIADO ->
            if (c.transporte == ModoTransporte.SIMULADO) "Envio simulado: nada foi transmitido a um equipamento"
            else "Comando aceito pelo broker. O equipamento não confirma a abertura"
        StatusComando.FALHOU -> c.motivoFalha ?: "O comando não foi enviado"
        StatusComando.EXPIRADO -> "O pedido ficou sem resultado e expirou"
    }
}
