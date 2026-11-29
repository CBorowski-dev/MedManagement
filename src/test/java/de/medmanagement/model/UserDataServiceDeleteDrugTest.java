package de.medmanagement.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserDataService#deleteDrug ownership check")
class UserDataServiceDeleteDrugTest {

    private static final String OWNER = "alice";
    private static final String OTHER_USER = "bob";
    private static final int DRUG_ID = 42;

    @Mock
    private DrugRepository drugRepository;

    @InjectMocks
    private UserDataService userDataService;

    private Drug alicesDrug;

    @BeforeEach
    void setUp() {
        alicesDrug = new Drug("MedA", 100, new Date(), 1, 0, 1, false, 100, null, OWNER);
        alicesDrug.setId(DRUG_ID);
    }

    @Test
    @DisplayName("deletes a drug that belongs to the user")
    void deletesOwnDrug() {
        // given
        given(drugRepository.findByIdAndUserName(DRUG_ID, OWNER)).willReturn(Optional.of(alicesDrug));

        // when
        boolean deleted = userDataService.deleteDrug(DRUG_ID, OWNER);

        // then
        assertThat(deleted).isTrue();
        then(drugRepository).should().delete(alicesDrug);
    }

    @Test
    @DisplayName("does not delete a drug that belongs to another user")
    void doesNotDeleteOtherUsersDrug() {
        // given
        given(drugRepository.findByIdAndUserName(DRUG_ID, OTHER_USER)).willReturn(Optional.empty());

        // when
        boolean deleted = userDataService.deleteDrug(DRUG_ID, OTHER_USER);

        // then
        assertThat(deleted).isFalse();
        then(drugRepository).should(never()).delete(any());
        then(drugRepository).should(never()).deleteById(anyInt());
    }

    @Test
    @DisplayName("removes the deleted drug from the user's cached drug list")
    void removesDrugFromCache() {
        // given
        given(drugRepository.findAllByUserName(OWNER)).willReturn(List.of(alicesDrug));
        userDataService.getDrugs(OWNER); // populate cache
        given(drugRepository.findByIdAndUserName(DRUG_ID, OWNER)).willReturn(Optional.of(alicesDrug));

        // when
        userDataService.deleteDrug(DRUG_ID, OWNER);

        // then
        assertThat(userDataService.containsDrug("MedA", OWNER)).isFalse();
    }

    @Test
    @DisplayName("ignores a missing drug id")
    void ignoresNullId() {
        assertThat(userDataService.deleteDrug(null, OWNER)).isFalse();
        then(drugRepository).shouldHaveNoInteractions();
    }
}
