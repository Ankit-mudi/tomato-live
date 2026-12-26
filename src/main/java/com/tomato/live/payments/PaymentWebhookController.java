package com.tomato.live.payments;

import com.tomato.live.payments.PaymentWebhookService.WebhookResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentWebhookController {

  private final PaymentWebhookService paymentWebhookService;

  public PaymentWebhookController(PaymentWebhookService paymentWebhookService) {
    this.paymentWebhookService = paymentWebhookService;
  }

  @PostMapping("/webhook")
  public ResponseEntity<WebhookResult> handleWebhook(
      @RequestBody String rawBody,
      @RequestHeader(value = "X-Signature", required = false) String xSignature,
      @RequestHeader(value = "X-Webhook-Signature", required = false) String xWebhookSignature) {

    String signature = (xSignature != null && !xSignature.isBlank()) ? xSignature : xWebhookSignature;
    WebhookResult result = paymentWebhookService.handleWebhook(rawBody, signature);
    return ResponseEntity.ok(result);
  }
}