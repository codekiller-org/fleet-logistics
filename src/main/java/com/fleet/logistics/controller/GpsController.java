package com.fleet.logistics.controller;

import com.fleet.logistics.model.Delivery;
import com.fleet.logistics.model.FleetEnums.DeliveryStatus;
import com.fleet.logistics.model.GpsLog;
import com.fleet.logistics.model.Vehicle;
import com.fleet.logistics.repository.DeliveryRepository;
import com.fleet.logistics.repository.GpsLogRepository;
import com.fleet.logistics.repository.VehicleRepository;
import com.fleet.logistics.service.LogisticsAiService;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/gps")
@CrossOrigin(origins = "*")
public class GpsController {

    private final GpsLogRepository gpsLogRepository;
    private final VehicleRepository vehicleRepository;
    private final DeliveryRepository deliveryRepository;
    private final LogisticsAiService aiService;
    private final SimpMessagingTemplate messagingTemplate;

    public GpsController(GpsLogRepository gpsLogRepository,
                         VehicleRepository vehicleRepository,
                         DeliveryRepository deliveryRepository,
                         LogisticsAiService aiService,
                         SimpMessagingTemplate messagingTemplate) {
        this.gpsLogRepository = gpsLogRepository;
        this.vehicleRepository = vehicleRepository;
        this.deliveryRepository = deliveryRepository;
        this.aiService = aiService;
        this.messagingTemplate = messagingTemplate;
    }

    public static class GpsUpdateRequest {
        public Long vehicleId;
        public BigDecimal latitude;
        public BigDecimal longitude;
        public BigDecimal speedKmh;
    }

    @PostMapping("/update")
    public ResponseEntity<?> receiveGps(@RequestBody GpsUpdateRequest req) {
        if (req.vehicleId == null || req.latitude == null || req.longitude == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "vehicleId, latitude na longitude zinahitajika."));
        }

        Vehicle vehicle = vehicleRepository.findById(req.vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Gari halikupatikana: ID " + req.vehicleId));

        GpsLog log = new GpsLog();
        log.setVehicle(vehicle);
        log.setLatitude(req.latitude);
        log.setLongitude(req.longitude);
        log.setSpeedKmh(req.speedKmh != null ? req.speedKmh : BigDecimal.ZERO);
        GpsLog saved = gpsLogRepository.save(log);

        // Sasisha ETA na Delay Risk za mizigo hai ya gari hili
        List<Delivery> vehicleDeliveries = deliveryRepository.findByVehicle_VehicleId(vehicle.getVehicleId());
        for (Delivery d : vehicleDeliveries) {
            if (d.getStatus() != DeliveryStatus.DELIVERED && d.getStatus() != DeliveryStatus.FAILED) {
                int eta = aiService.estimateEtaMinutes(d, saved.getSpeedKmh().doubleValue());
                int risk = aiService.calculateDelayRisk(d, saved.getSpeedKmh().doubleValue());
                d.setAiEtaMinutes(eta);
                d.setAiDelayRisk(risk);
                deliveryRepository.save(d);
            }
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("logId", saved.getLogId());
        payload.put("vehicleId", vehicle.getVehicleId());
        payload.put("plateNumber", vehicle.getPlateNumber());
        payload.put("latitude", saved.getLatitude());
        payload.put("longitude", saved.getLongitude());
        payload.put("speedKmh", saved.getSpeedKmh());

        messagingTemplate.convertAndSend("/topic/gps-updates", payload);

        return ResponseEntity.ok(payload);
    }

    @GetMapping("/latest/{vehicleId}")
    public ResponseEntity<?> latestForVehicle(@PathVariable Long vehicleId) {
        return gpsLogRepository.findTopByVehicle_VehicleIdOrderByRecordedAtDesc(vehicleId)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/history/{vehicleId}")
    public List<GpsLog> historyForVehicle(@PathVariable Long vehicleId) {
        return gpsLogRepository.findTop20ByVehicle_VehicleIdOrderByRecordedAtDesc(vehicleId);
    }
}
