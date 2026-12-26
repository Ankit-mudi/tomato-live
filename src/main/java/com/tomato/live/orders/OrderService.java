package com.tomato.live.orders;

import com.tomato.live.common.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

  private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
      "PLACED", Set.of("ACCEPTED", "CANCELLED"),
      "ACCEPTED", Set.of("READY", "CANCELLED"),
      "READY", Set.of("PICKED_UP"),
      "PICKED_UP", Set.of("DELIVERED"),
      "DELIVERED", Set.of(),
      "CANCELLED", Set.of()
  );

  private final OrderRepository orderRepository;
  private final OrderEventRepository orderEventRepository;

  public OrderService(OrderRepository orderRepository, OrderEventRepository orderEventRepository) {
    this.orderRepository = orderRepository;
    this.orderEventRepository = orderEventRepository;
  }

  @Transactional
  public OrderEntity transitionStatus(UUID orderId, String rawTargetStatus, String rawActorRole) {
    if (rawTargetStatus == null || rawTargetStatus.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS", "Target status is required");
    }

    String targetStatus = rawTargetStatus.trim().toUpperCase(Locale.ROOT);
    String actorRole = normalizeRole(rawActorRole);

    OrderEntity order = orderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(
            HttpStatus.NOT_FOUND,
            "ORDER_NOT_FOUND",
            "Order not found",
            Map.of("orderId", orderId.toString())));

    String currentStatus = order.getStatus();
    Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of());

    if (!allowed.contains(targetStatus)) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "INVALID_STATE_TRANSITION",
          "Cannot transition order status",
          Map.of("from", currentStatus, "to", targetStatus));
    }

    if (!isRoleAllowedForTransition(currentStatus, targetStatus, actorRole)) {
      throw new ApiException(
          HttpStatus.FORBIDDEN,
          "FORBIDDEN_TRANSITION",
          "Role is not allowed for this order transition",
          Map.of("role", actorRole, "from", currentStatus, "to", targetStatus));
    }

    Instant now = Instant.now();
    order.setStatus(targetStatus);
    order.setUpdatedAt(now);
    orderRepository.save(order);

    OrderEventEntity event = new OrderEventEntity();
    event.setId(UUID.randomUUID());
    event.setOrderId(order.getId());
    event.setFromStatus(currentStatus);
    event.setToStatus(targetStatus);
    event.setActorRole(actorRole);
    event.setCreatedAt(now);
    orderEventRepository.save(event);

    return order;
  }

  public List<OrderEventEntity> getOrderEvents(UUID orderId) {
    if (!orderRepository.existsById(orderId)) {
      throw new ApiException(
          HttpStatus.NOT_FOUND,
          "ORDER_NOT_FOUND",
          "Order not found",
          Map.of("orderId", orderId.toString()));
    }
    return orderEventRepository.findByOrderIdOrderByCreatedAtAsc(orderId);
  }

  private boolean isRoleAllowedForTransition(String from, String to, String role) {
    if ("ADMIN".equals(role)) {
      return true;
    }
    return switch (to) {
      case "ACCEPTED", "READY" -> "RESTAURANT".equals(role);
      case "PICKED_UP", "DELIVERED" -> "RIDER".equals(role);
      case "CANCELLED" -> ("PLACED".equals(from) && "CUSTOMER".equals(role))
          || "RESTAURANT".equals(role);
      default -> false;
    };
  }

  private String normalizeRole(String rawRole) {
    if (rawRole == null || rawRole.isBlank()) {
      return "UNKNOWN";
    }
    String role = rawRole.trim().toUpperCase(Locale.ROOT);
    return role.startsWith("ROLE_") ? role.substring(5) : role;
  }
}