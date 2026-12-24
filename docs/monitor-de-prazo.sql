-- Gabarito do monitor de prazo: rode no banco de leitura. O teste ponta a ponta compara o resultado com os alertas.
select envio_id, status, ultimo_evento_em as desde
from painel_envio
where ultimo_evento_em < now() - case status
        when 'EM_TRANSITO' then interval '24 hours'
        when 'NO_CENTRO' then interval '12 hours'
        when 'SAIU_PARA_ENTREGA' then interval '6 hours'
      end
order by envio_id;
