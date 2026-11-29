package de.medmanagement.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Drug dose changes")
class DrugDoseChangeTest {

    private Drug drug;

    /** Drug created 10 days ago with 100 pills and a dose of 1-0-1 (2 pills per day). */
    @BeforeEach
    void setUp() {
        drug = new Drug("MedA", 100, daysAgo(10), 1, 0, 1, false, 100, null, "alice");
    }

    @Test
    @DisplayName("without a change, consumption uses the initial dose")
    void consumptionWithoutChange() {
        // 10 days * 2 pills
        assertThat(drug.getCurrentDrugCount()).isEqualTo(80f);
        assertThat(drug.getDaysLeft()).isEqualTo(40);
    }

    @Test
    @DisplayName("days before a dose change keep the previous dose")
    void previousDoseAppliesBeforeChange() {
        // when: dose reduced to 1-0-0 four days ago
        boolean changed = drug.changeDose(1, 0, 0, daysAgo(4), "reduced");

        // then: 6 days * 2 pills + 4 days * 1 pill = 16 pills consumed
        assertThat(changed).isTrue();
        assertThat(drug.getCurrentDrugCount()).isEqualTo(84f);
        assertThat(drug.getDaysLeft()).isEqualTo(84);
        assertThat(drug.getMorningDose()).isEqualTo(1f);
        assertThat(drug.getNoonDose()).isEqualTo(0f);
        assertThat(drug.getEveningDose()).isEqualTo(0f);
    }

    @Test
    @DisplayName("a change today does not alter past consumption")
    void changeTodayKeepsPastConsumption() {
        drug.changeDose(0.5f, 0, 0, new Date(), "reduced");

        // 10 days * 2 pills, new dose of 0.5 per day only counts from today
        assertThat(drug.getCurrentDrugCount()).isEqualTo(80f);
        assertThat(drug.getDaysLeft()).isEqualTo(160);
    }

    @Test
    @DisplayName("an unchanged dose is not recorded")
    void unchangedDoseIsIgnored() {
        assertThat(drug.changeDose(1, 0, 1, daysAgo(4), "same")).isFalse();
        assertThat(drug.getCurrentDrugCount()).isEqualTo(80f);
    }

    @Test
    @DisplayName("a second change on the same day replaces the first one")
    void secondChangeOnSameDayReplacesFirst() {
        drug.changeDose(1, 0, 0, daysAgo(4), "first");
        drug.changeDose(2, 0, 1, daysAgo(4), "corrected");

        // 6 days * 2 pills + 4 days * 3 pills = 24 pills consumed
        assertThat(drug.getCurrentDrugCount()).isEqualTo(76f);
        assertThat(drug.getMorningDose()).isEqualTo(2f);
        assertThat(drug.getEveningDose()).isEqualTo(1f);
    }

    @Test
    @DisplayName("a change cannot be dated before the latest change")
    void backdatingIsRejected() {
        drug.changeDose(1, 0, 0, daysAgo(4), "reduced");

        assertThatThrownBy(() -> drug.changeDose(2, 0, 0, daysAgo(6), "too early"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Date daysAgo(int days) {
        return Date.from(LocalDate.now().minusDays(days).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
