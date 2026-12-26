package com.tomato.live.orders;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKeyEntity {

  @EmbeddedId
  private IdempotencyKeyId id;

  @Column(name = "request_hash", length = 64, nullable = false)
  private String requestHash;

  @Column(name = "status_code", nullable = false)
  private int statusCode;

  @Column(name = "response_body", columnDefinition = "TEXT", nullable = false)
  private String responseBody;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  public IdempotencyKeyId getId() { return id; }
  public void setId(IdempotencyKeyId id) { this.id = id; }

  public String getRequestHash() { return requestHash; }
  public void setRequestHash(String requestHash) { this.requestHash = requestHash; }

  public int getStatusCode() { return statusCode; }
  public void setStatusCode(int statusCode) { this.statusCode = statusCode; }

  public String getResponseBody() { return responseBody; }
  public void setResponseBody(String responseBody) { this.responseBody = responseBody; }

  public Instant getCreatedAt() { return createdAt; }
  public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}