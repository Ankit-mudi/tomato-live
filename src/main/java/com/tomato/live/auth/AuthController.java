package com.tomato.live.auth;

import com.tomato.live.security.JwtService;
import com.tomato.live.security.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final JwtService jwtService;

  public AuthController(JwtService jwtService) {
    this.jwtService = jwtService;
  }

  public record DevTokenRequest(
      @NotNull UUID userId,
      @NotNull Role role
  ) {}

  public record DevTokenResponse(
      String token,
      String tokenType,
      UUID userId,
      Role role
  ) {}

  @PostMapping("/dev-token")
  public DevTokenResponse devToken(@Valid @RequestBody DevTokenRequest req) {
    String token = jwtService.generateToken(req.userId(), req.role());
    return new DevTokenResponse(token, "Bearer", req.userId(), req.role());
  }
}