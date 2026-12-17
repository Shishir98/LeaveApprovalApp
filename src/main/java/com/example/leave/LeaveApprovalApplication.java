package com.example.leave;

import io.camunda.client.annotation.Deployment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@Deployment(resources = "classpath:processes/leave-approval.bpmn")
public class LeaveApprovalApplication {

  public static void main(String[] args) {
    SpringApplication.run(LeaveApprovalApplication.class, args);
  }
}
