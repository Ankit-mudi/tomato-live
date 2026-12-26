package com.tomato.live.tracking;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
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

  private static final String GEO_KEY = "riders:geo";
  private static final String ALIVE_PREFIX = "rider:loc:alive:";
  private static final Duration TTL = Duration.ofSeconds(60);

  private final StringRedisTemplate redis;

  public RiderLocationService(StringRedisTemplate redis) {
    this.redis = redis;
  }

  public void recordPing(UUID riderId, double lat, double lng) {
    String member = riderId.toString();
    redis.opsForGeo().add(GEO_KEY, new Point(lng, lat), member);
    redis.opsForValue().set(ALIVE_PREFIX + member, "1", TTL);
  }

  public List<UUID> findNearbyActiveRiders(double lat, double lng, double radiusKm) {
    Circle area = new Circle(new Point(lng, lat), new Distance(radiusKm, Metrics.KILOMETERS));
    GeoResults<GeoLocation<String>> results = redis.opsForGeo().radius(GEO_KEY, area);
    if (results == null) {
      return List.of();
    }
    return results.getContent().stream()
        .map(r -> r.getContent().getName())
        .filter(id -> Boolean.TRUE.equals(redis.hasKey(ALIVE_PREFIX + id)))
        .map(UUID::fromString)
        .toList();
  }
}