package com.tomato.live.tracking;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tracking")
public class TrackingController {

  public record LocationPingRequest(double lat, double lng) {}

  private final RiderLocationService riderLocationService;

  public TrackingController(RiderLocationService riderLocationService) {
    this.riderLocationService = riderLocationService;
  }

  @PostMapping("/riders/{riderId}/ping")
  @PreAuthorize("hasAnyRole('RIDER','ADMIN')")
  public ResponseEntity<Void> ping(
      @PathVariable UUID riderId,
      @RequestBody LocationPingRequest req) {
    riderLocationService.recordPing(riderId, req.lat(), req.lng());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/nearby")
  @PreAuthorize("hasAnyRole('RESTAURANT','ADMIN')")
  public ResponseEntity<List<UUID>> nearby(
      @RequestParam double lat,
      @RequestParam double lng,
      @RequestParam(defaultValue = "5.0") double radiusKm) {
    return ResponseEntity.ok(riderLocationService.findNearbyActiveRiders(lat, lng, radiusKm));
  }
}