-- Registros FICTÍCIOS no esquema original, para conferir que a migração preserva dados antigos.
-- Somente para um banco de homologação vazio. A senha abaixo não é um hash válido (ver senha-legado).
INSERT INTO condominios (active, numero, cnpj, bairro, cidade, rua, nome) VALUES (1, 10, '99000000000001', 'Bairro Legado', 'São Paulo', 'Rua Antiga', 'Condomínio Legado (fictício)');
INSERT INTO apartamentos (active, numero, condominio_id, andar, bloco, interfone) SELECT 1, 101, id, '1', 'L', '101' FROM condominios WHERE cnpj = '99000000000001';
INSERT INTO areascomuns (active, capacidade, condominio_id, tipo, nome) SELECT 1, 10, id, 'Lazer', 'Pátio antigo' FROM condominios WHERE cnpj = '99000000000001';
INSERT INTO usuarios (active, data_registro, cpf, nome, email, papeis, senha) VALUES (1, NOW(6), '98000000001', 'Morador Legado (fictício)', 'legado.morador@lumen.test', 'MORADOR', 'sem-senha');
INSERT INTO visitantes (active, visita_autorizada, data_registro, documento, nome, foto) VALUES (1, 1, NOW(6), 'LEG-00001', 'Visitante Legado (fictício)', 'https://exemplo.invalid/foto.png');
INSERT INTO ocorrencias (active, condominio_id, criada_em, status, categoria, descricao) SELECT 1, id, NOW(6), 'Aberta', 'Manutenção', 'Registro legado fictício' FROM condominios WHERE cnpj = '99000000000001';
INSERT INTO despesas (active, data_pagamento, valor, vencimento, condominio_id, categoria, descricao) SELECT 1, NULL, 120.50, CURRENT_DATE, id, 'Manutenção', 'Despesa legada fictícia' FROM condominios WHERE cnpj = '99000000000001';
INSERT INTO encomendas (active, apartamento_id, recebida_em, status, codigo, descricao) SELECT 1, id, NOW(6), 'Na portaria', 'LEG-001', 'Caixa legada' FROM apartamentos WHERE bloco = 'L';
INSERT INTO cobrancas (active, valor, vencimento, competencia, apartamento_id, descricao) SELECT 1, 350.00, CURRENT_DATE, '2026-11', id, 'Cobrança legada fictícia' FROM apartamentos WHERE bloco = 'L';
INSERT INTO pagamentos (active, data_pagamento, valor, cobranca_id, confirmado_por_id, forma_pagamento) SELECT 1, CURRENT_DATE, 350.00, c.id, u.id, 'PIX' FROM cobrancas c JOIN usuarios u ON u.email = 'legado.morador@lumen.test';
INSERT INTO reservas (active, area_comum_id, fim, inicio, usuario_id, motivo) SELECT 1, a.id, NOW(6), NOW(6), u.id, 'Legado' FROM areascomuns a JOIN usuarios u ON u.email = 'legado.morador@lumen.test';
INSERT INTO log_movimento (active, camera_triggered, received_at, `timestamp`, mac_address, sensor, device_id, event_type, ip_address) VALUES (1, 1, NOW(6), NOW(6), '00:00:00:00:00:00', 'PIR', 'condominio-esp32-legado', 'MOTION_DETECTED', '0.0.0.0');
