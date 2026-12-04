package com.example.condominio.dto

import com.example.condominio.model.PapelCondominio
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size

/** Morador ou porteiro cadastrado pelo síndico. O condomínio vem da rota, nunca daqui. */
data class PessoaDoCondominioDTORequest(
    @field:NotBlank(message = "Informe o nome.")
    @field:Size(min = 3, max = 100, message = "O nome precisa ter entre 3 e 100 caracteres.")
    val nome: String = "",

    @field:Pattern(regexp = "(\\d{11})?", message = "O CPF precisa ter 11 dígitos.")
    val cpf: String? = null,

    @field:NotBlank(message = "Informe o e-mail.")
    @field:Email(message = "Informe um e-mail válido.")
    @field:Size(max = 200, message = "O e-mail pode ter no máximo 200 caracteres.")
    val email: String = "",

    @field:Size(min = 6, max = 50, message = "A senha precisa ter entre 6 e 50 caracteres.")
    val senha: String = "",

    @field:Size(min = 8, max = 20, message = "O telefone precisa ter de 8 a 20 caracteres.")
    val telefone: String? = null,

    @field:NotNull(message = "Escolha morador ou porteiro.")
    val papel: PapelCondominio? = null,

    @field:Positive(message = "Selecione uma unidade.")
    val apartamentoId: Long? = null
)
