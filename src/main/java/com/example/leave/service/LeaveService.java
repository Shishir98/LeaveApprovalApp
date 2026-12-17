package com.example.leave.service;

import com.example.leave.dto.DecisionForm;
import com.example.leave.dto.LeaveRequestForm;
import com.example.leave.dto.LeaveRequestStatus;
import com.example.leave.dto.PendingApproval;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.search.enums.UserTaskState;
import io.camunda.client.api.search.response.UserTask;
import io.camunda.client.api.search.response.Variable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class LeaveService {

  public static final String PROCESS_ID = "leave-approval";
  public static final String MANAGER_TASK_ID = "Task_ManagerApproval";
  public static final String PENDING_STATUS = "Pending";

  private final CamundaClient client;
  private final ObjectMapper objectMapper;

  public LeaveService(CamundaClient client, ObjectMapper objectMapper) {
    this.client = client;
    this.objectMapper = objectMapper;
  }

  public long startRequest(LeaveRequestForm form) {
    return client
        .newCreateInstanceCommand()
        .bpmnProcessId(PROCESS_ID)
        .latestVersion()
        .variables(
            Map.of(
                "employeeName", form.employeeName(),
                "numberOfDays", form.numberOfDays(),
                "leaveType", form.leaveType(),
                "reason", form.reason()))
        .send()
        .join()
        .getProcessInstanceKey();
  }

  public LeaveRequestStatus getStatus(long processInstanceKey) {
    Object status = variablesOf(processInstanceKey).get("status");
    return new LeaveRequestStatus(
        processInstanceKey, status == null ? PENDING_STATUS : status.toString());
  }

  public List<PendingApproval> pendingApprovals() {
    List<UserTask> tasks =
        client
            .newUserTaskSearchRequest()
            .filter(
                f ->
                    f.bpmnProcessId(PROCESS_ID)
                        .elementId(MANAGER_TASK_ID)
                        .state(UserTaskState.CREATED))
            .send()
            .join()
            .items();

    return tasks.stream()
        .map(
            task -> {
              Map<String, Object> variables = variablesOf(task.getProcessInstanceKey());
              return new PendingApproval(
                  task.getUserTaskKey(),
                  task.getProcessInstanceKey(),
                  (String) variables.get("employeeName"),
                  (Integer) variables.get("numberOfDays"),
                  (String) variables.get("leaveType"),
                  (String) variables.get("reason"));
            })
        .toList();
  }

  public void decide(long taskKey, DecisionForm form) {
    Map<String, Object> variables = new HashMap<>();
    variables.put("managerDecision", form.decision().name());
    variables.put("managerComment", form.comment() == null ? "" : form.comment());
    client.newCompleteUserTaskCommand(taskKey).variables(variables).send().join();
  }

  private Map<String, Object> variablesOf(long processInstanceKey) {
    List<Variable> variables =
        client
            .newVariableSearchRequest()
            .filter(f -> f.processInstanceKey(processInstanceKey))
            .page(p -> p.limit(100))
            .send()
            .join()
            .items();
    Map<String, Object> result = new HashMap<>();
    for (Variable variable : variables) {
      result.put(variable.getName(), parse(variable.getValue()));
    }
    return result;
  }

  private Object parse(String json) {
    try {
      return objectMapper.readValue(json, Object.class);
    } catch (JsonProcessingException e) {
      return json;
    }
  }
}
