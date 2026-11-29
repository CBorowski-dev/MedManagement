package de.medmanagement.model;

import jakarta.persistence.*;
import org.antlr.v4.runtime.misc.NotNull;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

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
     *
     * @return
     */
    private int getConsumedDrugCount() {
        int consumedDrugCount = 0;
        DrugDoseHistoryEntry entryOld = null;
        // Initialization of entryNew is necessary for the case when there is only one
        // drug dose entry for the current drug. Then the for loop is not performed and
        // therefore the initialization for the entryNew as well.
        DrugDoseHistoryEntry entryNew = drugDoseHistoryEntries.get(0);

        for (int i = drugDoseHistoryEntries.size()-1; i>0; i--) {
            entryOld = drugDoseHistoryEntries.get(i);
            entryNew = drugDoseHistoryEntries.get(i-1);
            consumedDrugCount += calculateDrugConsumption(entryOld, entryOld.getCreationDate(), entryNew.getCreationDate());
        }
        consumedDrugCount += calculateDrugConsumption(entryNew, entryNew.getCreationDate(), new Date());

        return consumedDrugCount;
    }

    /**
     *
     * @param entry
     * @param oldDate
     * @param newDate
     * @return
     */
    private int calculateDrugConsumption(DrugDoseHistoryEntry entry, Date oldDate, Date newDate) {
        long dayCount = daysBetween(oldDate, newDate);
        return (int) (dayCount * (entry.getMorningDose() + entry.getEveningDose() + entry.getNoonDose()));
    }

    /**
     * Counts calendar days between two dates (in the system time zone), so that days
     * with 23 or 25 hours (daylight saving time changes) still count as one day.
     */
    private static long daysBetween(Date from, Date to) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate fromDay = Instant.ofEpochMilli(from.getTime()).atZone(zone).toLocalDate();
        LocalDate toDay = Instant.ofEpochMilli(to.getTime()).atZone(zone).toLocalDate();
        return ChronoUnit.DAYS.between(fromDay, toDay);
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
     * Adds a history entry for this drug.
     * @param entry
     */
    public void addHistoryEntry(DrugHistoryEntry entry) {
        drugHistoryEntries.add(entry);
    }

    /**
     * Provides the day count since the first logged history entry for this drug.
     * @return day count
     */
    public int getDaysOff() {
        Date currentDate = new Date();
        Duration duration = Duration.ofMillis(currentDate.getTime() - getOldestCountUpdate().getTime());

        // Day count since first logged history entry for this drug
        return (int) duration.getSeconds()/60/60/24;
    }

    /**
     * Provides the day count the drug will available.
     * @return day count
     */
    public int getDaysLeft() {
        DrugDoseHistoryEntry entryNew = drugDoseHistoryEntries.get(0);
        float countPerDay = entryNew.getMorningDose() + entryNew.getNoonDose() + entryNew.getEveningDose();
        return (int) Math.floor((getTotalDrugCount() - getConsumedDrugCount()) / countPerDay);
    }

    /**
     * Provides the total drug count.
     * @return total drug count
     */
    private int getTotalDrugCount() {
        return drugHistoryEntries.stream().mapToInt(entry -> entry.getCount()).sum();
    }

    /**
     * Provides the current drug count.
     * @return
     */
    public float getCurrentDrugCount() {
        return getTotalDrugCount() - getConsumedDrugCount();
    }

    /**
     * Provides the date of the oldest history entry for this drug.
     * @return date of the oldest history entry
     */
    private Date getOldestCountUpdate() {
        return drugHistoryEntries.get(drugHistoryEntries.size()-1).getCreationDate();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Drug drug = (Drug) o;
        return name.equals(drug.name);
    }

}