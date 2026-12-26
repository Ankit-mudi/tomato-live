package com.tomato.live.payments;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.common.ApiException;
import com.tomato.live.orders.OrderEntity;
import com.tomato.live.orders.OrderRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentWebhookService {

  private static final long MAX_TIMESTAMP_DRIFT_SECONDS = 300L;

  private final PaymentEventRepository paymentEventRepository;
  private final OrderRepository orderRepository;
  private final ObjectMapper objectMapper;
  private final String webhookSecret;

  public PaymentWebhookService(
      PaymentEventRepository paymentEventRepository,
      OrderRepository orderRepository,
      ObjectMapper objectMapper,
      @Value("${app.payment-webhook-secret}") String webhookSecret) {
    this.paymentEventRepository = paymentEventRepository;
    this.orderRepository = orderRepository;
    this.objectMapper = objectMapper;
    this.webhookSecret = webhookSecret;
  }

  public record WebhookResult(boolean duplicate, String eventId, String orderId, String paymentStatus) {}

  private record ParsedWebhook(String eventId, UUID orderId, String status, BigDecimal amount) {}

  @Transactional
  public WebhookResult handleWebhook(String rawBody, String signatureHeader) {
    verifySignature(rawBody, signatureHeader);

    ParsedWebhook req = parsePayload(rawBody);
    String normalizedStatus = normalizeStatus(req.status());

    if (paymentEventRepository.existsById(req.eventId())) {
      OrderEntity existingOrder = orderRepository.findById(req.orderId()).orElse(null);
      String currentPaymentStatus = existingOrder != null ? existingOrder.getPaymentStatus() : normalizedStatus;
      return new WebhookResult(true, req.eventId(), req.orderId().toString(), currentPaymentStatus);
    }

    OrderEntity order = orderRepository.findById(req.orderId())
        .orElseThrow(() -> new ApiException(
            HttpStatus.NOT_FOUND,
            "ORDER_NOT_FOUND",
            "Order not found for payment webhook",
            Map.of("orderId", req.orderId().toString())));

    Instant now = Instant.now();

    PaymentEventEntity event = new PaymentEventEntity();
    event.setEventId(req.eventId());
    event.setOrderId(order.getId());
    event.setStatus(normalizedStatus);
    event.setAmount(req.amount());
    event.setProcessedAt(now);
    paymentEventRepository.save(event);

    order.setPaymentStatus(normalizedStatus);
    order.setUpdatedAt(now);
    orderRepository.save(order);

    return new WebhookResult(false, req.eventId(), order.getId().toString(), order.getPaymentStatus());
  }

  private void verifySignature(String rawBody, String signatureHeader) {
    if (rawBody == null || signatureHeader == null || signatureHeader.isBlank()) {
      throw new ApiException(
          HttpStatus.UNAUTHORIZED,
          "INVALID_WEBHOOK_SIGNATURE",
          "Missing payment webhook signature");
    }

    String trimmed = signatureHeader.trim();

    // Contract format: X-Signature: t=<unix>,v1=<hex HMAC-SHA256(secret, "<t>.<raw body>")>
    if (trimmed.contains("t=") && trimmed.contains("v1=")) {
      String timestampPart = null;
      String v1Part = null;

      for (String part : trimmed.split(",")) {
        String p = part.trim();
        if (p.startsWith("t=")) {
          timestampPart = p.substring(2).trim();
        } else if (p.startsWith("v1=")) {
          v1Part = p.substring(3).trim();
        }
      }

      if (timestampPart == null || v1Part == null || v1Part.isBlank()) {
        throw new ApiException(
            HttpStatus.UNAUTHORIZED,
            "INVALID_WEBHOOK_SIGNATURE",
            "Malformed X-Signature header");
      }

      long timestampSeconds;
      try {
        timestampSeconds = Long.parseLong(timestampPart);
      } catch (NumberFormatException ex) {
        throw new ApiException(
            HttpStatus.UNAUTHORIZED,
            "INVALID_WEBHOOK_SIGNATURE",
            "Invalid webhook timestamp");
      }

      long nowSeconds = Instant.now().getEpochSecond();
      if (Math.abs(nowSeconds - timestampSeconds) > MAX_TIMESTAMP_DRIFT_SECONDS) {
        throw new ApiException(
            HttpStatus.UNAUTHORIZED,
            "STALE_WEBHOOK_SIGNATURE",
            "Webhook signature timestamp is outside allowed window");
      }

      String signedPayload = timestampSeconds + "." + rawBody;
      String expected = hmacSha256Hex(signedPayload, webhookSecret);
      verifyHexMatches(expected, v1Part);
      return;
    }

    // Legacy fallback: raw hex or sha256=<hex>
    String provided = trimmed;
    if (provided.toLowerCase(Locale.ROOT).startsWith("sha256=")) {
      provided = provided.substring(7).trim();
    }
    String expected = hmacSha256Hex(rawBody, webhookSecret);
    verifyHexMatches(expected, provided);
  }

  private void verifyHexMatches(String expectedHex, String providedHex) {
    boolean matches = MessageDigest.isEqual(
        expectedHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8),
        providedHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));

    if (!matches) {
      throw new ApiException(
          HttpStatus.UNAUTHORIZED,
          "INVALID_WEBHOOK_SIGNATURE",
          "Payment webhook signature verification failed");
    }
  }

  private String hmacSha256Hex(String payload, String secret) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
      mac.init(keySpec);
      byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(rawHmac);
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException("Failed to compute HMAC-SHA256", ex);
    }
  }

  private ParsedWebhook parsePayload(String rawBody) {
    try {
      JsonNode root = objectMapper.readTree(rawBody);

      // Contract format: {"id","type":"payment.succeeded","data":{"order_id","amount"}}
      if (root.has("data") && root.get("data").isObject()) {
        String eventId = textOrNull(root, "id");
        String type = textOrNull(root, "type");
        JsonNode data = root.get("data");
        String orderIdRaw = textOrNull(data, "order_id");
        if (orderIdRaw == null) {
          orderIdRaw = textOrNull(data, "orderId");
        }

        if (eventId == null || eventId.isBlank() || type == null || type.isBlank() || orderIdRaw == null) {
          throw new ApiException(
              HttpStatus.BAD_REQUEST,
              "INVALID_WEBHOOK_PAYLOAD",
              "id, type, and data.order_id are required");
        }

        UUID orderId = UUID.fromString(orderIdRaw.trim());
        BigDecimal amount = data.has("amount") && data.get("amount").isNumber()
            ? data.get("amount").decimalValue()
            : BigDecimal.ZERO;

        String status = switch (type.trim().toLowerCase(Locale.ROOT)) {
          case "payment.succeeded", "succeeded" -> "SUCCEEDED";
          case "payment.failed", "failed" -> "FAILED";
          default -> throw new ApiException(
              HttpStatus.BAD_REQUEST,
              "INVALID_PAYMENT_STATUS",
              "Unsupported webhook event type",
              Map.of("type", type));
        };

        return new ParsedWebhook(eventId.trim(), orderId, status, amount);
      }

      // Legacy fallback: {"eventId","orderId","status","amount"}
      String eventId = textOrNull(root, "eventId");
      String orderIdRaw = textOrNull(root, "orderId");
      String status = textOrNull(root, "status");
      if (eventId == null || eventId.isBlank() || orderIdRaw == null || status == null) {
        throw new ApiException(
            HttpStatus.BAD_REQUEST,
            "INVALID_WEBHOOK_PAYLOAD",
            "eventId, orderId, and status are required");
      }

      UUID orderId = UUID.fromString(orderIdRaw.trim());
      BigDecimal amount = root.has("amount") && root.get("amount").isNumber()
          ? root.get("amount").decimalValue()
          : BigDecimal.ZERO;
      return new ParsedWebhook(eventId.trim(), orderId, status, amount);
    } catch (IllegalArgumentException ex) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "INVALID_WEBHOOK_PAYLOAD",
          "Invalid order_id UUID in webhook payload");
    } catch (Exception ex) {
      if (ex instanceof ApiException apiEx) {
        throw apiEx;
      }
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "INVALID_WEBHOOK_PAYLOAD",
          "Malformed webhook JSON payload");
    }
  }

  private String textOrNull(JsonNode node, String field) {
    if (node == null || !node.has(field) || node.get(field).isNull()) {
      return null;
    }
    return node.get(field).asText();
  }

  private String normalizeStatus(String status) {
    String upper = status.trim().toUpperCase(Locale.ROOT);
    if (!upper.equals("SUCCEEDED") && !upper.equals("FAILED")) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "INVALID_PAYMENT_STATUS",
          "Unsupported payment status",
          Map.of("status", status));
    }
    return upper;
  }
}