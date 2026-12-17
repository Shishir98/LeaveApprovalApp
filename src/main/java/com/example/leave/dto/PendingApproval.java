package com.example.leave.dto;

public record PendingApproval(
    long taskKey,
    long processInstanceKey,
    String employeeName,
    Integer numberOfDays,
    String leaveType,
    String reason) {}
