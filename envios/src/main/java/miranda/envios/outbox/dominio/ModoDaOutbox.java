package miranda.envios.outbox.dominio;

/** Quem publica: a consulta periódica desta aplicação ou o Debezium, lendo o log do banco. */
public enum ModoDaOutbox { CONSULTA, DEBEZIUM }
