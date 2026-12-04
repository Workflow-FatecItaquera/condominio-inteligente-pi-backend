# Executar o backend Lume

## IntelliJ e Gradle

1. Abra a pasta que contém `settings.gradle.kts`. Selecione o JDK 17 como SDK do projeto e JVM do Gradle e sincronize o wrapper 9.7.1.
2. Abra `src/main/resources/application.properties`. Se ele não existir (clone do Git), copie `application.properties.example` na mesma pasta com esse nome.
3. Preencha o banco (host, nome, usuário e senha) e `app.jwt.secret`. Salve.
4. Execute o `fun main` de `src/main/kotlin/com/example/condominio/CondominioApplication.kt` (classe `com.example.condominio.CondominioApplicationKt`). Pelo terminal, na raiz do backend:

```powershell
.\gradlew.bat bootRun
```

5. Abra `http://localhost:8080/swagger-ui.html` (contrato em `http://localhost:8080/v3/api-docs`) e aponte o frontend para a mesma API.

Nenhum perfil, script ou variável de ambiente é necessário. A precedência padrão do Spring Boot continua valendo: se o IntelliJ guardar argumentos ou variáveis de execuções anteriores, eles se sobrepõem ao arquivo. A sintaxe é a de Java Properties: uma barra invertida literal se escreve duplicada, e caracteres fora do ASCII usam escape Unicode.

## Banco (Alwaysdata) e autenticação

Use o host exato do painel, porta 3306 e o nome do banco MariaDB já homologado. Mantenha `sslMode=VERIFY_IDENTITY`, o driver `com.mysql.cj.jdbc.Driver`, o pool de até cinco conexões, o dialeto `com.example.condominio.config.MariaDbComConectorMySql` e `spring.jpa.hibernate.ddl-auto=validate`: a aplicação confere o esquema existente e não o altera. Usuário e senha ficam nos campos próprios, fora da URL. Ao iniciar contra o MariaDB, o aviso `HHH100045` (coluna `RESERVED`) é conhecido e não impede a validação.

O cadastro público pede só nome, e-mail e senha, então `usuarios.cpf` precisa aceitar vazio. Um banco criado antes dessa mudança é ajustado uma única vez, sem alterar linhas; o banco do projeto na Alwaysdata já foi ajustado em 04/12/2026:

```sql
ALTER TABLE usuarios MODIFY cpf varchar(11) NULL;
```

`app.jwt.secret` precisa de uma chave aleatória privativa (por exemplo, 32 bytes em Base64 gerados por um gerenciador de senhas). `app.jwt.expiration` está em milissegundos (86.400.000 = 24 h). Trocar a chave invalida os logins abertos. Não há conta de administrador: quem cadastra um condomínio passa a ser o síndico dele, e as chaves `app.admin.*` de arquivos antigos são ignoradas.

O CORS está em `SecurityConfiguration.origensDoFrontend()` (localhost e 127.0.0.1 em qualquer porta) e não tem chave no arquivo.

## MQTT e equipamentos

O modelo já vem pronto para o firmware original do Arduino: HiveMQ público, sem usuário, senha ou certificado. No firmware, mude apenas o nome e a senha do Wi-Fi.

| Propriedade | Valor do modelo |
| --- | --- |
| `app.mqtt.enabled` | `true` |
| `app.mqtt.broker-url` | `tcp://broker.hivemq.com:1883` |
| `app.mqtt.topic-events` | `condominio/+/eventos` |

O equipamento `condominio-esp32-01` publica em `condominio/condominio-esp32-01/eventos` e recebe `{"command":"OPEN"}` em `condominio/condominio-esp32-01/comandos`. Os eventos só aparecem no condomínio onde o equipamento está ativado. Para ouvir um só equipamento, troque o `+` pelo identificador. Duas instâncias do backend ligadas ao mesmo banco gravam o mesmo evento duas vezes.

O broker é público e o firmware obedece a qualquer mensagem que contenha `OPEN`: use somente dados fictícios e deixe a abertura restrita ao LED do protótipo, sem fechadura, portão ou outro atuador real. Pela API, apenas a portaria do condomínio envia o comando. A situação da conexão aparece em `GET /api/condominios/{cid}/dispositivos/integracao` e na tela Equipamentos. O listener e o envio ficam em `service/LogMovimentoService.kt`; o backend conecta sem usuário e senha.

Ajuste opcional de IoT: `app.iot.limite-pendentes` (50). O horário do equipamento é lido em UTC−3 e o envio do comando espera até 8 segundos. Fotografias: até 1.048.576 bytes e 4096 pixels por lado.

## Demonstração e contingência H2

A demonstração (`bootTestRun`) sobe H2 em memória com dados fictícios, escuta só em `127.0.0.1`, usa uma chave JWT própria a cada execução e perde tudo ao encerrar. O script opcional escolhe o modo:

| Objetivo | Comando na raiz do backend |
| --- | --- |
| Contingência: H2 e broker interno, sem equipamento | `.\ferramentas\homologacao\iniciar-backend.ps1 -Banco h2 -Mqtt desligado` |
| Broker e equipamentos simulados no próprio computador | `.\ferramentas\homologacao\iniciar-backend.ps1 -Banco h2 -Mqtt local` |
| Eventos reais do firmware original, somente recebimento | `.\ferramentas\homologacao\iniciar-backend.ps1 -Banco h2 -Mqtt publico -Equipamento condominio-esp32-01` |
| Broker do arquivo (sem usuário e senha) | `.\ferramentas\homologacao\iniciar-backend.ps1 -Banco h2 -Mqtt externo` |

Sem o script, `.\gradlew.bat bootTestRun` equivale à contingência. Sem nenhum parâmetro, o script executa a aplicação normal (`bootRun`).

**Contas fictícias:** `sindico@lumen.test`, `porteiro@lumen.test`, `morador@lumen.test` e as demais listadas no console. A senha de todas é `lumen.dev.senha` (8 ou mais caracteres). Se estiver vazia, o script pede uma no terminal sem exibi-la; pelo `gradlew` direto, uma senha é sorteada e mostrada no console.

**Wokwi:** `condominio-esp32-wk` começa livre; o síndico o associa em Equipamentos pelo identificador.

`-Banco mysql` é a demonstração **gravando a massa fictícia** no banco do arquivo, e só aceita nomes com `homolog` ou `ensaio`.

## Ferramentas opcionais de ensaio

`homologar-mysql.ps1` (com `-SomenteVerificar` não altera nada; sem ele grava dados de ensaio) e `verificar-broker.ps1` usam o `application.properties` e perguntam no terminal apenas o que faltar, com senhas ocultas. Para o `verificar-broker.ps1`, o usuário de um equipamento pode ficar em `lumen.homolog.mqtt-dispositivo.usuario` e `lumen.homolog.mqtt-dispositivo.senha`. Variáveis `LUMEN_*` definidas no terminal continuam valendo sobre o arquivo, mas não são necessárias. O `verificar-broker.ps1` serve apenas para conferir um broker protegido, que o backend desta versão não utiliza.

## Compartilhamento

`src/main/resources/application.properties` está no `.gitignore` e fora dos JARs. Antes de compartilhar, `git ls-files -- src/main/resources/application.properties` deve ficar sem saída. `git archive -o ../lume-fonte.zip HEAD` gera uma cópia só do código versionado. Não compartilhe o arquivo preenchido, a pasta `build` nem cópias da pasta de trabalho. Para executar um JAR, coloque um `application.properties` privado na pasta de execução.
