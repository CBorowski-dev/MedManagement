package de.medmanagement.mail;

import de.medmanagement.MedManagementProperties;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class EmailServiceImpl {

    private final JavaMailSender emailSender;
    private final String from;

    /**
     * The sender address is {@code medmanagement.mail.from} if set, otherwise {@code spring.mail.username}
     * (most SMTP providers only accept the account's own address as sender).
     */
    public EmailServiceImpl(JavaMailSender emailSender, MailProperties mailProperties, MedManagementProperties properties) {
        this.emailSender = emailSender;
        String configuredFrom = properties.mail().from();
        this.from = StringUtils.hasText(configuredFrom) ? configuredFrom : mailProperties.getUsername();
    }

    public void sendSimpleMessage(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (StringUtils.hasText(from)) {
            message.setFrom(from);
        }
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        emailSender.send(message);
    }
}
