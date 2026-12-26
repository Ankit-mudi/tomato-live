package com.tomato.live.support;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support")
public class SupportController {

  private final SupportService supportService;

  public SupportController(SupportService supportService) {
    this.supportService = supportService;
  }

  public record AskRequest(@NotNull UUID orderId, @NotBlank String question) {}

  @PostMapping("/ask")
  public SupportService.AskResponse ask(@Valid @RequestBody AskRequest request) {
    return supportService.ask(request.orderId(), request.question());
  }
}