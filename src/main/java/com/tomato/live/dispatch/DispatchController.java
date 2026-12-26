package com.tomato.live.dispatch;

import com.tomato.live.common.ApiException;
import com.tomato.live.orders.OrderEntity;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class DispatchController {

  private final DispatchService dispatchService;
  private final DispatchOfferRepository dispatchOfferRepository;

  public DispatchController(
      DispatchService dispatchService,
      DispatchOfferRepository dispatchOfferRepository) {
    this.dispatchService = dispatchService;
    this.dispatchOfferRepository = dispatchOfferRepository;
  }

  public record AssignRiderRequest(UUID riderId) {}
  public record AvailabilityRequest(String status) {}
  public record AssignRiderResponse(UUID orderId, String status, UUID assignedRiderId) {}
  public record OfferSummary(UUID offer_id, UUID order_id) {}
  public record RiderOffersResponse(List<OfferSummary> offers) {}

  @PostMapping("/orders/{orderId}/assign-rider")
  @PreAuthorize("hasAnyRole('RESTAURANT','ADMIN')")
  public ResponseEntity<AssignRiderResponse> assignRider(
      @PathVariable UUID orderId,
      @RequestBody(required = false) AssignRiderRequest req) {

    UUID preferredRiderId = req != null ? req.riderId() : null;
    OrderEntity updated = dispatchService.assignRider(orderId, preferredRiderId);
    return ResponseEntity.ok(new AssignRiderResponse(
        updated.getId(),
        updated.getStatus(),
        updated.getAssignedRiderId()
    ));
  }

  @PostMapping("/riders/{riderId}/availability")
  @PreAuthorize("hasAnyRole('RIDER','ADMIN')")
  public ResponseEntity<RiderEntity> updateAvailability(
      @PathVariable UUID riderId,
      @RequestBody AvailabilityRequest req) {

    return ResponseEntity.ok(dispatchService.updateAvailability(riderId, req.status()));
  }

  @GetMapping("/riders/{riderId}/offers")
  @PreAuthorize("hasAnyRole('RIDER','ADMIN')")
  public ResponseEntity<RiderOffersResponse> getOffers(
      @PathVariable UUID riderId,
      Authentication authentication) {

    enforceRiderOwnershipOrAdmin(riderId, authentication);

    List<OfferSummary> offers = dispatchOfferRepository
        .findByRiderIdAndStatus(riderId, "PENDING")
        .stream()
        .map(o -> new OfferSummary(o.getId(), o.getOrderId()))
        .toList();

    return ResponseEntity.ok(new RiderOffersResponse(offers));
  }

  private void enforceRiderOwnershipOrAdmin(UUID riderId, Authentication authentication) {
    if (authentication == null || authentication.getName() == null) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
    }

    boolean isAdmin = authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .anyMatch(a -> a.equals("ROLE_ADMIN"));

    if (!isAdmin && !authentication.getName().equals(riderId.toString())) {
      throw new ApiException(
          HttpStatus.FORBIDDEN,
          "FORBIDDEN",
          "Cannot access offers for another rider",
          Map.of("riderId", riderId.toString()));
    }
  }
}