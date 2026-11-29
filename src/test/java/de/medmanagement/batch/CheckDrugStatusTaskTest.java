package de.medmanagement.batch;

import de.medmanagement.MedManagementProperties;
import de.medmanagement.mail.EmailServiceImpl;
import de.medmanagement.model.Drug;
import de.medmanagement.model.UserDataService;
import de.medmanagement.rights.User;
import de.medmanagement.rights.UsersRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("CheckDrugStatusTask warning threshold")
class CheckDrugStatusTaskTest {

    @Mock
    private UsersRepository usersRepository;

    @Mock
    private UserDataService userDataService;

    @Mock
    private EmailServiceImpl emailService;

    @InjectMocks
    private CheckDrugStatusTask task;

    private final User user = new User("Udo", "User", "udo@example.org", "udo", "hash",
            "Street 1\nCity", "1", false, false, false, false);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(task, "performJob", "true");
        ReflectionTestUtils.setField(task, "properties", new MedManagementProperties(
                new MedManagementProperties.Mail(null), new MedManagementProperties.Stock(14, 8)));
        given(usersRepository.findAll()).willReturn(List.of(user));
    }

    @Test
    @DisplayName("notifies the user when a drug has fewer days left than the warning threshold")
    void notifiesBelowThreshold() throws Exception {
        // given: 26 pills at 2 per day -> 13 days left
        given(userDataService.getDrugs("udo")).willReturn(drugsWithPills(26));

        // when
        task.execute(null, null);

        // then
        then(emailService).should().sendSimpleMessage(eq("udo@example.org"), eq("MedManagement Info"), contains("MedA: 13"));
    }

    @Test
    @DisplayName("does not notify the user when a drug lasts exactly the warning threshold")
    void noNotificationAtThreshold() throws Exception {
        // given: 28 pills at 2 per day -> 14 days left
        given(userDataService.getDrugs("udo")).willReturn(drugsWithPills(28));

        // when
        task.execute(null, null);

        // then
        then(emailService).should(never()).sendSimpleMessage(anyString(), anyString(), anyString());
    }

    private static ArrayList<Drug> drugsWithPills(int pills) {
        Drug drug = new Drug("MedA", pills, new Date(), 1, 0, 1, false, 100, null, "udo");
        assertThat(drug.getDaysLeft()).isEqualTo(pills / 2);
        return new ArrayList<>(List.of(drug));
    }
}
