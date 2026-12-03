package com.example.condominio.service

import com.example.condominio.model.ProdutoIoT
import com.example.condominio.repository.ProdutoIoTRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ProdutoIoTService(private val repository: ProdutoIoTRepository) {

    @Transactional
    fun lumenAccess(): ProdutoIoT = repository.findByCodigo(LUMEN_ACCESS) ?: repository.save(
        ProdutoIoT(
            codigo = LUMEN_ACCESS, nome = "Lumen Access",
            descricao = "Protótipo acadêmico: sensor de presença; câmera e trava representadas por LEDs."
        )
    )

    @Transactional
    fun catalogo(): List<ProdutoIoT> {
        lumenAccess()
        return repository.findAllByActiveTrueOrderByNome()
    }

    companion object {
        const val LUMEN_ACCESS = "LUMEN_ACCESS"
    }
}
