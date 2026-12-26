package com.tomato.live.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class OrderEntity {

  @Id
  private UUID id;

  @Column(name = "customer_id", nullable = false)
  private UUID customerId;

  @Column(name = "restaurant_id", nullable = false)
  private UUID restaurantId;

  @Column(nullable = false, length = 20)
  private String status;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal total;

  @Column(name = "payment_status", nullable = false, length = 20)
  private String paymentStatus;

  @Column(name = "pickup_lat", nullable = false)
  private double pickupLat;

  @Column(name = "pickup_lng", nullable = false)
  private double pickupLng;

  @Column(name = "dropoff_lat", nullable = false)
  private double dropoffLat;

  @Column(name = "dropoff_lng", nullable = false)
  private double dropoffLng;

  @Column(name = "assigned_rider_id")
  private UUID assignedRiderId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public UUID getId() { return id; }
  public void setId(UUID id) { this.id = id; }

  public UUID getCustomerId() { return customerId; }
  public void setCustomerId(UUID customerId) { this.customerId = customerId; }

  public UUID getRestaurantId() { return restaurantId; }
  public void setRestaurantId(UUID restaurantId) { this.restaurantId = restaurantId; }

  public String getStatus() { return status; }
  public void setStatus(String status) { this.status = status; }

  public BigDecimal getTotal() { return total; }
  public void setTotal(BigDecimal total) { this.total = total; }

  public String getPaymentStatus() { return paymentStatus; }
  public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }

  public double getPickupLat() { return pickupLat; }
  public void setPickupLat(double pickupLat) { this.pickupLat = pickupLat; }

  public double getPickupLng() { return pickupLng; }
  public void setPickupLng(double pickupLng) { this.pickupLng = pickupLng; }

  public double getDropoffLat() { return dropoffLat; }
  public void setDropoffLat(double dropoffLat) { this.pickupLat = dropoffLat; } // নিচের লাইন ঠিক রাখো

  public double getDropoffLng() { return dropoffLng; }
  public void setDropoffLng(double dropoffLng) { this.dropoffLng = dropoffLng; }

  public UUID getAssignedRiderId() { return assignedRiderId; }
  public void setAssignedRiderId(UUID assignedRiderId) { this.assignedRiderId = assignedRiderId; }

  public Instant getCreatedAt() { return createdAt; }
  public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

  public Instant getUpdatedAt() { return updatedAt; }
  public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}