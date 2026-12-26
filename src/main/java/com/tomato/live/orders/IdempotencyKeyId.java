package com.tomato.live.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class IdempotencyKeyId implements Serializable {

  @Column(name = "idem_key", length = 128, nullable = false)
  private String idemKey;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  public IdempotencyKeyId() {}

  public IdempotencyKeyId(String idemKey, UUID userId) {
    this.idemKey = idemKey;
    this.userId = userId;
  }

  public String getIdemKey() { return idemKey; }
  public void setIdemKey(String idemKey) { this.idemKey = idemKey; }

  public UUID getUserId() { return userId; }
  public void setUserId(UUID userId) { this.userId = userId; }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof IdempotencyKeyId that)) return false;
    return Objects.equals(idemKey, that.idemKey) && Objects.equals(userId, that.userId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(idemKey, userId);
  }
}