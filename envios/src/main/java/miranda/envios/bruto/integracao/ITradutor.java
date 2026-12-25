package miranda.envios.bruto.integracao;

import java.util.List;
import miranda.envios.bruto.dominio.Item;

/** Traduz o formato de uma transportadora para os fatos da Miranda. */
public interface ITradutor {

    String transportadora();

    List<Item> traduzir(byte[] corpo);
}
