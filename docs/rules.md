# Regras do projeto Miranda

Contrato do projeto, apontado por `AGENTS.md`/`CLAUDE.md`. A política global está em `~/.agents/rules.md` (Puck v1.11.0). As regras abaixo só acrescentam ou restringem.

## Ordem de prioridades

Segurança > desempenho > qualidade de código > tempo de desenvolvimento. Em conflito, a prioridade maior vence e a escolha fica registrada na PR.

## Regras específicas

- **Superfícies críticas:** assinatura do webhook, histórico (`envio_evento`), outbox, dados do destinatário, migrações e CI.
- **Histórico:** todo fato de envio conhecido é gravado; a regra de estado decide só se o estado avança ([ADR 001](adr/001-fato-e-estado.md)). Nenhum código altera um fato gravado.
- **Eventos:** `evento_id` é único e determinístico. Entrega ao Kafka é "pelo menos uma vez"; cada consumidor deduplica.
- **Contratos:** arquivo em `contratos/esquemas/publicado/` nunca é editado; mudança incompatível cria a versão seguinte.
- **Dados pessoais:** ficam só em `destinatario`. Não entram em evento, log, trace nem exemplo. CPF é guardado como HMAC, com a chave fora do banco e do repositório.
- **Reconstrução:** lê o PostgreSQL e nunca passa pelo Notificador.
- **Estrutura:** `miranda.<aplicação>.<entidade>.<função>`, no fluxo REST → Actor → service, builder, DAO e integração ([ADR 005](adr/005-camadas.md)). Quem quiser outra organização abre a decisão antes do código.
- **Fronteiras:** `envios`, `leitura` e `reacao` só compartilham `contratos`; nenhuma lê o banco da outra.
- **Ariel:** sem código nem banco em comum; só a tabela de códigos de ocorrência, copiada como contrato.
- **Branch e merge:** PR para `dev`; `main` só recebe versões. Merge, release e deploy dependem de autorização do dono.
- **Idioma:** pt-BR em código de domínio, documentação e commits.
- **Segredos** nunca entram no repositório.

Inventário de bibliotecas em `docs/lib.md` e comandos em `docs/verificacao.md`.
