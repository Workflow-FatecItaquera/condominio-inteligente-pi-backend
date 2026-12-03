package com.example.condominio.mqtt

import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.net.URI
import java.util.UUID

/** Conexão com o broker. Usuário e senha vêm somente de configuração externa. */
@Component
class ConfiguracaoMqtt(
    // Desligado nos testes para que nada seja conectado ou publicado no broker real.
    @Value("\${app.mqtt.enabled:true}") val habilitado: Boolean,
    @Value("\${app.mqtt.broker-url:tcp://broker.hivemq.com:1883}") val brokerUrl: String,
    @Value("\${app.mqtt.username:}") val usuario: String,
    @Value("\${app.mqtt.password:}") private val senha: String,
    @Value("\${app.mqtt.client-id:}") clientId: String,
    @Value("\${app.mqtt.topic-events:condominio/+/eventos}") val topicoEventos: String
) {

    /** Um identificador fixo faria duas instâncias do backend se derrubarem no mesmo broker. */
    val clientId: String = clientId.ifBlank { "condominio-backend-listener-${sufixo()}" }

    val temCredenciais: Boolean get() = usuario.isNotBlank() && senha.isNotBlank()

    /** Endereço sem usuário nem senha, para logs e diagnóstico. */
    val brokerSemCredenciais: String
        get() = runCatching { URI(brokerUrl).let { "${it.scheme}://${it.host}:${it.port}" } }.getOrDefault("endereço inválido")

    fun opcoes(reconectar: Boolean): MqttConnectOptions = MqttConnectOptions().also {
        it.isAutomaticReconnect = reconectar
        it.isCleanSession = true
        it.connectionTimeout = 10
        if (usuario.isNotBlank()) it.userName = usuario
        if (senha.isNotBlank()) it.password = senha.toCharArray()
    }

    fun sufixo(): String = UUID.randomUUID().toString().take(8)
}
