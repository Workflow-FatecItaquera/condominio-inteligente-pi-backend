-- Esquema original (branch main, commit 96f6875) como o Hibernate o gera no dialeto MySQL.
-- Usado somente para ensaiar a migração num banco de homologação VAZIO.
create table apartamentos (active bit not null, numero integer not null, condominio_id bigint not null, id bigint not null auto_increment, andar varchar(10) not null, bloco varchar(10) not null, interfone varchar(10) not null, primary key (id)) engine=InnoDB;
create table areascomuns (active bit not null, capacidade integer not null, condominio_id bigint not null, id bigint not null auto_increment, tipo varchar(50) not null, nome varchar(100) not null, foto varchar(255), primary key (id)) engine=InnoDB;
create table cobrancas (active bit not null, valor decimal(10,2) not null, vencimento date not null, competencia varchar(7) not null, apartamento_id bigint not null, id bigint not null auto_increment, descricao varchar(255) not null, primary key (id)) engine=InnoDB;
create table condominios (active bit not null, numero integer not null, id bigint not null auto_increment, cnpj varchar(14) not null, bairro varchar(80) not null, cidade varchar(80) not null, rua varchar(80) not null, nome varchar(100) not null, foto varchar(255), primary key (id)) engine=InnoDB;
create table despesas (active bit not null, data_pagamento date, valor decimal(10,2) not null, vencimento date not null, condominio_id bigint not null, id bigint not null auto_increment, categoria varchar(50) not null, descricao varchar(255) not null, primary key (id)) engine=InnoDB;
create table encomendas (active bit not null, apartamento_id bigint not null, id bigint not null auto_increment, recebida_em datetime(6) not null, retirada_em datetime(6), status varchar(30) not null, codigo varchar(50) not null, descricao varchar(255) not null, primary key (id)) engine=InnoDB;
create table log_movimento (active bit not null, camera_triggered bit not null, id bigint not null auto_increment, received_at datetime(6) not null, timestamp datetime(6) not null, mac_address varchar(30) not null, sensor varchar(30) not null, device_id varchar(50) not null, event_type varchar(50) not null, ip_address varchar(50) not null, primary key (id)) engine=InnoDB;
create table ocorrencias (active bit not null, condominio_id bigint not null, criada_em datetime(6) not null, id bigint not null auto_increment, status varchar(30) not null, categoria varchar(50) not null, descricao varchar(255) not null, primary key (id)) engine=InnoDB;
create table pagamentos (active bit not null, data_pagamento date not null, valor decimal(10,2) not null, cobranca_id bigint not null, confirmado_por_id bigint not null, id bigint not null auto_increment, forma_pagamento varchar(30) not null, primary key (id)) engine=InnoDB;
create table reservas (active bit not null, area_comum_id bigint not null, fim datetime(6) not null, id bigint not null auto_increment, inicio datetime(6) not null, usuario_id bigint not null, motivo varchar(30) not null, recorrencia varchar(30), primary key (id)) engine=InnoDB;
create table usuarios (active bit not null, data_registro datetime(6) not null, id bigint not null auto_increment, cpf varchar(11) not null, telefone varchar(20), nome varchar(100) not null, email varchar(200) not null, foto varchar(255), papeis varchar(255) not null, senha varchar(255) not null, primary key (id)) engine=InnoDB;
create table visitantes (active bit not null, visita_autorizada bit not null, data_registro datetime(6) not null, id bigint not null auto_increment, ultima_visita datetime(6), documento varchar(20) not null, telefone varchar(20), email varchar(100), nome varchar(100) not null, foto varchar(255), primary key (id)) engine=InnoDB;
alter table condominios add constraint UK2fm87pmkktbda42qvj76mfk4d unique (cnpj);
alter table usuarios add constraint UK2et2smpfrtsohr7w9fe1v8a5e unique (cpf);
alter table usuarios add constraint UKkfsp0s1tflm1cwlj8idhqsad0 unique (email);
alter table apartamentos add constraint FKiu4ev64hnibdtsnapdwy7hypv foreign key (condominio_id) references condominios (id);
alter table areascomuns add constraint FKmbnyidb9vfs92s0do9ing1yyw foreign key (condominio_id) references condominios (id);
alter table cobrancas add constraint FKlsxhpqmy4tnfhrhbqmo3v0w5e foreign key (apartamento_id) references apartamentos (id);
alter table despesas add constraint FKgs95mj2x6hb5bj90fa99c1yb2 foreign key (condominio_id) references condominios (id);
alter table encomendas add constraint FKqcxr5mm6t8j4c6kcfg32u7i9j foreign key (apartamento_id) references apartamentos (id);
alter table ocorrencias add constraint FKclpa3vxrrd6g1l3j6bqygh85y foreign key (condominio_id) references condominios (id);
alter table pagamentos add constraint FKq09npvwvoxos8ky98nvfascbg foreign key (cobranca_id) references cobrancas (id);
alter table pagamentos add constraint FKgne27y3o5hrh9w8bepmoxhkkg foreign key (confirmado_por_id) references usuarios (id);
alter table reservas add constraint FK5jjmxh4arne55o84kf5p5i8iu foreign key (area_comum_id) references areascomuns (id);
alter table reservas add constraint FKcfh7qcr7oxomqk5hhbxdg2m7p foreign key (usuario_id) references usuarios (id);
