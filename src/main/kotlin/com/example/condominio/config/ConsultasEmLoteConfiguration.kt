package com.example.condominio.config

import org.hibernate.cfg.AvailableSettings
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ConsultasEmLoteConfiguration {

    @Bean
    fun carregamentoEmLote() = HibernatePropertiesCustomizer { it[AvailableSettings.DEFAULT_BATCH_FETCH_SIZE] = 32 }
}
