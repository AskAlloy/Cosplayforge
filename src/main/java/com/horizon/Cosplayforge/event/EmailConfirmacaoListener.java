package com.horizon.Cosplayforge.event;

import com.horizon.Cosplayforge.service.EmailService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class EmailConfirmacaoListener {

    private final EmailService emailService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitarConfirmacao(ConfirmacaoDeEmailSolicitadaEvent evento){
       emailService.enviarConfirmacaoCadastro(evento.email(),evento.nome(),evento.token());
    }
}
