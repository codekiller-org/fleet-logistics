package com.fleet.logistics.controller;

import com.fleet.logistics.model.Delivery;
import com.fleet.logistics.model.DeliveryLog;
import com.fleet.logistics.model.FleetEnums.DeliveryStatus;
import com.fleet.logistics.model.FleetEnums.VehicleStatus;
import com.fleet.logistics.model.User;
import com.fleet.logistics.model.Vehicle;
import com.fleet.logistics.repository.DeliveryLogRepository;
import com.fleet.logistics.repository.DeliveryRepository;
import com.fleet.logistics.repository.UserRepository;
import com.fleet.logistics.repository.VehicleRepository;
import com.fleet.logistics.service.LogisticsAiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/deliveries")
@CrossOrigin(origins = "*")
public class DeliveryController {

    private final DeliveryRepository deliveryRepository;
    private final DeliveryLogRepository deliveryLogRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final LogisticsAiService aiService;

    public DeliveryController(DeliveryRepository deliveryRepository,
                              DeliveryLogRepository deliveryLogRepository,
                              VehicleRepository vehicleRepository,
                              UserRepository userRepository,
                              LogisticsAiService aiService) {
        this.deliveryRepository = deliveryRepository;
        this.deliveryLogRepository = deliveryLogRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.aiService = aiService;
    }

    public static class StatusUpdateRequest {
        public DeliveryStatus status;
        public String notes;
        public String proofImageUrl;
        public Long updatedByUserId;
    }

    @GetMapping
    public List<Delivery> getAll() {
        return deliveryRepository.findAll();
    }

    @GetMapping("/track/{trackingCode}")
    public ResponseEntity<Delivery> track(@PathVariable String trackingCode) {
        return deliveryRepository.findByTrackingCode(trackingCode)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{deliveryId}/logs")
    public List<DeliveryLog> logs(@PathVariable Long deliveryId) {
        return deliveryLogRepository.findByDelivery_DeliveryIdOrderByCreatedAtAsc(deliveryId);
    }

    @GetMapping("/recommend-vehicle")
    public ResponseEntity<?> recommendVehicle(@RequestParam BigDecimal weightKg) {
        return aiService.recommendBestVehicle(weightKg)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.ok(Map.of("message", "Hakuna gari linalopatikana lenye uwezo wa kubeba uzito huu kwa sasa.")));
    }

    @PostMapping
    public Delivery create(@RequestBody Delivery delivery) {
        if (delivery.getTrackingCode() == null || delivery.getTrackingCode().isBlank()) {
            String code = "TRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            delivery.setTrackingCode(code);
        }
        if (delivery.getStatus() == null) {
            delivery.setStatus(DeliveryStatus.PENDING);
        }
        delivery.setAiEtaMinutes(aiService.estimateEtaMinutes(delivery, null));
        delivery.setAiDelayRisk(aiService.calculateDelayRisk(delivery, null));

        Delivery saved = deliveryRepository.save(delivery);
        recordLog(saved, saved.getStatus(), "Oda ya mzigo imesajiliwa mfumo.", null, null);
        return saved;
    }

    @PostMapping("/{deliveryId}/assign/{vehicleId}")
    public ResponseEntity<?> assignVehicle(@PathVariable Long deliveryId,
                                           @PathVariable Long vehicleId,
                                           @RequestParam(required = false) Long dispatcherId) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new IllegalArgumentException("Mzigo haukupatikana: " + deliveryId));
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Gari halikupatikana: " + vehicleId));

        if (vehicle.getCapacityKg().compareTo(delivery.getWeightKg()) < 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "Uzito wa mzigo umezidi uwezo wa gari hili."));
        }

        delivery.setVehicle(vehicle);
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.setAiEtaMinutes(aiService.estimateEtaMinutes(delivery, null));
        delivery.setAiDelayRisk(aiService.calculateDelayRisk(delivery, null));
        Delivery updated = deliveryRepository.save(delivery);

        vehicle.setStatus(VehicleStatus.ON_TRIP);
        vehicleRepository.save(vehicle);

        User actor = dispatcherId != null ? userRepository.findById(dispatcherId).orElse(null) : null;
        recordLog(updated, DeliveryStatus.ASSIGNED, "Mzigo umegawiwa gari " + vehicle.getPlateNumber(), null, actor);

        return ResponseEntity.ok(updated);
    }

    @PatchMapping("/{deliveryId}/status")
    public ResponseEntity<Delivery> updateStatus(@PathVariable Long deliveryId,
                                                 @RequestBody StatusUpdateRequest req) {
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new IllegalArgumentException("Mzigo haukupatikana: " + deliveryId));

        if (req.status != null) {
            delivery.setStatus(req.status);
            if ((req.status == DeliveryStatus.DELIVERED || req.status == DeliveryStatus.FAILED)
                    && delivery.getVehicle() != null) {
                Vehicle v = delivery.getVehicle();
                v.setStatus(VehicleStatus.AVAILABLE);
                vehicleRepository.save(v);
            }
        }
        Delivery updated = deliveryRepository.save(delivery);

        User actor = req.updatedByUserId != null ? userRepository.findById(req.updatedByUserId).orElse(null) : null;
        recordLog(updated, updated.getStatus(),
                req.notes != null ? req.notes : "Hali ya mzigo imesasishwa.",
                req.proofImageUrl, actor);

        return ResponseEntity.ok(updated);
    }

    private void recordLog(Delivery delivery, DeliveryStatus status, String notes, String proofUrl, User actor) {
        DeliveryLog log = new DeliveryLog();
        log.setDelivery(delivery);
        log.setStatus(status);
        log.setNotes(notes);
        log.setProofImageUrl(proofUrl);
        log.setUpdatedBy(actor);
        deliveryLogRepository.save(log);
    }
}
