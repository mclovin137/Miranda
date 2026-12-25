# ADR 005: aplicações em camadas, com uma pasta por entidade

**Situação:** proposta (25/12/2026). Segue a correção que o dono pediu ao notar que o código não usava os playbooks do Puck; os detalhes aguardam o aceite dele.

**Contexto.** Cada aplicação tinha todas as classes no mesmo pacote, e os controllers falavam SQL direto. A seção A do playbook de backend proíbe as duas coisas, e nenhuma decisão explicava o desvio.

**Decisão.** `envios`, `leitura` e `reacao` seguem a estrutura do playbook:

```
miranda.<aplicação>.<entidade>.<função>
REST ou rotina → Actor → { Service, Builder, DAO, integração }
```

- `rotina` é a entrada pelo relógio ou pelo Kafka, com as mesmas restrições de `rest`. `integracao` fala com o que está fora do processo e não é o banco. O playbook não cobre as duas.
- Um actor pode chamar outro da mesma aplicação quando a parte também tem entrada própria. É o caso de `RegistrarFatoActor`, usado no cadastro e nos eventos brutos.
- A transação pertence ao actor.
- Interface recebe o prefixo `I` e só existe com duas implementações ou mais: `ITradutor` e `ICanal`, este com o canal simulado e os que falham nos testes.
- `EventoPublicado` sai direto no histórico interno, porque já é o contrato publicado em `contratos`. Os demais retornos são DTOs.
- `contratos` e `simulador` ficam como estão: o primeiro é o que as aplicações compartilham, e o segundo é ferramenta de teste.
- Object Calisthenics vale para domínio, service, actor e builder quando deixar a regra mais clara. DTO, configuração e integração ficam fora.

| Regra | Função | Não importa |
|---|---|---|
| RA-001, RA-011, RA-012 | `envios`, `leitura`, `reacao` | outra aplicação |
| RA-002 | `rest` | dao, service, builder, integracao, rotina |
| RA-003 | `rotina` | dao, service, builder, dominio, rest. Exceção: `OutboxRotina` lê `ModoDaOutbox`, que é configuração |
| RA-004 | `actor` | rest, rotina |
| RA-005 | `service` | rest, rotina, actor, builder, dao, dto, integracao |
| RA-006 | `builder` | rest, rotina, actor, service, dao, integracao |
| RA-007 | `dao` | rest, rotina, actor, service, builder, dto, integracao |
| RA-008 | `dominio` | todas |
| RA-009 | `integracao` | rest, rotina, actor, service, builder, dao. Exceção: `CanalSimulado` grava no banco o que um canal real mandaria |
| RA-010 | `dto` | todas, menos dominio (só enum) |

`rest` pode importar `dominio` só para o enum que escolhe o status da resposta.

A CI confere a tabela por `docs/arquitetura/restricoes.json`, e `scripts/ci/architecture-review.sh` confere que só `dao` fala SQL e que o domínio não conhece framework.

**Consequências.** (+) A regra de prazo, a de aviso e a de projeção se leem sem banco. (+) Recusa tem código e mensagem (`{"codigo", "mensagem"}`), com os mesmos status de antes. (−) Mais arquivos e mais métodos públicos.
