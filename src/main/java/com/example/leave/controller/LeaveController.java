package com.example.leave.controller;

import com.example.leave.dto.DecisionForm;
import com.example.leave.dto.LeaveRequestForm;
import com.example.leave.dto.LeaveRequestStarted;
import com.example.leave.dto.LeaveRequestStatus;
import com.example.leave.dto.PendingApproval;
import com.example.leave.service.LeaveService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/leave-requests")
public class LeaveController {

  private final LeaveService leaveService;

  public LeaveController(LeaveService leaveService) {
    this.leaveService = leaveService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.ACCEPTED)
  public LeaveRequestStarted submit(@Valid @RequestBody LeaveRequestForm form) {
    return new LeaveRequestStarted(leaveService.startRequest(form));
  }

  @GetMapping("/{processInstanceKey}")
  public LeaveRequestStatus status(@PathVariable long processInstanceKey) {
    return leaveService.getStatus(processInstanceKey);
  }

  @GetMapping("/pending-approvals")
  public List<PendingApproval> pendingApprovals() {
    return leaveService.pendingApprovals();
  }

  @PostMapping("/tasks/{taskKey}/decision")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void decide(@PathVariable long taskKey, @Valid @RequestBody DecisionForm form) {
    leaveService.decide(taskKey, form);
  }
}
