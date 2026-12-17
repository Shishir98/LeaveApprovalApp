package com.example.leave.dto;

import jakarta.validation.constraints.NotNull;

public record DecisionForm(@NotNull Decision decision, String comment) {

  public enum Decision {
    Accept,
    Reject
  }
}
