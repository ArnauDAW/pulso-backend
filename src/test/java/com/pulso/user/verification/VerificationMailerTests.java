package com.pulso.user.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

import com.pulso.business.BusinessSettingsRepository;
import com.pulso.user.entity.User;
import com.pulso.user.repository.UserRepository;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/** Con servidor de correo el código solo viaja por correo; sin él, la web lo enseña. */
class VerificationMailerTests {

    @SuppressWarnings("unchecked")
    private VerificationMailer mailer(JavaMailSender sender, String host) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        when(provider.getObject()).thenReturn(sender);
        BusinessSettingsRepository business = mock(BusinessSettingsRepository.class);
        when(business.findById(1)).thenReturn(Optional.empty());
        return new VerificationMailer(provider, business, host, "", "pulso@correo.test", "https://pulso.test");
    }

    private EmailVerificationService service(VerificationMailer mailer) {
        UserRepository users = mock(UserRepository.class);
        User ana = new User();
        ana.setName("Ana López");
        ana.setEmail("ana@pulso.test");
        ana.setPassword("hash");
        ana.setEmailVerified(false);
        when(users.findByEmail("ana@pulso.test")).thenReturn(Optional.of(ana));
        return new EmailVerificationService(mock(EmailVerificationRepository.class), users, mailer, false);
    }

    @Test
    void conServidorDeCorreoElCodigoSeEnviaYNoSeDevuelve() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));

        VerificationDelivery delivery = service(mailer(sender, "smtp.correo.test")).createVerification("ana@pulso.test");

        assertThat(delivery.demoCode()).isNull();
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        MimeMessage message = sent.getValue();
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo("ana@pulso.test");
        assertThat(message.getSubject()).matches("\\d{6} · Confirma tu correo en PULSO");
    }

    @Test
    void sinServidorDeCorreoLaWebEnsenaElCodigo() {
        JavaMailSender sender = mock(JavaMailSender.class);

        VerificationDelivery delivery = service(mailer(sender, "")).createVerification("ana@pulso.test");

        assertThat(delivery.demoCode()).matches("\\d{6}");
        verify(sender, org.mockito.Mockito.never()).send(any(MimeMessage.class));
    }
}
