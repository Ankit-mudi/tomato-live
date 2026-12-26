package com.tomato.live.orders;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

  private final OrderRepository orderRepository;
  private final IdempotencyKeyRepository idempotencyKeyRepository;
  private final OrderService orderService;
  private final ObjectMapper objectMapper;

  public OrderController(
      OrderRepository orderRepository,
      IdempotencyKeyRepository idempotencyKeyRepository,
      OrderService orderService,
      ObjectMapper objectMapper) {
    this.orderRepository = orderRepository;
    this.idempotencyKeyRepository = idempotencyKeyRepository;
    this.orderService = orderService;
    this.objectMapper = objectMapper;
  }

  public record CreateOrderRequest(
      @NotNull UUID restaurantId,
      @NotNull @DecimalMin("0.01") BigDecimal total,
      @NotNull Double pickupLat,
      @NotNull Double pickupLng,
      @NotNull Double dropoffLat,
      @NotNull Double dropoffLng
  ) {}

  public record OrderResponse(UUID id, String status, BigDecimal total) {}

  public record OrderDetailResponse(
      UUID id,
      UUID customerId,
      UUID restaurantId,
      UUID assignedRiderId,
      String status,
      String paymentStatus,
      BigDecimal total,
      Double pickupLat,
      Double pickupLng,
      Double dropoffLat,
      Double dropoffLng,
      Instant createdAt,
      Instant updatedAt
  ) {}

  public record StatusUpdateRequest(String status) {}

  @PostMapping
  @PreAuthorize("hasRole('CUSTOMER')")
  public ResponseEntity<String> createOrder(
      Authentication auth,
      @RequestHeader(value = "Idempotency-Key", required = false) String idemKey,
      @Valid @RequestBody CreateOrderRequest req) throws JsonProcessingException {

    if (auth == null || auth.getName() == null) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
    }

    if (idemKey == null || idemKey.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_IDEMPOTENCY_KEY", "Idempotency-Key header is required");
    }

    UUID userId = UUID.fromString(auth.getName());
    String rawPayload = objectMapper.writeValueAsString(req);
    String requestHash = sha256(rawPayload);

    IdempotencyKeyId keyId = new IdempotencyKeyId(idemKey.trim(), userId);
    var existing = idempotencyKeyRepository.findById(keyId);
    if (existing.isPresent()) {
      IdempotencyKeyEntity saved = existing.get();
      if (!saved.getRequestHash().equals(requestHash)) {
        throw new ApiException(
            HttpStatus.CONFLICT,
            "IDEMPOTENCY_CONFLICT",
            "Idempotency-Key reused with a different request payload",
            Map.of("idempotencyKey", idemKey));
      }
      return ResponseEntity.status(saved.getStatusCode())
          .contentType(MediaType.APPLICATION_JSON)
          .body(saved.getResponseBody());
    }

    Instant now = Instant.now();
    OrderEntity order = new OrderEntity();
    order.setId(UUID.randomUUID());
    order.setCustomerId(userId);
    order.setRestaurantId(req.restaurantId());
    order.setStatus("PLACED");
    order.setTotal(req.total());
    order.setPaymentStatus("PENDING");
    order.setPickupLat(req.pickupLat());
    order.setPickupLng(req.pickupLng());
    order.setDropoffLat(req.dropoffLat());
    order.setDropoffLng(req.dropoffLng());
    order.setCreatedAt(now);
    order.setUpdatedAt(now);
    orderRepository.save(order);

    String body = objectMapper.writeValueAsString(
        new OrderResponse(order.getId(), order.getStatus(), order.getTotal()));

    IdempotencyKeyEntity idemRecord = new IdempotencyKeyEntity();
    idemRecord.setId(keyId);
    idemRecord.setRequestHash(requestHash);
    idemRecord.setStatusCode(HttpStatus.CREATED.value());
    idemRecord.setResponseBody(body);
    idemRecord.setCreatedAt(now);
    idempotencyKeyRepository.save(idemRecord);

    return ResponseEntity.status(HttpStatus.CREATED)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body);
  }

  @GetMapping("/{orderId}")
  @PreAuthorize("hasAnyRole('CUSTOMER','RESTAURANT','RIDER','ADMIN')")
  public ResponseEntity<OrderDetailResponse> getOrder(@PathVariable UUID orderId) {
    OrderEntity order = orderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(
            HttpStatus.NOT_FOUND,
            "ORDER_NOT_FOUND",
            "Order not found",
            Map.of("orderId", orderId)));

    return ResponseEntity.ok(new OrderDetailResponse(
        order.getId(),
        order.getCustomerId(),
        order.getRestaurantId(),
        order.getAssignedRiderId(),
        order.getStatus(),
        order.getPaymentStatus(),
        order.getTotal(),
        order.getPickupLat(),
        order.getPickupLng(),
        order.getDropoffLat(),
        order.getDropoffLng(),
        order.getCreatedAt(),
        order.getUpdatedAt()
    ));
  }

  @PatchMapping("/{orderId}/status")
  @PreAuthorize("hasAnyRole('CUSTOMER','RESTAURANT','RIDER','ADMIN')")
  public ResponseEntity<OrderResponse> updateStatus(
      Authentication auth,
      @PathVariable UUID orderId,
      @RequestBody StatusUpdateRequest req) {

    String role = auth == null
        ? "UNKNOWN"
        : auth.getAuthorities().stream()
            .findFirst()
            .map(GrantedAuthority::getAuthority)
            .orElse("UNKNOWN");

    OrderEntity updated = orderService.transitionStatus(orderId, req.status(), role);
    return ResponseEntity.ok(
        new OrderResponse(updated.getId(), updated.getStatus(), updated.getTotal()));
  }

  @GetMapping("/{orderId}/events")
  @PreAuthorize("hasAnyRole('CUSTOMER','RESTAURANT','RIDER','ADMIN')")
  public ResponseEntity<List<OrderEventEntity>> events(@PathVariable UUID orderId) {
    return ResponseEntity.ok(orderService.getOrderEvents(orderId));
  }

  private String sha256(String input) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}