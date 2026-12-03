package com.example.condominio.controller

import com.example.condominio.dto.FotoVisitanteDTOResponse
import com.example.condominio.dto.caminhoFotoVisitante
import com.example.condominio.model.ImagemArmazenada
import com.example.condominio.service.FotoVisitanteService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.multipart.support.MissingServletRequestPartException

@RestController
@Tag(name = "Visitantes")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/condominios/{cid}/visitantes/{id}/foto")
class FotoVisitanteController(private val service: FotoVisitanteService) {

    @Operation(summary = "Envia ou substitui a fotografia (multipart/form-data, campo 'arquivo', JPEG ou PNG, até 1 MB)")
    @RequestMapping(method = [RequestMethod.POST, RequestMethod.PUT], consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun enviar(
        @PathVariable cid: Long, @PathVariable id: Long, @RequestPart("arquivo") arquivo: MultipartFile
    ): ResponseEntity<FotoVisitanteDTOResponse> {
        val salva = service.enviar(cid, id, arquivo)
        val i = salva.imagem
        val corpo = FotoVisitanteDTOResponse(id, i.contentType, i.tamanho, i.sha256, i.atualizadaEm, caminhoFotoVisitante(cid, id))
        return ResponseEntity.status(if (salva.criada) HttpStatus.CREATED else HttpStatus.OK).body(corpo)
    }

    @Operation(summary = "Baixa a fotografia (image/jpeg ou image/png). Exige Authorization")
    @GetMapping
    fun obter(@PathVariable cid: Long, @PathVariable id: Long) = respostaDeImagem(service.obter(cid, id))

    @Operation(summary = "Remove a fotografia")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun remover(@PathVariable cid: Long, @PathVariable id: Long) = service.remover(cid, id)
}

/** Resposta privada: o navegador revalida a cada uso e nenhum cache compartilhado a guarda. */
fun respostaDeImagem(imagem: ImagemArmazenada): ResponseEntity<ByteArray> = ResponseEntity.ok()
    .contentType(MediaType.parseMediaType(imagem.contentType))
    .contentLength(imagem.tamanho.toLong())
    .eTag(imagem.sha256)
    .cacheControl(CacheControl.noCache().cachePrivate())
    .header("X-Content-Type-Options", "nosniff")
    .body(imagem.dados)

/** Erros de multipart que o Spring lança antes (ou fora) do controller. */
@RestControllerAdvice
class MultipartExceptionHandler {
    @ExceptionHandler(MaxUploadSizeExceededException::class)
    fun grande(): ResponseEntity<Map<String, String>> = ResponseEntity.status(413)
        .body(mapOf("mensagem" to "A imagem excede o tamanho máximo permitido"))

    @ExceptionHandler(MissingServletRequestPartException::class)
    fun semArquivo(): ResponseEntity<Map<String, String>> = ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(mapOf("mensagem" to "Envie o arquivo no campo multipart 'arquivo'"))
}
