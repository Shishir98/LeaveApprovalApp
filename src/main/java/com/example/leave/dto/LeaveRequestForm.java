package com.example.leave.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record LeaveRequestForm(
    @NotBlank String employeeName,
    @Min(1) int numberOfDays,
    @NotBlank String leaveType,
    @NotBlank String reason) {}
