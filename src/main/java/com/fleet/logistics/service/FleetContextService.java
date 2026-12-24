package com.fleet.logistics.service;

import com.fleet.logistics.model.Delivery;
import com.fleet.logistics.model.FleetEnums.DeliveryStatus;
import com.fleet.logistics.model.FleetEnums.VehicleStatus;
import com.fleet.logistics.model.User;
import com.fleet.logistics.model.Vehicle;
import com.fleet.logistics.repository.DeliveryRepository;
import com.fleet.logistics.repository.GpsLogRepository;
import com.fleet.logistics.repository.UserRepository;
import com.fleet.logistics.repository.VehicleRepository;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class FleetContextService {

    private final VehicleRepository vehicleRepository;
    private final DeliveryRepository deliveryRepository;
    private final GpsLogRepository gpsLogRepository;
    private final UserRepository userRepository;

    public FleetContextService(VehicleRepository vehicleRepository,
                               DeliveryRepository deliveryRepository,
                               GpsLogRepository gpsLogRepository,
                               UserRepository userRepository) {
        this.vehicleRepository = vehicleRepository;
        this.deliveryRepository = deliveryRepository;
        this.gpsLogRepository = gpsLogRepository;
        this.userRepository = userRepository;
    }

    public String buildLiveContextSummary() {
        return buildLiveContextSummary("ADMIN");
    }

    public String buildLiveContextSummary(String role) {
        boolean isAdmin = "ADMIN".equalsIgnoreCase(role);
        StringBuilder sb = new StringBuilder();
        try {
            List<User> drivers = userRepository.findAll().stream()
                    .filter(u -> u.getRole() != null && "DRIVER".equalsIgnoreCase(u.getRole()))
                    .toList();
            sb.append("=== MADEREVA (").append(drivers.size()).append(") ===\n");
            for (User u : drivers) {
                sb.append("- ").append(u.getFullName() != null ? u.getFullName() : u.getUsername())
                  .append(" (Username: ").append(u.getUsername()).append(")\n");
            }

            List<Vehicle> vehicles = vehicleRepository.findAll();
            long onTrip = vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.ON_TRIP).count();
            long available = vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.AVAILABLE).count();
            sb.append("\n=== MAGARI (Jumla: ").append(vehicles.size())
              .append(", On Trip: ").append(onTrip)
              .append(", Available: ").append(available).append(") ===\n");
            for (Vehicle v : vehicles) {
                sb.append("- ").append(v.getPlateNumber())
                  .append(" | Model: ").append(v.getModel() != null ? v.getModel() : "-")
                  .append(" | Hali: ").append(v.getStatus())
                  .append(" | Uwezo: ").append(v.getCapacityKg()).append(" kg\n");
            }

            if (isAdmin) {
                List<Delivery> deliveries = deliveryRepository.findAll();
                long active = deliveries.stream()
                        .filter(d -> d.getStatus() != DeliveryStatus.DELIVERED && d.getStatus() != DeliveryStatus.FAILED)
                        .count();
                sb.append("\n=== MIZIGO (").append(active).append(" hai / ").append(deliveries.size()).append(" jumla) ===\n");
                Map<Long, String> gpsCache = new HashMap<>();

                for (Delivery d : deliveries) {
                    String plate = (d.getVehicle() != null) ? d.getVehicle().getPlateNumber() : "Hajagawiwa";
                    String speedInfo = "";
                    if (d.getVehicle() != null && d.getVehicle().getVehicleId() != null) {
                        Long vid = d.getVehicle().getVehicleId();
                        speedInfo = gpsCache.computeIfAbsent(vid, id ->
                                gpsLogRepository.findTopByVehicle_VehicleIdOrderByRecordedAtDesc(id)
                                        .map(g -> ", Kasi: " + g.getSpeedKmh() + " km/h (" + g.getLatitude() + ", " + g.getLongitude() + ")")
                                        .orElse("")
                        );
                    }
                    sb.append("- ").append(d.getTrackingCode())
                      .append(" | Mteja: ").append(d.getCustomerName() != null ? d.getCustomerName() : "-")
                      .append(" | Hali: ").append(d.getStatus())
                      .append(" | Gari: ").append(plate)
                      .append(" | ETA: ").append(d.getAiEtaMinutes()).append(" min")
                      .append(" | Delay Risk: ").append(d.getAiDelayRisk()).append("%")
                      .append(speedInfo)
                      .append("\n");
                }
            } else {
                sb.append("\n=== MIZIGO (ZUIO LA USALAMA) ===\n");
                sb.append("Huna ruhusa ya kuonyesha orodha ya mizigo wala taarifa za mizigo kwa mtumiaji huyu (Role: ").append(role).append(").\n");
                sb.append("Ikiwa atauliza kuhusu mizigo, orodha ya mizigo, au tracking code, MJIBU kwa heshima kuwa: ");
                sb.append("'Data za mizigo ni za siri. Tafadhali wasiliana na uongozi kupitia namba ya simu 0657609119 kwa msaada zaidi.'\n");
            }
        } catch (Exception e) {
            sb.append("Hitilafu ndogo wakati wa kusoma database: ").append(e.getMessage());
        }
        return sb.toString();
    }
}