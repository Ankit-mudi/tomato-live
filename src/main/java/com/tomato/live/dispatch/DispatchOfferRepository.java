package com.tomato.live.dispatch;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DispatchOfferRepository extends JpaRepository<DispatchOfferEntity, UUID> {

  List<DispatchOfferEntity> findByRiderIdAndStatus(UUID riderId, String status);

  List<DispatchOfferEntity> findByStatusAndExpiresAtBefore(String status, Instant cutoff);

  boolean existsByOrderIdAndStatus(UUID orderId, String status);

  boolean existsByOrderIdAndRiderId(UUID orderId, UUID riderId);
  
  List<DispatchOfferEntity> findByOrderId(UUID orderId);
}