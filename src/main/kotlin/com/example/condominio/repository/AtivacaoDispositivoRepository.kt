package com.example.condominio.repository

import com.example.condominio.model.AtivacaoDispositivo
import org.springframework.data.jpa.repository.JpaRepository

interface AtivacaoDispositivoRepository : JpaRepository<AtivacaoDispositivo, Long> {
    fun findAllByDispositivoIdAndDesativadoEmIsNull(dispositivoId: Long): List<AtivacaoDispositivo>
    fun findAllByDispositivoIdOrderByAtivadoEm(dispositivoId: Long): List<AtivacaoDispositivo>
}
