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
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.Instant
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageInputStream
import javax.imageio.stream.MemoryCacheImageOutputStream

/**
 * Armazenamento genérico de imagens no MySQL. Não decide permissão: quem chama já autorizou e
 * garantiu que o dono pertence ao condomínio informado.
 */
@Service
@Transactional(readOnly = true)
class ImagemService(
    private val imagens: ImagemArmazenadaRepository,
    @Value("\${app.imagens.tamanho-maximo-bytes:10485760}") private val tamanhoMaximo: Long,
    @Value("\${app.imagens.lado-maximo-pixels:10000}") private val ladoMaximo: Int
) {
    class Salva(val imagem: ImagemArmazenada, val criada: Boolean)

    fun buscar(cid: Long, tipo: TipoDonoImagem, donoId: Long): ImagemArmazenada? =
        imagens.findByCondominioIdAndTipoDonoAndDonoId(cid, tipo, donoId)

    fun buscarPessoal(tipo: TipoDonoImagem, donoId: Long): ImagemArmazenada? =
        imagens.findByTipoDonoAndDonoId(tipo, donoId)?.takeIf { it.condominio == null }

    @Transactional
    fun removerPessoal(tipo: TipoDonoImagem, donoId: Long): Boolean {
        val atual = buscarPessoal(tipo, donoId) ?: return false
        imagens.delete(atual)
        imagens.flush()
        return true
    }

    fun exigirTamanho(tamanho: Long) {
        if (tamanho <= 0) throw requisicaoInvalida("Arquivo vazio")
        if (tamanho > tamanhoMaximo) throw grande()
    }

    fun validar(dados: ByteArray): String = conferir(dados).first

    private fun conferir(dados: ByteArray): Pair<String, BufferedImage> {
        exigirTamanho(dados.size.toLong())
        val formato = detectarFormato(dados)
        return formato to decodificar(dados, formato)
    }

    private fun detectarFormato(dados: ByteArray): String {
        return when {
            dados.size >= 3 && dados[0] == 0xFF.toByte() && dados[1] == 0xD8.toByte() && dados[2] == 0xFF.toByte() ->
                "image/jpeg"
            dados.size >= PNG.size && PNG.indices.all { dados[it] == PNG[it] } -> "image/png"
            else -> throw ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Envie uma imagem JPEG ou PNG")
        }
    }

    /** As dimensões são lidas do cabeçalho antes de reservar memória para os pixels. */
    private fun decodificar(dados: ByteArray, formato: String): BufferedImage {
        val leitor = ImageIO.getImageReadersByMIMEType(formato).next()
        // O leitor de JPEG não lança erro em arquivo cortado: apenas avisa.
        var truncada = false
        val pixels: BufferedImage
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
                pixels = leitor.read(0)
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (e: Exception) {
            throw corrompida()
        } finally {
            leitor.dispose()
        }
        if (truncada) throw corrompida()
        return pixels
    }

    private fun ajustar(dados: ByteArray, formato: String, pixels: BufferedImage): ByteArray {
        val orientacao = if (formato == JPEG) orientacaoExif(dados) else 1
        val maiorLado = maxOf(pixels.width, pixels.height)
        if (orientacao == 1 && maiorLado <= LADO_ARMAZENADO) return dados
        var lado = minOf(maiorLado, LADO_ARMAZENADO)
        while (lado > 0) {
            val bytes = codificar(redesenhar(pixels, orientacao, lado, formato), formato)
            if (bytes.size <= tamanhoMaximo) return bytes
            lado = lado * 3 / 4
        }
        throw grande()
    }

    private fun redesenhar(pixels: BufferedImage, orientacao: Int, lado: Int, formato: String): BufferedImage {
        val escala = lado.toDouble() / maxOf(pixels.width, pixels.height)
        val largura = maxOf(1, (pixels.width * escala).toInt())
        val altura = maxOf(1, (pixels.height * escala).toInt())
        val deitada = orientacao >= 5
        val tipo = if (formato == PNG_MIME && pixels.colorModel.hasAlpha()) BufferedImage.TYPE_INT_ARGB
        else BufferedImage.TYPE_INT_RGB
        val saida = BufferedImage(if (deitada) altura else largura, if (deitada) largura else altura, tipo)
        val w = largura.toDouble()
        val h = altura.toDouble()
        val giro = when (orientacao) {
            2 -> AffineTransform(-1.0, 0.0, 0.0, 1.0, w, 0.0)
            3 -> AffineTransform(-1.0, 0.0, 0.0, -1.0, w, h)
            4 -> AffineTransform(1.0, 0.0, 0.0, -1.0, 0.0, h)
            5 -> AffineTransform(0.0, 1.0, 1.0, 0.0, 0.0, 0.0)
            6 -> AffineTransform(0.0, 1.0, -1.0, 0.0, h, 0.0)
            7 -> AffineTransform(0.0, -1.0, -1.0, 0.0, h, w)
            8 -> AffineTransform(0.0, -1.0, 1.0, 0.0, 0.0, w)
            else -> AffineTransform()
        }
        val desenho = saida.createGraphics()
        try {
            desenho.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            desenho.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            desenho.transform(giro)
            desenho.drawImage(pixels, 0, 0, largura, altura, null)
        } finally {
            desenho.dispose()
        }
        return saida
    }

    private fun codificar(imagem: BufferedImage, formato: String): ByteArray {
        val saida = ByteArrayOutputStream()
        val escritor = ImageIO.getImageWritersByMIMEType(formato).next()
        try {
            MemoryCacheImageOutputStream(saida).use { fluxo ->
                escritor.output = fluxo
                val parametros = escritor.defaultWriteParam
                if (formato == JPEG) {
                    parametros.compressionMode = ImageWriteParam.MODE_EXPLICIT
                    parametros.compressionQuality = QUALIDADE_JPEG
                }
                escritor.write(null, IIOImage(imagem, null, null), parametros)
            }
        } finally {
            escritor.dispose()
        }
        return saida.toByteArray()
    }

    private fun orientacaoExif(dados: ByteArray): Int = runCatching {
        fun byte(i: Int) = dados[i].toInt() and 0xFF
        var posicao = 2
        while (posicao + 4 <= dados.size && byte(posicao) == 0xFF) {
            val marca = byte(posicao + 1)
            if (marca == 0xDA || marca == 0xD9) break
            val tamanho = (byte(posicao + 2) shl 8) or byte(posicao + 3)
            if (marca == 0xE1 && String(dados, posicao + 4, 4, Charsets.US_ASCII) == "Exif") {
                val base = posicao + 10
                val grandeEndian = byte(base) == 'M'.code
                fun curto(i: Int) = if (grandeEndian) (byte(i) shl 8) or byte(i + 1) else (byte(i + 1) shl 8) or byte(i)
                fun longo(i: Int) = if (grandeEndian) (curto(i) shl 16) or curto(i + 2) else (curto(i + 2) shl 16) or curto(i)
                val diretorio = base + longo(base + 4)
                for (n in 0 until curto(diretorio)) {
                    val entrada = diretorio + 2 + 12 * n
                    if (curto(entrada) == 0x0112) return@runCatching curto(entrada + 8).takeIf { it in 1..8 } ?: 1
                }
                break
            }
            posicao += 2 + tamanho
        }
        1
    }.getOrDefault(1)

    /** Cria ou substitui a imagem do dono. O chamador deve estar numa transação que serialize o dono. */
    @Transactional
    fun salvar(condominio: Condominio?, tipo: TipoDonoImagem, donoId: Long, recebidos: ByteArray): Salva {
        val (formato, pixels) = conferir(recebidos)
        val dados = ajustar(recebidos, formato, pixels)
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
        HttpStatusCode.valueOf(413), "A imagem excede o limite de ${tamanhoPorExtenso(tamanhoMaximo)}")

    private fun tamanhoPorExtenso(bytes: Long) =
        if (bytes >= MEGA && bytes % MEGA == 0L) "${bytes / MEGA} MB" else "${bytes / 1024} KB"

    private companion object {
        const val JPEG = "image/jpeg"
        const val PNG_MIME = "image/png"
        const val MEGA = 1024L * 1024
        const val LADO_ARMAZENADO = 4096
        const val QUALIDADE_JPEG = 0.92f
        val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
