import java.net.URI;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.eclipse.paho.client.mqttv3.IMqttToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/**
 * Confere o broker protegido: TLS validado, autenticação obrigatória e permissões por tópico.
 * Executado pelo Java, sem compilar: java -cp org.eclipse.paho.client.mqttv3.jar VerificarBroker.java
 * As mensagens de teste são {"teste":"homologacao"}: nenhuma é um comando de abertura.
 */
public class VerificarBroker {

    private static final String TESTE = "{\"teste\":\"homologacao\"}";
    private static final List<String> PUBLICOS = List.of("broker.hivemq.com", "broker.mqttdashboard.com",
            "test.mosquitto.org", "broker.emqx.io", "mqtt.eclipseprojects.io", "public.mqtthq.com");
    private static String url;
    private static int falhas = 0;

    private static final class Cliente {
        final MqttAsyncClient mqtt;
        final LinkedBlockingQueue<String> recebidas = new LinkedBlockingQueue<>();
        private final MqttConnectOptions opcoes;

        Cliente(String usuario, String senha) throws MqttException {
            mqtt = new MqttAsyncClient(url, "lumen-verificacao-" + UUID.randomUUID().toString().substring(0, 8), new MemoryPersistence());
            opcoes = new MqttConnectOptions();
            opcoes.setCleanSession(true);
            opcoes.setConnectionTimeout(15);
            if (usuario != null) opcoes.setUserName(usuario);
            if (senha != null) opcoes.setPassword(senha.toCharArray());
        }

        void conectar() throws MqttException {
            if (!mqtt.isConnected()) mqtt.connect(opcoes).waitForCompletion(20000);
        }

        /** Verdadeiro se o broker concedeu a inscrição. */
        boolean assinar(String topico) {
            try {
                conectar();
                IMqttToken t = mqtt.subscribe(topico, 1, null, null, (nome, m) -> recebidas.add(nome));
                t.waitForCompletion(10000);
                int[] qos = t.getGrantedQos();
                return qos == null || qos.length == 0 || qos[0] != 128;
            } catch (MqttException e) {
                return false;
            }
        }

        void publicar(String topico) {
            try {
                conectar();
                mqtt.publish(topico, TESTE.getBytes(), 1, false).waitForCompletion(10000);
            } catch (MqttException e) {
                // um broker pode derrubar a conexão ao negar; a entrega é conferida no assinante
            }
        }

        boolean recebeu(String topico, int segundos) throws InterruptedException {
            long fim = System.currentTimeMillis() + segundos * 1000L;
            while (System.currentTimeMillis() < fim) {
                String nome = recebidas.poll(Math.max(1, fim - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
                if (topico.equals(nome)) return true;
            }
            return false;
        }

        void fechar() {
            try {
                if (mqtt.isConnected()) mqtt.disconnectForcibly(0, 1000);
                mqtt.close(true);
            } catch (MqttException ignorada) {
                // encerrando
            }
        }
    }

    private static void passo(String nome, boolean ok, String detalhe) {
        if (!ok) falhas++;
        System.out.println((ok ? "OK    " : "FALHA ") + nome + (detalhe.isEmpty() ? "" : " (" + detalhe + ")"));
    }

    private static String motivo(Exception e) {
        Throwable raiz = e;
        while (raiz.getCause() != null) raiz = raiz.getCause();
        String detalhe = e instanceof MqttException m ? "código " + m.getReasonCode() + ", " : "";
        return detalhe + raiz.getClass().getSimpleName();
    }

    private static String exigir(String nome) {
        String v = System.getenv(nome);
        if (v == null || v.isBlank()) throw new IllegalStateException("variável " + nome + " não definida");
        return v;
    }

    private static boolean recusa(String usuario, String senha) throws MqttException {
        Cliente c = new Cliente(usuario, senha);
        try {
            c.conectar();
            return false;
        } catch (MqttException e) {
            return true;
        } finally {
            c.fechar();
        }
    }

    public static void main(String[] args) throws Exception {
        url = exigir("LUMEN_MQTT_URL").trim();
        URI endereco = URI.create(url);
        boolean isolado = Boolean.parseBoolean(System.getenv("LUMEN_MQTT_ISOLADO"));
        if (endereco.getHost() == null) throw new IllegalStateException("LUMEN_MQTT_URL inválida");
        if (PUBLICOS.contains(endereco.getHost().toLowerCase())) throw new IllegalStateException("broker público: não homologue nele");
        if (!"ssl".equals(endereco.getScheme()) && !isolado) throw new IllegalStateException("use ssl:// (TLS)");
        String backendUsuario = exigir("LUMEN_MQTT_USUARIO");
        String backendSenha = exigir("LUMEN_MQTT_SENHA");
        String id = System.getenv().getOrDefault("LUMEN_MQTT_DISP_ID", "condominio-esp32-wk");
        String outro = "condominio-esp32-01".equals(id) ? "condominio-esp32-wk" : "condominio-esp32-01";
        String eventos = "condominio/" + id + "/eventos", comandos = "condominio/" + id + "/comandos";

        Cliente backend = new Cliente(backendUsuario, backendSenha);
        try {
            backend.conectar();
            passo("backend conecta" + ("ssl".equals(endereco.getScheme()) ? " com TLS e certificado validado" : " (sem TLS, rede isolada)"), true, "");
        } catch (MqttException e) {
            passo("backend conecta", false, motivo(e));
            System.exit(1);
        }
        passo("conexão sem usuário é recusada", recusa(null, null), "");
        passo("senha errada é recusada", recusa(backendUsuario, "errada-" + UUID.randomUUID()), "");
        passo("backend assina condominio/+/eventos", backend.assinar("condominio/+/eventos"), "");

        Cliente disp = new Cliente(exigir("LUMEN_MQTT_DISP_USUARIO"), exigir("LUMEN_MQTT_DISP_SENHA"));
        try {
            disp.conectar();
            passo("equipamento " + id + " conecta", true, "");
        } catch (MqttException e) {
            passo("equipamento " + id + " conecta", false, motivo(e));
            System.exit(1);
        }
        passo("equipamento assina o próprio tópico de comandos", disp.assinar(comandos), "");
        disp.publicar(eventos);
        passo("evento do equipamento chega ao backend", backend.recebeu(eventos, 10), "");
        backend.publicar(comandos);
        passo("mensagem do backend chega ao equipamento", disp.recebeu(comandos, 10), "");

        backend.recebidas.clear();
        disp.publicar("condominio/" + outro + "/eventos");
        passo("equipamento NÃO publica em nome de outro", !backend.recebeu("condominio/" + outro + "/eventos", 5), "");
        disp.recebidas.clear();
        if (disp.assinar("condominio/" + outro + "/comandos")) {
            backend.publicar("condominio/" + outro + "/comandos");
            passo("equipamento NÃO lê comandos de outro", !disp.recebeu("condominio/" + outro + "/comandos", 5), "");
        } else {
            passo("equipamento NÃO lê comandos de outro", true, "inscrição recusada");
        }
        disp.recebidas.clear();
        if (disp.assinar("condominio/+/eventos")) {
            disp.publicar(eventos);
            passo("equipamento NÃO lê eventos", !disp.recebeu(eventos, 5), "inscrição aceita; conferida a entrega");
        } else {
            passo("equipamento NÃO lê eventos", true, "inscrição recusada");
        }
        disp.fechar();
        backend.fechar();
        System.out.println("FALHAS=" + falhas);
        System.exit(falhas == 0 ? 0 : 2);
    }
}
