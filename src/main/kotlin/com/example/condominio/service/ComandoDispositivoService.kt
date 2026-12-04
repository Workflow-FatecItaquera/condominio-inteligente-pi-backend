package com.example.condominio.service

import com.example.condominio.model.ComandoDispositivo
import com.example.condominio.model.Dispositivo
import com.example.condominio.model.ModoTransporte
import com.example.condominio.model.StatusAtivacao
import com.example.condominio.model.StatusComando
import com.example.condominio.model.StatusVisita
import com.example.condominio.repository.ComandoDispositivoRepository
import com.example.condominio.repository.DispositivoRepository
import com.example.condominio.security.*
import com.example.condominio.security.Permissao.CONSULTAR_DISPOSITIVOS
import com.example.condominio.security.Permissao.OPERAR_PORTAO
import java.time.Instant
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service

data class DisponibilidadeDeAbertura(val modo: ModoTransporte, val motivo: String?)

enum class DesfechoDoPedido { ENVIADO, BLOQUEADO, FALHA_DE_COMUNICACAO }

data class PedidoDeAbertura(val comando: ComandoDispositivo, val desfecho: DesfechoDoPedido)

/** Abertura eletrônica simulada (LED verde), sempre autorizada pelo condomínio e auditada. */
@Service
class ComandoDispositivoService(
    private val repository: ComandoDispositivoRepository,
    private val dispositivos: DispositivoRepository,
    private val visitas: VisitaService,
    private val autorizacao: AutorizacaoCondominioService,
    private val mqtt: LogMovimentoService
) {

    private val registro = Any()

    /**
     * Sem transação envolvendo o método: o pedido precisa estar gravado antes de qualquer
     * comunicação, e o resultado é gravado depois, mesmo que o envio falhe.
     */
    fun solicitarAbertura(condominioId: Long, dispositivoId: Long, visitaId: Long?): PedidoDeAbertura {
        val vinculo = autorizacao.exigir(condominioId, OPERAR_PORTAO).vinculoObrigatorio()
        val dispositivo = dispositivos.findByIdAndCondominioIdAndActiveTrue(dispositivoId, condominioId)
            ?: throw naoEncontrado()
        if (dispositivo.statusAtivacao != StatusAtivacao.ATIVADO) throw conflito("O equipamento não está ativado")
        if (visitaId != null) {
            val visita = visitas.buscarNoCondominio(condominioId, visitaId)
                ?: throw naoEncontrado("Visita não encontrada neste condomínio")
            if (visita.status == StatusVisita.AUTORIZADA) {
                throw conflito("Autorize a entrada desta visita antes de acionar o equipamento")
            }
            if (visita.status != StatusVisita.LIBERADA_PELA_PORTARIA && visita.status != StatusVisita.ENTRADA_REGISTRADA) {
                throw conflito("Esta visita não permite acionar o equipamento")
            }
        }

        // Conferir e registrar juntos impede que dois cliques seguidos publiquem dois comandos.
        var comando = synchronized(registro) {
            exigirSemPedidoRecente(condominioId, dispositivoId, visitaId)
            repository.save(
                ComandoDispositivo(
                    dispositivo = dispositivo, condominio = vinculo.condominio, solicitadoPor = vinculo,
                    transporte = mqtt.modoDeEnvio(), visitaId = visitaId
                )
            )
        }
        mqtt.envioIndisponivel()?.let { return falhar(comando, it, DesfechoDoPedido.BLOQUEADO) }
        try {
            mqtt.publicarComandoAbertura(dispositivo.identificadorExterno)
        } catch (e: FalhaNoEnvioMqtt) {
            return falhar(comando, e.message ?: "Falha de comunicação", DesfechoDoPedido.FALHA_DE_COMUNICACAO)
        } catch (e: RuntimeException) {
            falhar(comando, "Erro inesperado no envio", DesfechoDoPedido.FALHA_DE_COMUNICACAO)
            throw e
        }
        comando.status = StatusComando.ENVIADO
        comando.enviadoEm = Instant.now()
        comando = repository.save(comando)
        return PedidoDeAbertura(comando, DesfechoDoPedido.ENVIADO)
    }

    private fun exigirSemPedidoRecente(condominioId: Long, dispositivoId: Long, visitaId: Long?) {
        val desde = Instant.now().minusSeconds(INTERVALO_ENTRE_PEDIDOS)
        val repetido = repository.findByCondominioIdAndDispositivoIdAndSolicitadoEmAfter(condominioId, dispositivoId, desde)
            .any { it.visitaId == visitaId && it.status in setOf(StatusComando.SOLICITADO, StatusComando.ENVIADO) }
        if (repetido) throw conflito("Um pedido de abertura acabou de ser feito. Aguarde alguns segundos antes de repetir")
    }

    fun disponibilidade(condominioId: Long, dispositivo: Dispositivo): DisponibilidadeDeAbertura {
        autorizacao.exigir(condominioId, CONSULTAR_DISPOSITIVOS)
        val motivo = when {
            !autorizacao.pode(condominioId, OPERAR_PORTAO) -> "Somente a portaria deste condomínio solicita aberturas"
            dispositivo.statusAtivacao != StatusAtivacao.ATIVADO -> "O equipamento não está ativado"
            else -> mqtt.envioIndisponivel()
        }
        return DisponibilidadeDeAbertura(mqtt.modoDeEnvio(), motivo)
    }

    fun buscar(condominioId: Long, id: Long): ComandoDispositivo {
        autorizacao.exigir(condominioId, CONSULTAR_DISPOSITIVOS)
        return atualizar(repository.findByIdAndCondominioId(id, condominioId) ?: throw naoEncontrado())
    }

    fun listar(condominioId: Long, dispositivoId: Long, pagina: Int, tamanho: Int): Page<ComandoDispositivo> {
        autorizacao.exigir(condominioId, CONSULTAR_DISPOSITIVOS)
        dispositivos.findByIdAndCondominioIdAndActiveTrue(dispositivoId, condominioId) ?: throw naoEncontrado()
        return repository.findByCondominioIdAndDispositivoIdOrderBySolicitadoEmDescIdDesc(
            condominioId, dispositivoId, PageRequest.of(pagina.coerceAtLeast(0), tamanho.coerceIn(1, 100))
        ).map(::atualizar)
    }

    private fun falhar(comando: ComandoDispositivo, motivo: String, desfecho: DesfechoDoPedido): PedidoDeAbertura {
        comando.status = StatusComando.FALHOU
        comando.motivoFalha = motivo.take(255)
        return PedidoDeAbertura(repository.save(comando), desfecho)
    }

    /** Um pedido interrompido (servidor encerrado durante o envio) não pode parecer pendente para sempre. */
    private fun atualizar(comando: ComandoDispositivo): ComandoDispositivo {
        if (comando.status != StatusComando.SOLICITADO || comando.expiraEm.isAfter(Instant.now())) return comando
        comando.status = StatusComando.EXPIRADO
        return repository.save(comando)
    }

    private companion object {
        const val INTERVALO_ENTRE_PEDIDOS = 8L
    }
}
