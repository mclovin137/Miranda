package miranda.envios.comum;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** O PostgreSQL recebe {@code timestamptz} como {@link OffsetDateTime} em UTC. */
public final class Instantes {

    private Instantes() {}

    public static OffsetDateTime paraBanco(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }

    public static Instant doBanco(ResultSet linha, String coluna) throws SQLException {
        return linha.getObject(coluna, OffsetDateTime.class).toInstant();
    }
}
