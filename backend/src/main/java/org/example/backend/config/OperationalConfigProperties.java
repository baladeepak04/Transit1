package org.example.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "transitops.ops")
@Getter
@Setter
public class OperationalConfigProperties {
    private double defaultFuelPricePerLiter = 100.0;
    private double defaultTollPerKm = 1.75;
    private double defaultDriverAllowancePerKm = 2.50;
    private double defaultOtherCostPerTrip = 350.0;
    private double dieselEmissionKgPerLiter = 2.68;
    private double petrolEmissionKgPerLiter = 2.31;
    private double cngEmissionKgPerLiter = 1.96;
    private double electricEmissionKgPerLiter = 0.0;
    private double maintenanceDueSoonKm = 1500.0;
    private double defaultServiceIntervalKm = 10000.0;
    private int licenseWarningDays = 30;
    private String routingOsrmBaseUrl = "https://router.project-osrm.org";
    private String routingNominatimBaseUrl = "https://nominatim.openstreetmap.org";
}

