package miranda.leitura.comum;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Único lugar que liga uma recusa a um status HTTP. */
@RestControllerAdvice
class Erros {

    @ExceptionHandler
    ResponseEntity<ErroDTO> recusar(Recusa recusa) {
        HttpStatus status = switch (recusa.motivo()) {
            case ENTRADA_INVALIDA -> HttpStatus.BAD_REQUEST;
            case NAO_AUTORIZADO -> HttpStatus.UNAUTHORIZED;
            case NAO_ENCONTRADO -> HttpStatus.NOT_FOUND;
        };
        return ResponseEntity.status(status).body(new ErroDTO(recusa.motivo().name(), recusa.getMessage()));
    }
}
