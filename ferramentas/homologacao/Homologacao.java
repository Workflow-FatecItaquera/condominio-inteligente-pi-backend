import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

/**
 * Verificação e migração de um banco MySQL/MariaDB de homologação. Executado pelo Java, sem compilar:
 * java -cp mysql-connector-j.jar Homologacao.java <modo> [arquivos]
 * Conexão por LUMEN_DB_URL, LUMEN_DB_USUARIO e LUMEN_DB_SENHA; nada disso é impresso.
 * Modos: verificar e dialeto (somente leitura), preparar-base (esquema original; com um segundo arquivo, também
 * registros legados fictícios), migrar, conferir (somente leitura), senha-legado.
 * Os modos que gravam exigem "homolog" ou "ensaio" no nome do banco. Nenhum modo apaga nada.
 */
public class Homologacao {

    private static final List<String> TABELAS_ORIGINAIS = List.of("apartamentos", "areascomuns", "cobrancas",
            "condominios", "despesas", "encomendas", "log_movimento", "ocorrencias", "pagamentos", "reservas",
            "usuarios", "visitantes");
    private static final List<String> TABELAS_NOVAS = List.of("ativacoes_dispositivo", "comandos_dispositivo",
            "dispositivos", "imagens_armazenadas", "produtos_iot", "solicitacoes_ingresso", "vinculos_apartamento",
            "vinculos_condominio", "vinculos_papel", "visitas");
    private static final Set<String> INDICES_NOVOS = Set.of("uk_apartamento_unidade", "idx_comando_dispositivo",
            "uk_imagem_dono", "idx_log_movimento_dispositivo", "idx_log_movimento_condominio", "ix_solicitacao_condominio",
            "uk_solicitacao_aberta", "ix_ocupacao_apartamento", "uk_ocupacao_vigente", "ix_vinculo_condominio",
            "uk_vinculo_usuario_condominio", "uk_vinculo_papel", "uk_visitante_documento", "ix_visitas_agenda",
            "uk_visita_codigo");
    private static final int CHAVES_ESTRANGEIRAS_ESPERADAS = 43; // 10 do esquema original + 33 da migração

    private static String usuario = "";

    public static void main(String[] args) {
        try {
            if (args.length == 0) throw new IllegalArgumentException("informe o modo");
            String url = exigir("LUMEN_DB_URL");
            usuario = exigir("LUMEN_DB_USUARIO");
            Properties p = new Properties();
            p.setProperty("user", usuario);
            p.setProperty("password", exigir("LUMEN_DB_SENHA"));
            p.setProperty("connectTimeout", "15000");
            p.setProperty("socketTimeout", "120000");
            try (Connection c = DriverManager.getConnection(url, p)) {
                switch (args[0]) {
                    case "verificar" -> { verificar(c); medirIdaEVolta(c); conferirCertificado(url, p); }
                    case "dialeto" -> System.out.println("DIALETO=" + dialeto(texto(c, "SELECT VERSION()")));
                    case "preparar-base" -> { exigirHomologacao(c); prepararBase(c, args[1], args.length > 2 ? args[2] : null); }
                    case "migrar" -> { exigirHomologacao(c); migrar(c, args[1]); }
                    case "conferir" -> conferir(c);
                    case "senha-legado" -> { exigirHomologacao(c); senhaLegado(c); }
                    default -> throw new IllegalArgumentException("modo desconhecido: " + args[0]);
                }
            }
        } catch (Exception e) {
            System.out.println("ERRO: " + limpar(e.getClass().getSimpleName() + ": " + e.getMessage()));
            System.exit(1);
        }
    }

    private static String exigir(String nome) {
        String v = System.getenv(nome);
        if (v == null || v.isBlank()) throw new IllegalStateException("variável " + nome + " não definida");
        return v;
    }

    /** Remove o nome de usuário e endereços IP das mensagens do servidor. */
    private static String limpar(String texto) {
        String t = usuario.isEmpty() ? texto : texto.replace(usuario, "<usuario>");
        return t.replaceAll("\\b\\d{1,3}(\\.\\d{1,3}){3}\\b", "<ip>");
    }

    private static void exigirHomologacao(Connection c) throws SQLException {
        String banco = texto(c, "SELECT DATABASE()");
        String b = banco == null ? "" : banco.toLowerCase();
        if (!b.contains("homolog") && !b.contains("ensaio"))
            throw new IllegalStateException("o banco '" + banco + "' não parece ser de homologação; nada foi alterado");
    }

    private static String texto(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            return r.next() ? r.getString(1) : null;
        }
    }

    private static List<String[]> linhas(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            int n = r.getMetaData().getColumnCount();
            List<String[]> saida = new ArrayList<>();
            while (r.next()) {
                String[] linha = new String[n];
                for (int i = 0; i < n; i++) linha[i] = r.getString(i + 1);
                saida.add(linha);
            }
            return saida;
        }
    }

    private static List<String> tabelas(Connection c) throws SQLException {
        List<String> t = new ArrayList<>();
        for (String[] l : linhas(c, "SELECT TABLE_NAME FROM information_schema.TABLES "
                + "WHERE TABLE_SCHEMA = DATABASE() ORDER BY TABLE_NAME")) t.add(l[0].toLowerCase());
        return t;
    }

    private static boolean coluna(Connection c, String tabela, String nome) throws SQLException {
        return !"0".equals(texto(c, "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                + "AND TABLE_NAME = '" + tabela + "' AND COLUMN_NAME = '" + nome + "'"));
    }

    private static String estado(Connection c) throws SQLException {
        List<String> t = tabelas(c);
        if (t.isEmpty()) return "vazio";
        boolean originais = t.containsAll(TABELAS_ORIGINAIS);
        long novas = TABELAS_NOVAS.stream().filter(t::contains).count();
        if (originais && novas == 0 && !coluna(c, "visitantes", "condominio_id")
                && !coluna(c, "usuarios", "papel_global")) return "original";
        if (originais && novas == TABELAS_NOVAS.size() && coluna(c, "visitantes", "condominio_id")
                && "YES".equals(nulidadeDoHorario(c))) return "migrado";
        return "outro";
    }

    private static String nulidadeDoHorario(Connection c) throws SQLException {
        return texto(c, "SELECT IS_NULLABLE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                + "AND TABLE_NAME = 'log_movimento' AND COLUMN_NAME = 'timestamp'");
    }

    private static void contagens(Connection c) throws SQLException {
        for (String t : tabelas(c)) {
            if (t.matches("[a-z_]+")) System.out.println("CONTAGEM " + t + "=" + texto(c, "SELECT COUNT(*) FROM `" + t + "`"));
        }
    }

    private static void verificar(Connection c) throws SQLException {
        String versao = texto(c, "SELECT VERSION()");
        boolean mariadb = versao.toLowerCase().contains("mariadb");
        System.out.println("VERSAO=" + versao);
        System.out.println("MOTOR=" + (mariadb ? "MariaDB" : "MySQL"));
        System.out.println("DIALETO=" + dialeto(versao));
        System.out.println("ISOLAMENTO=" + texto(c, "SELECT @@transaction_isolation"));
        List<String[]> instantaneo = linhas(c, "SHOW VARIABLES LIKE 'innodb_snapshot_isolation'");
        if (!instantaneo.isEmpty()) System.out.println("INNODB_SNAPSHOT_ISOLATION=" + instantaneo.get(0)[1]);
        System.out.println("BANCO=" + texto(c, "SELECT DATABASE()"));
        long pacote = Long.parseLong(texto(c, "SELECT @@max_allowed_packet"));
        System.out.println("MAX_ALLOWED_PACKET=" + pacote + (pacote >= 4L * 1024 * 1024 ? " (suficiente)" : " (MENOR QUE 4 MB)"));
        System.out.println("CHARSET=" + texto(c, "SELECT CONCAT(@@character_set_database, ' / ', @@collation_database)"));
        System.out.println("SQL_MODE=" + texto(c, "SELECT @@sql_mode"));
        System.out.println("MOTOR_PADRAO=" + texto(c, "SELECT @@default_storage_engine"));
        List<String[]> tls = linhas(c, "SHOW SESSION STATUS LIKE 'Ssl_cipher'");
        System.out.println("TLS=" + (tls.isEmpty() || tls.get(0)[1] == null || tls.get(0)[1].isBlank()
                ? "NAO (conexão sem criptografia)" : "sim (" + tls.get(0)[1] + ")"));
        double total = 0;
        for (String[] l : linhas(c, "SELECT TABLE_NAME, ENGINE, ROUND((DATA_LENGTH + INDEX_LENGTH) / 1048576, 2) "
                + "FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() ORDER BY TABLE_NAME")) {
            System.out.println("TABELA " + l[0] + " motor=" + l[1] + " mb=" + l[2]);
            if (l[2] != null) total += Double.parseDouble(l[2]);
        }
        System.out.printf("TAMANHO_TOTAL_MB=%.2f%n", total);
        String estado = estado(c);
        System.out.println("ESTADO=" + estado);
        if (tabelas(c).contains("apartamentos")) {
            int repetidas = linhas(c, "SELECT condominio_id, bloco, numero FROM apartamentos "
                    + "GROUP BY condominio_id, bloco, numero HAVING COUNT(*) > 1").size();
            System.out.println("UNIDADES_REPETIDAS=" + repetidas);
        }
        contagens(c);
    }

    /** Dialeto do Hibernate que funciona com o conector do MySQL em cada servidor. */
    private static String dialeto(String versao) {
        return versao.toLowerCase().contains("mariadb")
                ? "com.example.condominio.config.MariaDbComConectorMySql"
                : "org.hibernate.dialect.MySQLDialect";
    }

    /** Tempo mediano de uma consulta vazia: é o custo fixo de rede de cada comando enviado ao banco. */
    private static void medirIdaEVolta(Connection c) throws SQLException {
        long[] tempos = new long[9];
        for (int i = 0; i < tempos.length; i++) {
            long inicio = System.nanoTime();
            texto(c, "SELECT 1");
            tempos[i] = (System.nanoTime() - inicio) / 1_000_000;
        }
        java.util.Arrays.sort(tempos);
        System.out.println("IDA_E_VOLTA_MS=" + tempos[tempos.length / 2] + " (mediana de " + tempos.length + " consultas vazias)");
    }

    /** Tenta uma segunda conexão exigindo certificado válido e nome do servidor conferido. */
    private static void conferirCertificado(String url, Properties p) {
        String estrita = url.replaceAll("([?&])sslMode=[A-Z_]+&?", "$1").replaceAll("[?&]$", "");
        estrita += (estrita.contains("?") ? "&" : "?") + "sslMode=VERIFY_IDENTITY";
        try (Connection c = DriverManager.getConnection(estrita, p)) {
            System.out.println("CERTIFICADO_DO_SERVIDOR=validado (sslMode=VERIFY_IDENTITY funciona)");
        } catch (SQLException e) {
            Throwable raiz = e;
            while (raiz.getCause() != null) raiz = raiz.getCause();
            System.out.println("CERTIFICADO_DO_SERVIDOR=nao validado (" + raiz.getClass().getSimpleName() + ")");
        }
    }

    private static List<String> comandos(String arquivo) throws Exception {
        StringBuilder sql = new StringBuilder();
        for (String linha : Files.readAllLines(Path.of(arquivo), StandardCharsets.UTF_8)) {
            String l = linha.replace("﻿", "").trim();
            if (!l.isEmpty() && !l.startsWith("--")) sql.append(l).append('\n');
        }
        List<String> saida = new ArrayList<>();
        for (String s : sql.toString().split(";\\s*(\\n|$)")) if (!s.isBlank()) saida.add(s.trim());
        return saida;
    }

    /** Executa um comando por vez e para no primeiro erro (o DDL do MySQL não tem ROLLBACK). */
    private static void executar(Connection c, String arquivo) throws Exception {
        List<String> lista = comandos(arquivo);
        try (Statement s = c.createStatement()) {
            for (int i = 0; i < lista.size(); i++) {
                try {
                    s.execute(lista.get(i));
                } catch (SQLException e) {
                    String inicio = lista.get(i).substring(0, Math.min(120, lista.get(i).length()));
                    throw new SQLException("comando " + (i + 1) + " de " + lista.size() + " [" + inicio + "...]: " + e.getMessage());
                }
            }
        }
        System.out.println("EXECUTADOS=" + lista.size() + " comandos de " + Path.of(arquivo).getFileName());
    }

    private static void prepararBase(Connection c, String esquema, String dados) throws Exception {
        if (!"vazio".equals(estado(c))) throw new IllegalStateException("o banco não está vazio; nada foi alterado");
        executar(c, esquema);
        if (dados != null) executar(c, dados);
        System.out.println("ESTADO=" + estado(c));
        contagens(c);
    }

    private static void migrar(Connection c, String script) throws Exception {
        String estado = estado(c);
        if (!"original".equals(estado)) throw new IllegalStateException("a migração exige o esquema original; estado atual: " + estado);
        executar(c, script);
        System.out.println("ESTADO=" + estado(c));
    }

    private static void conferir(Connection c) throws SQLException {
        int falhas = 0;
        String estado = estado(c);
        System.out.println("ESTADO=" + estado);
        if (!"migrado".equals(estado)) falhas++;
        String horario = nulidadeDoHorario(c);
        System.out.println("LOG_MOVIMENTO_TIMESTAMP_ACEITA_NULO=" + horario);
        if (!"YES".equals(horario)) falhas++;
        String foto = texto(c, "SELECT DATA_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                + "AND TABLE_NAME = 'imagens_armazenadas' AND COLUMN_NAME = 'dados'");
        System.out.println("TIPO_DA_FOTOGRAFIA=" + foto);
        if (!"mediumblob".equalsIgnoreCase(foto)) falhas++;
        int chaves = Integer.parseInt(texto(c, "SELECT COUNT(*) FROM information_schema.KEY_COLUMN_USAGE "
                + "WHERE TABLE_SCHEMA = DATABASE() AND REFERENCED_TABLE_NAME IS NOT NULL"));
        System.out.println("CHAVES_ESTRANGEIRAS=" + chaves + " (esperadas " + CHAVES_ESTRANGEIRAS_ESPERADAS + ")");
        if (chaves < CHAVES_ESTRANGEIRAS_ESPERADAS) falhas++;
        TreeMap<String, Boolean> indices = new TreeMap<>();
        for (String nome : INDICES_NOVOS) indices.put(nome, false);
        for (String[] l : linhas(c, "SELECT DISTINCT INDEX_NAME FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()"))
            indices.computeIfPresent(l[0], (k, v) -> true);
        List<String> faltando = indices.entrySet().stream().filter(e -> !e.getValue()).map(e -> e.getKey()).toList();
        System.out.println("INDICES_NOVOS=" + (indices.size() - faltando.size()) + " de " + indices.size()
                + (faltando.isEmpty() ? "" : " faltando " + faltando));
        if (!faltando.isEmpty()) falhas++;
        int quantas = tabelas(c).size();
        int esperadas = TABELAS_ORIGINAIS.size() + TABELAS_NOVAS.size();
        System.out.println("TABELAS=" + quantas + " (esperadas " + esperadas + ")");
        if (quantas < esperadas) falhas++;
        String naoInnodb = texto(c, "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND ENGINE <> 'InnoDB'");
        System.out.println("TABELAS_FORA_DO_INNODB=" + naoInnodb);
        if (!"0".equals(naoInnodb)) falhas++;
        if (tabelas(c).contains("imagens_armazenadas")) {
            for (String[] l : linhas(c, "SELECT tipo_dono, COUNT(*), MAX(tamanho), SUM(OCTET_LENGTH(dados) = tamanho) "
                    + "FROM imagens_armazenadas GROUP BY tipo_dono ORDER BY tipo_dono"))
                System.out.println("FOTOS " + l[0] + " quantidade=" + l[1] + " maior_bytes=" + l[2] + " integras=" + l[3]);
        }
        contagens(c);
        System.out.println("FALHAS=" + falhas);
        if (falhas > 0) System.exit(2);
    }

    /** Dá às contas legadas fictícias a mesma senha de demonstração do administrador, para testar o acesso. */
    private static void senhaLegado(Connection c) throws SQLException {
        try (Statement s = c.createStatement()) {
            int n = s.executeUpdate("UPDATE usuarios u JOIN (SELECT senha FROM usuarios WHERE email = 'admin@condominio.com') a "
                    + "SET u.senha = a.senha WHERE u.email LIKE 'legado.%@lumen.test'");
            System.out.println("CONTAS_LEGADAS_ATUALIZADAS=" + n);
        }
    }
}
