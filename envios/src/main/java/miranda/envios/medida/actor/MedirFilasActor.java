package miranda.envios.medida.actor;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import miranda.envios.medida.dao.MedidaDAO;
import org.springframework.stereotype.Component;

/** Filas internas: se crescem, algo parou. O atraso dos consumidores do Kafka já vem do cliente. */
@Component
class MedirFilasActor implements MeterBinder {

    private final MedidaDAO medidas;

    MedirFilasActor(MedidaDAO medidas) {
        this.medidas = medidas;
    }

    @Override
    public void bindTo(MeterRegistry registro) {
        Gauge.builder("miranda.brutos.pendentes", medidas::brutosPendentes).register(registro);
        Gauge.builder("miranda.outbox.pendentes", medidas::outboxPendentes).register(registro);
        Gauge.builder("miranda.outbox.atraso.segundos", medidas::atrasoDaOutboxEmSegundos).register(registro);
        Gauge.builder("miranda.revisao.abertas", medidas::revisoesAbertas).register(registro);
        Gauge.builder("miranda.reentregas.vencidas", medidas::reentregasVencidas).register(registro);
    }
}
