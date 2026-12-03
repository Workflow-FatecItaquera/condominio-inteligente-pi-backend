package com.example.condominio.mqtt

import com.example.condominio.service.LogMovimentoService
import jakarta.annotation.PreDestroy
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

data class SituacaoDoListener(
    val habilitado: Boolean,
    val conectado: Boolean,
    val broker: String,
    val topico: String,
    val inscrito: Boolean,
    val mensagensRecebidas: Long,
    val mensagensRecusadas: Long,
    val ultimaRecusa: String?,
    val ultimaRecusaEm: Instant?
)

/** Assina os eventos dos equipamentos e entrega cada mensagem ao [LogMovimentoService]. */
@Component
class ListenerMqtt(private val config: ConfiguracaoMqtt, private val service: LogMovimentoService) {

    private val log = LoggerFactory.getLogger(javaClass)
    private val recebidas = AtomicLong()
    private val recusadas = AtomicLong()
    @Volatile private var ultimaRecusa: Pair<String, Instant>? = null
    @Volatile private var inscrito = false
    @Volatile private var encerrando = false
    @Volatile private var cliente: MqttAsyncClient? = null
    private var tentativas: Thread? = null

    @EventListener(ApplicationReadyEvent::class)
    fun iniciar() {
        if (!config.habilitado || tentativas != null) return
        tentativas = Thread(::conectar, "listener-mqtt").apply { isDaemon = true; start() }
    }

    /** Insiste até a primeira conexão; depois disso a reconexão é do próprio cliente. */
    private fun conectar() {
        val novo = try {
            MqttAsyncClient(config.brokerUrl, config.clientId, MemoryPersistence())
        } catch (e: IllegalArgumentException) {
            log.error("Endereço do broker MQTT inválido: {}", config.brokerSemCredenciais)
            return
        }
        novo.setCallback(Retorno(novo))
        cliente = novo
        while (!encerrando) {
            try {
                novo.connect(config.opcoes(reconectar = true)).waitForCompletion(15_000)
                return
            } catch (e: MqttException) {
                log.warn("Broker MQTT indisponível ({}): {}. Nova tentativa em 10s.", config.brokerSemCredenciais, e.message)
                try {
                    Thread.sleep(10_000)
                } catch (i: InterruptedException) {
                    return
                }
            }
        }
    }

    private inner class Retorno(private val conexao: MqttAsyncClient) : MqttCallbackExtended {
        /** A sessão é limpa: a assinatura precisa ser refeita a cada reconexão. */
        override fun connectComplete(reconnect: Boolean, serverURI: String?) {
            // Sem esperar a resposta aqui: este método roda na mesma linha que a entregaria.
            conexao.subscribe(config.topicoEventos, 1, null, object : IMqttActionListener {
                override fun onSuccess(token: IMqttToken?) {
                    inscrito = true
                    log.info("Listener MQTT inscrito em {} no broker {}", config.topicoEventos, config.brokerSemCredenciais)
                }

                override fun onFailure(token: IMqttToken?, erro: Throwable?) {
                    log.error("O broker recusou a assinatura de {}: {}", config.topicoEventos, erro?.message)
                }
            })
        }

        override fun connectionLost(cause: Throwable?) {
            inscrito = false
            log.warn("Conexão MQTT perdida: {}", cause?.message)
        }

        /** Nenhuma exceção pode sair daqui: o cliente MQTT encerraria a conexão. */
        override fun messageArrived(topic: String, message: MqttMessage) {
            recebidas.incrementAndGet()
            try {
                service.processarMensagem(topic, message.payload, message.isRetained)
            } catch (e: MensagemInvalida) {
                recusar(e.message ?: "mensagem inválida")
                log.warn("Mensagem MQTT recusada: {}", e.message)
            } catch (e: Exception) {
                recusar("falha ao gravar")
                log.error("Falha ao gravar evento recebido por MQTT", e)
            }
        }

        override fun deliveryComplete(token: IMqttDeliveryToken?) {}
    }

    private fun recusar(motivo: String) {
        recusadas.incrementAndGet()
        ultimaRecusa = motivo to Instant.now()
    }

    fun situacao() = SituacaoDoListener(
        habilitado = config.habilitado,
        conectado = cliente?.isConnected == true,
        broker = config.brokerSemCredenciais,
        topico = config.topicoEventos,
        inscrito = inscrito && cliente?.isConnected == true,
        mensagensRecebidas = recebidas.get(),
        mensagensRecusadas = recusadas.get(),
        ultimaRecusa = ultimaRecusa?.first,
        ultimaRecusaEm = ultimaRecusa?.second
    )

    @PreDestroy
    fun encerrar() {
        encerrando = true
        tentativas?.interrupt()
        val atual = cliente ?: return
        runCatching { if (atual.isConnected) atual.disconnect().waitForCompletion(3_000) }
        runCatching { atual.close(true) }
    }
}
