package com.fleet.logistics.repository;

import com.fleet.logistics.model.Delivery;
import com.fleet.logistics.model.FleetEnums.DeliveryStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {
    Optional<Delivery> findByTrackingCode(String trackingCode);
    List<Delivery> findByStatus(DeliveryStatus status);
    List<Delivery> findByVehicle_VehicleId(Long vehicleId);
}
