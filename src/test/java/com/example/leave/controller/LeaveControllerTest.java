package com.example.leave.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.leave.dto.DecisionForm;
import com.example.leave.dto.DecisionForm.Decision;
import com.example.leave.dto.LeaveRequestForm;
import com.example.leave.dto.LeaveRequestStatus;
import com.example.leave.dto.PendingApproval;
import com.example.leave.service.LeaveService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(LeaveController.class)
class LeaveControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private LeaveService leaveService;

  @Test
  void submitStartsProcess() throws Exception {
    when(leaveService.startRequest(any())).thenReturn(42L);

    mockMvc
        .perform(
            post("/leave-requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"employeeName":"Asha","numberOfDays":2,"leaveType":"Sick","reason":"Flu"}
                    """))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.processInstanceKey").value(42));

    verify(leaveService).startRequest(new LeaveRequestForm("Asha", 2, "Sick", "Flu"));
  }

  @Test
  void submitRejectsInvalidInput() throws Exception {
    mockMvc
        .perform(
            post("/leave-requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"employeeName":" ","numberOfDays":0,"leaveType":"","reason":"Flu"}
                    """))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(leaveService);
  }

  @Test
  void statusIsReturned() throws Exception {
    when(leaveService.getStatus(42L)).thenReturn(new LeaveRequestStatus(42L, "Accepted"));

    mockMvc
        .perform(get("/leave-requests/42"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Accepted"));
  }

  @Test
  void pendingApprovalsAreListed() throws Exception {
    when(leaveService.pendingApprovals())
        .thenReturn(List.of(new PendingApproval(7L, 42L, "Asha", 5, "Annual", "Trip")));

    mockMvc
        .perform(get("/leave-requests/pending-approvals"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].taskKey").value(7))
        .andExpect(jsonPath("$[0].employeeName").value("Asha"));
  }

  @Test
  void decisionCompletesTask() throws Exception {
    mockMvc
        .perform(
            post("/leave-requests/tasks/7/decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"Reject\",\"comment\":\"Busy week\"}"))
        .andExpect(status().isNoContent());

    verify(leaveService).decide(7L, new DecisionForm(Decision.Reject, "Busy week"));
  }

  @Test
  void decisionRejectsUnknownValue() throws Exception {
    mockMvc
        .perform(
            post("/leave-requests/tasks/7/decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"Maybe\"}"))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(leaveService);
  }
}
