package de.medmanagement.mail;

import de.medmanagement.MedManagementProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
@DisplayName("EmailServiceImpl")
class EmailServiceImplTest {

    @Mock
    private JavaMailSender mailSender;

    @Captor
    private ArgumentCaptor<SimpleMailMessage> sentMessage;

    private final MailProperties mailProperties = new MailProperties();

    @BeforeEach
    void setUp() {
        mailProperties.setUsername("account@example.org");
    }

    @Test
    @DisplayName("uses the mail account (spring.mail.username) as sender by default")
    void senderDefaultsToMailAccount() {
        EmailServiceImpl service = new EmailServiceImpl(mailSender, mailProperties, properties(null));

        service.sendSimpleMessage("user@example.org", "MedManagement Info", "text");

        then(mailSender).should().send(sentMessage.capture());
        assertThat(sentMessage.getValue().getFrom()).isEqualTo("account@example.org");
        assertThat(sentMessage.getValue().getTo()).containsExactly("user@example.org");
        assertThat(sentMessage.getValue().getSubject()).isEqualTo("MedManagement Info");
        assertThat(sentMessage.getValue().getText()).isEqualTo("text");
    }

    @Test
    @DisplayName("uses medmanagement.mail.from as sender when configured")
    void configuredSenderWins() {
        EmailServiceImpl service = new EmailServiceImpl(mailSender, mailProperties, properties("noreply@example.org"));

        service.sendSimpleMessage("user@example.org", "subject", "text");

        then(mailSender).should().send(sentMessage.capture());
        assertThat(sentMessage.getValue().getFrom()).isEqualTo("noreply@example.org");
    }

    @Test
    @DisplayName("never sends an unresolved placeholder as sender")
    void noPlaceholderAsSender() {
        EmailServiceImpl service = new EmailServiceImpl(mailSender, mailProperties, properties(null));

        service.sendSimpleMessage("user@example.org", "subject", "text");

        then(mailSender).should().send(sentMessage.capture());
        assertThat(sentMessage.getValue().getFrom()).doesNotContain("${");
    }

    private static MedManagementProperties properties(String from) {
        return new MedManagementProperties(new MedManagementProperties.Mail(from), new MedManagementProperties.Stock(14, 8));
    }
}
