package com.tomato.live.payments.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record PaymentWebhookRequest(
    @NotBlank String eventId,
    @NotNull UUID orderId,
    @NotBlank String status,
    BigDecimal amount
) {}