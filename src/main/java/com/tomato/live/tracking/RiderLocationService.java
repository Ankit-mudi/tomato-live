package com.tomato.live.tracking;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class RiderLocationService {

  private static final Logger log = LoggerFactory.getLogger(RiderLocationService.class);
  private static final String GEO_KEY = "riders:geo";
  private static final String ALIVE_PREFIX = "rider:loc:alive:";
  private static final Duration TTL = Duration.ofSeconds(60);

  private record RiderPoint(double lat, double lng, long expiresAtMs) {}

  private final StringRedisTemplate redis;
  private final Map<UUID, RiderPoint> fallbackLocations = new ConcurrentHashMap<>();

  public RiderLocationService(StringRedisTemplate redis) {
    this.redis = redis;
  }

  public void recordPing(UUID riderId, double lat, double lng) {
    String member = riderId.toString();
    fallbackLocations.put(riderId, new RiderPoint(lat, lng, System.currentTimeMillis() + TTL.toMillis()));
    try {
      redis.opsForGeo().add(GEO_KEY, new Point(lng, lat), member);
      redis.opsForValue().set(ALIVE_PREFIX + member, "1", TTL);
    } catch (Exception ex) {
      log.warn("Redis ping failed for rider {}, using fallback store: {}", riderId, ex.getMessage());
    }
  }

  public List<UUID> findNearbyActiveRiders(double lat, double lng, double radiusKm) {
    try {
      Circle area = new Circle(new Point(lng, lat), new Distance(radiusKm, Metrics.KILOMETERS));
      GeoResults<GeoLocation<String>> results = redis.opsForGeo().radius(GEO_KEY, area);
      if (results != null) {
        return results.getContent().stream()
            .map(r -> r.getContent().getName())
            .filter(id -> Boolean.TRUE.equals(redis.hasKey(ALIVE_PREFIX + id)))
            .map(this::parseUuidSafely)
            .filter(id -> id != null)
            .toList();
      }
    } catch (Exception ex) {
      log.warn("Redis nearby query failed, using fallback store: {}", ex.getMessage());
    }

    long now = System.currentTimeMillis();
    return fallbackLocations.entrySet().stream()
        .filter(e -> e.getValue().expiresAtMs() > now)
        .filter(e -> distanceKm(lat, lng, e.getValue().lat(), e.getValue().lng()) <= radiusKm)
        .map(Map.Entry::getKey)
        .toList();
  }

  private UUID parseUuidSafely(String value) {
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  private static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
    double r = 6371.0;
    double dLat = Math.toRadians(lat2 - lat1);
    double dLng = Math.toRadians(lng2 - lng1);
    double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
        + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
        * Math.sin(dLng / 2) * Math.sin(dLng / 2);
    return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  }
}