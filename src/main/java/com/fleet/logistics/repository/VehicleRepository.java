package com.fleet.logistics.repository;

import com.fleet.logistics.model.FleetEnums.VehicleStatus;
import com.fleet.logistics.model.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    Optional<Vehicle> findByPlateNumber(String plateNumber);
    List<Vehicle> findByStatus(VehicleStatus status);
}
