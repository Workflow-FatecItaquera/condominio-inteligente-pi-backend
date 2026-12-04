package com.example.condominio.service

import com.example.condominio.model.*
import com.example.condominio.repository.ImagemArmazenadaRepository
import com.example.condominio.security.requisicaoInvalida
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.time.Instant
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream

/**
 * Armazenamento genérico de imagens no MySQL. Não decide permissão: quem chama já autorizou e
 * garantiu que o dono pertence ao condomínio informado.
 */
@Service
@Transactional(readOnly = true)
class ImagemService(
    private val imagens: ImagemArmazenadaRepository,
    @Value("\${app.imagens.tamanho-maximo-bytes:1048576}") private val tamanhoMaximo: Long,
    @Value("\${app.imagens.lado-maximo-pixels:4096}") private val ladoMaximo: Int
) {
    class Salva(val imagem: ImagemArmazenada, val criada: Boolean)

    fun buscar(cid: Long, tipo: TipoDonoImagem, donoId: Long): ImagemArmazenada? =
        imagens.findByCondominioIdAndTipoDonoAndDonoId(cid, tipo, donoId)

    fun buscarPessoal(tipo: TipoDonoImagem, donoId: Long): ImagemArmazenada? =
        imagens.findByTipoDonoAndDonoId(tipo, donoId)?.takeIf { it.condominio == null }

    /** @return `true` se havia imagem. */
    @Transactional
    fun removerPessoal(tipo: TipoDonoImagem, donoId: Long): Boolean {
        val atual = buscarPessoal(tipo, donoId) ?: return false
        imagens.delete(atual)
        imagens.flush()
        return true
    }

    /** Valida o tamanho informado pelo cliente antes de ler o arquivo para a memória. */
    fun exigirTamanho(tamanho: Long) {
        if (tamanho <= 0) throw requisicaoInvalida("Arquivo vazio")
        if (tamanho > tamanhoMaximo) throw grande()
    }

    /**
     * Confere tamanho, formato, dimensões e se o arquivo pode ser decodificado por inteiro.
     * @return o tipo deduzido do conteúdo.
     */
    fun validar(dados: ByteArray): String {
        exigirTamanho(dados.size.toLong())
        val formato = detectarFormato(dados)
        decodificar(dados, formato)
        return formato
    }

    /** Deduz o formato pelos primeiros bytes. Falha com 415 se não for JPEG nem PNG. */
    private fun detectarFormato(dados: ByteArray): String {
        return when {
            dados.size >= 3 && dados[0] == 0xFF.toByte() && dados[1] == 0xD8.toByte() && dados[2] == 0xFF.toByte() ->
                "image/jpeg"
            dados.size >= PNG.size && PNG.indices.all { dados[it] == PNG[it] } -> "image/png"
            else -> throw ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Envie uma imagem JPEG ou PNG")
        }
    }

    /** As dimensões são lidas do cabeçalho antes de reservar memória para os pixels. */
    private fun decodificar(dados: ByteArray, formato: String) {
        val leitor = ImageIO.getImageReadersByMIMEType(formato).next()
        // O leitor de JPEG não lança erro em arquivo cortado: apenas avisa.
        var truncada = false
        try {
            MemoryCacheImageInputStream(ByteArrayInputStream(dados)).use { entrada ->
                leitor.setInput(entrada, true, true)
                val largura = leitor.getWidth(0)
                val altura = leitor.getHeight(0)
                if (largura > ladoMaximo || altura > ladoMaximo) throw ResponseStatusException(
                    HttpStatusCode.valueOf(413), "A imagem excede ${ladoMaximo} x ${ladoMaximo} pixels")
                leitor.addIIOReadWarningListener { _, aviso ->
                    if (aviso.contains("premature end", ignoreCase = true)) truncada = true
                }
                leitor.read(0)
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (e: Exception) {
            throw corrompida()
        } finally {
            leitor.dispose()
        }
        if (truncada) throw corrompida()
    }

    /** Cria ou substitui a imagem do dono. O chamador deve estar numa transação que serialize o dono. */
    @Transactional
    fun salvar(condominio: Condominio?, tipo: TipoDonoImagem, donoId: Long, dados: ByteArray): Salva {
        val formato = validar(dados)
        val hash = MessageDigest.getInstance("SHA-256").digest(dados).joinToString("") { "%02x".format(it) }
        val atual = imagens.findByTipoDonoAndDonoId(tipo, donoId)
        if (atual == null) {
            return Salva(imagens.saveAndFlush(ImagemArmazenada(
                condominio = condominio, tipoDono = tipo, donoId = donoId, contentType = formato,
                tamanho = dados.size, sha256 = hash, dados = dados
            )), true)
        }
        atual.contentType = formato
        atual.tamanho = dados.size
        atual.sha256 = hash
        atual.dados = dados
        atual.atualizadaEm = Instant.now()
        return Salva(imagens.saveAndFlush(atual), false)
    }

    /** @return `true` se havia imagem. */
    @Transactional
    fun remover(cid: Long, tipo: TipoDonoImagem, donoId: Long): Boolean {
        val atual = imagens.findByCondominioIdAndTipoDonoAndDonoId(cid, tipo, donoId) ?: return false
        imagens.delete(atual)
        imagens.flush()
        return true
    }

    private fun corrompida() =
        ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "A imagem está corrompida ou incompleta")

    private fun grande() = ResponseStatusException(
        HttpStatusCode.valueOf(413), "A imagem excede o limite de ${tamanhoMaximo / 1024} KB")

    private companion object {
        val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
