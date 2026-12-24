package com.fleet.logistics.service;

import com.fleet.logistics.model.Delivery;
import com.fleet.logistics.model.FleetEnums.VehicleStatus;
import com.fleet.logistics.model.Vehicle;
import com.fleet.logistics.repository.VehicleRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class LogisticsAiService {

    private final VehicleRepository vehicleRepository;

    public LogisticsAiService(VehicleRepository vehicleRepository) {
        this.vehicleRepository = vehicleRepository;
    }

    // Umbali wa mstari wa moja kwa moja kwa kilomita (Haversine formula)
    public double calculateDistanceKm(double lat1, double lon1, double lat2, double lon2) {
        final double EARTH_RADIUS_KM = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    public int estimateEtaMinutes(Delivery delivery, Double currentSpeedKmh) {
        double distanceKm = calculateDistanceKm(
                delivery.getPickupLat().doubleValue(),
                delivery.getPickupLng().doubleValue(),
                delivery.getDropoffLat().doubleValue(),
                delivery.getDropoffLng().doubleValue()
        );
        // Ongeza 1.25x kwa ajili ya mzunguko wa barabara mjini
        double roadFactorKm = Math.max(1.0, distanceKm * 1.25);

        double effectiveSpeed = (currentSpeedKmh != null && currentSpeedKmh > 5.0)
                ? currentSpeedKmh
                : (isRushHour(LocalTime.now()) ? 18.0 : 28.0);

        int minutes = (int) Math.ceil((roadFactorKm / effectiveSpeed) * 60.0) + 5;
        return Math.max(5, minutes);
    }

    public int calculateDelayRisk(Delivery delivery, Double currentSpeedKmh) {
        int risk = 10;

        if (isRushHour(LocalTime.now())) {
            risk += 25;
        }
        if (currentSpeedKmh != null && currentSpeedKmh < 10.0) {
            risk += 20;
        }
        if (delivery.getVehicle() != null && delivery.getWeightKg() != null) {
            BigDecimal cap = delivery.getVehicle().getCapacityKg();
            if (cap != null && cap.compareTo(BigDecimal.ZERO) > 0) {
                double loadRatio = delivery.getWeightKg().doubleValue() / cap.doubleValue();
                if (loadRatio > 0.85) {
                    risk += 15;
                }
            }
        }
        return Math.min(95, Math.max(5, risk));
    }

    public Optional<Vehicle> recommendBestVehicle(BigDecimal weightKg) {
        List<Vehicle> available = vehicleRepository.findByStatus(VehicleStatus.AVAILABLE);
        return available.stream()
                .filter(v -> v.getCapacityKg() != null && v.getCapacityKg().compareTo(weightKg) >= 0)
                .min(Comparator.comparing(Vehicle::getCapacityKg));
    }

    private boolean isRushHour(LocalTime time) {
        boolean morning = !time.isBefore(LocalTime.of(7, 0)) && !time.isAfter(LocalTime.of(9, 30));
        boolean evening = !time.isBefore(LocalTime.of(16, 30)) && !time.isAfter(LocalTime.of(19, 30));
        return morning || evening;
    }
}
