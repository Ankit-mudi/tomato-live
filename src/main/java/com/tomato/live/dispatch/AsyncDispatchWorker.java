package com.tomato.live.dispatch;

import com.tomato.live.orders.OrderEntity;
import com.tomato.live.orders.OrderRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AsyncDispatchWorker {

  private static final Logger log = LoggerFactory.getLogger(AsyncDispatchWorker.class);

  private final DispatchOfferRepository offerRepository;
  private final RiderRepository riderRepository;
  private final OrderRepository orderRepository;
  private final DispatchService dispatchService;
  private final StringRedisTemplate redisTemplate;

  @Value("${dispatch.worker.offer-ttl-seconds:30}")
  private long offerTtlSeconds;

  public AsyncDispatchWorker(
      DispatchOfferRepository offerRepository,
      RiderRepository riderRepository,
      OrderRepository orderRepository,
      DispatchService dispatchService,
      StringRedisTemplate redisTemplate) {
    this.offerRepository = offerRepository;
    this.riderRepository = riderRepository;
    this.orderRepository = orderRepository;
    this.dispatchService = dispatchService;
    this.redisTemplate = redisTemplate;
  }

  @Scheduled(fixedDelayString = "${dispatch.worker.poll-ms:5000}")
  @Transactional
  public void runDispatchCycle() {
    Instant now = Instant.now();

    // 1. Expire old PENDING offers and release Redis lock
    List<DispatchOfferEntity> expiredOffers =
        offerRepository.findByStatusAndExpiresAtBefore("PENDING", now);
    for (DispatchOfferEntity offer : expiredOffers) {
      offer.setStatus("EXPIRED");
      offerRepository.save(offer);
      releaseRiderLock(offer.getRiderId());
    }

    // 2. Scan orders and create offers for unassigned active orders
    List<OrderEntity> orders = orderRepository.findAll();
    for (OrderEntity order : orders) {
      if (order.getAssignedRiderId() != null) {
        continue;
      }
      String status = order.getStatus();
      if ("CANCELLED".equals(status) || "DELIVERED".equals(status)) {
        continue;
      }
      if (offerRepository.existsByOrderIdAndStatus(order.getId(), "PENDING")) {
        continue;
      }

      riderRepository.findFirstAvailableForUpdate().ifPresent(rider -> {
        if (!tryAcquireRiderLock(rider.getId(), Duration.ofSeconds(offerTtlSeconds))) {
          return;
        }
        if (offerRepository.existsByOrderIdAndRiderId(order.getId(), rider.getId())) {
          releaseRiderLock(rider.getId());
          return;
        }

        DispatchOfferEntity offer = new DispatchOfferEntity();
        offer.setId(UUID.randomUUID());
        offer.setOrderId(order.getId());
        offer.setRiderId(rider.getId());
        offer.setStatus("PENDING");
        offer.setCreatedAt(now);
        offer.setExpiresAt(now.plusSeconds(offerTtlSeconds));
        offerRepository.save(offer);

        log.info("Created dispatch offer {} for order {} -> rider {}",
            offer.getId(), order.getId(), rider.getId());
      });
    }
  }

  @Transactional
  public OrderEntity acceptOffer(UUID offerId) {
    DispatchOfferEntity offer = offerRepository.findById(offerId)
        .orElseThrow(() -> new IllegalArgumentException("Offer not found: " + offerId));

    OrderEntity assigned = dispatchService.assignRider(offer.getOrderId(), offer.getRiderId());
    offer.setStatus("ACCEPTED");
    offerRepository.save(offer);
    releaseRiderLock(offer.getRiderId());
    return assigned;
  }

  private boolean tryAcquireRiderLock(UUID riderId, Duration ttl) {
    String key = "dispatch:lock:rider:" + riderId;
    Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, "1", ttl);
    return Boolean.TRUE.equals(acquired);
  }

  private void releaseRiderLock(UUID riderId) {
    String key = "dispatch:lock:rider:" + riderId;
    redisTemplate.delete(key);
  }
}