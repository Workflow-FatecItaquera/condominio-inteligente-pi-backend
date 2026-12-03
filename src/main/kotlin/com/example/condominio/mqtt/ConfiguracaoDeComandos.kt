package com.example.condominio.mqtt

import com.example.condominio.model.ModoTransporte
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ConfiguracaoDeComandos {

    @Bean
    fun transporteDeComandos(
        config: ConfiguracaoMqtt,
        @Value("\${app.iot.comandos.transporte:DESATIVADO}") modo: String,
        @Value("\${app.mqtt.broker-isolado:false}") isolado: Boolean,
        @Value("\${app.iot.comandos.tempo-limite-ms:8000}") limiteMs: Long
    ): TransporteDeComandos = when (ModoTransporte.valueOf(modo.trim().uppercase())) {
        ModoTransporte.DESATIVADO -> TransporteDesativado()
        ModoTransporte.SIMULADO -> TransporteSimulado()
        ModoTransporte.MQTT -> TransporteMqtt(config, isolado, limiteMs)
    }
}
