package com.tomato.live.dispatch;

import com.tomato.live.common.ApiException;
import com.tomato.live.orders.OrderEntity;
import com.tomato.live.orders.OrderRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DispatchService {

  private static final Set<String> ALLOWED_STATUSES = Set.of("AVAILABLE", "BUSY", "OFFLINE");

  private final RiderRepository riderRepository;
  private final OrderRepository orderRepository;

  public DispatchService(RiderRepository riderRepository, OrderRepository orderRepository) {
    this.riderRepository = riderRepository;
    this.orderRepository = orderRepository;
  }

  @Transactional
  public OrderEntity assignRider(UUID orderId, UUID preferredRiderId) {
    OrderEntity order = orderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(
            HttpStatus.NOT_FOUND,
            "ORDER_NOT_FOUND",
            "Order not found",
            Map.of("orderId", orderId.toString())));

    if (order.getAssignedRiderId() != null) {
      return order; // idempotent if already assigned
    }

    if ("CANCELLED".equals(order.getStatus()) || "DELIVERED".equals(order.getStatus())) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "INVALID_ORDER_STATE",
          "Cannot assign rider to completed or cancelled order",
          Map.of("status", order.getStatus()));
    }

    RiderEntity rider;
    if (preferredRiderId != null) {
      rider = riderRepository.findByIdForUpdate(preferredRiderId)
          .orElseThrow(() -> new ApiException(
              HttpStatus.NOT_FOUND,
              "RIDER_NOT_FOUND",
              "Rider not found",
              Map.of("riderId", preferredRiderId.toString())));

      if (!"AVAILABLE".equals(rider.getStatus())) {
        throw new ApiException(
            HttpStatus.CONFLICT,
            "RIDER_NOT_AVAILABLE",
            "Rider is not available",
            Map.of("riderId", rider.getId().toString(), "status", rider.getStatus()));
      }
    } else {
      rider = riderRepository.findFirstAvailableForUpdate()
          .orElseThrow(() -> new ApiException(
              HttpStatus.CONFLICT,
              "NO_RIDER_AVAILABLE",
              "No available rider found"));
    }

    Instant now = Instant.now();
    rider.setStatus("BUSY");
    rider.setUpdatedAt(now);
    riderRepository.save(rider);

    order.setAssignedRiderId(rider.getId());
    order.setUpdatedAt(now);
    return orderRepository.save(order);
  }

  @Transactional
  public RiderEntity updateAvailability(UUID riderId, String rawStatus) {
    if (rawStatus == null || rawStatus.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RIDER_STATUS", "Status is required");
    }

    String status = rawStatus.trim().toUpperCase(Locale.ROOT);
    if (!ALLOWED_STATUSES.contains(status)) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "INVALID_RIDER_STATUS",
          "Unsupported rider status",
          Map.of("status", rawStatus));
    }

    RiderEntity rider = riderRepository.findByIdForUpdate(riderId)
        .orElseThrow(() -> new ApiException(
            HttpStatus.NOT_FOUND,
            "RIDER_NOT_FOUND",
            "Rider not found",
            Map.of("riderId", riderId.toString())));

    rider.setStatus(status);
    rider.setUpdatedAt(Instant.now());
    return riderRepository.save(rider);
  }
}