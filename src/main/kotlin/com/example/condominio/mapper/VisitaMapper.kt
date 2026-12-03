package com.example.condominio.mapper

import com.example.condominio.dto.*
import com.example.condominio.model.Visita
import org.springframework.stereotype.Component
import java.time.Instant

@Component
class VisitaMapper {
    fun resposta(v: Visita, exibirCodigo: Boolean, agora: Instant): VisitaDTOResponse {
        val p = v.visitante
        val ap = v.apartamento
        return VisitaDTOResponse(v.id!!, v.condominio.id!!, PessoaVisitanteDTO(p.id!!, p.nome, p.documento, p.foto),
            p.nome, ap.id!!, ap.bloco, ap.numero, "${ap.bloco} ${ap.numero}", v.autorizadoPor.usuario.nome,
            v.inicioPrevisto, v.fimPrevisto, v.statusEm(agora), v.codigo.takeIf { exibirCodigo },
            v.entradaEm, v.saidaEm, v.motivo)
    }

    fun esperada(v: Visita): VisitaEsperadaDTO {
        val ap = v.apartamento
        return VisitaEsperadaDTO(v.id!!, v.visitante.id!!, v.visitante.nome, v.visitante.foto,
            ap.id!!, ap.bloco, ap.numero, "${ap.bloco} ${ap.numero}", v.autorizadoPor.usuario.nome,
            v.inicioPrevisto, v.fimPrevisto, v.statusEm(Instant.now()), v.entradaEm, v.saidaEm)
    }
}
