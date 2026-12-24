package com.fleet.logistics.repository;

import com.fleet.logistics.model.GpsLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GpsLogRepository extends JpaRepository<GpsLog, Long> {
    Optional<GpsLog> findTopByVehicle_VehicleIdOrderByRecordedAtDesc(Long vehicleId);
    List<GpsLog> findTop20ByVehicle_VehicleIdOrderByRecordedAtDesc(Long vehicleId);
}
