# Leave Approval App

A small Camunda 8 + Spring Boot example of a leave approval process. It is intentionally simple so it can be extended later.

## Process

```mermaid
flowchart TD
    start[Leave request submitted] --> gw1{"numberOfDays <= 3"}
    gw1 -->|yes| accepted1[Accept automatically]
    gw1 -->|no| mgr[User task: Manager approval]
    mgr --> gw2{"managerDecision = Accept"}
    gw2 -->|Accept| accepted2[Mark as Accepted]
    gw2 -->|Reject| rejected[Mark as Rejected]
    accepted1 --> endNode[End]
    accepted2 --> endNode
    rejected --> endNode
```

- Leave of **3 days or less** is accepted automatically.
- Longer leave goes to a manager as a user task. The manager picks `Accept` or `Reject` and adds a comment.
- The final `status` variable is `Accepted` or `Rejected`. Anything other than `Accept` counts as a rejection.

The model is in [`src/main/resources/processes/leave-approval.bpmn`](src/main/resources/processes/leave-approval.bpmn) and can be opened in Camunda Modeler. No job workers are needed: `status` is set with FEEL script tasks.

### Process variables

| Variable          | Type    | Set by       | Description                  |
|-------------------|---------|--------------|------------------------------|
| `employeeName`    | String  | Start        | Name of the employee         |
| `numberOfDays`    | Integer | Start        | Number of leave days         |
| `leaveType`       | String  | Start        | Casual / Sick / Annual, etc. |
| `reason`          | String  | Start        | Reason for leave             |
| `managerDecision` | String  | Manager task | `Accept` or `Reject`         |
| `managerComment`  | String  | Manager task | Manager's comment            |
| `status`          | String  | Process      | `Accepted` or `Rejected`     |

## Prerequisites

- Java 17+ and Maven 3.9+
- Camunda 8.8, either:
  - a local [Camunda 8 Run](https://docs.camunda.io/docs/self-managed/quickstart/developer-quickstart/c8run/) (the default configuration), or
  - a Camunda 8 SaaS cluster (activate the `saas` Spring profile)

## Running

Local Camunda 8 Run (REST on `localhost:8080`, gRPC on `localhost:26500`):

```bash
mvn spring-boot:run
```

Camunda 8 SaaS:

```bash
export CAMUNDA_CLUSTER_ID=...
export CAMUNDA_CLUSTER_REGION=...
export CAMUNDA_CLIENT_ID=...
export CAMUNDA_CLIENT_SECRET=...
SPRING_PROFILES_ACTIVE=saas mvn spring-boot:run
```

The BPMN is deployed automatically on startup.

## REST API

| Method | Path                                      | Purpose                                              |
|--------|-------------------------------------------|------------------------------------------------------|
| POST   | `/leave-requests`                         | Submit a leave request; returns the process instance key |
| GET    | `/leave-requests/{processInstanceKey}`    | Current `status` (`Pending`, `Accepted`, `Rejected`) |
| GET    | `/leave-requests/pending-approvals`       | Open manager approval tasks                          |
| POST   | `/leave-requests/tasks/{taskKey}/decision`| Manager decision (`Accept` or `Reject`) with comment |

Status and task lists come from Camunda's search API, which is eventually consistent, so a just-started request can take a moment to appear.

### Example: short leave (auto-accepted)

```bash
curl -s -X POST localhost:8081/leave-requests -H 'Content-Type: application/json' \
  -d '{"employeeName":"Asha","numberOfDays":2,"leaveType":"Sick","reason":"Flu"}'
# {"processInstanceKey":2251799813685251}

curl -s localhost:8081/leave-requests/2251799813685251
# {"processInstanceKey":2251799813685251,"status":"Accepted"}
```

### Example: long leave (manager approval)

```bash
curl -s -X POST localhost:8081/leave-requests -H 'Content-Type: application/json' \
  -d '{"employeeName":"Asha","numberOfDays":5,"leaveType":"Annual","reason":"Family trip"}'

curl -s localhost:8081/leave-requests/pending-approvals
# [{"taskKey":2251799813685260,"processInstanceKey":...,"employeeName":"Asha","numberOfDays":5,...}]

curl -s -X POST localhost:8081/leave-requests/tasks/2251799813685260/decision \
  -H 'Content-Type: application/json' \
  -d '{"decision":"Reject","comment":"Release week, please reschedule"}'
```

The app listens on port 8081 because Camunda 8 Run already uses 8080 (change `server.port` in `application.yaml` if needed).

You can also complete the manager task in **Tasklist** and inspect instances in **Operate** (both at `http://localhost:8080` with Camunda 8 Run).

## Tests

```bash
mvn verify
```

- `LeaveApprovalProcessTest` runs the BPMN on an in-memory Zeebe engine (no Docker needed): the 1, 2, 3 day auto-accept paths, the 4 and 10 day manager-task paths, and the accept / reject outcomes.
- `LeaveControllerTest` covers request validation and the REST contract.

Limitation: the in-memory engine only speaks gRPC, while native user tasks are completed over REST. The accept/reject tests therefore start an instance just before the decision gateway with the variables the manager task would set. Completing the user task through `LeaveService.decide` is only exercised against a real Camunda cluster.

## Ideas for later

- A Camunda Form for the manager task (decision and comment fields)
- Assignment of the manager task to a candidate group
- Notifications or a status-recording job worker
- Stronger input validation and error handling
- Dates instead of a plain number of days
