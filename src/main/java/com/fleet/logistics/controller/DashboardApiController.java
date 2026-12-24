package com.fleet.logistics.controller;

import com.fleet.logistics.model.Delivery;
import com.fleet.logistics.model.FleetEnums.DeliveryStatus;
import com.fleet.logistics.model.FleetEnums.VehicleStatus;
import com.fleet.logistics.model.User;
import com.fleet.logistics.model.Vehicle;
import com.fleet.logistics.repository.DeliveryRepository;
import com.fleet.logistics.repository.UserRepository;
import com.fleet.logistics.repository.VehicleRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardApiController {

    private final VehicleRepository vehicleRepository;
    private final DeliveryRepository deliveryRepository;
    private final UserRepository userRepository;

    public DashboardApiController(VehicleRepository vehicleRepository,
                                  DeliveryRepository deliveryRepository,
                                  UserRepository userRepository) {
        this.vehicleRepository = vehicleRepository;
        this.deliveryRepository = deliveryRepository;
        this.userRepository = userRepository;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<Delivery> deliveries = deliveryRepository.findAll();
        long onTrip = vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.ON_TRIP).count();
        long available = vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.AVAILABLE).count();
        long activeDeliveries = deliveries.stream()
                .filter(d -> d.getStatus() != DeliveryStatus.DELIVERED && d.getStatus() != DeliveryStatus.FAILED)
                .count();

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("totalVehicles", vehicles.size());
        map.put("onTripVehicles", onTrip);
        map.put("availableVehicles", available);
        map.put("totalDeliveries", deliveries.size());
        map.put("activeDeliveries", activeDeliveries);
        map.put("totalUsers", userRepository.count());
        return map;
    }

    @GetMapping("/vehicles")
    public List<Map<String, Object>> vehicles() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Vehicle v : vehicleRepository.findAll()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", v.getVehicleId());
            m.put("plateNumber", v.getPlateNumber());
            m.put("model", v.getModel());
            m.put("capacityKg", v.getCapacityKg());
            m.put("status", v.getStatus() != null ? v.getStatus().name() : "");
            list.add(m);
        }
        return list;
    }

    @GetMapping("/deliveries")
    public List<Map<String, Object>> deliveries() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Delivery d : deliveryRepository.findAll()) {
            list.add(toDeliveryMap(d));
        }
        return list;
    }

    @GetMapping("/track/{code}")
    public ResponseEntity<?> track(@PathVariable String code) {
        return deliveryRepository.findAll().stream()
                .filter(d -> d.getTrackingCode() != null && d.getTrackingCode().equalsIgnoreCase(code.trim()))
                .findFirst()
                .<ResponseEntity<?>>map(d -> ResponseEntity.ok(toDeliveryMap(d)))
                .orElseGet(() -> ResponseEntity.status(404).body(Map.of("error", "Mzigo wenye code '" + code + "' haujapatikana.")));
    }

    @GetMapping("/users")
    public List<Map<String, Object>> users() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (User u : userRepository.findAll()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("fullName", u.getFullName());
            m.put("role", u.getRole());
            list.add(m);
        }
        return list;
    }

    @PostMapping("/deliveries")
    public ResponseEntity<?> createOrder(@RequestBody Map<String, String> body) {
        String customerName = body.getOrDefault("customerName", "").trim();
        if (customerName.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Weka jina la mteja."));
        }
        Delivery d = new Delivery();
        long nextNum = deliveryRepository.count() + 1;
        String code = String.format("TRK-2026-%03d", nextNum);
        while (true) {
            String checkCode = code;
            boolean exists = deliveryRepository.findAll().stream().anyMatch(x -> checkCode.equalsIgnoreCase(x.getTrackingCode()));
            if (!exists) break;
            nextNum++;
            code = String.format("TRK-2026-%03d", nextNum);
        }
        d.setTrackingCode(code);
        d.setCustomerName(customerName);
        d.setStatus(DeliveryStatus.PENDING);
        d.setAiEtaMinutes(30);
        d.setAiDelayRisk(15);
        Delivery saved = deliveryRepository.save(d);
        return ResponseEntity.ok(toDeliveryMap(saved));
    }

    private Map<String, Object> toDeliveryMap(Delivery d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("trackingCode", d.getTrackingCode());
        m.put("customerName", d.getCustomerName());
        m.put("status", d.getStatus() != null ? d.getStatus().name() : "");
        m.put("vehicle", d.getVehicle() != null ? d.getVehicle().getPlateNumber() : "Hajagawiwa");
        m.put("etaMinutes", d.getAiEtaMinutes());
        m.put("delayRisk", d.getAiDelayRisk());
        return m;
    }

    @PostMapping("/deliveries/{code}/status")
    public ResponseEntity<?> updateStatus(@PathVariable String code, @RequestBody Map<String, String> body) {
        String newStatus = body.getOrDefault("status", "").trim().toUpperCase();
        Optional<Delivery> opt = deliveryRepository.findAll().stream()
                .filter(d -> d.getTrackingCode() != null && d.getTrackingCode().equalsIgnoreCase(code.trim()))
                .findFirst();
        if (opt.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "Mzigo haujapatikana."));
        }
        try {
            Delivery d = opt.get();
            d.setStatus(DeliveryStatus.valueOf(newStatus));
            if (d.getStatus() == DeliveryStatus.DELIVERED) {
                d.setAiEtaMinutes(0);
                d.setAiDelayRisk(0);
            }
            return ResponseEntity.ok(toDeliveryMap(deliveryRepository.save(d)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Hali si sahihi: " + newStatus));
        }
    }

    @PostMapping("/deliveries/{code}/assign")
    public ResponseEntity<?> assignVehicle(@PathVariable String code, @RequestBody Map<String, String> body) {
        String plate = body.getOrDefault("plateNumber", "").trim();
        Optional<Delivery> optDel = deliveryRepository.findAll().stream()
                .filter(d -> d.getTrackingCode() != null && d.getTrackingCode().equalsIgnoreCase(code.trim()))
                .findFirst();
        Optional<Vehicle> optVeh = vehicleRepository.findAll().stream()
                .filter(v -> v.getPlateNumber() != null && v.getPlateNumber().equalsIgnoreCase(plate))
                .findFirst();
        if (optDel.isEmpty() || optVeh.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "Mzigo au gari halijapatikana."));
        }
        Delivery d = optDel.get();
        Vehicle v = optVeh.get();
        d.setVehicle(v);
        d.setStatus(DeliveryStatus.IN_TRANSIT);
        v.setStatus(VehicleStatus.ON_TRIP);
        vehicleRepository.save(v);
        return ResponseEntity.ok(toDeliveryMap(deliveryRepository.save(d)));
    }

    @PostMapping("/vehicles")
    public ResponseEntity<?> createVehicle(@RequestBody Map<String, String> body) {
        String plate = body.getOrDefault("plateNumber", "").trim().toUpperCase();
        if (plate.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Weka namba ya gari (Plate Number)."));
        }
        Vehicle v = new Vehicle();
        v.setPlateNumber(plate);
        v.setStatus(VehicleStatus.AVAILABLE);
        v.setModel(body.getOrDefault("model", "Standard Truck"));
        v.setCapacityKg(new BigDecimal(body.getOrDefault("capacityKg", "1000")));
        Vehicle saved = vehicleRepository.save(v);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", saved.getVehicleId());
        m.put("plateNumber", saved.getPlateNumber());
        m.put("status", saved.getStatus().name());
        return ResponseEntity.ok(m);
    }

    @PostMapping("/vehicles/{id}/status")
    public ResponseEntity<?> updateVehicleStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String newStatus = body.getOrDefault("status", "").trim().toUpperCase();
        Optional<Vehicle> opt = vehicleRepository.findById(id);
        if (opt.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "Gari halijapatikana."));
        }
        try {
            Vehicle v = opt.get();
            v.setStatus(VehicleStatus.valueOf(newStatus));
            Vehicle saved = vehicleRepository.save(v);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", saved.getVehicleId());
            m.put("plateNumber", saved.getPlateNumber());
            m.put("model", saved.getModel());
            m.put("capacityKg", saved.getCapacityKg());
            m.put("status", saved.getStatus().name());
            return ResponseEntity.ok(m);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Hali si sahihi: " + newStatus));
        }
    }

    @DeleteMapping("/deliveries/{code}")
    public ResponseEntity<?> deleteDelivery(@PathVariable String code) {
        Optional<Delivery> opt = deliveryRepository.findAll().stream()
                .filter(d -> d.getTrackingCode() != null && d.getTrackingCode().equalsIgnoreCase(code.trim()))
                .findFirst();
        if (opt.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "Safari haijapatikana."));
        }
        Delivery d = opt.get();
        if (d.getVehicle() != null) {
            Vehicle v = d.getVehicle();
            v.setStatus(VehicleStatus.AVAILABLE);
            vehicleRepository.save(v);
        }
        deliveryRepository.delete(d);
        return ResponseEntity.ok(Map.of("message", "Safari " + code + " imefutwa."));
    }

    @PostMapping("/drivers")
    public ResponseEntity<?> addDriver(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "").trim();
        String fullName = body.getOrDefault("fullName", "").trim();
        String password = body.getOrDefault("password", "").trim();
        if (username.isEmpty() || fullName.isEmpty() || password.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Jaza username, jina kamili na password."));
        }
        boolean exists = userRepository.findAll().stream()
                .anyMatch(u -> username.equalsIgnoreCase(u.getUsername()));
        if (exists) {
            return ResponseEntity.badRequest().body(Map.of("error", "Username tayari ipo kwenye mfumo."));
        }
        User driver = new User();
        driver.setUsername(username);
        driver.setFullName(fullName);
        driver.setPassword(password);
        driver.setRole("DRIVER");
        userRepository.save(driver);
        return ResponseEntity.ok(Map.of("message", "Dereva amesajiliwa!", "id", driver.getId()));
    }
}
