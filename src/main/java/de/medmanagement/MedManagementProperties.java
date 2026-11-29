package de.medmanagement;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Application settings with the prefix {@code medmanagement}. All values have defaults,
 * so nothing has to be configured.
 *
 * @param mail  e-mail settings
 * @param stock thresholds for the remaining days of a drug
 */
@ConfigurationProperties(prefix = "medmanagement")
public record MedManagementProperties(@DefaultValue Mail mail, @DefaultValue Stock stock) {

    /**
     * @param from sender address of notification e-mails; if empty, {@code spring.mail.username} is used
     */
    public record Mail(String from) {
    }

    /**
     * @param warningDays  below this number of days left, a drug is shown orange and the user is notified by e-mail
     * @param criticalDays below this number of days left, a drug is shown red
     */
    public record Stock(@DefaultValue("14") int warningDays, @DefaultValue("8") int criticalDays) {
    }
}
