package com.example.condominio.service

import com.example.condominio.dto.CampoMenuDTOResponse
import com.example.condominio.dto.ItemMenuDTOResponse
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.model.TipoOcupacao
import com.example.condominio.model.VisibilidadeOcorrencia
import org.springframework.stereotype.Service

/** Menu do portal. É só apresentação: cada operação é autorizada de novo no serviço correspondente. */
@Service
class MenuService(private val autorizacao: AutorizacaoCondominioService) {

    private val campoCondominio = CampoMenuDTOResponse("condominioId", tipo = "Long", referencia = "condominios")

    private val camposDoCondominio = listOf(
        CampoMenuDTOResponse("nome"), CampoMenuDTOResponse("cnpj"), CampoMenuDTOResponse("rua"),
        CampoMenuDTOResponse("numero", tipo = "Int"), CampoMenuDTOResponse("bairro"), CampoMenuDTOResponse("cidade"),
        CampoMenuDTOResponse("uf", false), CampoMenuDTOResponse("cep", false), CampoMenuDTOResponse("descricao", false)
    )

    private val camposDaUnidade = listOf(
        campoCondominio, CampoMenuDTOResponse("bloco"), CampoMenuDTOResponse("numero", tipo = "Int"),
        CampoMenuDTOResponse("andar"), CampoMenuDTOResponse("interfone", false)
    )

    private val camposDaOcupacao = listOf(
        CampoMenuDTOResponse("vinculoId", tipo = "Long", referencia = "membros"),
        CampoMenuDTOResponse("apartamentoId", tipo = "Long", referencia = "apartamentos"),
        CampoMenuDTOResponse("tipo", opcoes = TipoOcupacao.entries.map { it.name }),
        CampoMenuDTOResponse("responsavelFinanceiro", false, opcoes = listOf("true", "false"))
    )

    private val camposDaArea = listOf(
        campoCondominio, CampoMenuDTOResponse("nome"), CampoMenuDTOResponse("tipo"),
        CampoMenuDTOResponse("capacidade", tipo = "Int")
    )

    private val camposDaOcorrencia = listOf(
        campoCondominio, CampoMenuDTOResponse("categoria"), CampoMenuDTOResponse("descricao"),
        CampoMenuDTOResponse("visibilidade", false, opcoes = VisibilidadeOcorrencia.entries.map { it.name })
    )

    private val camposDaEncomenda = listOf(
        CampoMenuDTOResponse("apartamentoId", tipo = "Long", referencia = "apartamentos"),
        CampoMenuDTOResponse("codigo"), CampoMenuDTOResponse("descricao"),
        CampoMenuDTOResponse("recebidaEm", false, "LocalDateTime")
    )

    fun montar(condominioId: Long?, perfil: String?): List<ItemMenuDTOResponse> {
        val contaAdmin = autorizacao.ehAdminPlataforma()
        val papeisDaConta = condominioId?.let(autorizacao::papeis).orEmpty()
        // O perfil escolhido na tela só pode reduzir o que a conta já tem.
        val escolhido = PapelCondominio.entries.find { it.name == perfil }?.takeIf { it in papeisDaConta }
        val papeis = if (escolhido != null) setOf(escolhido) else papeisDaConta
        val admin = escolhido == null && contaAdmin

        fun eh(vararg aceitos: PapelCondominio) = admin || aceitos.any { it in papeis }
        val participa = admin || papeis.isNotEmpty()
        // Dados de visitantes exigem vínculo: o administrador da plataforma não os acessa.
        val acessaVisitas = !contaAdmin && papeis.isNotEmpty()

        fun cadastro(id: String, titulo: String, icone: String, grava: Boolean) =
            ItemMenuDTOResponse(id, titulo, icone, criar = grava, editar = grava, excluir = grava)

        return listOfNotNull(
            // Qualquer conta pode cadastrar um condomínio, que nasce pendente de verificação.
            ItemMenuDTOResponse("condominios", "Condomínios", "building", true, camposDoCondominio, eh(SINDICO), admin),
            ItemMenuDTOResponse("apartamentos", "Unidades", "home", eh(SINDICO), camposDaUnidade, eh(SINDICO), eh(SINDICO))
                .takeIf { participa },
            ItemMenuDTOResponse("usuarios", "Usuários", "person", criar = admin, editar = eh(SINDICO), excluir = admin)
                .takeIf { eh(PORTARIA, SINDICO) },
            ItemMenuDTOResponse("membros", "Membros", "person").takeIf { eh(SINDICO, PORTARIA) },
            ItemMenuDTOResponse("ocupacoes", "Moradores por unidade", "home", true, camposDaOcupacao).takeIf { eh(SINDICO) },
            ItemMenuDTOResponse("vinculos", "Pedidos de acesso", "link", true),
            ItemMenuDTOResponse("areascomuns", "Áreas comuns", "sun", eh(SINDICO), camposDaArea, eh(SINDICO), eh(SINDICO))
                .takeIf { participa },
            cadastro("reservas", "Reservas", "cal", eh(MORADOR, SINDICO)).takeIf { participa },
            // Só papéis locais: o administrador global não opera ocorrências sem vínculo.
            ItemMenuDTOResponse("ocorrencias", "Ocorrências", "flag", true, camposDaOcorrencia, true, true)
                .takeIf { papeis.isNotEmpty() },
            ItemMenuDTOResponse("visitantes", "Visitantes", "pass", criar = true, editar = true, excluir = true)
                .takeIf { acessaVisitas },
            ItemMenuDTOResponse(
                "visitas", if (eh(PORTARIA, SINDICO)) "Visitas e acessos" else "Minhas visitas", "clock", criar = true
            ).takeIf { acessaVisitas },
            ItemMenuDTOResponse("encomendas", "Encomendas", "box", eh(PORTARIA), camposDaEncomenda, eh(PORTARIA), admin)
                .takeIf { participa },
            cadastro("cobrancas", "Cobranças", "wallet", eh(SINDICO)).takeIf { eh(MORADOR, SINDICO) },
            cadastro("pagamentos", "Pagamentos registrados", "wallet", true).takeIf { eh(SINDICO) },
            cadastro("despesas", "Despesas", "chart", true).takeIf { eh(SINDICO) }
        )
    }
}
