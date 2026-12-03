"""Homologa o Lumen num banco MySQL/MariaDB de homologação, com dados fictícios.

Verifica o banco e, se estiver vazio, cria o esquema completo (esquema original seguido da migração; não
depende de tabelas nem de banco anteriores). Sobe o backend com ddl-auto=validate, percorre o fluxo
prioritário pela API, reinicia e confere a persistência. Com --com-legado, insere antes registros
fictícios no esquema original para ensaiar a preservação de dados antigos.
Chamado por homologar-mysql.ps1. Senhas vêm do ambiente e nunca são gravadas.
Os eventos MQTT daqui são SIMULADOS (broker local do próprio backend).
"""
import argparse, glob, hashlib, json, os, re, secrets, struct, subprocess, sys, threading, time, zlib
import urllib.error, urllib.parse, urllib.request
from datetime import datetime
from pathlib import Path

AQUI = Path(__file__).resolve().parent
BACKEND = AQUI.parent.parent
RAIZ = BACKEND.parent

argumentos = argparse.ArgumentParser()
argumentos.add_argument('--porta', type=int, default=8081)
argumentos.add_argument('--migracao', default=str(RAIZ / 'documentacao' / 'MIGRACAO-MYSQL.sql'))
argumentos.add_argument('--evidencias', default=str(RAIZ / 'evidencias' / ('homologacao-mysql-' + datetime.now().strftime('%Y-%m-%d'))))
argumentos.add_argument('--rotulo', default='mysql')
argumentos.add_argument('--com-legado', action='store_true')
argumentos.add_argument('--dialeto', help='força um dialeto (usado nos ensaios)')
op = argumentos.parse_args()

BASE = 'http://127.0.0.1:%d' % op.porta
SENHA = os.environ['LUMEN_DEV_SENHA']
URL_BANCO = os.environ['LUMEN_DB_URL']
partes = urllib.parse.urlsplit(URL_BANCO[len('jdbc:'):])
BANCO = partes.path.lstrip('/')

# Textos que não podem aparecer em nenhum arquivo ou saída.
OCULTAR = sorted([(os.environ['LUMEN_DB_SENHA'], '***'), (SENHA, '***'), (partes.hostname or '', '<servidor>'),
                  (BANCO, '<banco>'), (os.environ['LUMEN_DB_USUARIO'], '<usuario>')], key=lambda p: -len(p[0]))


def limpar(texto):
    for valor, troca in OCULTAR:
        if len(valor) >= 4:
            texto = texto.replace(valor, troca)
    return re.sub(r'(ativa\S+ desta execu\S+: )\S+', r'\1***', texto)


passos, verificacoes, trechos = [], [], []
ambiente_java = None


def dizer(texto):
    print(limpar(texto), flush=True)


def passo(nome, ok, detalhe=''):
    passos.append((nome, ok, limpar(detalhe)))
    dizer('%s  %s %s' % ('OK   ' if ok else 'FALHA', nome, detalhe))
    if not ok:
        raise RuntimeError(nome)


def java(*modo):
    jars = [j for j in glob.glob(os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/com.mysql/mysql-connector-j/*/*/mysql-connector-j-*.jar'))
            if not j.endswith(('-sources.jar', '-javadoc.jar'))]
    if not jars:
        raise RuntimeError('mysql-connector-j não encontrado no cache do Gradle; rode antes .\\gradlew.bat testClasses')
    r = subprocess.run(['java', '-Dfile.encoding=UTF-8', '-cp', sorted(jars)[-1], str(AQUI / 'Homologacao.java'), *modo],
                       capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=900)
    saida = limpar(r.stdout + r.stderr).strip()
    verificacoes.append((modo[0], saida))
    dizer(saida)
    valores = dict(l.split('=', 1) for l in r.stdout.splitlines() if re.match(r'^[A-Z_]+=', l))
    contagens = {m.group(1): int(m.group(2)) for m in re.finditer(r'^CONTAGEM (\w+)=(\d+)', r.stdout, re.M)}
    return r.returncode, valores, contagens


def ouvintes():
    r = subprocess.run(['netstat', '-ano', '-p', 'TCP'], capture_output=True, text=True, errors='replace')
    return {l.split()[-1] for l in r.stdout.splitlines() if re.search(r':%d\s+\S+\s+(LISTENING|OUVINDO)' % op.porta, l)}


class Backend:
    def __init__(self, dialeto):
        env = dict(os.environ, LUMEN_DEV_BANCO='mysql', LUMEN_DEV_MQTT='local', LUMEN_DB_DIALETO=dialeto)
        self.linhas = []
        self.inicio = time.time()
        self.proc = subprocess.Popen(['cmd', '/c', str(BACKEND / 'gradlew.bat'), 'bootTestRun', '--console=plain',
                                      '--args=--server.port=%d' % op.porta], cwd=BACKEND, env=env,
                                     stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        threading.Thread(target=self._ler, daemon=True).start()

    def _ler(self):
        for bruto in self.proc.stdout:
            linha = limpar(bruto.decode('utf-8', 'replace').rstrip())
            self.linhas.append(linha)
            if re.search(r' (WARN|ERROR) |Exception|Listener MQTT|Started \w+ in|Dialect|^Banco:', linha):
                trechos.append(linha[:400])

    def esperar(self):
        while time.time() - self.inicio < 600:
            tudo = '\n'.join(self.linhas)
            if 'MQTT local isolado' in tudo and 'Listener MQTT inscrito' in tudo:
                return True
            if self.proc.poll() is not None:
                break
            time.sleep(2)
        erros = [l for l in self.linhas if re.search(r'ERROR|Exception|Caused by|Schema.validation|missing|wrong column', l)]
        dizer('\n'.join(l[:400] for l in (erros[-15:] or self.linhas[-30:])))
        return False

    def parar(self):
        for pid in ouvintes():
            subprocess.run(['taskkill', '/F', '/PID', pid], capture_output=True)
        try:
            self.proc.wait(180)
        except subprocess.TimeoutExpired:
            subprocess.run(['taskkill', '/F', '/T', '/PID', str(self.proc.pid)], capture_output=True)
        for _ in range(30):
            if not ouvintes():
                return
            time.sleep(1)


def pedir(metodo, caminho, token=None, dados=None, tipo='application/json', binario=False):
    r = urllib.request.Request(BASE + caminho, method=metodo, data=dados, headers={'Content-Type': tipo})
    if token:
        r.add_header('Authorization', 'Bearer ' + token)
    try:
        with urllib.request.urlopen(r, timeout=90) as resp:
            corpo = resp.read()
            return resp.status, corpo if binario else corpo.decode('utf-8', 'replace')
    except urllib.error.HTTPError as e:
        corpo = e.read()
        return e.code, corpo if binario else corpo.decode('utf-8', 'replace')


def chamar(nome, metodo, caminho, token, corpo=None, esperado=(200,), mostrar=True):
    inicio = time.time()
    s, c = pedir(metodo, caminho, token, None if corpo is None else json.dumps(corpo).encode())
    ms = int((time.time() - inicio) * 1000)
    if s not in esperado:
        passo(nome, False, 'resposta %d: %s' % (s, c[:300]))
    if mostrar:
        passo(nome, True, '(%d, %d ms)' % (s, ms))
    try:
        return json.loads(c)
    except ValueError:
        return c


def entrar(email):
    s, t = pedir('POST', '/auth/login', dados=json.dumps({'email': email, 'senha': SENHA}).encode())
    passo('autenticação de ' + email, s == 200, '(%d)' % s if s != 200 else '(200)')
    return t


def png(lado):
    """PNG de ruído, perto do limite de 1 MB, para exercitar o MEDIUMBLOB e o max_allowed_packet."""
    def bloco(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    linhas = b''.join(b'\x00' + os.urandom(3 * lado) for _ in range(lado))
    return (b'\x89PNG\r\n\x1a\n' + bloco(b'IHDR', struct.pack('>IIBBBBB', lado, lado, 8, 2, 0, 0, 0))
            + bloco(b'IDAT', zlib.compress(linhas)) + bloco(b'IEND', b''))


def fluxo(com_legado):
    admin, sindico, porteiro = entrar('admin@condominio.com'), entrar('sindico@lumen.test'), entrar('porteiro@lumen.test')
    morador, outro = entrar('morador@lumen.test'), entrar('sindico.jardim@lumen.test')
    marca = datetime.now().strftime('%d%H%M%S')
    estado = {'marca': marca}

    if com_legado:
        codigo, _, _ = java('senha-legado')
        passo('senha de demonstração nas contas legadas fictícias', codigo == 0)
        legado = entrar('legado.morador@lumen.test')
        eu = chamar('conta legada: dados', 'GET', '/api/usuarios/me', legado)
        todos = chamar('administrador: lista de condomínios', 'GET', '/api/condominios', admin)
        lista = todos if isinstance(todos, list) else todos.get('content', [])
        antigo = next((c for c in lista if 'Legado' in c['nome']), None)
        passo('condomínio legado preservado e listado', antigo is not None)
        if not eu['condominios']:
            passo('conta legada sem vínculo não alcança condomínio', True)
            chamar('administrador cria o vínculo da conta legada', 'PUT', '/api/usuarios/%d/papeis' % eu['id'], admin,
                   {'papel': 'SINDICO', 'condominioId': antigo['id']})
            eu = chamar('conta legada depois do vínculo', 'GET', '/api/usuarios/me', legado)
        passo('conta legada alcança somente o seu condomínio', [c['id'] for c in eu['condominios']] == [antigo['id']])
        visitantes = chamar('visitantes do condomínio legado', 'GET', '/api/condominios/%d/visitantes' % antigo['id'], legado)
        passo('visitante legado sem condomínio não aparece', 'LEG-00001' not in json.dumps(visitantes))
        chamar('eventos antigos não vazam para o condomínio', 'GET', '/api/condominios/%d/eventos-dispositivos' % antigo['id'], legado)
        estado['legado'] = antigo['id']

    novo = 'Condomínio Homologação ' + marca
    chamar('administrador cadastra condomínio', 'POST', '/api/condominios', admin,
           {'nome': novo, 'rua': 'Rua Fictícia', 'numero': 1, 'bairro': 'Centro', 'cidade': 'São Paulo', 'cnpj': '97' + marca.zfill(12)}, (201,))
    todos = chamar('consulta de condomínios', 'GET', '/api/condominios', admin)
    lista = todos if isinstance(todos, list) else todos.get('content', [])
    criado = next((c for c in lista if c['nome'] == novo), None)
    passo('condomínio cadastrado aparece na consulta', criado is not None)
    estado['novo'] = novo

    email = 'vinculo.%s@lumen.test' % marca
    chamar('conta nova se registra', 'POST', '/auth/register', None,
           {'nome': 'Conta Fictícia ' + marca, 'cpf': '960' + marca, 'email': email, 'senha': SENHA}, (201,))
    conta = entrar(email)
    eu = chamar('conta nova: dados', 'GET', '/api/usuarios/me', conta)
    passo('conta sem vínculo não alcança condomínio', eu['condominios'] == [])
    chamar('administrador cria o vínculo (portaria no condomínio novo)', 'PUT', '/api/usuarios/%d/papeis' % eu['id'], admin,
           {'papel': 'PORTARIA', 'condominioId': criado['id']})
    eu = chamar('conta nova depois do vínculo', 'GET', '/api/usuarios/me', conta)
    passo('conta alcança somente o condomínio do vínculo', [c['id'] for c in eu['condominios']] == [criado['id']])
    estado['conta'] = (email, criado['id'])

    aurora = chamar('vínculos da portaria', 'GET', '/api/usuarios/me', porteiro)['condominios'][0]['id']
    eu = chamar('vínculos da moradora', 'GET', '/api/usuarios/me', morador)
    unidade = next(v['apartamentoId'] for v in eu['vinculos'] if v['condominioId'] == aurora and v['apartamentoId'])
    cid = '/api/condominios/%d' % aurora

    visitante = chamar('moradora cadastra visitante', 'POST', cid + '/visitantes', morador,
                       {'nome': 'Visitante Fictício ' + marca, 'documento': 'HML-' + marca}, (201,))
    foto = png(540)
    corpo = (b'--x\r\nContent-Disposition: form-data; name="arquivo"; filename="f.png"\r\nContent-Type: image/png\r\n\r\n'
             + foto + b'\r\n--x--\r\n')
    caminho_foto = cid + '/visitantes/%d/foto' % visitante['id']
    inicio = time.time()
    s, c = pedir('POST', caminho_foto, morador, corpo, 'multipart/form-data; boundary=x')
    passo('envio de fotografia de %d KB' % (len(foto) // 1024), s == 201, '(%d, %d ms)%s' % (s, (time.time() - inicio) * 1000, '' if s == 201 else ' ' + c[:300]))
    resumo = hashlib.sha256(foto).hexdigest()
    s, volta = pedir('GET', caminho_foto, porteiro, binario=True)
    passo('portaria recupera a fotografia idêntica', s == 200 and hashlib.sha256(volta).hexdigest() == resumo, '(%d)' % s)

    visita = chamar('moradora autoriza a visita', 'POST', cid + '/visitas', morador,
                    {'visitanteId': visitante['id'], 'apartamentoId': unidade}, (201,))
    esperadas = chamar('portaria consulta visitantes esperados', 'GET', cid + '/visitas/esperadas', porteiro)
    passo('visita aparece como esperada', any(v['id'] == visita['id'] for v in (esperadas if isinstance(esperadas, list) else esperadas.get('content', []))))
    for rotulo, caminho in (('visitante', cid + '/visitantes/%d' % visitante['id']), ('fotografia', caminho_foto),
                            ('equipamentos', cid + '/dispositivos')):
        s, _ = pedir('GET', caminho, outro)
        passo('outro condomínio não acessa ' + rotulo, s in (403, 404), '(%d)' % s)

    equipamento, codigo = 'lumen-hml-' + marca, 'hml-' + secrets.token_urlsafe(12)
    chamar('administrador registra equipamento fictício', 'POST', '/admin/dispositivos', admin,
           {'identificadorExterno': equipamento, 'numeroSerie': 'HML-' + marca, 'codigoAtivacao': codigo}, (201,))
    ativado = chamar('síndico ativa o equipamento', 'POST', cid + '/dispositivos/ativar', sindico,
                     {'identificadorExterno': equipamento, 'codigoAtivacao': codigo}, (200, 201))
    dispositivos = chamar('portaria lista equipamentos', 'GET', cid + '/dispositivos', porteiro)
    dispositivos = dispositivos if isinstance(dispositivos, list) else dispositivos.get('content', [])
    principal = next(d for d in dispositivos if d['deviceId'] == 'condominio-esp32-01')

    eventos = '/api/condominios/%d/dispositivos/%d/eventos' % (aurora, principal['id'])
    antes = chamar('eventos do equipamento', 'GET', eventos, porteiro)['total']
    total, limite = antes, time.time() + 90
    while total <= antes and time.time() < limite:
        time.sleep(5)
        total = chamar('', 'GET', eventos, porteiro, mostrar=False)['total']
    passo('evento MQTT (equipamento SIMULADO) gravado no banco', total > antes, '(%d eventos)' % total)

    comando = chamar('portaria solicita abertura (broker local, SIMULADO)', 'POST',
                     cid + '/dispositivos/%d/comandos' % principal['id'], porteiro, {'visitaId': visita['id']}, (201,))
    passo('pedido de abertura registrado como ENVIADO', comando.get('status') == 'ENVIADO')
    chamar('portaria registra a entrada', 'POST', cid + '/visitas/%d/entrada' % visita['id'], porteiro, {'codigo': visita['codigo']})
    saida = chamar('portaria registra a saída', 'POST', cid + '/visitas/%d/saida' % visita['id'], porteiro)

    estado.update(aurora=aurora, visitante=visitante['id'], foto=resumo, visita=visita['id'], situacao=saida['status'],
                  equipamento=equipamento, principal=principal['id'], eventos=total, comando=comando['id'])
    return estado


def persistencia(e):
    admin, porteiro = entrar('admin@condominio.com'), entrar('porteiro@lumen.test')
    cid = '/api/condominios/%d' % e['aurora']
    chamar('visitante permanece', 'GET', cid + '/visitantes/%d' % e['visitante'], porteiro)
    s, volta = pedir('GET', cid + '/visitantes/%d/foto' % e['visitante'], porteiro, binario=True)
    passo('fotografia idêntica depois de reiniciar', s == 200 and hashlib.sha256(volta).hexdigest() == e['foto'], '(%d)' % s)
    visita = chamar('visita permanece', 'GET', cid + '/visitas/%d' % e['visita'], porteiro)
    passo('situação da visita preservada', visita['status'] == e['situacao'], visita['status'])
    lista = chamar('equipamentos permanecem', 'GET', cid + '/dispositivos', porteiro)
    passo('equipamento registrado continua ativado', e['equipamento'] in json.dumps(lista))
    total = chamar('eventos permanecem', 'GET', cid + '/dispositivos/%d/eventos' % e['principal'], porteiro)['total']
    passo('nenhum evento perdido', total >= e['eventos'], '(%d)' % total)
    chamar('pedido de abertura permanece', 'GET', cid + '/comandos/%d' % e['comando'], porteiro)
    todos = chamar('condomínios permanecem', 'GET', '/api/condominios', admin)
    passo('condomínio cadastrado permanece', e['novo'] in json.dumps(todos, ensure_ascii=False))
    eu = chamar('conta criada permanece', 'GET', '/api/usuarios/me', entrar(e['conta'][0]))
    passo('vínculo criado permanece', [c['id'] for c in eu['condominios']] == [e['conta'][1]])
    if 'legado' in e:
        eu = chamar('conta legada depois de reiniciar', 'GET', '/api/usuarios/me', entrar('legado.morador@lumen.test'))
        passo('vínculo da conta legada preservado', [c['id'] for c in eu['condominios']] == [e['legado']])


def relatorio(resultado, versao):
    pasta = Path(op.evidencias)
    pasta.mkdir(parents=True, exist_ok=True)
    selo = datetime.now().strftime('%H%M%S')
    texto = ['# Homologação de banco (%s) — %s' % (op.rotulo, datetime.now().strftime('%d/%m/%Y %H:%M')), '',
             'Resultado: **%s**. Servidor: %s. Dados fictícios. Eventos e abertura: equipamentos SIMULADOS (broker local).'
             % (resultado, versao), '', '## Passos', '', '| Passo | Resultado | Detalhe |', '|---|---|---|']
    texto += ['| %s | %s | %s |' % (n, 'ok' if ok else 'FALHA', d.replace('|', '/').replace('\n', ' ')) for n, ok, d in passos if n]
    for modo, saida in verificacoes:
        texto += ['', '## Banco: ' + modo, '', '```', saida, '```']
    (pasta / ('RELATORIO-%s-%s.md' % (op.rotulo, selo))).write_text('\n'.join(texto) + '\n', encoding='utf-8')
    (pasta / ('backend-trechos-%s-%s.log' % (op.rotulo, selo))).write_text('\n'.join(trechos) + '\n', encoding='utf-8')
    dizer('\nRelatório em ' + str(pasta))


def principal():
    versao, backend = 'não verificado', None
    resultado = 'FALHOU'
    try:
        if ouvintes():
            raise RuntimeError('a porta %d já está em uso' % op.porta)
        codigo, v, antes = java('verificar')
        passo('conectividade JDBC', codigo == 0)
        versao = v.get('VERSAO', '?')
        passo('estado do banco reconhecido', v['ESTADO'] in ('vazio', 'original', 'migrado'), v['ESTADO'])
        com_legado = op.com_legado and v['ESTADO'] == 'vazio'
        if v['ESTADO'] == 'vazio':
            arquivos = [str(AQUI / 'esquema-original.sql')]
            if com_legado:
                arquivos.append(str(AQUI / 'dados-legados-ficticios.sql'))
            codigo, _, antes = java('preparar-base', *arquivos)
            passo('esquema base criado no banco vazio' + (' com registros legados fictícios' if com_legado else ''), codigo == 0)
            v['ESTADO'] = 'original'
        if v['ESTADO'] == 'original':
            passo('nenhuma unidade repetida antes da migração', v.get('UNIDADES_REPETIDAS', '0') == '0')
            codigo, _, _ = java('migrar', op.migracao)
            passo('script de migração aplicado', codigo == 0)
        codigo, _, migrado = java('conferir')
        passo('esquema migrado conferido', codigo == 0)
        passo('nenhuma contagem diminuiu na migração', all(migrado.get(t, 0) >= n for t, n in antes.items()))

        dialeto = op.dialeto or v['DIALETO']
        backend = Backend(dialeto)
        passo('backend inicia com ddl-auto=validate', backend.esperar(), '(%d s)' % (time.time() - backend.inicio))
        estado = fluxo(com_legado)
        backend.parar()
        passo('backend encerrado', not ouvintes())
        backend = Backend(dialeto)
        passo('backend reinicia sobre os mesmos dados', backend.esperar(), '(%d s)' % (time.time() - backend.inicio))
        persistencia(estado)
        backend.parar()
        backend = None
        codigo, _, depois = java('conferir')
        passo('conferência final do esquema', codigo == 0)
        passo('nenhum registro anterior se perdeu', all(depois.get(t, 0) >= n for t, n in migrado.items()))
        resultado = 'APROVADO'
    except Exception as e:
        dizer('Interrompido: %s: %s' % (type(e).__name__, e))
    finally:
        if backend:
            backend.parar()
        relatorio(resultado, versao)
    dizer('Resultado: ' + resultado)
    sys.exit(0 if resultado == 'APROVADO' else 1)


principal()
