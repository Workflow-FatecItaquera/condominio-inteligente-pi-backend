# Lume · Backend

**Grupo:** Workflow<br>
**Repositório (Front):** [condominio-inteligente-pi-frontend](https://github.com/Workflow-FatecItaquera/condominio-inteligente-pi-frontend) <br>
**Repositório (Back):** [condominio-inteligente-pi-backend](https://github.com/Workflow-FatecItaquera/condominio-inteligente-pi-backend)

API do Lume para gestão e automação condominial, em Kotlin e Spring Boot.

## Requisitos

- JDK 17
- Banco MariaDB (Alwaysdata) com o esquema já criado

## Configuração

Tudo fica em `src/main/resources/application.properties`. Em um clone do Git, copie `application.properties.example`, na mesma pasta, com esse nome. Preencha:

| Propriedade | O que informar |
| --- | --- |
| `spring.datasource.url` | host da Alwaysdata e nome do banco (mantenha `sslMode=VERIFY_IDENTITY`) |
| `spring.datasource.username` e `spring.datasource.password` | usuário e senha do banco |
| `app.jwt.secret` | chave aleatória com 32 caracteres ou mais |
| `app.admin.senha` | opcional: 8 ou mais caracteres para criar `admin@condominio.com` |

Porta, Hibernate (`validate`, sem alterar o esquema), fotografias e MQTT já vêm preenchidos. O arquivo preenchido é privado.

## Executar

No IntelliJ, abra esta pasta, selecione o JDK 17 e execute a função `main` de `CondominioApplication.kt`. Pelo terminal:

```powershell
.\gradlew.bat bootRun
```

Swagger: `http://localhost:8080/swagger-ui.html`

Testes (banco em memória, sem tocar na Alwaysdata nem no broker):

```powershell
.\gradlew.bat test
```

## Arduino (firmware original)

No firmware, altere somente o nome e a senha do Wi-Fi. A configuração MQTT do `application.properties` já é compatível:

| Item | Valor |
| --- | --- |
| Broker | `tcp://broker.hivemq.com:1883`, sem usuário, senha ou certificado |
| Identificador | `condominio-esp32-01` |
| Eventos (equipamento → servidor) | `condominio/condominio-esp32-01/eventos` |
| Comandos (servidor → equipamento) | `condominio/condominio-esp32-01/comandos` |
| Abertura de demonstração | `{"command":"OPEN"}` |

Evento publicado pelo firmware:

```json
{"deviceId":"condominio-esp32-01","eventType":"MOTION_DETECTED","sensor":"PIR","macAddress":"AA:BB:CC:DD:EE:FF","ipAddress":"192.168.0.10","timestamp":"2026-12-03T20:15:30","cameraTriggered":true}
```

O equipamento precisa estar ativado em um condomínio. As movimentações aparecem na central de portaria, e o botão de abertura (perfil Portaria) publica o comando.

O broker é público: use somente dados fictícios. O comando aciona apenas o LED do protótipo acadêmico; não ligue fechadura, portão ou outro atuador real. Evite deixar dois backends ligados ao mesmo banco, pois cada um grava o mesmo evento.

## Equipe de desenvolvimento

Projeto desenvolvido pelo grupo **Workflow**:

- **Kevyn Cavalcanti** — [@Kevyn-Cavalcanti](https://github.com/Kevyn-Cavalcanti) — Usuário, Condomínio e Apartamento.
- **Trinitydevs** — [@trinitydevs](https://github.com/trinitydevs) — Visitante, Reserva e Área Comum.
- **Pedro Fink** — [@finkDev](https://github.com/finkDev) — Pagamento Registrado, Cobrança Condominial e Despesa.
- **Lucas Retanero** — [@Lucas-Retanero](https://github.com/Lucas-Retanero) — Ocorrência, Encomenda e criação inicial do repositório frontend.
