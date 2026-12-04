package com.example.condominio.controller

import jakarta.validation.ConstraintViolationException
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.dao.QueryTimeoutException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.transaction.CannotCreateTransactionException
import org.springframework.validation.FieldError
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.DatabindException

@RestControllerAdvice
class ApplicationExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidationExceptions(ex: MethodArgumentNotValidException): ResponseEntity<Map<String, String>> {
        val errors = HashMap<String, String>()
        ex.bindingResult.allErrors.forEach { error ->
            if (error is FieldError) {
                errors[error.field] = error.defaultMessage ?: "Erro no campo ${error.field}"
            }
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors)
    }

    /** O frontend lê o campo "mensagem"; os motivos são escritos para o usuário final. */
    @ExceptionHandler(ResponseStatusException::class)
    fun handleStatus(ex: ResponseStatusException): ResponseEntity<Map<String, Any>> =
        ResponseEntity.status(ex.statusCode)
            .body(ex.reason?.let { mapOf<String, Any>("mensagem" to it) } ?: emptyMap())

    @ExceptionHandler(ConstraintViolationException::class)
    fun handleRestricoes(ex: ConstraintViolationException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ex.constraintViolations.associate { it.propertyPath.toString() to it.message })

    /** Corpo que nem chegou a ser lido: informa o campo quando o conversor o identifica. */
    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleCorpoIlegivel(ex: HttpMessageNotReadableException): ResponseEntity<Map<String, String>> {
        val campo = (ex.cause as? DatabindException)?.path?.lastOrNull { it.propertyName != null }?.propertyName
        val mensagem = if (campo == null) "Não foi possível ler os dados enviados. Confira o formato."
        else "O campo $campo está vazio ou em formato inválido."
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(mapOf("mensagem" to mensagem))
    }

    @ExceptionHandler(DataAccessResourceFailureException::class, CannotCreateTransactionException::class, QueryTimeoutException::class)
    fun handleBancoIndisponivel(): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(mapOf("mensagem" to "Não foi possível acessar o banco de dados. Tente novamente em instantes."))

    @ExceptionHandler(DataIntegrityViolationException::class, OptimisticLockingFailureException::class)
    fun handleConflito(): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.CONFLICT)
            .body(mapOf("mensagem" to "O registro já existe ou foi alterado por outra operação"))
}