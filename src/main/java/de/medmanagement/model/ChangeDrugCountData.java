package de.medmanagement.model;

import lombok.Data;
import lombok.Getter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
@Getter
public class ChangeDrugCountData {

    Integer id;
    String name;
    Float currentDrugCount;
    int count;
    // Day the pills were purchased and became available; may lie in the past
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    LocalDate availableFrom = LocalDate.now();
    String comment;

    public ChangeDrugCountData() {}

    public ChangeDrugCountData(Drug drug) {
        id = drug.getId();
        name = drug.getName();
        currentDrugCount = drug.getCurrentDrugCount();
    }
}
