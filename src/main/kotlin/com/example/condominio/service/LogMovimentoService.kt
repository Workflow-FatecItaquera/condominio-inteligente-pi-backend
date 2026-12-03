package com.example.condominio.service

import com.example.condominio.dto.LogMovimentoDTORequest
import com.example.condominio.mapper.LogMovimentoMapper
import com.example.condominio.model.LogMovimento
import com.example.condominio.repository.LogMovimentoRepository
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import jakarta.annotation.PostConstruct
import org.eclipse.paho.client.mqttv3.*
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service

@Service
class LogMovimentoService(
    private val repository: LogMovimentoRepository,
    private val mapper: LogMovimentoMapper,
    // Desligado nos testes para que nada seja conectado ou publicado no broker real.
    @Value("\${app.mqtt.enabled:true}") private val mqttHabilitado: Boolean
) {

    private val brokerUrl = "tcp://broker.hivemq.com:1883"
    private val clientId = "condominio-backend-listener"
    private val topicoEventos = "condominio/+/eventos"

    @PostConstruct
    fun iniciarListenerMqtt() {
        if (!mqttHabilitado) return
        Thread {
            try {
                val client = MqttClient(brokerUrl, clientId, org.eclipse.paho.client.mqttv3.persist.MemoryPersistence())
                val options = MqttConnectOptions().apply {
                    isAutomaticReconnect = true
                    isCleanSession = true
                    connectionTimeout = 10
                }

                client.setCallback(object : MqttCallback {
                    override fun connectionLost(cause: Throwable?) {
                        println("Conexão MQTT perdida: ${cause?.message}")
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        try {
                            val payload = message?.payload?.let { String(it) } ?: return
                            val jacksonMapper = ObjectMapper().registerKotlinModule().registerModule(JavaTimeModule())
                            val eventMessage = jacksonMapper.readValue(payload, LogMovimentoDTORequest::class.java)

                            processarESalvarEvento(eventMessage)
                        } catch (e: Exception) {
                            println("Erro ao processar mensagem MQTT: ${e.message}")
                        }
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                client.connect(options)
                client.subscribe(topicoEventos, 1)
                println("Listener MQTT inscrito com sucesso no tópico: $topicoEventos")

            } catch (e: MqttException) {
                println("Erro na inicialização do MQTT: ${e.message}")
            }
        }.start()
    }

    fun processarESalvarEvento(message: LogMovimentoDTORequest) {
        val entity = mapper.toModel(message)
        repository.save(entity)
        println("Log de movimento do dispositivo ${message.deviceId} salvo com sucesso no banco!")
    }

    fun lerTodos(): List<LogMovimento> {
        return repository.findAll()
    }

    fun listarPorDispositivo(deviceId: String): List<LogMovimento> {
        return repository.findByDeviceIdOrderByTimestampDesc(deviceId)
    }

    fun publicarComandoAbertura(deviceId: String) {
        if (!mqttHabilitado) return
        try {
            val publisherId = "condominio-backend-publisher-$deviceId"
            val publisherClient = MqttClient(brokerUrl, publisherId, org.eclipse.paho.client.mqttv3.persist.MemoryPersistence())

            val options = MqttConnectOptions().apply {
                isCleanSession = true
                connectionTimeout = 10
            }

            publisherClient.connect(options)

            val topicoComando = "condominio/$deviceId/comandos"
            val payload = "{\"command\":\"OPEN\"}"

            val message = MqttMessage(payload.toByteArray())
            message.qos = 1

            publisherClient.publish(topicoComando, message)
            publisherClient.disconnect()
            publisherClient.close()

            println("Comando OPEN enviado com sucesso via MQTT para o dispositivo: $deviceId")
        } catch (e: MqttException) {
            println("Erro ao enviar comando MQTT: ${e.message}")
        }
    }
}