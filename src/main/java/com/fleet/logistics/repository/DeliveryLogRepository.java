package com.fleet.logistics.repository;

import com.fleet.logistics.model.DeliveryLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DeliveryLogRepository extends JpaRepository<DeliveryLog, Long> {
    List<DeliveryLog> findByDelivery_DeliveryIdOrderByCreatedAtAsc(Long deliveryId);
}
