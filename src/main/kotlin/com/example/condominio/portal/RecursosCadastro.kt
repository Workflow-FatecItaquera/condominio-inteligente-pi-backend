package com.example.condominio.portal

import com.example.condominio.dto.ApartamentoDTORequest
import com.example.condominio.dto.AreaComumDTORequest
import com.example.condominio.dto.CondominioDTORequest
import com.example.condominio.mapper.ApartamentoMapper
import com.example.condominio.mapper.AreaComumMapper
import com.example.condominio.mapper.CondominioMapper
import com.example.condominio.model.Apartamento
import com.example.condominio.model.AreaComum
import com.example.condominio.model.Condominio
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.security.Permissao.ADMINISTRAR_CONDOMINIO
import com.example.condominio.security.Permissao.GERENCIAR_AREAS
import com.example.condominio.security.Permissao.GERENCIAR_UNIDADES
import com.example.condominio.security.naoEncontrado
import com.example.condominio.service.*
import org.springframework.stereotype.Component

fun situacaoDoCondominio(condominio: Condominio) = when {
    !condominio.active -> "Arquivado"
    condominio.statusVerificacao == StatusVerificacao.PENDENTE -> "Aguardando verificação"
    condominio.statusVerificacao == StatusVerificacao.VERIFICADO -> "Verificado"
    condominio.statusVerificacao == StatusVerificacao.REJEITADO -> "Recusado"
    else -> "Suspenso"
}

@Component
class RecursoCondominios(
    private val service: CondominioService,
    private val mapper: CondominioMapper,
    private val validador: ValidadorPortal,
    private val autorizacao: AutorizacaoCondominioService
) : RecursoPortal {
    override val id = "condominios"
    override val ordem = 10

    private val campos = listOf(
        CampoPortal("nome"), CampoPortal("cnpj"), CampoPortal("rua"), CampoPortal("numero", tipo = "Int"),
        CampoPortal("bairro"), CampoPortal("cidade"), CampoPortal("uf", false), CampoPortal("cep", false),
        CampoPortal("descricao", false)
    )

    // Qualquer conta pode cadastrar um condomínio, que nasce pendente de verificação.
    override fun menu(contexto: ContextoMenu) =
        ItemMenu(id, "Condomínios", "building", true, campos, editar = contexto.eh(SINDICO), excluir = contexto.admin)

    private fun registro(c: Condominio): RegistroPortal {
        val cid = requireNotNull(c.id)
        return RegistroPortal(
            cid, c.nome, situacaoDoCondominio(c),
            campos = linkedMapOf(
                "nome" to c.nome, "cnpj" to c.cnpj, "rua" to c.rua, "numero" to c.numero, "bairro" to c.bairro,
                "cidade" to c.cidade, "uf" to c.uf, "cep" to c.cep, "descricao" to c.descricao
            ),
            acoes = if (c.statusVerificacao == StatusVerificacao.PENDENTE && autorizacao.ehAdminPlataforma()) {
                listOf("aprovar", "recusar")
            } else emptyList(),
            podeEditar = autorizacao.pode(cid, ADMINISTRAR_CONDOMINIO),
            podeExcluir = autorizacao.ehAdminPlataforma()
        )
    }

    override fun listar() = service.lerTodos().sortedBy { it.nome }.map(::registro)

    override fun detalhar(id: Long) = service.lerPorId(id)?.takeIf { it.active }?.let(::registro)

    private fun requisicao(dados: DadosPortal, atual: Condominio?) = validador.validar(
        CondominioDTORequest(
            nome = dados.obrigatorio("nome"), rua = dados.obrigatorio("rua"), numero = dados.inteiro("numero"),
            bairro = dados.obrigatorio("bairro"), cidade = dados.obrigatorio("cidade"),
            cnpj = dados.digitos("cnpj").orEmpty(), foto = atual?.foto, active = atual?.active ?: true,
            cep = dados.digitos("cep")?.ifEmpty { null }, uf = dados.texto("uf")?.uppercase(),
            complemento = dados.texto("complemento"), descricao = dados.texto("descricao"),
            telefoneContato = dados.texto("telefoneContato"), emailContato = dados.texto("emailContato")
        )
    )

    override fun criar(dados: DadosPortal): Long =
        requireNotNull(service.cadastrar(mapper.toModel(requisicao(dados, null))).id)

    override fun atualizar(id: Long, dados: DadosPortal) {
        val atual = service.lerPorId(id) ?: throw naoEncontrado()
        if (!service.atualizar(id, mapper.toModel(requisicao(dados, atual)))) throw naoEncontrado()
    }

    override fun excluir(id: Long) {
        if (!service.apagar(id)) throw naoEncontrado()
    }

    override fun agir(id: Long, operacao: String, dados: DadosPortal) {
        when (operacao) {
            "aprovar" -> service.verificar(id, true)
            "recusar" -> service.verificar(id, false)
            else -> throw operacaoIndisponivel()
        }
    }
}

@Component
class RecursoApartamentos(
    private val service: ApartamentoService,
    private val mapper: ApartamentoMapper,
    private val validador: ValidadorPortal,
    private val autorizacao: AutorizacaoCondominioService
) : RecursoPortal {
    override val id = "apartamentos"
    override val ordem = 20

    private val campos = listOf(
        CampoPortal("condominioId", tipo = "Long", referencia = "condominios"), CampoPortal("bloco"),
        CampoPortal("numero", tipo = "Int"), CampoPortal("andar"), CampoPortal("interfone", false)
    )

    override fun menu(contexto: ContextoMenu) =
        if (!contexto.participa) null
        else ItemMenu(id, "Unidades", "home", contexto.eh(SINDICO), campos, contexto.eh(SINDICO), contexto.eh(SINDICO))

    private fun registro(a: Apartamento): RegistroPortal {
        val cid = requireNotNull(a.condominio.id)
        val gerencia = autorizacao.pode(cid, GERENCIAR_UNIDADES)
        return RegistroPortal(
            requireNotNull(a.id), nomeDaUnidade(a),
            campos = linkedMapOf(
                "condominioId" to cid, "bloco" to a.bloco, "numero" to a.numero, "andar" to a.andar, "interfone" to a.interfone
            ),
            referencias = mapOf("condominioId" to a.condominio.nome),
            podeEditar = gerencia, podeExcluir = gerencia, condominioId = cid
        )
    }

    override fun listar() = service.lerTodos().sortedWith(compareBy({ it.condominio.nome }, { it.bloco }, { it.numero })).map(::registro)

    override fun detalhar(id: Long) = service.lerPorId(id)?.let(::registro)

    private fun modelo(dados: DadosPortal) = mapper.toModel(
        validador.validar(
            ApartamentoDTORequest(
                condominioId = dados.numeroObrigatorio("condominioId"), bloco = dados.obrigatorio("bloco"),
                numero = dados.inteiro("numero"), andar = dados.obrigatorio("andar"), interfone = dados.texto("interfone").orEmpty()
            )
        )
    )

    override fun criar(dados: DadosPortal): Long = requireNotNull(service.cadastrar(modelo(dados)).id)

    override fun atualizar(id: Long, dados: DadosPortal) {
        if (!service.atualizar(id, modelo(dados))) throw naoEncontrado()
    }

    override fun excluir(id: Long) {
        if (!service.apagar(id)) throw naoEncontrado()
    }
}

@Component
class RecursoAreasComuns(
    private val service: AreaComumService,
    private val mapper: AreaComumMapper,
    private val validador: ValidadorPortal,
    private val autorizacao: AutorizacaoCondominioService
) : RecursoPortal {
    override val id = "areascomuns"
    override val ordem = 60

    private val campos = listOf(
        CampoPortal("condominioId", tipo = "Long", referencia = "condominios"), CampoPortal("nome"),
        CampoPortal("tipo"), CampoPortal("capacidade", tipo = "Int")
    )

    override fun menu(contexto: ContextoMenu) =
        if (!contexto.participa) null
        else ItemMenu(id, "Áreas comuns", "sun", contexto.eh(SINDICO), campos, contexto.eh(SINDICO), contexto.eh(SINDICO))

    private fun registro(a: AreaComum): RegistroPortal {
        val cid = requireNotNull(a.condominio.id)
        val gerencia = autorizacao.pode(cid, GERENCIAR_AREAS)
        return RegistroPortal(
            requireNotNull(a.id), a.nome, "Ativa",
            campos = linkedMapOf("condominioId" to cid, "nome" to a.nome, "tipo" to a.tipo, "capacidade" to a.capacidade),
            referencias = mapOf("condominioId" to a.condominio.nome),
            podeEditar = gerencia, podeExcluir = gerencia, condominioId = cid
        )
    }

    override fun listar() = service.lerTodos().sortedBy { it.nome }.map(::registro)

    override fun detalhar(id: Long) = service.lerPorId(id)?.let(::registro)

    private fun modelo(dados: DadosPortal, atual: AreaComum?) = mapper.toModel(
        validador.validar(
            AreaComumDTORequest(
                condominioId = dados.numeroObrigatorio("condominioId"), nome = dados.obrigatorio("nome"),
                tipo = dados.obrigatorio("tipo"), capacidade = dados.inteiro("capacidade"), foto = atual?.foto
            )
        )
    )

    override fun criar(dados: DadosPortal): Long = requireNotNull(service.cadastrar(modelo(dados, null)).id)

    override fun atualizar(id: Long, dados: DadosPortal) {
        val atual = service.lerPorId(id) ?: throw naoEncontrado()
        if (!service.atualizar(id, modelo(dados, atual))) throw naoEncontrado()
    }

    override fun excluir(id: Long) {
        if (!service.apagar(id)) throw naoEncontrado()
    }
}
