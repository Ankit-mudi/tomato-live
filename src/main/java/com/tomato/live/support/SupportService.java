package com.tomato.live.support;

import com.tomato.live.common.ApiException;
import com.tomato.live.dispatch.DispatchOfferEntity;
import com.tomato.live.dispatch.DispatchOfferRepository;
import com.tomato.live.orders.OrderEntity;
import com.tomato.live.orders.OrderEventEntity;
import com.tomato.live.orders.OrderEventRepository;
import com.tomato.live.orders.OrderRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupportService {

  private final OrderRepository orderRepository;
  private final OrderEventRepository orderEventRepository;
  private final DispatchOfferRepository dispatchOfferRepository;

  public SupportService(
      OrderRepository orderRepository,
      OrderEventRepository orderEventRepository,
      DispatchOfferRepository dispatchOfferRepository) {
    this.orderRepository = orderRepository;
    this.orderEventRepository = orderEventRepository;
    this.dispatchOfferRepository = dispatchOfferRepository;
  }

  public record AskResponse(
      UUID orderId,
      String status,
      UUID assignedRiderId,
      DelayReason delayReason,
      long ageMinutes,
      long pendingOffers,
      int eventCount,
      String answer,
      boolean grounded) {}

  @Transactional(readOnly = true)
  public AskResponse ask(UUID orderId, String question) {
    OrderEntity order =
        orderRepository
            .findById(orderId)
            .orElseThrow(
                () ->
                    new ApiException(
                        HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));

    List<OrderEventEntity> events = orderEventRepository.findByOrderIdOrderByCreatedAtAsc(orderId);
    List<DispatchOfferEntity> offers = dispatchOfferRepository.findByOrderId(orderId);
    long pendingOffers =
        offers.stream().filter(o -> "PENDING".equalsIgnoreCase(o.getStatus())).count();

    Instant createdAt = order.getCreatedAt() != null ? order.getCreatedAt() : Instant.now();
    long ageMinutes = Math.max(0, Duration.between(createdAt, Instant.now()).toMinutes());
    String status = order.getStatus() != null ? order.getStatus() : "UNKNOWN";

    DelayReason reason = classifyDelay(status, order.getAssignedRiderId(), ageMinutes, pendingOffers);
    String answer =
        buildGroundedAnswer(
            order, status, reason, ageMinutes, pendingOffers, events.size(), question);

    return new AskResponse(
        order.getId(),
        status,
        order.getAssignedRiderId(),
        reason,
        ageMinutes,
        pendingOffers,
        events.size(),
        answer,
        true);
  }

  private DelayReason classifyDelay(
      String status, UUID assignedRiderId, long ageMinutes, long pendingOffers) {
    return switch (status.toUpperCase(Locale.ROOT)) {
      case "DELIVERED", "CANCELLED" -> DelayReason.CLOSED;
      case "PLACED" -> ageMinutes >= 10 ? DelayReason.PAYMENT_PENDING : DelayReason.ON_TRACK;
      case "ACCEPTED" -> ageMinutes >= 15 ? DelayReason.KITCHEN_DELAY : DelayReason.ON_TRACK;
      case "READY" -> assignedRiderId == null ? DelayReason.RIDER_UNAVAILABLE : DelayReason.ON_TRACK;
      case "PICKED_UP" -> ageMinutes >= 35 ? DelayReason.IN_TRANSIT : DelayReason.ON_TRACK;
      default -> pendingOffers > 0 ? DelayReason.RIDER_UNAVAILABLE : DelayReason.ON_TRACK;
    };
  }

  private String buildGroundedAnswer(
      OrderEntity order,
      String status,
      DelayReason reason,
      long ageMinutes,
      long pendingOffers,
      int eventCount,
      String question) {
    String q = question == null ? "" : question.toLowerCase(Locale.ROOT);
    String riderPart =
        order.getAssignedRiderId() != null
            ? "Assigned rider: " + order.getAssignedRiderId() + "."
            : "No rider is assigned yet.";

    if (q.contains("late") || q.contains("delay") || q.contains("why")) {
      return "Order "
          + order.getId()
          + " is currently "
          + status
          + " (age: "
          + ageMinutes
          + " min, events: "
          + eventCount
          + ", pending offers: "
          + pendingOffers
          + "). Classification: "
          + reason
          + ". "
          + riderPart;
    }

    return "Order "
        + order.getId()
        + " is in status "
        + status
        + " with total "
        + order.getTotal()
        + ". "
        + riderPart
        + " Pending offers: "
        + pendingOffers
        + ", recorded events: "
        + eventCount
        + ", delay classification: "
        + reason
        + ".";
  }
}