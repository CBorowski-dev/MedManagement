package de.medmanagement.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Drug stock calculation")
class DrugStockTest {

    private static final LocalDate OCT_01 = LocalDate.of(2026, 10, 1);
    private static final LocalDate OCT_05 = LocalDate.of(2026, 10, 5);
    private static final LocalDate OCT_11 = LocalDate.of(2026, 10, 11);
    private static final LocalDate OCT_15 = LocalDate.of(2026, 10, 15);
    private static final LocalDate OCT_20 = LocalDate.of(2026, 10, 20);

    private Drug drug;

    /** 20 pills on 01.10.2026, dose 1-0-1 (2 pills per day). */
    @BeforeEach
    void setUp() {
        drug = new Drug("MedA", 20, toDate(OCT_01), 1, 0, 1, false, 20, null, "alice");
    }

    @Test
    @DisplayName("pills run out after 10 days")
    void pillsRunOut() {
        assertThat(drug.getCurrentDrugCount(OCT_05)).isEqualTo(12f);
        assertThat(drug.getCurrentDrugCount(OCT_11)).isEqualTo(0f);
        assertThat(drug.getDaysLeft(OCT_11)).isZero();
    }

    @Test
    @DisplayName("the count never drops below zero while no pills are on hand")
    void countNeverNegative() {
        assertThat(drug.getCurrentDrugCount(OCT_15)).isEqualTo(0f);
        assertThat(drug.getDaysLeft(OCT_15)).isZero();
    }

    @Test
    @DisplayName("pills bought after running out restart consumption on their date, even when entered later")
    void restockAfterRunningOut() {
        // given: 20 new pills available from 15.10., entered on 20.10.
        drug.addDrugCount(20, OCT_15, "new package", OCT_20);

        // then: 15.10.-19.10. = 5 days * 2 pills consumed from the new package
        assertThat(drug.getCurrentDrugCount(OCT_15)).isEqualTo(20f);
        assertThat(drug.getCurrentDrugCount(OCT_20)).isEqualTo(10f);
        assertThat(drug.getDaysLeft(OCT_20)).isEqualTo(5);
    }

    @Test
    @DisplayName("pills bought while pills are still on hand are added to the existing count")
    void restockWhilePillsOnHand() {
        // given: 12 pills left on 05.10. (4 days * 2 consumed) when 20 new pills arrive
        drug.addDrugCount(20, OCT_05, "new package", OCT_20);

        // then: 12 + 20 = 32 on 05.10., no gap in consumption: 32 - 10 days * 2 = 12 on 15.10., 2 on 20.10.
        assertThat(drug.getCurrentDrugCount(OCT_05)).isEqualTo(32f);
        assertThat(drug.getCurrentDrugCount(OCT_15)).isEqualTo(12f);
        assertThat(drug.getCurrentDrugCount(OCT_20)).isEqualTo(2f);
    }

    @Test
    @DisplayName("a negative correction cannot make the count negative")
    void negativeCorrectionStopsAtZero() {
        drug.addDrugCount(-50, OCT_05, "lost package", OCT_20);
        drug.addDrugCount(20, OCT_15, "new package", OCT_20);

        assertThat(drug.getCurrentDrugCount(OCT_05)).isEqualTo(0f);
        assertThat(drug.getCurrentDrugCount(OCT_20)).isEqualTo(10f);
    }

    @Test
    @DisplayName("the purchase date must not be in the future")
    void futureDateIsRejected() {
        assertThatThrownBy(() -> drug.addDrugCount(20, OCT_20.plusDays(1), "too early", OCT_20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("future");
    }

    @Test
    @DisplayName("the purchase date must not be before the drug was created")
    void dateBeforeCreationIsRejected() {
        assertThatThrownBy(() -> drug.addDrugCount(20, OCT_01.minusDays(1), "too old", OCT_20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2026-10-01");
    }

    @Test
    @DisplayName("a missing purchase date is rejected")
    void missingDateIsRejected() {
        assertThatThrownBy(() -> drug.addDrugCount(20, null, "no date", OCT_20))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a daily dose of zero lasts indefinitely")
    void zeroDoseLastsIndefinitely() {
        Drug paused = new Drug("MedZ", 20, toDate(OCT_01), 0, 0, 0, false, 20, null, "alice");

        assertThat(paused.getCurrentDrugCount(OCT_20)).isEqualTo(20f);
        assertThat(paused.getDaysLeft(OCT_20)).isEqualTo(Integer.MAX_VALUE);
    }

    private static Date toDate(LocalDate day) {
        return Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
