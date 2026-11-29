package de.medmanagement.model;

import jakarta.persistence.*;
import org.antlr.v4.runtime.misc.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Stellt das konkrete Medikament dar. Inkl. der Einnahmemenge,
 * Anzahl Tabletten und dem zugehörigen Datum der letzten Zählung.
 */
@Entity // This tells Hibernate to make a table out of this class
// Drug names are unique per user, not globally (constraint name matches the existing production schema)
@Table(name = "drugs", uniqueConstraints = @UniqueConstraint(
        name = "unique_drug_per_user", columnNames = {"name", "user_name"}))
public class Drug {

    @Id
    @GeneratedValue(strategy= GenerationType.AUTO)
    private Integer id;

    @NotNull
    private String name;
    @NotNull
    private boolean isOriginalDrug = false;
    @NotNull
    private int defaultPackageSize;
    @NotNull
    private String userName;

    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "drug_id")
    // @SortNatural
    @OrderBy("creationDate DESC")
    private List<DrugHistoryEntry> drugHistoryEntries = new ArrayList<DrugHistoryEntry>();

    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "drug_id")
    // @SortNatural
    @OrderBy("creationDate DESC")
    private List<DrugDoseHistoryEntry> drugDoseHistoryEntries = new ArrayList<DrugDoseHistoryEntry>();

    // Default constructor is needed for Hibernate
    public Drug() {}

    /**
     *
     * @param name Drug name
     * @param count Initial drug count
     * @param creationDate
     * @param morningDose Morning dose
     * @param noonDose Noon dose
     * @param eveningDose Evening dose
     * @param comment Comment
     * @param userName User name
     */
    public Drug(String name, int count, Date creationDate, float morningDose, float noonDose, float eveningDose, boolean isOriginalDrug, int defaultPackageSize, String comment, String userName) {
        this.name = name;
        this.isOriginalDrug = isOriginalDrug;
        this.defaultPackageSize = defaultPackageSize;
        this.userName = userName;

        drugHistoryEntries.add(new DrugHistoryEntry(count, creationDate, comment));
        drugDoseHistoryEntries.add(new DrugDoseHistoryEntry(morningDose, noonDose, eveningDose, creationDate, "Initial dose"));
    }

    /**
     *
     * @return
     */
    private DrugDoseHistoryEntry getLatestDrugDoseHistoryEntry() {
        return drugDoseHistoryEntries.get(0);
    }

    /**
     * Calculates the drug count on the given day by replaying every day since the
     * drug's first entry: pills become available at midnight of their date, each
     * completed day consumes the dose effective on that day, and the count never
     * drops below zero (no pills on hand means nothing can be taken).
     */
    float getCurrentDrugCount(LocalDate today) {
        Map<LocalDate, Integer> additionsPerDay = drugHistoryEntries.stream().collect(Collectors.groupingBy(
                entry -> toLocalDate(entry.getCreationDate()),
                Collectors.summingInt(DrugHistoryEntry::getCount)));

        double count = 0;
        for (LocalDate day = getFirstDay(); !day.isAfter(today); day = day.plusDays(1)) {
            count = Math.max(0, count + additionsPerDay.getOrDefault(day, 0));
            if (day.isBefore(today)) {
                count = Math.max(0, count - getDailyDose(day));
            }
        }
        return (float) count;
    }

    /**
     * Provides the number of days the drug will last on the given day.
     * Returns Integer.MAX_VALUE if the current daily dose is zero.
     */
    int getDaysLeft(LocalDate today) {
        float dailyDose = getDailyDose(today);
        if (dailyDose <= 0) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.floor(getCurrentDrugCount(today) / dailyDose);
    }

    /** Daily dose effective on the given day (newest dose entry dated on or before that day). */
    private float getDailyDose(LocalDate day) {
        return drugDoseHistoryEntries.stream()
                .filter(entry -> !toLocalDate(entry.getCreationDate()).isAfter(day))
                .max(Comparator.comparing(DrugDoseHistoryEntry::getCreationDate))
                .map(entry -> entry.getMorningDose() + entry.getNoonDose() + entry.getEveningDose())
                .orElse(0f);
    }

    /** The day the drug was created (day of the initial dose). */
    private LocalDate getCreationDay() {
        return drugDoseHistoryEntries.stream()
                .map(entry -> toLocalDate(entry.getCreationDate()))
                .min(Comparator.naturalOrder())
                .orElseThrow();
    }

    /** The earliest day with a count or dose entry. */
    private LocalDate getFirstDay() {
        return Stream.concat(
                        drugHistoryEntries.stream().map(DrugHistoryEntry::getCreationDate),
                        drugDoseHistoryEntries.stream().map(DrugDoseHistoryEntry::getCreationDate))
                .map(Drug::toLocalDate)
                .min(Comparator.naturalOrder())
                .orElseThrow();
    }

    /** Converts a date to a calendar day in the system time zone. */
    private static LocalDate toLocalDate(Date date) {
        return Instant.ofEpochMilli(date.getTime()).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /**
     * Counts calendar days between two dates (in the system time zone), so that days
     * with 23 or 25 hours (daylight saving time changes) still count as one day.
     */
    private static long daysBetween(Date from, Date to) {
        return ChronoUnit.DAYS.between(toLocalDate(from), toLocalDate(to));
    }

    /**
     * Changes the daily dose from the given date on. Consumption before that date is
     * still calculated with the previous dose. Like the initial dose, a change takes
     * effect at midnight of the change date; a second change on the same day replaces
     * the first one.
     *
     * @param changeDate date of the change; must not be before the latest dose change
     * @return true if the dose was changed, false if it equals the current dose
     */
    public boolean changeDose(float morningDose, float noonDose, float eveningDose, Date changeDate, String comment) {
        DrugDoseHistoryEntry latest = getLatestDrugDoseHistoryEntry();
        if (latest.getMorningDose() == morningDose
                && latest.getNoonDose() == noonDose
                && latest.getEveningDose() == eveningDose) {
            return false;
        }
        long daysSinceLatestChange = daysBetween(latest.getCreationDate(), changeDate);
        if (daysSinceLatestChange < 0) {
            throw new IllegalArgumentException("A dose change cannot be dated before the latest dose change");
        }
        if (daysSinceLatestChange == 0) {
            latest.setMorningDose(morningDose);
            latest.setNoonDose(noonDose);
            latest.setEveningDose(eveningDose);
            latest.setComment(comment);
        } else {
            // Keep the list ordered by creation date, newest first (see @OrderBy)
            drugDoseHistoryEntries.add(0, new DrugDoseHistoryEntry(morningDose, noonDose, eveningDose, changeDate, comment));
        }
        return true;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public float getMorningDose() {
        return getLatestDrugDoseHistoryEntry().getMorningDose();
    }

    public float getNoonDose() {
        return getLatestDrugDoseHistoryEntry().getNoonDose();
    }

    public float getEveningDose() {
        return getLatestDrugDoseHistoryEntry().getEveningDose();
    }

    public boolean isOriginalDrug() {
        return isOriginalDrug;
    }

    public void setOriginalDrug(boolean originalDrug) {
        isOriginalDrug = originalDrug;
    }

    public int getDefaultPackageSize() {
        return defaultPackageSize;
    }

    public void setDefaultPackageSize(int defaultPackageSize) {
        this.defaultPackageSize = defaultPackageSize;
    }

    /**
     * Adds (or, with a negative count, removes) pills that are available from the given day on.
     * The day may lie in the past, e.g. when a purchase is entered later.
     *
     * @param count number of pills; negative to correct the count downwards
     * @param availableFrom day the pills were purchased and became available
     * @throws IllegalArgumentException if the day is missing, in the future or before the drug was created
     */
    public void addDrugCount(int count, LocalDate availableFrom, String comment) {
        addDrugCount(count, availableFrom, comment, LocalDate.now());
    }

    void addDrugCount(int count, LocalDate availableFrom, String comment, LocalDate today) {
        if (availableFrom == null) {
            throw new IllegalArgumentException("Please enter the date from which the pills are available.");
        }
        if (availableFrom.isAfter(today)) {
            throw new IllegalArgumentException("The date must not be in the future.");
        }
        if (availableFrom.isBefore(getCreationDay())) {
            throw new IllegalArgumentException("The date must not be before the drug was created (" + getCreationDay() + ").");
        }
        Date date = Date.from(availableFrom.atStartOfDay(ZoneId.systemDefault()).toInstant());
        drugHistoryEntries.add(new DrugHistoryEntry(count, date, comment));
    }

    /**
     * Provides the day count since the first logged count entry for this drug.
     * @return day count
     */
    public int getDaysOff() {
        LocalDate firstCountDay = drugHistoryEntries.stream()
                .map(entry -> toLocalDate(entry.getCreationDate()))
                .min(Comparator.naturalOrder())
                .orElseThrow();
        return (int) ChronoUnit.DAYS.between(firstCountDay, LocalDate.now());
    }

    /**
     * Provides the number of days the drug will last.
     * @return day count, Integer.MAX_VALUE if the current daily dose is zero
     */
    public int getDaysLeft() {
        return getDaysLeft(LocalDate.now());
    }

    /**
     * Provides the current drug count (never negative).
     * @return current drug count
     */
    public float getCurrentDrugCount() {
        return getCurrentDrugCount(LocalDate.now());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Drug drug = (Drug) o;
        return name.equals(drug.name);
    }

}