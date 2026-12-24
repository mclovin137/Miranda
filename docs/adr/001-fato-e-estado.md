# ADR 001: fato sempre gravado, estado decidido à parte

**Situação:** proposta (24/12/2026). Os dois primeiros itens vêm da especificação; os três últimos são escolhas feitas na implementação e aguardam o dono.

A máquina de estados do caderno recusava casos reais: etapa pulada, avaria em trânsito, entrega logo após ocorrência, volta ao centro. A regra passa a ser:

1. Todo fato entra no histórico. Antes do fim, o estado pode ir de qualquer etapa para qualquer outra.
2. Depois de `ENTREGUE` ou `DEVOLVIDO` nada muda; o fato entra como tardio.
3. Fato com instante anterior ao último aplicado também entra como tardio e não volta o estado. Exceção: `Entregue` e `Devolvido` sempre finalizam, porque o relógio da transportadora pode estar atrasado.
4. Só destinatário ausente e endereço não encontrado contam como tentativa. Avaria não conta: ninguém tentou entregar.
5. `DevolucaoSolicitada` marca o pedido sem mudar o estado. Se o destinatário receber depois do pedido, vale a entrega.
