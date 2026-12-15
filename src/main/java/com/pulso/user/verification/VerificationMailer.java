package com.pulso.user.verification;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

import com.pulso.business.BusinessSettings;
import com.pulso.business.BusinessSettingsRepository;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * Envía por correo los códigos de verificación (confirmar el correo al registrarse, activar
 * una cuenta de recepción y recuperar la contraseña).
 *
 * <p>Solo envía si hay un servidor SMTP configurado ({@code PULSO_MAIL_HOST}). Sin él, como en
 * la demo local, {@link #enabled()} es falso y la web enseña el código en pantalla.
 */
@Component
public class VerificationMailer {

    /** Para qué es el código: cambia el asunto y el texto del correo. */
    public enum Purpose {
        EMAIL_CONFIRMATION("Confirma tu correo", "Para terminar de crear tu cuenta, introduce este código en la web:"),
        ACTIVATION("Activa tu cuenta", "Para activar la cuenta que te creamos en recepción, introduce este código y elige tu contraseña:"),
        PASSWORD_RESET("Recupera tu contraseña", "Para crear una contraseña nueva, introduce este código en la web:");

        final String subject;
        final String intro;

        Purpose(String subject, String intro) {
            this.subject = subject;
            this.intro = intro;
        }
    }

    private static final Logger logger = LoggerFactory.getLogger(VerificationMailer.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final BusinessSettingsRepository business;
    private final String host;
    private final String from;
    private final String username;
    private final String publicUrl;

    public VerificationMailer(
            ObjectProvider<JavaMailSender> mailSender,
            BusinessSettingsRepository business,
            @Value("${spring.mail.host:}") String host,
            @Value("${app.mail.from:}") String from,
            @Value("${spring.mail.username:}") String username,
            @Value("${app.public-url:}") String publicUrl) {
        this.mailSender = mailSender;
        this.business = business;
        this.host = host;
        this.from = from;
        this.username = username;
        this.publicUrl = publicUrl;
    }

    /** Hay servidor de correo: los códigos se envían y la web no los ve. */
    public boolean enabled() {
        return host != null && !host.isBlank() && mailSender.getIfAvailable() != null;
    }

    /**
     * Envía el código. Si el servidor de correo falla se lanza un 503: la transacción que lo
     * llama se deshace y el socio puede volver a intentarlo.
     */
    public void send(String email, String name, String code, int minutes, Purpose purpose) {
        String gym = gymName();
        String color = business.findById(1).map(BusinessSettings::getPrimaryColor)
                .filter(c -> c != null && c.matches("#[0-9a-fA-F]{6}"))
                .orElse("#ff5a36");
        String greeting = name == null || name.isBlank() ? "Hola" : "Hola, " + name.trim().split("\\s+")[0];

        try {
            MimeMessage message = mailSender.getObject().createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setTo(email);
            helper.setFrom(from == null || from.isBlank() ? username : from, gym);
            helper.setSubject(code + " · " + purpose.subject + " en " + gym);
            helper.setText(plainText(greeting, gym, code, minutes, purpose), html(greeting, gym, color, code, minutes, purpose));
            mailSender.getObject().send(message);
            logger.info("Código de verificación ({}) enviado por correo", purpose);
        } catch (MailException | MessagingException | java.io.UnsupportedEncodingException e) {
            logger.error("No se ha podido enviar el correo de verificación: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No hemos podido enviarte el correo. Inténtalo de nuevo en unos minutos.");
        }
    }

    private String gymName() {
        return business.findById(1).map(BusinessSettings::getName)
                .filter(n -> n != null && !n.isBlank())
                .orElse("PULSO");
    }

    private String plainText(String greeting, String gym, String code, int minutes, Purpose purpose) {
        return greeting + ":\n\n"
                + purpose.intro + "\n\n"
                + "    " + code + "\n\n"
                + "Caduca en " + minutes + " minutos.\n\n"
                + "Si no has sido tú, ignora este correo: sin el código nadie puede usar tu dirección.\n\n"
                + gym + (publicUrl == null || publicUrl.isBlank() ? "" : " · " + publicUrl) + "\n";
    }

    private String html(String greeting, String gym, String color, String code, int minutes, Purpose purpose) {
        String g = HtmlUtils.htmlEscape(gym);
        String link = publicUrl == null || publicUrl.isBlank() ? ""
                : "<p style=\"margin:24px 0 0;font-size:13px;color:#8a8f98\"><a href=\"" + HtmlUtils.htmlEscape(publicUrl)
                        + "\" style=\"color:#8a8f98\">" + HtmlUtils.htmlEscape(publicUrl.replaceFirst("^https?://", "")) + "</a></p>";
        return """
                <!doctype html>
                <html lang="es"><body style="margin:0;padding:0;background:#f3f3f1;font-family:Arial,Helvetica,sans-serif;color:#16181d">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#f3f3f1;padding:32px 12px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#ffffff;border-radius:16px;overflow:hidden">
                <tr><td style="background:#16181d;padding:22px 28px;color:#ffffff;font-size:20px;font-weight:800;letter-spacing:2px">%s
                <div style="height:3px;width:48px;margin-top:10px;background:%s;border-radius:2px"></div></td></tr>
                <tr><td style="padding:28px">
                <p style="margin:0 0 6px;font-size:13px;font-weight:700;letter-spacing:1px;text-transform:uppercase;color:%s">%s</p>
                <p style="margin:0 0 18px;font-size:16px;line-height:1.5">%s:<br>%s</p>
                <p style="margin:0 0 18px;padding:16px;border-radius:12px;background:#f3f3f1;text-align:center;font-size:34px;font-weight:800;letter-spacing:10px;font-family:'Courier New',monospace">%s</p>
                <p style="margin:0;font-size:14px;line-height:1.5;color:#555b66">Caduca en %d minutos. Si no has sido tú, ignora este correo: sin el código nadie puede usar tu dirección.</p>
                %s
                </td></tr></table>
                </td></tr></table>
                </body></html>
                """.formatted(g, color, color, HtmlUtils.htmlEscape(purpose.subject), HtmlUtils.htmlEscape(greeting),
                HtmlUtils.htmlEscape(purpose.intro), code, minutes, link);
    }
}
