package com.example.condominio.dto

import com.example.condominio.security.requisicaoInvalida
import java.time.LocalDateTime

/** Corpo dos formulários do portal: os valores chegam como texto e campos vazios vêm em branco. */
class FormularioDTORequest(private val valores: Map<String, Any?> = emptyMap()) {

    fun texto(nome: String): String? = valores[nome]?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    fun obrigatorio(nome: String): String = texto(nome) ?: throw requisicaoInvalida("Informe o campo $nome")

    fun numero(nome: String): Long? =
        texto(nome)?.let { it.toLongOrNull() ?: throw requisicaoInvalida("O campo $nome precisa ser um número") }

    fun numeroObrigatorio(nome: String): Long = numero(nome) ?: throw requisicaoInvalida("Informe o campo $nome")

    fun inteiro(nome: String): Int {
        val valor = numeroObrigatorio(nome)
        if (valor < Int.MIN_VALUE || valor > Int.MAX_VALUE) throw requisicaoInvalida("O campo $nome está fora do limite")
        return valor.toInt()
    }

    fun digitos(nome: String): String? = texto(nome)?.filter(Char::isDigit)

    fun dataHora(nome: String): LocalDateTime? = texto(nome)?.let {
        runCatching { LocalDateTime.parse(it.replace(' ', 'T')) }
            .getOrElse { throw requisicaoInvalida("Use o formato AAAA-MM-DD HH:mm no campo $nome") }
    }
}
