package com.example.condominio.dto

import com.example.condominio.model.VisibilidadeOcorrencia
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size

data class OcorrenciaDTORequest(
    @Positive(message = "O campo condominioId precisa ser informado")
    @Schema(example = "1")
    val condominioId: Long = 0,

    @NotBlank(message = "O campo descricao precisa ser preenchido")
    @Size(min = 10, max = 255)
    @Schema(example = "Lâmpada queimada no corredor do bloco A")
    val descricao: String = "",

    @NotBlank(message = "O campo categoria precisa ser preenchido")
    @Size(max = 50)
    @Schema(example = "Manutenção")
    val categoria: String = "",

    @NotBlank(message = "O campo status precisa ser preenchido")
    @Size(min = 3, max = 30)
    @Schema(example = "ABERTA")
    val status: String = "",

    @Schema(
        example = "RESTRITA",
        description = "RESTRITA (autor e síndico), PORTARIA ou CONDOMINIO. Ausente: RESTRITA na criação; na edição, mantém a atual"
    )
    val visibilidade: VisibilidadeOcorrencia? = null
)
