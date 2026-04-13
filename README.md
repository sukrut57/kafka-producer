# Kafka Producer Observability Demo

This project is a Spring Boot Kafka producer/consumer application instrumented with Micrometer and monitored with Prometheus and Grafana on Kubernetes.

It is a good starter project if you want to learn:

- Spring Boot + Kafka
- Micrometer custom metrics
- Prometheus scraping
- Grafana dashboards
- Kubernetes deployments, Services, ConfigMaps, and basic RBAC

## What This Project Does

The application does four main things:

1. Starts a Spring Boot web application on port `8080`
2. Produces Kafka messages to the topic configured in Kubernetes
3. Consumes messages from the same Kafka topic
4. Exposes application and JVM metrics at `/actuator/prometheus`

The repo also includes Kubernetes manifests for:

- Kafka via Strimzi
- The Spring Boot application
- Prometheus
- Grafana

## Project Structure

```text
.
|-- Dockerfile
|-- pom.xml
|-- src/
|   |-- main/
|   |   |-- java/com/kafka/kafkaproducer/
|   |   |   |-- KafkaProducerApplication.java
|   |   |   |-- controller/KafkaController.java
|   |   |   |-- model/Event.java
|   |   |   |-- service/KafkaService.java
|   |   |   |-- service/kafkaconsumer/KafkaListenerService.java
|   |   |   |-- service/metrics/KafkaMetricsService.java
|   |   |-- resources/application.yaml
|-- k8s/
|   |-- namespaces.yaml
|   |-- kafka-cluster.yaml
|   |-- kafka-nodepool.yaml
|   |-- kafka-topic.yaml
|   |-- configMap.yaml
|   |-- app-deployment.yaml
|   |-- app-service.yaml
|   |-- monitoring-persistence.yaml
|   |-- prometheus-config.yaml
|   |-- prometheus-deployment.yaml
|   |-- prometheus-rbac.yaml
|   |-- prometheus-service.yaml
|   |-- grafana-deployment.yaml
|   |-- grafana-service.yaml
|   |-- kafka-access-networkpolicy.yaml
|   |-- test-event.json
```

## Architecture Overview

```text
Client / curl / Postman
          |
          v
Spring Boot app (/kafka/send-event)
          |
          v
Kafka topic (impinj-io)
          |
          v
Kafka consumer in same app

Micrometer metrics
          |
          v
/actuator/prometheus
          |
          v
Prometheus
          |
          v
Grafana
```

## How The Application Is Wired

### Spring Boot entry point

The application starts in `KafkaProducerApplication.java`.

It uses:

- `@SpringBootApplication`
- `@EnableKafka`

This enables the web application and Kafka listener support.

### REST API

The controller is in `src/main/java/com/kafka/kafkaproducer/controller/KafkaController.java`.

Endpoint:

- `POST /kafka/send-event`

This endpoint accepts an `Event` JSON payload and calls the Kafka producer service.

Example request:

```json
{
  "eventId": "sensor-1",
  "type": "SENSOR",
  "value": 42.5,
  "timestamp": 1775848000000
}
```

### Kafka producer

The producer logic is in `KafkaService.java`.

Important behavior:

- Sends messages with `KafkaTemplate`
- Records send latency with a Micrometer timer
- Increments success and failure counters
- Automatically generates and sends 100 events on startup using `@EventListener(ApplicationReadyEvent.class)`

That startup burst is useful because it gives you immediate metrics to inspect in Prometheus and Grafana.

### Kafka consumer

The consumer logic is in `KafkaListenerService.java`.

Important behavior:

- Listens on partitions `0`, `1`, `2`, and `3`
- Uses consumer group configured in `application.yaml`
- Increments a Micrometer counter when messages are received
- Logs received messages

### Event model

`Event.java` represents the payload sent to Kafka.

Fields:

- `eventId`
- `type`
- `value`
- `timestamp`

## Micrometer Setup

Micrometer is the metrics library used by Spring Boot.

### Why Micrometer exists here

Micrometer is the bridge between your Java code and your monitoring system.

It lets you define metrics like:

- counters
- timers
- gauges

Prometheus then scrapes those metrics from the app.

### Dependencies

Micrometer and Prometheus support are enabled by these dependencies in `pom.xml`:

- `spring-boot-starter-actuator`
- `micrometer-registry-prometheus`

### Actuator configuration

In `src/main/resources/application.yaml`, the following is enabled:

- `health`
- `info`
- `metrics`
- `prometheus`

That exposes:

- `/actuator`
- `/actuator/health`
- `/actuator/metrics`
- `/actuator/prometheus`

### Custom metrics in this project

Custom metrics are defined in `KafkaMetricsService.java`.

Counters:

- `kafka_messages_sent_total`
- `kafka_messages_failed_total`
- `kafka_messages_received_total`

Timer:

- `kafka_message_send_duration_seconds`

Labels used on custom metrics:

- `service`
- `operation`
- `event_type`
- `error_type` for failures

### What happens when a message is sent

1. A timer sample starts
2. The message is sent to Kafka
3. Send duration is recorded
4. `kafka_messages_sent_total` is incremented
5. If there is an exception, `kafka_messages_failed_total` is incremented instead

### What happens when a message is consumed

1. Kafka listener receives an event
2. The app extracts `eventType`
3. `kafka_messages_received_total` is incremented

## Prometheus Setup

Prometheus is deployed into namespace `bow`.

### Prometheus files

- `k8s/monitoring-persistence.yaml`
- `k8s/prometheus-config.yaml`
- `k8s/prometheus-deployment.yaml`
- `k8s/prometheus-rbac.yaml`
- `k8s/prometheus-service.yaml`

### How Prometheus discovers targets

This project uses Kubernetes pod discovery, not a fixed service target.

Prometheus is configured to:

- discover pods in namespace `bow`
- keep only pods with `prometheus.io/scrape: "true"`
- use `prometheus.io/path`
- use `prometheus.io/port`

That means Prometheus scrapes each matching pod individually.

This is important because:

- scraping a Service only hits one backing pod at a time
- scraping pods directly gives per-pod visibility

### Why RBAC is required

Prometheus needs Kubernetes API permissions to discover pods.

`k8s/prometheus-rbac.yaml` creates:

- a `ServiceAccount`
- a `ClusterRole`
- a `ClusterRoleBinding`

These allow Prometheus to `get`, `list`, and `watch`:

- `nodes`
- `services`
- `endpoints`
- `pods`

### Prometheus scrape flow in this project

1. App pod starts in namespace `bow`
2. Pod has these annotations:
   - `prometheus.io/scrape: "true"`
   - `prometheus.io/path: "/actuator/prometheus"`
   - `prometheus.io/port: "8080"`
3. Prometheus discovers the pod via Kubernetes API
4. Prometheus scrapes `http://<pod-ip>:8080/actuator/prometheus`
5. Metrics become queryable in Prometheus

### Prometheus persistence

Prometheus data is now mounted at:

```text
/prometheus
```

The `PersistentVolumeClaim` is defined in:

- `k8s/monitoring-persistence.yaml`

By default, the manifest requests:

- `5Gi` for Prometheus

## Grafana Setup

Grafana is deployed in namespace `bow`.

### Grafana files

- `k8s/monitoring-persistence.yaml`
- `k8s/grafana-deployment.yaml`
- `k8s/grafana-service.yaml`

### Default credentials

From `grafana-deployment.yaml`:

- Username: `admin`
- Password: `admin`

The password is set with:

```yaml
- name: GF_SECURITY_ADMIN_PASSWORD
  value: "admin"
```

### How Grafana connects to Prometheus

Once Grafana is running, add a Prometheus data source with this URL:

```text
http://prometheus-service:9090
```

Use the in-cluster Service URL, not your browser's local port-forward URL, because Grafana runs inside the cluster.

### Grafana persistence

Grafana data is now mounted at:

```text
/var/lib/grafana
```

The `PersistentVolumeClaim` is defined in:

- `k8s/monitoring-persistence.yaml`

By default, the manifest requests:

- `2Gi` for Grafana

## Kubernetes Setup

This repo uses two namespaces:

- `stern` for Kafka and Strimzi
- `bow` for the app, Prometheus, and Grafana

### Kafka resources

Kafka is created using Strimzi.

Files:

- `k8s/kafka-cluster.yaml`
- `k8s/kafka-nodepool.yaml`
- `k8s/kafka-topic.yaml`

Key config:

- Kafka cluster name: `rfid-cluster`
- Topic: `impinj-io`
- Bootstrap service used by app: `rfid-cluster-kafka-bootstrap.stern.svc:9092`

### App configuration

The app reads Kafka settings from `k8s/configMap.yaml`.

Values:

- `SPRING_KAFKA_BOOTSTRAP_SERVERS`
- `SPRING_KAFKA_CONSUMER_GROUP_ID`
- `SPRING_KAFKA_CONSUMER_AUTO_OFFSET_RESET`
- `KAFKA_TOPIC`

### App deployment

The Spring Boot app is defined in `k8s/app-deployment.yaml`.

Important settings:

- `replicas: 3`
- image: `kafka-producer:1.0.1`
- port `8080`
- Prometheus annotations on pod template

## How To Run Everything Locally

There are two practical "local" workflows in this repo:

1. Run the app locally on your machine and point it to Kafka
2. Run the full stack on local Kubernetes, typically Minikube

For this project, the second option is the most complete because Prometheus and Grafana are already set up in Kubernetes manifests.

## Option 1: Run Only The Spring Boot App Locally

This is useful if you want to develop the Java application without rebuilding the Docker image every time.

### Prerequisites

- Java 17
- Maven wrapper available in repo
- A reachable Kafka broker

### Environment variables

Set these before starting the app:

```powershell
$env:SPRING_KAFKA_BOOTSTRAP_SERVERS="rfid-cluster-kafka-bootstrap.stern.svc:9092"
$env:KAFKA_TOPIC="impinj-io"
$env:SPRING_KAFKA_CONSUMER_GROUP_ID="impinj-group1"
$env:SPRING_KAFKA_CONSUMER_AUTO_OFFSET_RESET="earliest"
```

Then run:

```powershell
.\mvnw spring-boot:run
```

If Kafka is only available inside Kubernetes DNS, this local-machine approach may not work unless you expose Kafka appropriately.

## Option 2: Run The Full Stack Locally With Minikube

This is the recommended workflow for this repo.

### Prerequisites

- Minikube
- kubectl
- Docker

### Step 1: Start Minikube

```powershell
minikube start
```

### Step 2: Apply namespaces

```powershell
kubectl apply -f k8s/namespaces.yaml
```

### Step 3: Deploy Kafka

Apply the Kafka-related manifests:

```powershell
kubectl apply -f k8s/kafka-nodepool.yaml
kubectl apply -f k8s/kafka-cluster.yaml
kubectl apply -f k8s/kafka-topic.yaml
```

Wait until Kafka is ready:

```powershell
kubectl get pods -n stern
```

### Step 4: Build the app image

Build the Docker image:

```powershell
docker build -t kafka-producer:1.0.1 .
```

### Step 5: Load image into Minikube

This step is important when using a local image tag.

```powershell
minikube image load kafka-producer:1.0.1
```

### Step 6: Deploy the application

```powershell
kubectl apply -f k8s/configMap.yaml
kubectl apply -f k8s/app-deployment.yaml
kubectl apply -f k8s/app-service.yaml
```

### Step 7: Deploy Prometheus

```powershell
kubectl apply -f k8s/monitoring-persistence.yaml
kubectl apply -f k8s/prometheus-rbac.yaml
kubectl apply -f k8s/prometheus-config.yaml
kubectl apply -f k8s/prometheus-deployment.yaml
kubectl apply -f k8s/prometheus-service.yaml
```

### Step 8: Deploy Grafana

```powershell
kubectl apply -f k8s/grafana-deployment.yaml
kubectl apply -f k8s/grafana-service.yaml
```

### Step 9: Verify pods

```powershell
kubectl get pods -A
```

Verify the claims are bound:

```powershell
kubectl get pvc -n bow
```

## Accessing The App, Prometheus, And Grafana Locally

You can use NodePorts or port-forwarding.

Port-forwarding is usually easier while learning.

### App

```powershell
kubectl port-forward -n bow svc/kafka-producer-service 8080:8080
```

Then open or call:

```text
http://localhost:8080
```

### Prometheus

```powershell
kubectl port-forward -n bow svc/prometheus-service 9090:9090
```

Open:

```text
http://localhost:9090
```

### Grafana

```powershell
kubectl port-forward -n bow svc/grafana-service 3000:3000
```

Open:

```text
http://localhost:3000
```

Login:

```text
admin / admin
```

## Persistence For Prometheus And Grafana

By default, dashboards and historical metrics are lost when pods are recreated unless storage is mounted.

This repo now includes persistence for both services.

### Persistence manifest

File:

- `k8s/monitoring-persistence.yaml`

This creates two `PersistentVolumeClaim` resources in namespace `bow`:

- `prometheus-pvc`
- `grafana-pvc`

Requested sizes:

- Prometheus: `5Gi`
- Grafana: `2Gi`

### Mount paths

Prometheus stores data at:

```text
/prometheus
```

Configured in:

- `k8s/prometheus-deployment.yaml`

Grafana stores data at:

```text
/var/lib/grafana
```

Configured in:

- `k8s/grafana-deployment.yaml`

### Apply persistence

Run:

```powershell
kubectl apply -f k8s/monitoring-persistence.yaml
kubectl apply -f k8s/prometheus-deployment.yaml
kubectl apply -f k8s/grafana-deployment.yaml
```

### Verify persistence

Check that the claims are created and bound:

```powershell
kubectl get pvc -n bow
```

Expected:

- `prometheus-pvc` should be `Bound`
- `grafana-pvc` should be `Bound`

Then verify the pods rolled successfully:

```powershell
kubectl rollout status deployment/prometheus -n bow
kubectl rollout status deployment/grafana -n bow
```

### Why this matters

Without persistence:

- Grafana dashboards disappear after restart
- Grafana data sources disappear after restart
- Prometheus loses historical metric data after restart

With persistence:

- Grafana keeps dashboards and configuration
- Prometheus keeps time-series data across pod restarts

### Minikube note

In Minikube, this usually works with the default storage class.

If a claim stays in `Pending`, check available storage classes:

```powershell
kubectl get storageclass
```

If needed, inspect the claim:

```powershell
kubectl describe pvc prometheus-pvc -n bow
kubectl describe pvc grafana-pvc -n bow
```

## Testing The Application

### Use the sample JSON file

The repo includes `k8s/test-event.json`.

You can send it with:

```powershell
Invoke-RestMethod -Method Post `
  -Uri http://localhost:8080/kafka/send-event `
  -ContentType "application/json" `
  -InFile k8s/test-event.json
```

Or with curl:

```powershell
curl -X POST http://localhost:8080/kafka/send-event `
  -H "Content-Type: application/json" `
  --data "@k8s/test-event.json"
```

### Check Actuator endpoints

```powershell
Invoke-WebRequest http://localhost:8080/actuator
Invoke-WebRequest http://localhost:8080/actuator/prometheus
```

## Verifying Prometheus

In Prometheus, try these queries:

### Scrape health

```promql
up{job="kubernetes-pods", app="kafka-producer"}
```

Expected result:

- three series
- each should be `1`

### Total sent

```promql
sum(kafka_messages_sent_total)
```

### Total received

```promql
sum(kafka_messages_received_total)
```

### Sent by event type

```promql
sum by (event_type) (kafka_messages_sent_total)
```

### Received by pod

```promql
sum by (pod) (kafka_messages_received_total)
```

### Send rate

```promql
sum(rate(kafka_messages_sent_total[1m]))
```

### List all Kafka-related metrics

```promql
{__name__=~"kafka_.*"}
```

## Building A Simple Grafana Dashboard

After logging in to Grafana:

1. Go to `Connections`
2. Open `Data sources`
3. Add or select `Prometheus`
4. Use URL:

```text
http://prometheus-service:9090
```

5. Click `Save & test`

Then create a dashboard with these panels.

### Panel 1: Total Messages Sent

- Visualization: `Stat`
- Query:

```promql
sum(kafka_messages_sent_total)
```

### Panel 2: Total Messages Received

- Visualization: `Stat`
- Query:

```promql
sum(kafka_messages_received_total)
```

### Panel 3: Messages Sent By Event Type

- Visualization: `Bar chart`
- Query:

```promql
sum by (event_type) (kafka_messages_sent_total)
```

### Panel 4: Messages Received By Pod

- Visualization: `Bar chart`
- Query:

```promql
sum by (pod) (kafka_messages_received_total)
```

### Panel 5: Send Rate

- Visualization: `Time series`
- Query:

```promql
sum(rate(kafka_messages_sent_total[1m]))
```

### Panel 6: Scrape Health

- Visualization: `Stat` or `Time series`
- Query:

```promql
up{job="kubernetes-pods", app="kafka-producer"}
```

### Important Grafana tip

When entering expressions like:

```promql
sum(kafka_messages_sent_total)
```

use Grafana's `Code` mode, not just the metric picker in `Builder` mode.

## Beginner Explanation: How Micrometer, Prometheus, and Grafana Fit Together

If you are new to this stack, this is the simplest mental model:

### Micrometer

Micrometer lives inside your Java application.

It creates and updates metric values in memory, for example:

- "messages sent"
- "messages received"
- "send duration"

### Spring Boot Actuator

Actuator exposes those metrics over HTTP.

In this project, the key endpoint is:

```text
/actuator/prometheus
```

### Prometheus

Prometheus does not receive pushed metrics by default.

Instead, it pulls them by scraping the app at intervals.

So every few seconds, Prometheus asks:

```text
What metrics do you have right now?
```

and stores the answer as time-series data.

### Grafana

Grafana does not collect metrics itself here.

It visualizes data stored in Prometheus.

Grafana sends PromQL queries to Prometheus and turns the results into:

- graphs
- gauges
- stat panels
- bar charts

## Common Problems And Fixes

### Problem: Prometheus target is down with `404`

Cause:

- `/actuator/prometheus` is not enabled
- app image is stale

Fix:

- ensure `spring-boot-starter-actuator` is present
- ensure `micrometer-registry-prometheus` is present
- ensure `management.endpoints.web.exposure.include` includes `prometheus`
- rebuild and redeploy the image

### Problem: Prometheus target is down with `connection refused`

Cause:

- app is not fully started yet
- pod is terminating or restarting

Fix:

- wait for rollout to finish
- verify pods are `Ready`

### Problem: New image tag is applied but pod shows `ErrImagePull`

Cause:

- Minikube cannot see the locally built image

Fix:

```powershell
minikube image load kafka-producer:1.0.1
kubectl rollout restart deployment/kafka-producer -n bow
```

### Problem: Grafana shows no data

Cause:

- data source points to wrong URL
- query entered in Builder mode incorrectly

Fix:

- use `http://prometheus-service:9090`
- use `Code` mode for PromQL expressions

### Problem: Grafana dashboards disappear after restart

Cause:

- Grafana was running without persistent storage

Fix:

- apply `k8s/monitoring-persistence.yaml`
- make sure `grafana-deployment.yaml` mounts `/var/lib/grafana`
- verify the Grafana PVC is `Bound`

### Problem: Prometheus loses historical data after restart

Cause:

- Prometheus was running without persistent storage

Fix:

- apply `k8s/monitoring-persistence.yaml`
- make sure `prometheus-deployment.yaml` mounts `/prometheus`
- verify the Prometheus PVC is `Bound`

### Problem: `sum(kafka_messages_sent_total)` only shows one number

Cause:

- `sum(...)` aggregates all labels

Fix:

Use label-aware queries like:

```promql
sum by (pod) (kafka_messages_sent_total)
```

or:

```promql
sum by (event_type) (kafka_messages_sent_total)
```

## Useful kubectl Commands

### See all pods

```powershell
kubectl get pods -A
```

### See app pods

```powershell
kubectl get pods -n bow -l app=kafka-producer -o wide
```

### See Prometheus targets indirectly by API

```powershell
kubectl port-forward -n bow svc/prometheus-service 9090:9090
```

Then open:

```text
http://localhost:9090/targets
```

### Check pod annotations

```powershell
kubectl get pod -n bow -l app=kafka-producer -o jsonpath="{range .items[*]}{.metadata.name}{' annotations='}{.metadata.annotations.prometheus\.io/scrape}{','}{.metadata.annotations.prometheus\.io/path}{','}{.metadata.annotations.prometheus\.io/port}{'\n'}{end}"
```

### Restart the app deployment

```powershell
kubectl rollout restart deployment/kafka-producer -n bow
```

### Watch rollout

```powershell
kubectl rollout status deployment/kafka-producer -n bow
```

## Suggested Learning Path

If you want to get comfortable with this stack, I would learn it in this order:

1. Run the app and call `/kafka/send-event`
2. Open `/actuator/prometheus` and see raw metrics
3. Query the metrics in Prometheus
4. Build the same queries in Grafana
5. Break down metrics by `pod` and `event_type`
6. Change code in `KafkaMetricsService` and watch the new metrics appear

## Future Improvements

Good next steps for this repo:

- move Grafana password into a Kubernetes Secret
- add a readiness probe and liveness probe for the app
- add persistent storage for Prometheus and Grafana
- add a prebuilt Grafana dashboard JSON file
- add Alertmanager
- add Strimzi/Kafka broker metrics into Prometheus
- add tests around the REST endpoint and metrics behavior

## Summary

This project is a complete small observability pipeline:

- Spring Boot app produces and consumes Kafka messages
- Micrometer creates application metrics
- Actuator exposes them
- Prometheus scrapes them from each pod
- Grafana visualizes them

If you are new to Kubernetes, Prometheus, Grafana, or Micrometer, this repo is already structured in a way that lets you learn each piece one layer at a time.
