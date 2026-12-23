package com.planning.backend.dto.date;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

// Точка на мапі: обидві координати або жодної (прибрати місце)
public record PlaceRequest(
        @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @DecimalMin("-180") @DecimalMax("180") Double longitude) {

    @AssertTrue(message = "Вкажіть обидві координати або жодної")
    public boolean isComplete() {
        return (latitude == null) == (longitude == null);
    }
}
