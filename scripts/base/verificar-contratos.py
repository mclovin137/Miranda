#!/usr/bin/env python3
"""Valida os exemplos e recusa mudança incompatível em relação aos esquemas publicados.

Compatível: acrescentar propriedade opcional ou tipo de evento. Incompatível: remover ou alterar qualquer
outra coisa que já foi publicada. Mudança incompatível exige esquema v2, nunca editar `publicado/`.
"""
import copy
import json
import sys
from pathlib import Path

from jsonschema import Draft202012Validator

RAIZ = Path(__file__).resolve().parents[2] / "contratos"


def ler(caminho):
    return json.loads(caminho.read_text(encoding="utf-8"))


def ramos(esquema):
    return {r["if"]["properties"]["type"]["const"]: r["then"] for r in esquema["allOf"]}


def quebras(antigo, novo, onde="$"):
    if isinstance(antigo, dict) and isinstance(novo, dict):
        erros = []
        for chave in sorted(set(antigo) | set(novo)):
            local = f"{onde}.{chave}"
            if chave in ("description", "title"):
                continue
            if chave == "allOf" and onde == "$":
                a, n = ramos(antigo), ramos(novo)
                for tipo in a:
                    erros += quebras(a[tipo], n[tipo], tipo) if tipo in n else [f"tipo removido: {tipo}"]
            elif chave not in novo:
                erros.append(f"removido: {local}")
            elif chave not in antigo:
                if not onde.endswith(".properties"):
                    erros.append(f"restrição nova: {local}")
            elif local == "$.properties.type":
                faltam = set(antigo[chave]["enum"]) - set(novo[chave]["enum"])
                erros += [f"tipo removido: {t}" for t in sorted(faltam)]
            else:
                erros += quebras(antigo[chave], novo[chave], local)
        return erros
    return [] if antigo == novo else [f"alterado: {onde}"]


def autoteste(base):
    def mudar(f):
        e = copy.deepcopy(base)
        f(e)
        return bool(quebras(base, e))

    casos = [
        ("propriedade opcional", False, lambda e: e["properties"].update(novo={"type": "string"})),
        ("campo obrigatório novo", True, lambda e: e["required"].append("tardio")),
        ("propriedade removida", True, lambda e: e["properties"].pop("tardio")),
        ("tipo removido", True, lambda e: e["allOf"].pop()),
        ("motivo alterado", True, lambda e: ramos(e)["miranda.envio.Ocorrencia"]["properties"]["data"]["properties"]["motivo"]["enum"].pop()),
        ("campos extras proibidos", True, lambda e: e.update(additionalProperties=False)),
    ]
    return [f"autoteste: {nome}" for nome, esperado, f in casos if mudar(f) != esperado]


def main():
    erros = []
    publicados = sorted((RAIZ / "esquemas/publicado").glob("*.json"))
    if not publicados:
        erros.append("nenhum esquema publicado")
    for caminho in publicados:
        atual = RAIZ / "esquemas" / caminho.name
        erros += quebras(ler(caminho), ler(atual)) if atual.exists() else [f"esquema apagado: {caminho.name}"]
        erros += autoteste(ler(caminho))
    esquema = ler(RAIZ / "esquemas/evento-envio.v1.json")
    Draft202012Validator.check_schema(esquema)
    validador = Draft202012Validator(esquema)
    validos = ler(RAIZ / "exemplos/v1/eventos.json")
    if {e["type"] for e in validos} != set(esquema["properties"]["type"]["enum"]):
        erros.append("há tipo de evento sem exemplo")
    if set(ramos(esquema)) != set(esquema["properties"]["type"]["enum"]):
        erros.append("há tipo de evento sem regra para data")
    for e in validos:
        erros += [f"{e['type']}: {x.message}" for x in validador.iter_errors(e)]
    for caso in ler(RAIZ / "exemplos/invalidos/eventos.json"):
        if validador.is_valid(caso["evento"]):
            erros.append(f"deveria recusar: {caso['motivo']}")
    print("\n".join(erros) or "contratos ok")
    return 1 if erros else 0


if __name__ == "__main__":
    sys.exit(main())
