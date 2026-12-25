package miranda.envios.configuracao;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Nega por padrão: só o webhook (que confere HMAC) e a saúde ficam fora do token interno. */
@Component
class AcessoInterno implements HandlerInterceptor, WebMvcConfigurer {
    private final byte[] esperado;

    AcessoInterno(Configuracao configuracao) {
        this.esperado = ("Bearer " + configuracao.tokenInterno()).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(this).addPathPatterns("/**").excludePathPatterns("/webhooks/*", "/error");
    }

    @Override
    public boolean preHandle(HttpServletRequest pedido, HttpServletResponse resposta, Object alvo) {
        String recebido = pedido.getHeader("Authorization");
        if (recebido != null && MessageDigest.isEqual(esperado, recebido.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        resposta.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return false;
    }
}
