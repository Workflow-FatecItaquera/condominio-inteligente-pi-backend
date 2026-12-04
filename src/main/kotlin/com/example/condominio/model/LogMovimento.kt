package com.example.condominio.model

import jakarta.persistence.*
import java.time.LocalDateTime
import java.time.ZoneOffset

@Entity
@Table(name = "log_movimento", indexes = [
    Index(name = "idx_log_movimento_dispositivo", columnList = "dispositivo_id, receivedAt"),
    Index(name = "idx_log_movimento_condominio", columnList = "condominio_id, receivedAt")
])
data class LogMovimento(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(length = 50, nullable = false)
    val deviceId: String = "",

    @Column(length = 50, nullable = false)
    val eventType: String = "",

    @Column(length = 30, nullable = false)
    val sensor: String = "",

    @Column(length = 30, nullable = false)
    val macAddress: String = "",

    @Column(length = 50, nullable = false)
    val ipAddress: String = "",

    @Column(nullable = true)
    val timestamp: LocalDateTime? = null,

    @Column(nullable = false)
    val cameraTriggered: Boolean = false,

    @Column(nullable = false)
    val receivedAt: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    val active: Boolean = true,

    @ManyToOne @JoinColumn(name = "dispositivo_id")
    val dispositivo: Dispositivo? = null,

    @ManyToOne @JoinColumn(name = "condominio_id")
    val condominio: Condominio? = null
) {
    companion object {
        val FUSO_DO_DISPOSITIVO: ZoneOffset = ZoneOffset.of("-03:00")
    }
}
