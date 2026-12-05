# Projeto Integrador Final: Lume · Backend

**Grupo:** Workflow<br>
**Repositório (Front):** [condominio-inteligente-pi-frontend](https://github.com/Workflow-FatecItaquera/condominio-inteligente-pi-frontend) <br>
**Repositório (Back):** [condominio-inteligente-pi-backend](https://github.com/Workflow-FatecItaquera/condominio-inteligente-pi-backend)

**API REST** do Lume, plataforma de gestão condominial gratuita com automação modular (**Lume Access**). Uma mesma conta pode participar de vários condomínios, com papéis diferentes em cada um. A API cuida de condomínios, apartamentos, vínculos, visitantes e visitas, reservas de áreas comuns, encomendas, ocorrências, cobranças, pagamentos, despesas e dos equipamentos integrados por MQTT.

<br>

## **Tecnologias:** 

##### Linguagem
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=Kotlin&logoColor=white)

##### Framework e ecossistema
![SpringBoot](https://img.shields.io/badge/Spring_Boot_4-6DBF65?style=for-the-badge&logo=SpringBoot&logoColor=white)
![SpringData](https://img.shields.io/badge/Spring_Data_JPA-58A851?style=for-the-badge&logo=SpringBoot&logoColor=white)
![SpringSecurity](https://img.shields.io/badge/Spring_Security_%26_JWT-3d7a37?style=for-the-badge&logo=SpringSecurity&logoColor=white)

##### Banco de dados
![MySQL](https://img.shields.io/badge/MySQL-005D87?style=for-the-badge&logo=MySQL&logoColor=white)

##### Integração com hardware
![MQTT](https://img.shields.io/badge/MQTT-660066?style=for-the-badge&logo=mqtt&logoColor=white)

##### Build e hospedagem
![Gradle](https://img.shields.io/badge/Gradle-002E38?style=for-the-badge&logo=Gradle&logoColor=white)
![AlwaysData](https://img.shields.io/badge/AlwaysData-E0538E?style=for-the-badge&logo=AlwaysData&logoColor=white)

<br>

## Arquitetura do projeto

### Backend

O backend utiliza uma arquitetura em camadas, organizada dentro de `src/main/kotlin/com/example/condominio`:

- **`model`** — entidades persistidas no banco de dados por meio do JPA.
- **`repository`** — interfaces de acesso aos dados utilizando Spring Data JPA.
- **`service`** — regras de negócio e operações de CRUD, incluindo o listener e o envio MQTT.
- **`dto`** — objetos utilizados na entrada e na saída de dados da API.
- **`mapper`** — conversão entre entidades e DTOs.
- **`controller`** — endpoints REST e tratamento das requisições HTTP.
- **`security`** — autenticação, geração e validação de JWT e autorização por condomínio.
- **`config`** — configuração do Swagger/OpenAPI, da web e do banco.
- **`src/main/resources`** — configurações da aplicação e do banco de dados.
- **`src/test`** — testes automatizados e configurações exclusivas do ambiente de teste.

### Entidades

| Grupo | Entidades |
| --- | --- |
| Cadastros | `Usuario`, `Condominio`, `Apartamento`, `AreaComum`, `Visitante` |
| Gestão condominial | `Reserva`, `Encomenda`, `Ocorrencia`, `Visita` |
| Financeiro | `CobrancaCondominial`, `PagamentoRegistrado`, `Despesa` |
| Participação | `VinculoCondominio`, `VinculoPapel`, `VinculoApartamento`, `SolicitacaoIngresso` |
| Lume Access | `ProdutoIoT`, `Dispositivo`, `AtivacaoDispositivo`, `LogMovimento`, `ComandoDispositivo` |
| Fotografias | `ImagemArmazenada` |

### Frontend

O frontend é desenvolvido em um [repositório separado](https://github.com/Workflow-FatecItaquera/condominio-inteligente-pi-frontend), utilizando Kotlin Multiplatform e Compose Multiplatform para Android, Desktop e Web. A criação inicial do repositório ficou sob responsabilidade de Lucas Retanero.

<br>

## Instalação e execução

### Pré-requisitos:
- Ter uma cópia do repositório https://github.com/Workflow-FatecItaquera/condominio-inteligente-pi-backend.git ou o arquivo `Lume-backend.zip` extraído.

```sh
git clone https://github.com/Workflow-FatecItaquera/condominio-inteligente-pi-backend.git
```

Além disso:

- Ter o **JDK 17** instalado (conferir com `java -version` em CMD). Outras versões fazem o Gradle falhar na hora de achar o Java.
- Ter um banco **MariaDB/MySQL na Alwaysdata** com o esquema do projeto já criado. Não é preciso instalar MySQL no computador. Os dados de acesso ao banco do grupo são enviados à parte, por canal privado.
- Ter acesso à internet (banco e broker MQTT).

> Recomendável: usar o **Swagger** da própria API ou o **Postman** para testar as rotas.

<br>

### Configuração

Tudo fica em `src/main/resources/application.properties`. No `Lume-backend.zip` o arquivo já vem com os campos privados vazios; em um clone do Git, copie `application.properties.example`, na mesma pasta, com esse nome. Preencha:

| Propriedade | O que informar |
| --- | --- |
| `spring.datasource.url` | host da Alwaysdata e nome do banco (mantenha `sslMode=VERIFY_IDENTITY`) |
| `spring.datasource.username` e `spring.datasource.password` | usuário e senha do banco |
| `app.jwt.secret` | chave aleatória com 32 caracteres ou mais |

Os demais valores já vêm preenchidos: porta `8080`, Hibernate em `validate` (a aplicação confere o esquema e não o altera), validade do token (`app.jwt.expiration`, 24 h), MQTT e fotografias (até **10 MB** e 10.000 pixels por lado; imagens maiores que 4.096 pixels são reduzidas pelo servidor).

> O `application.properties` tem senhas e **não deve ser enviado ao GitHub**. Só o arquivo `.example` vai para o repositório.

Um banco criado antes do cadastro sem CPF precisa deste ajuste, uma única vez (não altera linhas; o banco do projeto já foi ajustado):

```sql
ALTER TABLE usuarios MODIFY cpf varchar(11) NULL;
```

<br>

### Como executar:

1. No IntelliJ, abra a pasta que contém `settings.gradle.kts`, selecione o JDK 17 e execute a função `main` de `CondominioApplication.kt`. Pelo terminal, na raiz do backend:

```sh
.\gradlew.bat bootRun
```

2. Aguarde as linhas `Started CondominioApplicationKt` (o servidor subiu e o esquema do banco foi conferido) e `Listener MQTT inscrito em condominio/+/eventos`.

3. A API fica em `http://localhost:8080` e o Swagger em `http://localhost:8080/swagger-ui.html`.

4. Para conferir a conexão com o banco, crie uma conta e faça o login pelo Swagger (veja **Como Testar**). Se aparecer `Communications link failure` ou `Access denied` no console, revise os dados do banco.

A aplicação sempre usa o banco informado no `application.properties`; não há banco alternativo para executá-la.

Para executar os testes automatizados (usam H2 em memória e broker local apenas durante o teste, sem tocar na Alwaysdata nem no broker público):

```sh
.\gradlew.bat test
```

<br>

## Arduino e MQTT (Lume Access)

| Item | Valor |
| --- | --- |
| Broker | `tcp://broker.hivemq.com:1883`, sem usuário, senha ou certificado |
| Eventos (equipamento → servidor) | `condominio/{identificador}/eventos` |
| Comandos (servidor → equipamento) | `condominio/{identificador}/comandos` |
| Abertura de demonstração | `{"command":"OPEN"}` |
| ESP32 físico | `condominio-esp32-01` |
| ESP32 simulado (Wokwi) | `condominio-esp32-wk` |

Evento publicado pelo firmware:

```json
{"deviceId":"condominio-esp32-01","eventType":"MOTION_DETECTED","sensor":"PIR","macAddress":"AA:BB:CC:DD:EE:FF","ipAddress":"192.168.0.10","timestamp":"2026-12-04T08:15:30","cameraTriggered":true}
```

O identificador é a constante `ID_DISPOSITIVO` do firmware. O síndico associa o equipamento ao condomínio em **Equipamentos**; a movimentação passa a aparecer na central de portaria desse condomínio e fica gravada no banco. No firmware, altere somente o nome e a senha do Wi-Fi (`REDE_WIFI` e `SENHA_WIFI`).

Ao pedir a abertura, o aplicativo informa apenas que o broker aceitou o comando; o equipamento não confirma a abertura física. O broker é público: use somente dados fictícios e o LED do protótipo, sem ligar fechadura, portão ou outro atuador real. Não deixe dois backends ligados ao mesmo banco, pois cada um grava o mesmo evento.

<br>

## Como contribuir

### Como desenvolver:

1. Após abrir o repositório, crie uma nova branch a partir da `main`. É nessa branch que você irá trabalhar na feature a ser desenvolvida.

- PADRÃO: NOME/o-que-fez.
- Ex: KEVYN/dashboard

utilize o código:
```sh
git checkout -b SUA/branch
```

<br>

2. Após terminar a implementação dentro de sua branch, verifique antes se não há mudanças posteriores na branch `main`:

```sh
git checkout main
git pull origin main
git checkout SUA/branch
git merge main
```

<br>

3. Faça o commit da sua branch, depois envie-a para o repositório remoto no github.
```sh
git add .
git commit -m "Comentário identificador"
git push origin SUA/branch
```

<br>

4. Quando seu trabalho estiver completamente finalizado e você for trabalhar em outra feature, solicite o pull request da sua branch.

> Após a avaliação e aprovação da sua branch, o conteúdo dela será incluído na branch `main` e a branch será excluída.

<br>

### Como Testar:

Todas as rotas `/api/...` exigem um token JWT. Apenas as rotas `/auth/**` e o Swagger são abertos.

1. **Criar uma conta**

- `POST http://localhost:8080/auth/register`

```json
{
  "nome": "Maria Silva",
  "email": "maria@exemplo.com",
  "senha": "senha123"
}
```

`cpf` (11 dígitos) e `telefone` são opcionais. A conta nasce sem condomínio.

<br>

2. **Fazer login**

- `POST http://localhost:8080/auth/login`

```json
{
  "email": "maria@exemplo.com",
  "senha": "senha123"
}
```

A resposta é o token JWT.

<br>

3. **Usar o token:**

No Swagger, clique em **Authorize** e cole o token. No Postman, abra **Authorization** > **Bearer Token**; o mais prático é colocar o token na **Collection** e deixar as requisições em *Inherit auth from parent*.

<br>

4. **Participar de um condomínio**

- Cadastrar um condomínio (`POST /api/condominios`) torna a conta **síndica** dele.
- Para entrar em um condomínio existente, busque em `GET /api/condominios/busca` e envie o pedido de ingresso (`POST /api/portal/vinculos`, também pelo aplicativo). O síndico aprova ou recusa.
- Nos CRUDs `/api/{recurso}`, envie o cabeçalho `X-Condominio` com o ID do condomínio em uso.

<br>

> Papéis (valem **por condomínio**) <br><br>
**`MORADOR`** | Reserva áreas comuns, cadastra visitantes e visitas, abre ocorrências, acompanha encomendas e consulta cobranças.<br><br>
**`PORTARIA`** | Registra encomendas, controla visitas e entradas, acompanha a central de portaria e pede a abertura.
<br><br>
**`SÍNDICO`** | Gerencia membros, apartamentos, áreas comuns, reservas, ocorrências, equipamentos e finanças.

O papel e o condomínio saem do vínculo gravado no banco, nunca do corpo da requisição. Não há administrador global: nenhum papel dá acesso a condomínios sem vínculo.

<br>

### Principais rotas

**CRUDs** — seguem o padrão `GET` (listagem), `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}` e uma consulta em `GET /busca/{parametro}`:

| Área | Rotas |
| --- | --- |
| Condomínios e usuários | `/api/usuarios`, `/api/condominios`, `/api/apartamentos` |
| Gestão condominial | `/api/areascomuns`, `/api/reservas`, `/api/encomendas`, `/api/ocorrencias` |
| Financeiro | `/api/cobrancas`, `/api/pagamentos`, `/api/despesas` |
| Visitantes | `/api/condominios/{cid}/visitantes` (sem a rota de busca) |

**Conta, vínculos e portal**

- `/auth/login` e `/auth/register`
- `/api/usuarios/me` e `/api/usuarios/me/senha`
- `/api/menu`, `/api/indicadores`, `/api/aprovacoes`
- `/api/portal/{recurso}` e `/api/portal/{recurso}/{id}/acoes/{operacao}`

**Visitas, equipamentos e eventos** (sob `/api/condominios/{cid}`)

- `/visitas`, `/visitas/esperadas` e as ações `/autorizar`, `/entrada`, `/saida`, `/recusar`, `/cancelar`
- `/dispositivos`, `/dispositivos/{id}/status`, `/dispositivos/{id}/comandos`
- `/eventos-dispositivos`, `/dispositivos/{id}/eventos`, `/dispositivos/{id}/ultimo-movimento`

**Fotografias** (envio `multipart`, campo `arquivo`, até 10 MB, JPEG ou PNG)

- `/api/usuarios/me/foto`, `/api/condominios/{cid}/foto`
- `/api/condominios/{cid}/areascomuns/{id}/foto`, `/api/condominios/{cid}/visitantes/{id}/foto`

A lista completa, com exemplos, está no Swagger.

> Alguns recursos possuem dependências por chave estrangeira. Recomenda-se cadastrar primeiro o condomínio, seguido dos apartamentos e áreas comuns. Depois, podem ser cadastradas reservas, encomendas e cobranças e, por último, os pagamentos.

<br>

## Preparação para a entrega

Antes de compactar o backend, execute:

```sh
.\gradlew.bat clean
```

Depois, confirme que a pasta `build` foi removida e que ela não está presente no arquivo `.zip`. O arquivo do backend deve ser nomeado como `Lume-backend.zip` e não pode conter um `application.properties` com senhas.

<br>

## FAQ

- Erro: `Cannot find a Java installation ... languageVersion=17`: <br> • Verificar a instalação do JDK 17

- Erro: `Could not resolve placeholder 'app.jwt.secret'` ou falha ao gerar o token: <br> • Verificar a existência do `application.properties` e se possui as chaves `app.jwt.*`

- Erro: `Communications link failure` ou `Access denied`: <br> • Conferir host, banco, usuário e senha da Alwaysdata e a conexão com a internet

- Aviso `HHH100045` (coluna `RESERVED`) ao iniciar: <br> • É conhecido no MariaDB e não impede a execução

- Erro `Port 8080 was already in use`: <br> • Encerrar o outro backend em execução

- Erro `403` nas rotas `/api`: <br> • Verificar se o token está sendo enviado, se não expirou e se o vínculo no condomínio tem a permissão

- `Broker MQTT indisponível`: <br> • Verificar a internet ou bloqueio da porta 1883 na rede; o backend tenta de novo sozinho

<br>

## Equipe de desenvolvimento

Projeto desenvolvido pelo grupo **Workflow**:

| Integrante | GitHub | Entidades e cadastros | Áreas de responsabilidade |
| --- | --- | --- | --- |
| **Kevyn Cavalcanti** | [@Kevyn-Cavalcanti](https://github.com/Kevyn-Cavalcanti) | Usuário, Condomínio e Apartamento | ESP32, firmware, MQTT, dispositivos, registro de movimentação e IoT |
| **Trinitydevs** | [@trinitydevs](https://github.com/trinitydevs) | Visitante, Reserva e Área Comum | Visitas, telas complementares, formulários, componentes visuais e interface |
| **Pedro Fink** | [@FinkDev](https://github.com/FinkDev) | Pagamento Registrado, Cobrança Condominial e Despesa | Integração front-back, Ktor, comunicação HTTP e tratamento de erros |
| **Lucas Retanero** | [@Lucas-Retanero](https://github.com/Lucas-Retanero) | Ocorrência, Encomenda e criação inicial do repositório frontend | Entidades de vínculo, multi-condomínio, autorização, arquitetura e identidade visual |
