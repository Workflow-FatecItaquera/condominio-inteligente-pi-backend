package com.example.condominio.service

import com.example.condominio.dto.LogMovimentoDTORequest
import com.example.condominio.dto.SituacaoMqttDTOResponse
import com.example.condominio.mapper.LogMovimentoMapper
import com.example.condominio.model.LogMovimento
import com.example.condominio.model.ModoTransporte
import com.example.condominio.model.StatusAtivacao
import com.example.condominio.repository.LogMovimentoRepository
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import jakarta.validation.Validator
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.io.IOException
import java.net.URI
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** Falha ao entregar o comando. A mensagem é escrita para o usuário e não contém dados de conexão. */
class FalhaNoEnvioMqtt(motivo: String, causa: Throwable? = null) : RuntimeException(motivo, causa)

/** Recebe os eventos que o Arduino publica no MQTT, grava no banco e envia o comando de abertura. */
@Service
class LogMovimentoService(
    private val repository: LogMovimentoRepository,
    private val mapper: LogMovimentoMapper,
    private val dispositivos: DispositivoService,
    private val validador: Validator,
    private val transacoes: TransactionTemplate,
    @Value("\${app.mqtt.enabled:true}") private val mqttHabilitado: Boolean,
    @Value("\${app.mqtt.broker-url:tcp://broker.hivemq.com:1883}") private val brokerUrl: String,
    @Value("\${app.mqtt.topic-events:condominio/+/eventos}") private val topicoEventos: String
) {

    private val log = LoggerFactory.getLogger(javaClass)

    // Um identificador fixo faria duas instâncias do backend se derrubarem no broker público.
    private val clientId = "condominio-backend-listener-${sufixo()}"
    private val topicoDeEvento = Regex("^condominio/([A-Za-z0-9_-]{3,50})/eventos$")
    private val conversor = ObjectMapper().registerKotlinModule().registerModule(JavaTimeModule())
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)

    private val recebidas = AtomicLong()
    private val recusadas = AtomicLong()
    @Volatile private var ultimaRecusa: Pair<String, Instant>? = null
    @Volatile private var inscrito = false
    @Volatile private var encerrando = false
    @Volatile private var cliente: MqttAsyncClient? = null
    private var conexao: Thread? = null

    @PostConstruct
    fun iniciarListenerMqtt() {
        if (!mqttHabilitado) return
        conexao = thread(isDaemon = true, name = "listener-mqtt") { conectar() }
    }

    /** Insiste até a primeira conexão; depois disso a reconexão é do próprio cliente. */
    private fun conectar() {
        val novo = try {
            MqttAsyncClient(brokerUrl, clientId, MemoryPersistence())
        } catch (e: IllegalArgumentException) {
            log.error("Endereço do broker MQTT inválido: {}", brokerSemCredenciais())
            return
        }
        novo.setCallback(object : MqttCallbackExtended {
            override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                assinar(novo)
            }

            override fun connectionLost(cause: Throwable?) {
                inscrito = false
                log.warn("Conexão MQTT perdida: {}", cause?.message)
            }

            override fun messageArrived(topic: String, message: MqttMessage) {
                receber(topic, message)
            }

            override fun deliveryComplete(token: IMqttDeliveryToken?) {}
        })
        cliente = novo
        while (!encerrando) {
            try {
                novo.connect(opcoes(reconectar = true)).waitForCompletion(TEMPO_LIMITE)
                return
            } catch (e: MqttException) {
                log.warn("Broker MQTT indisponível ({}): {}. Nova tentativa em 10s.", brokerSemCredenciais(), e.message)
                try {
                    Thread.sleep(10_000)
                } catch (i: InterruptedException) {
                    return
                }
            }
        }
    }

    /** A sessão é limpa: a assinatura precisa ser refeita a cada reconexão. */
    private fun assinar(atual: MqttAsyncClient) {
        // Sem esperar a resposta aqui: este método roda na mesma linha que a entregaria.
        atual.subscribe(topicoEventos, 1, null, object : IMqttActionListener {
            override fun onSuccess(token: IMqttToken?) {
                inscrito = true
                log.info("Listener MQTT inscrito em {} no broker {}", topicoEventos, brokerSemCredenciais())
            }

            override fun onFailure(token: IMqttToken?, erro: Throwable?) {
                log.error("O broker recusou a assinatura de {}: {}", topicoEventos, erro?.message)
            }
        })
    }

    /** Nenhuma exceção pode sair daqui: o cliente MQTT encerraria a conexão. */
    private fun receber(topico: String, mensagem: MqttMessage) {
        recebidas.incrementAndGet()
        try {
            processarMensagem(topico, mensagem.payload, mensagem.isRetained)
        } catch (e: IllegalArgumentException) {
            recusar(e.message ?: "mensagem inválida")
            log.warn("Mensagem MQTT recusada: {}", e.message)
        } catch (e: Exception) {
            recusar("falha ao gravar")
            log.error("Falha ao gravar evento recebido por MQTT", e)
        }
    }

    private fun recusar(motivo: String) {
        recusadas.incrementAndGet()
        ultimaRecusa = motivo to Instant.now()
    }

    /**
     * Valida e grava uma mensagem do broker. Mensagens retidas são ignoradas, porque seriam
     * regravadas como novas a cada reconexão.
     *
     * @throws IllegalArgumentException quando a mensagem não segue o formato do firmware
     */
    fun processarMensagem(topico: String, corpo: ByteArray, retida: Boolean): LogMovimento? {
        if (retida) return null
        val mensagem = lerMensagem(topico, corpo)
        val agora = Instant.now()
        // Último contato e evento entram juntos: se a gravação do evento falhar, o contato não avança.
        val salvo = transacoes.execute {
            val dispositivo = dispositivos.registrarContato(mensagem.deviceId, mensagem.macAddress, mensagem.ipAddress, agora)
            // O que o equipamento envia nunca escolhe o condomínio: vale a ativação feita pelo síndico.
            val condominio = dispositivo?.takeIf { it.statusAtivacao == StatusAtivacao.ATIVADO && it.active }?.condominio
            val recebidoEm = LocalDateTime.ofInstant(agora, LogMovimento.FUSO_DO_DISPOSITIVO)
            repository.save(mapper.toModel(mensagem, recebidoEm, dispositivo, condominio))
        }
        log.info("Evento {} do dispositivo {} gravado", mensagem.eventType, mensagem.deviceId)
        return salvo
    }

    /** O broker pode receber mensagens de qualquer pessoa: nada é convertido por aproximação. */
    private fun lerMensagem(topico: String, corpo: ByteArray): LogMovimentoDTORequest {
        require(corpo.size <= TAMANHO_MAXIMO) { "mensagem maior que $TAMANHO_MAXIMO bytes" }
        val doTopico = requireNotNull(topicoDeEvento.find(topico)) { "tópico fora do padrão" }.groupValues[1]
        val json = try {
            conversor.readTree(corpo)
        } catch (e: IOException) {
            throw IllegalArgumentException("conteúdo não é JSON")
        }
        require(json is ObjectNode) { "conteúdo não é um objeto JSON" }
        for (campo in CAMPOS_DE_TEXTO) {
            require(json.get(campo)?.isTextual == true) { "campo $campo ausente ou não textual" }
        }
        val horario = json.get("timestamp")
        require(horario == null || horario.isNull || horario.isTextual) { "timestamp não textual" }
        val camera = json.get("cameraTriggered")
        require(camera == null || camera.isNull || camera.isBoolean) { "cameraTriggered não é verdadeiro/falso" }
        if (horario?.asText() == HORARIO_INDISPONIVEL) json.putNull("timestamp")
        if (camera?.isNull == true) json.remove("cameraTriggered")
        val mensagem = try {
            conversor.treeToValue(json, LogMovimentoDTORequest::class.java)
        } catch (e: IOException) {
            throw IllegalArgumentException("campo em formato desconhecido")
        }
        validador.validate(mensagem).firstOrNull()?.let { throw IllegalArgumentException(it.message) }
        require(mensagem.deviceId == doTopico) { "deviceId diferente do identificador do tópico" }
        return mensagem
    }

    fun modoDeEnvio() = if (mqttHabilitado) ModoTransporte.MQTT else ModoTransporte.DESATIVADO

    fun envioIndisponivel(): String? = if (mqttHabilitado) null else "O MQTT está desligado neste servidor"

    /**
     * Publica o comando que o firmware original espera e retorna somente quando o broker o aceita.
     * No broker público o comando serve apenas ao LED do protótipo: não ligue fechadura ou portão real.
     *
     * @throws FalhaNoEnvioMqtt
     */
    fun publicarComandoAbertura(deviceId: String) {
        envioIndisponivel()?.let { throw FalhaNoEnvioMqtt(it) }
        var publicador: MqttAsyncClient? = null
        var etapa = "Não foi possível conectar ao broker MQTT"
        try {
            val novo = MqttAsyncClient(brokerUrl, "condominio-backend-publisher-${sufixo()}", MemoryPersistence())
            publicador = novo
            novo.connect(opcoes(reconectar = false)).waitForCompletion(TEMPO_LIMITE)
            etapa = "O broker não confirmou o recebimento; o comando pode ou não ter sido entregue"
            novo.publish("condominio/$deviceId/comandos", COMANDO_DE_ABERTURA.toByteArray(), 1, false)
                .waitForCompletion(TEMPO_LIMITE)
            runCatching { novo.disconnect().waitForCompletion(TEMPO_LIMITE) }
        } catch (e: MqttException) {
            log.warn("Falha ao publicar comando no broker {}: {}", brokerSemCredenciais(), e.message)
            throw FalhaNoEnvioMqtt(etapa, e)
        } finally {
            publicador?.let { atual ->
                runCatching { if (atual.isConnected) atual.disconnectForcibly(0, 1_000) }
                runCatching { atual.close(true) }
            }
        }
    }

    fun situacaoMqtt() = SituacaoMqttDTOResponse(
        habilitado = mqttHabilitado,
        conectado = cliente?.isConnected == true,
        broker = brokerSemCredenciais(),
        topico = topicoEventos,
        inscrito = inscrito && cliente?.isConnected == true,
        mensagensRecebidas = recebidas.get(),
        mensagensRecusadas = recusadas.get(),
        ultimaRecusa = ultimaRecusa?.first,
        ultimaRecusaEm = ultimaRecusa?.second
    )

    @PreDestroy
    fun encerrarListenerMqtt() {
        encerrando = true
        conexao?.interrupt()
        val atual = cliente ?: return
        runCatching { if (atual.isConnected) atual.disconnect().waitForCompletion(3_000) }
        runCatching { atual.close(true) }
    }

    fun eventosDoDispositivo(condominioId: Long, dispositivoId: Long, pagina: Int, tamanho: Int): Page<LogMovimento> {
        dispositivos.buscar(condominioId, dispositivoId)
        return repository.findByCondominioIdAndDispositivoIdAndActiveTrueOrderByReceivedAtDescIdDesc(
            condominioId, dispositivoId, pagina(pagina, tamanho)
        )
    }

    fun ultimoMovimento(condominioId: Long, dispositivoId: Long): LogMovimento? {
        dispositivos.buscar(condominioId, dispositivoId)
        return repository.findFirstByCondominioIdAndDispositivoIdAndEventTypeAndActiveTrueOrderByReceivedAtDescIdDesc(
            condominioId, dispositivoId, MOVIMENTO
        )
    }

    /** Histórico do condomínio, inclusive de equipamentos que depois saíram dele. */
    fun eventosDoCondominio(condominioId: Long, pagina: Int, tamanho: Int): Page<LogMovimento> {
        dispositivos.exigirConsulta(condominioId)
        return repository.findByCondominioIdAndActiveTrueOrderByReceivedAtDescIdDesc(condominioId, pagina(pagina, tamanho))
    }

    /** Rotas antigas de eventos: só aparecem os dos condomínios que a sessão consulta. */
    fun lerTodos(): List<LogMovimento> =
        repository.findByCondominioIdInAndActiveTrueOrderByReceivedAtDescIdDesc(dispositivos.condominiosComConsulta())

    fun listarPorDispositivo(deviceId: String): List<LogMovimento> =
        repository.findByDeviceIdAndCondominioIdInAndActiveTrueOrderByReceivedAtDescIdDesc(
            deviceId, dispositivos.condominiosComConsulta()
        )

    private fun pagina(numero: Int, tamanho: Int) = PageRequest.of(numero.coerceAtLeast(0), tamanho.coerceIn(1, 100))

    private fun opcoes(reconectar: Boolean) = MqttConnectOptions().apply {
        isAutomaticReconnect = reconectar
        isCleanSession = true
        connectionTimeout = 10
    }

    private fun sufixo() = UUID.randomUUID().toString().take(8)

    private fun brokerSemCredenciais() =
        runCatching { URI(brokerUrl).let { "${it.scheme}://${it.host}:${it.port}" } }.getOrDefault("endereço inválido")

    companion object {
        const val MOVIMENTO = "MOTION_DETECTED"

        /** O firmware abre ao encontrar OPEN no corpo recebido no tópico de comandos. */
        const val COMANDO_DE_ABERTURA = """{"command":"OPEN"}"""

        private const val HORARIO_INDISPONIVEL = "HORARIO_INDISPONIVEL"
        private const val TAMANHO_MAXIMO = 1024
        private const val TEMPO_LIMITE = 8_000L
        private val CAMPOS_DE_TEXTO = listOf("deviceId", "eventType", "sensor", "macAddress", "ipAddress")
    }
}
