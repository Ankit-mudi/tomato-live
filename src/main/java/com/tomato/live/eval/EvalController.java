package com.tomato.live.eval;

import com.tomato.live.common.ApiException;
import com.tomato.live.security.JwtService;
import com.tomato.live.security.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval")
public class EvalController {

  private final JwtService jwtService;
  private final boolean evalHooksEnabled;

  public EvalController(
      JwtService jwtService,
      @Value("${app.eval-hooks-enabled:false}") boolean evalHooksEnabled) {
    this.jwtService = jwtService;
    this.evalHooksEnabled = evalHooksEnabled;
  }

  public record NearPoint(@NotNull Double lat, @NotNull Double lng) {}

  public record EvalActorsRequest(
      @Min(0) int riders,
      @Min(0) int restaurants,
      @Min(0) int customers,
      NearPoint near,
      Integer rider_capacity
  ) {}

  public record RiderActor(UUID id, String token, int capacity) {}

  public record BasicActor(UUID id, String token) {}

  public record EvalActorsResponse(
      List<RiderActor> riders,
      List<BasicActor> restaurants,
      List<BasicActor> customers
  ) {}

  @PostMapping("/actors")
  public ResponseEntity<EvalActorsResponse> createActors(@Valid @RequestBody EvalActorsRequest req) {
    if (!evalHooksEnabled) {
      throw new ApiException(
          HttpStatus.NOT_FOUND,
          "EVAL_HOOKS_DISABLED",
          "Eval hooks are disabled",
          Map.of());
    }

    int capacity = (req.rider_capacity() != null && req.rider_capacity() > 0)
        ? req.rider_capacity()
        : 2;

    List<RiderActor> riders = new ArrayList<>();
    for (int i = 0; i < req.riders(); i++) {
      UUID id = UUID.randomUUID();
      String token = jwtService.generateToken(id, Role.RIDER);
      riders.add(new RiderActor(id, token, capacity));
    }

    List<BasicActor> restaurants = new ArrayList<>();
    for (int i = 0; i < req.restaurants(); i++) {
      UUID id = UUID.randomUUID();
      String token = jwtService.generateToken(id, Role.RESTAURANT);
      restaurants.add(new BasicActor(id, token));
    }

    List<BasicActor> customers = new ArrayList<>();
    for (int i = 0; i < req.customers(); i++) {
      UUID id = UUID.randomUUID();
      String token = jwtService.generateToken(id, Role.CUSTOMER);
      customers.add(new BasicActor(id, token));
    }

    return ResponseEntity.ok(new EvalActorsResponse(riders, restaurants, customers));
  }
}