package com.example.condominio.controller

import jakarta.validation.ConstraintViolationException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.validation.FieldError
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.server.ResponseStatusException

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

    @ExceptionHandler(DataIntegrityViolationException::class, OptimisticLockingFailureException::class)
    fun handleConflito(): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.CONFLICT)
            .body(mapOf("mensagem" to "O registro já existe ou foi alterado por outra operação"))
}