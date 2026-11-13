package com.horizon.Cosplayforge.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Slf4j
@Service
public class EmailService {

    private final ObjectProvider<JavaMailSender> smtp;
    private final String remetente;
    private final String baseUrl;

    public EmailService(ObjectProvider<JavaMailSender> smtp,
                        @Value("${app.mail.from}") String remetente,
                        @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.smtp = smtp;
        this.remetente = remetente;
        this.baseUrl = baseUrl;
    }

    public void enviarConfirmacaoCadastro(String para, String nome, String token) {
        String link = baseUrl + "/cadastro?confirmar=" + token;

        JavaMailSender sender = smtp.getIfAvailable();
        if (sender == null) {
            // Modo desenvolvimento: sem SMTP,
            // o link aparece no console o da API serve para o Postman

            log.info("[SMTP OFF] Confirmação de {} | página: {} | API: {}/api/auth/confirmar-email?token={}",
                    para, link, baseUrl, token);
            return;
        }

        try {
            MimeMessage mensagem = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensagem, true, "UTF-8");
            helper.setFrom(remetente);
            helper.setTo(para);
            helper.setSubject("Confirme seu cadastro no CosplayForge");
            helper.setText(texto(nome, link), html(nome, link)); // versão simples + versão HTML
            sender.send(mensagem);
            log.info("E-mail de confirmação enviado para {}", para);
        } catch (MessagingException | MailException e) {
            // Não derruba o cadastro: o usuário pode pedir "Reenviar link"
            log.warn("Não foi possível enviar o e-mail de confirmação para {}: {}", para, e.getMessage());
        }
    }

    private String texto(String nome, String link) {
        return """
                Olá, %s!

                Para ativar sua conta no CosplayForge, abra o link abaixo (ele vale por 24 horas):
                %s

                Se você não criou esta conta, ignore este e-mail.
                """.formatted(nome, link);
    }

    private String html(String nome, String link) {
        String nomeSeguro = HtmlUtils.htmlEscape(nome); // o nome vem do usuário: nunca entra cru no HTML
        return """
                <div style="font-family:Arial,sans-serif;max-width:480px;margin:auto;color:#1f2937">
                  <h2 style="color:#6d28d9">CosplayForge</h2>
                  <p>Olá, <strong>%s</strong>!</p>
                  <p>Para ativar sua conta, confirme seu e-mail:</p>
                  <p><a href="%s" style="background:#6d28d9;color:#ffffff;padding:12px 20px;border-radius:8px;text-decoration:none;display:inline-block">Confirmar e-mail</a></p>
                  <p style="font-size:13px;color:#6b7280">O link vale por 24 horas. Se o botão não funcionar, copie e cole este endereço no navegador:<br>%s</p>
                  <p style="font-size:13px;color:#6b7280">Se você não criou esta conta, ignore este e-mail.</p>
                </div>
                """.formatted(nomeSeguro, link, link);
    }
}