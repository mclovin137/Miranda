package miranda.envios.envio.dto;

public record NovoEnvioDTO(String id, String transportadora, String cidadeDestino, DestinatarioDTO destinatario) {

    /** O CPF em claro só existe aqui: o banco guarda o HMAC. */
    public record DestinatarioDTO(String nome, String contato, String cpf) {

        @Override
        public String toString() {
            return "DestinatarioDTO[dados omitidos]";
        }
    }
}
