package miranda.reacao.aviso.integracao;

import miranda.reacao.aviso.dominio.Aviso;

/** Por onde o aviso sai. Além do simulado, os testes usam canais que falham. */
public interface ICanal {

    /** @throws NaoEnviado quando é certo que nada saiu */
    void enviar(Aviso aviso, String texto);
}
