package com.example.condominio.controller

import com.example.condominio.dto.*
import com.example.condominio.service.FotoCadastroService
import com.example.condominio.service.ImagemService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile

private const val ENVIO = "Envia ou substitui (multipart/form-data, campo 'arquivo', JPEG ou PNG, até 10 MB)"

@RestController
@Tag(name = "Fotografias", description = "Fotos de perfil, de condomínio e de áreas comuns; sempre com Authorization")
@SecurityRequirement(name = "bearerAuth")
class FotoCadastroController(private val service: FotoCadastroService) {

    private fun enviada(salva: ImagemService.Salva, url: String): ResponseEntity<FotoDTOResponse> {
        val i = salva.imagem
        val corpo = FotoDTOResponse(i.donoId, i.contentType, i.tamanho, i.sha256, i.atualizadaEm, url)
        return ResponseEntity.status(if (salva.criada) HttpStatus.CREATED else HttpStatus.OK).body(corpo)
    }

    @Operation(summary = "Própria foto de perfil: $ENVIO")
    @RequestMapping(
        "/api/usuarios/me/foto", method = [RequestMethod.POST, RequestMethod.PUT],
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    fun enviarPerfil(@RequestPart("arquivo") arquivo: MultipartFile) =
        enviada(service.enviarDoPerfil(arquivo), CAMINHO_FOTO_DO_PERFIL)

    @Operation(summary = "Baixa a própria foto de perfil")
    @GetMapping("/api/usuarios/me/foto")
    fun obterPerfil() = respostaDeImagem(service.obterDoPerfil())

    @Operation(summary = "Remove a própria foto de perfil")
    @DeleteMapping("/api/usuarios/me/foto")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removerPerfil() = service.removerDoPerfil()

    @Operation(summary = "Baixa a foto de perfil de uma conta que a sessão pode consultar")
    @GetMapping("/api/usuarios/{id}/foto")
    fun obterDeUsuario(@PathVariable id: Long) = respostaDeImagem(service.obterDeUsuario(id))

    @Operation(summary = "Foto do condomínio: $ENVIO")
    @RequestMapping(
        "/api/condominios/{cid}/foto", method = [RequestMethod.POST, RequestMethod.PUT],
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    fun enviarCondominio(@PathVariable cid: Long, @RequestPart("arquivo") arquivo: MultipartFile) =
        enviada(service.enviarDeCondominio(cid, arquivo), caminhoFotoCondominio(cid))

    @Operation(summary = "Baixa a foto do condomínio")
    @GetMapping("/api/condominios/{cid}/foto")
    fun obterCondominio(@PathVariable cid: Long) = respostaDeImagem(service.obterDeCondominio(cid))

    @Operation(summary = "Remove a foto do condomínio")
    @DeleteMapping("/api/condominios/{cid}/foto")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removerCondominio(@PathVariable cid: Long) = service.removerDeCondominio(cid)

    @Operation(summary = "Foto da área comum: $ENVIO")
    @RequestMapping(
        "/api/condominios/{cid}/areascomuns/{id}/foto", method = [RequestMethod.POST, RequestMethod.PUT],
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    fun enviarArea(@PathVariable cid: Long, @PathVariable id: Long, @RequestPart("arquivo") arquivo: MultipartFile) =
        enviada(service.enviarDeArea(cid, id, arquivo), caminhoFotoArea(cid, id))

    @Operation(summary = "Baixa a foto da área comum")
    @GetMapping("/api/condominios/{cid}/areascomuns/{id}/foto")
    fun obterArea(@PathVariable cid: Long, @PathVariable id: Long) = respostaDeImagem(service.obterDeArea(cid, id))

    @Operation(summary = "Remove a foto da área comum")
    @DeleteMapping("/api/condominios/{cid}/areascomuns/{id}/foto")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removerArea(@PathVariable cid: Long, @PathVariable id: Long) = service.removerDeArea(cid, id)
}
