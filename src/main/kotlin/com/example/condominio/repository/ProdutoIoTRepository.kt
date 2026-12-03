package com.example.condominio.repository

import com.example.condominio.model.ProdutoIoT
import org.springframework.data.jpa.repository.JpaRepository

interface ProdutoIoTRepository : JpaRepository<ProdutoIoT, Long> {
    fun findByCodigo(codigo: String): ProdutoIoT?
    fun findAllByActiveTrueOrderByNome(): List<ProdutoIoT>
}
