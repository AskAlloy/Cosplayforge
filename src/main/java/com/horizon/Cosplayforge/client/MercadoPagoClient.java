package com.horizon.Cosplayforge.client;

import com.horizon.Cosplayforge.exception.RegraNegocioException;
import com.horizon.Cosplayforge.exception.ServicoExternoException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.Map;
import java.util.regex.*;

@Slf4j
@Component
public class MercadoPagoClient {



    private final RestClient rest;

    public MercadoPagoClient(@Value("${mercadopago.url}") String url,
                             @Value("${mercadopago.access-token}") String token){
        var http = java.net.http.HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        var factory = new org.springframework.http.client.JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(15));

        this.rest = RestClient.builder().baseUrl(url).requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token).build();
    }


    @SuppressWarnings("unchecked")
    public Map<String, Object> criarOrder(Map<String, Object> body, String idempotencyKey) {
        try {
            return rest.post().uri("/v1/orders")
                    .header("X-Idempotency-Key", idempotencyKey)
                    .contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().body(Map.class);
        } catch (HttpClientErrorException e) {
            String corpo = e.getResponseBodyAsString();
            log.warn("MP respondeu {}: {}", e.getStatusCode(), corpo);
            if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 403) {
                throw new ServicoExternoException("Pagamento indisponível: o Mercado Pago recusou as credenciais (" + extrairMotivo(corpo) + ").");
            }
            throw new RegraNegocioException("Mercado Pago: " + extrairMotivo(corpo));
        } catch (RestClientException e) {
            log.warn("Falha ao falar com o MP: {}", e.toString());
            throw new ServicoExternoException("Pagamento indisponível no momento. Tente novamente em instantes.");
        }
    }

    private String extrairMotivo(String corpo) {
        String msg = busca(corpo, "\"message\"\\s*:\\s*\"([^\"]*)\"");
        String causa = busca(corpo, "\"description\"\\s*:\\s*\"([^\"]*)\"");
        if (!causa.isBlank()) return msg.isBlank() ? causa : msg + " (" + causa + ")";
        return msg.isBlank() ? "pagamento não autorizado." : msg;
    }

    private String busca(String texto, String regex) {
        Matcher m = Pattern.compile(regex).matcher(texto == null ? "" : texto);
        return m.find() ? m.group(1) : "";
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> buscarOrder(String orderId) {
        try {
            return rest.get().uri("/v1/orders/{id}", orderId).retrieve().body(Map.class);
        } catch (RestClientException e) {
            throw new ServicoExternoException("Não foi possível consultar o pagamento agora.");
        }
    }

}// final do client
