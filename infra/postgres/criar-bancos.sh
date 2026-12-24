#!/bin/sh
# Roda só na primeira partida do volume. Cada aplicação é dona do próprio banco e não conecta nos outros.
set -eu
criar() {
  psql -v ON_ERROR_STOP=1 -U postgres -v nome="$1" -v senha="$2" <<'SQL'
create role :"nome" login password :'senha';
create database :"nome" owner :"nome";
revoke connect on database :"nome" from public;
SQL
}
criar envios "$SENHA_ENVIOS"
criar leitura "$SENHA_LEITURA"
criar reacao "$SENHA_REACAO"
