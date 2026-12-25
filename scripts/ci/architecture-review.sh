#!/usr/bin/env bash
# architecture-review: fronteiras entre aplicações. Cada uma só conhece a si mesma e a contratos.
set -euo pipefail
cd "$(dirname "$0")/../.."
falhas=0
for app in envios leitura reacao; do
  for outra in envios leitura reacao; do
    [ "$app" != "$outra" ] || continue
    if grep -rnE "import (static )?miranda\.$outra\b" "$app/src"; then echo "$app depende de $outra" >&2; falhas=1; fi
    if grep -nE "<artifactId>$outra</artifactId>" "$app/pom.xml"; then echo "$app declara $outra no pom" >&2; falhas=1; fi
  done
  test -d "$app/src/main/java" || { echo "$app sem código: verificação sem alcance" >&2; exit 2; }
done
if grep -rnE 'import (org\.springframework|miranda\.(envios|leitura|reacao|simulador))' contratos/src/main; then
  echo "contratos não pode depender de framework nem de aplicação" >&2; falhas=1
fi
java() { git ls-files -co --exclude-standard "*/src/main/java/miranda/**/$1/*.java"; }
[ "$(java dao | wc -l)" -ge 5 ] && [ "$(java dominio | wc -l)" -ge 5 ] || { echo "camadas não encontradas: verificação sem alcance" >&2; exit 2; }
if git grep --untracked -nE '\bjdbc\.sql\(' -- '*/src/main/*.java' | grep -v '/dao/'; then echo "SQL só em dao" >&2; falhas=1; fi
if java dominio | xargs grep -nE '^import (static )?(org\.|java\.sql|jakarta|tools\.jackson|com\.fasterxml)'; then echo "domínio não conhece framework, JDBC nem serialização" >&2; falhas=1; fi
if java service | xargs grep -nE '^import (static )?(jakarta\.servlet|java\.sql|java\.net|org\.springframework\.(jdbc|web|http|kafka)|org\.apache)'; then echo "service não conhece HTTP, banco nem fila" >&2; falhas=1; fi
[ "$falhas" = 0 ] && echo "fronteiras ok"
exit "$falhas"
