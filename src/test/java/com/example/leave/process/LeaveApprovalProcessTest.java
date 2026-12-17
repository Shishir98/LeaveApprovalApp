package com.example.leave.process;

import static io.camunda.zeebe.process.test.assertions.BpmnAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import io.camunda.zeebe.client.ZeebeClient;
import io.camunda.zeebe.client.api.response.ProcessInstanceEvent;
import io.camunda.zeebe.process.test.api.ZeebeTestEngine;
import io.camunda.zeebe.process.test.extension.ZeebeProcessTest;
import io.camunda.zeebe.process.test.filters.RecordStream;
import io.camunda.zeebe.protocol.record.Record;
import io.camunda.zeebe.protocol.record.ValueType;
import io.camunda.zeebe.protocol.record.intent.UserTaskIntent;
import io.camunda.zeebe.protocol.record.value.UserTaskRecordValue;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@ZeebeProcessTest
class LeaveApprovalProcessTest {

  private static final String PROCESS_ID = "leave-approval";
  private static final String MANAGER_TASK = "Task_ManagerApproval";

  private ZeebeClient client;
  private ZeebeTestEngine engine;

  @BeforeEach
  void deployProcess() {
    client
        .newDeployResourceCommand()
        .addResourceFromClasspath("processes/leave-approval.bpmn")
        .send()
        .join();
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3})
  void leaveOfThreeDaysOrLessIsAcceptedAutomatically(int days) throws Exception {
    ProcessInstanceEvent instance = startRequest(days);
    waitForIdle();

    assertThat(instance)
        .isCompleted()
        .hasPassedElement("Task_AutoAccept")
        .hasNotPassedElement(MANAGER_TASK)
        .hasVariableWithValue("status", "Accepted");
    assertThat(managerTaskKeys()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {4, 10})
  void leaveOfMoreThanThreeDaysWaitsForManager(int days) throws Exception {
    ProcessInstanceEvent instance = startRequest(days);
    waitForIdle();

    assertThat(instance).isNotCompleted().isWaitingAtElements(MANAGER_TASK);
    assertThat(managerTaskKeys()).hasSize(1);
  }

  // The in-memory engine only exposes gRPC, while native user tasks are completed over REST.
  // The manager decision is therefore simulated by starting the instance right before the
  // decision gateway with the variables the completed user task would have produced.
  @Test
  void managerAcceptsLongLeave() throws Exception {
    ProcessInstanceEvent instance = startAfterManagerTask(5, "Accept", "Enjoy the break");
    waitForIdle();

    assertThat(instance)
        .isCompleted()
        .hasPassedElementsInOrder("Task_MarkAccepted", "EndEvent_Decided")
        .hasNotPassedElement("Task_MarkRejected")
        .hasVariableWithValue("status", "Accepted");
  }

  @Test
  void managerRejectsLongLeave() throws Exception {
    ProcessInstanceEvent instance = startAfterManagerTask(5, "Reject", "Release week, sorry");
    waitForIdle();

    assertThat(instance)
        .isCompleted()
        .hasPassedElementsInOrder("Task_MarkRejected", "EndEvent_Decided")
        .hasNotPassedElement("Task_MarkAccepted")
        .hasVariableWithValue("status", "Rejected");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "Maybe"})
  void anythingOtherThanAcceptIsRejected(String decision) throws Exception {
    ProcessInstanceEvent instance = startAfterManagerTask(5, decision, "");
    waitForIdle();

    assertThat(instance).isCompleted().hasVariableWithValue("status", "Rejected");
  }

  private ProcessInstanceEvent startRequest(int days) {
    return client
        .newCreateInstanceCommand()
        .bpmnProcessId(PROCESS_ID)
        .latestVersion()
        .variables(
            Map.of(
                "employeeName", "Asha",
                "numberOfDays", days,
                "leaveType", "Annual",
                "reason", "Family trip"))
        .send()
        .join();
  }

  private ProcessInstanceEvent startAfterManagerTask(int days, String decision, String comment) {
    return client
        .newCreateInstanceCommand()
        .bpmnProcessId(PROCESS_ID)
        .latestVersion()
        .variables(
            Map.of(
                "employeeName", "Asha",
                "numberOfDays", days,
                "leaveType", "Annual",
                "reason", "Family trip",
                "managerDecision", decision,
                "managerComment", comment))
        .startBeforeElement("Gateway_ManagerDecision")
        .send()
        .join();
  }

  private List<Long> managerTaskKeys() {
    return java.util.stream.StreamSupport.stream(
            RecordStream.of(engine.getRecordStreamSource()).records().spliterator(), false)
        .filter(r -> r.getValueType() == ValueType.USER_TASK)
        .filter(r -> r.getIntent() == UserTaskIntent.CREATED)
        .map(r -> (Record<UserTaskRecordValue>) r)
        .map(r -> r.getValue().getUserTaskKey())
        .toList();
  }

  private void waitForIdle() throws InterruptedException, TimeoutException {
    engine.waitForIdleState(Duration.ofSeconds(5));
  }
}
