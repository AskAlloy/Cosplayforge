package com.horizon.Cosplayforge.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.horizon.Cosplayforge.security.UsuarioLogado;
import com.horizon.Cosplayforge.service.PagamentoService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class PagamentoController {

    private final PagamentoService service;

    @Value("${mercadopago.public-key}")
    private String publicKey;

    @Value("${mercadopago.webhook-secret}")
    private String webhookSecret;

    @GetMapping("/api/pagamentos/config")
    public Map<String, String> config() {
        return Map.of("publicKey", publicKey);
    }

    @PostMapping("/api/pedidos/{id}/pagamento")
    public Map<String, Object> pagar(@AuthenticationPrincipal UsuarioLogado u,
                                     @PathVariable("id") Long id,
                                     @RequestBody Map<String, Object> formData) {
        return service.pagar(u.id(), id, formData);
    }

    @PostMapping("/api/pagamentos/webhook")
    public ResponseEntity<Void> webhook(@RequestHeader("x-signature") String assinatura,
                                        @RequestHeader("x-request-id") String requestId,
                                        @RequestParam("data.id") String dataId,
                                        @RequestParam(value = "type", required = false) String tipo) {
        if (!assinaturaValida(assinatura, requestId, dataId)) {
            return ResponseEntity.status(401).build();
        }
        if ("order".equals(tipo)) {
            service.sincronizarOrder(dataId);
        }
        return ResponseEntity.ok().build();
    }

    private boolean assinaturaValida(String assinatura, String requestId, String dataId) {
        try {
            String ts = null, v1 = null;
            for (String parte : assinatura.split(",")) {
                String[] kv = parte.trim().split("=", 2);
                if (kv.length != 2) continue;
                if (kv[0].equals("ts")) ts = kv[1];
                else if (kv[0].equals("v1")) v1 = kv[1];
            }
            if (ts == null || v1 == null) return false;

            String manifesto = "id:" + dataId.toLowerCase() + ";request-id:" + requestId + ";ts:" + ts + ";";
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String calculado = HexFormat.of().formatHex(mac.doFinal(manifesto.getBytes(StandardCharsets.UTF_8)));

            return MessageDigest.isEqual(calculado.getBytes(StandardCharsets.UTF_8),
                    v1.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }
}