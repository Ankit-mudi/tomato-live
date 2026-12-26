package com.tomato.live.payments;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_events")
public class PaymentEventEntity {

  @Id
  @Column(name = "event_id", length = 128, nullable = false)
  private String eventId;

  @Column(name = "order_id", nullable = false)
  private UUID orderId;

  @Column(nullable = false, length = 20)
  private String status;

  @Column(precision = 12, scale = 2)
  private BigDecimal amount;

  @Column(name = "processed_at", nullable = false)
  private Instant processedAt;

  public String getEventId() { return eventId; }
  public void setEventId(String eventId) { this.eventId = eventId; }

  public UUID getOrderId() { return orderId; }
  public void setOrderId(UUID orderId) { this.orderId = orderId; }

  public String getStatus() { return status; }
  public void setStatus(String status) { this.status = status; }

  public BigDecimal getAmount() { return amount; }
  public void setAmount(BigDecimal amount) { this.amount = amount; }

  public Instant getProcessedAt() { return processedAt; }
  public void setProcessedAt(Instant processedAt) { this.processedAt = processedAt; }
}