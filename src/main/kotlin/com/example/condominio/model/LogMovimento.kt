package com.example.condominio.model

import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "log_movimento")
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

    @Column(nullable = false)
    val timestamp: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    val cameraTriggered: Boolean = false,

    @Column(nullable = false)
    val receivedAt: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    val active: Boolean = true
)