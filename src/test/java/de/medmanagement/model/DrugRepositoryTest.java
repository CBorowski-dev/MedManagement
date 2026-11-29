package de.medmanagement.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@DisplayName("DrugRepository")
class DrugRepositoryTest {

    @Autowired
    private DrugRepository drugRepository;

    @Autowired
    private TestEntityManager entityManager;

    private static Date daysAgo(int days) {
        return Date.from(LocalDate.now().minusDays(days).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private Drug alicesDrug;

    @BeforeEach
    void setUp() {
        alicesDrug = drugRepository.save(new Drug("MedA", 100, new Date(), 1, 0, 1, false, 100, null, "alice"));
    }

    @Test
    @DisplayName("findByIdAndUserName finds the drug for its owner")
    void findsDrugForOwner() {
        assertThat(drugRepository.findByIdAndUserName(alicesDrug.getId(), "alice"))
                .hasValueSatisfying(drug -> assertThat(drug.getName()).isEqualTo("MedA"));
    }

    @Test
    @DisplayName("findByIdAndUserName finds nothing for another user")
    void findsNothingForOtherUser() {
        assertThat(drugRepository.findByIdAndUserName(alicesDrug.getId(), "bob")).isEmpty();
    }

    @Test
    @DisplayName("different users may have a drug with the same name")
    void sameNameForDifferentUsersIsAllowed() {
        drugRepository.saveAndFlush(new Drug("MedA", 50, new Date(), 1, 0, 0, false, 50, null, "bob"));

        assertThat(drugRepository.findAllByUserName("alice")).extracting(Drug::getName).containsExactly("MedA");
        assertThat(drugRepository.findAllByUserName("bob")).extracting(Drug::getName).containsExactly("MedA");
    }

    @Test
    @DisplayName("a dose change is persisted as a new history entry and reloaded in order")
    void doseChangeIsPersistedAsHistory() {
        // given: 100 pills, 1-0-1 since 10 days, reduced to 1-0-0 four days ago
        Drug drug = new Drug("MedB", 100, daysAgo(10), 1, 0, 1, false, 100, null, "alice");
        drug.changeDose(1, 0, 0, daysAgo(4), "reduced");
        Integer id = drugRepository.saveAndFlush(drug).getId();
        entityManager.clear();

        // when
        Drug reloaded = drugRepository.findById(id).orElseThrow();

        // then: 6 days * 2 pills + 4 days * 1 pill = 16 pills consumed
        assertThat(reloaded.getCurrentDrugCount()).isEqualTo(84f);
        assertThat(reloaded.getEveningDose()).isEqualTo(0f);
    }

    @Test
    @DisplayName("the same user cannot have two drugs with the same name")
    void sameNameForSameUserIsRejected() {
        Drug duplicate = new Drug("MedA", 50, new Date(), 1, 0, 0, false, 50, null, "alice");

        assertThatThrownBy(() -> drugRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
