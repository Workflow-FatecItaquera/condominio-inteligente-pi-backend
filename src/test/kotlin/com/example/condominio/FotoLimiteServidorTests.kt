package com.example.condominio

import com.example.condominio.model.PapelCondominio
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import javax.imageio.ImageIO

/** Limites de multipart do contêiner, que só existem num servidor de verdade. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:fotoservidor;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "app.mqtt.enabled=false"
])
class FotoLimiteServidorTests : ApoioDeTeste() {

    private val cliente = HttpClient.newHttpClient()

    private fun enviar(caminho: String, quem: Pessoa, bytes: ByteArray): HttpResponse<String> {
        val divisa = "limite-de-teste"
        val corpo = ByteArrayOutputStream().apply {
            write("--$divisa\r\nContent-Disposition: form-data; name=\"arquivo\"; filename=\"foto.jpg\"\r\n".toByteArray())
            write("Content-Type: image/jpeg\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$divisa--\r\n".toByteArray())
        }.toByteArray()
        val pedido = HttpRequest.newBuilder(URI.create("http://localhost:$porta$caminho"))
            .header("Content-Type", "multipart/form-data; boundary=$divisa")
            .header("Authorization", "Bearer ${quem.token}")
            .POST(HttpRequest.BodyPublishers.ofByteArray(corpo))
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString())
    }

    @Test
    fun `servidor real aceita ate 10 MB e responde 413 com mensagem acima disso`() {
        val onde = condominio("Foto Servidor", "43000000000103")
        val porteiro = membro("porteiro-f", onde, PapelCondominio.PORTARIA)
        val id = criado("/api/condominios/${onde.id}/visitantes", porteiro,
            """{"nome":"Visitante grande","documento":"99887766"}""")
        val rota = "/api/condominios/${onde.id}/visitantes/$id/foto"
        val saida = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "jpeg", saida)
        val limite = saida.toByteArray().copyOf(10_485_760)

        for (tamanho in listOf(10_485_761, 10_900_000)) {
            val recusado = enviar(rota, porteiro, limite.copyOf(tamanho))
            assertEquals(413, recusado.statusCode(), recusado.body())
            assert(recusado.body().contains("mensagem")) { recusado.body() }
        }
        assertEquals(201, enviar(rota, porteiro, limite).statusCode())

        val baixado = cliente.send(
            HttpRequest.newBuilder(URI.create("http://localhost:$porta$rota"))
                .header("Authorization", "Bearer ${porteiro.token}").build(),
            HttpResponse.BodyHandlers.ofByteArray()
        )
        assertArrayEquals(limite, baixado.body())
    }
}
