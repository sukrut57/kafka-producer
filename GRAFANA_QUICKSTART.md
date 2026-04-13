# Grafana Quick Setup

This is a short reference for reconnecting Grafana to Prometheus and rebuilding the dashboard quickly.

## Login

If you are port-forwarding Grafana:

```powershell
kubectl port-forward -n bow svc/grafana-service 3000:3000
```

Open:

```text
http://localhost:3000
```

Default credentials:

```text
Username: admin
Password: admin
```

## Add Prometheus Data Source

1. Open Grafana
2. Go to `Connections`
3. Go to `Data sources`
4. Click `Add data source`
5. Select `Prometheus`
6. Set URL to:

```text
http://prometheus-service:9090
```

7. Click `Save & test`

Note:

- Use `http://prometheus-service:9090` inside Grafana
- Do not use your browser port-forward URL as the Grafana data source URL

## Create Dashboard

1. Go to `Dashboards`
2. Click `New`
3. Click `New dashboard`
4. Click `Add visualization`
5. Choose your Prometheus data source

Important:

- Use Grafana `Code` mode for the queries below
- For total counters, use `Stat`
- For trends, use `Time series`
- For grouped values, use `Bar chart`

## Panel 1: Total Messages Sent

- Title: `Total Messages Sent`
- Visualization: `Stat`
- Query:

```promql
sum(kafka_messages_sent_total)
```

## Panel 2: Total Messages Received

- Title: `Total Messages Received`
- Visualization: `Stat`
- Query:

```promql
sum(kafka_messages_received_total)
```

## Panel 3: Messages Sent By Event Type

- Title: `Messages Sent By Event Type`
- Visualization: `Bar chart`
- Query:

```promql
sum by (event_type) (kafka_messages_sent_total)
```

## Panel 4: Messages Received By Pod

- Title: `Messages Received By Pod`
- Visualization: `Bar chart`
- Query:

```promql
sum by (pod) (kafka_messages_received_total)
```

## Panel 5: Send Rate

- Title: `Send Rate`
- Visualization: `Time series`
- Query:

```promql
sum(rate(kafka_messages_sent_total[1m]))
```

## Panel 6: Receive Rate

- Title: `Receive Rate`
- Visualization: `Time series`
- Query:

```promql
sum(rate(kafka_messages_received_total[1m]))
```

## Panel 7: Scrape Health

- Title: `Scrape Health`
- Visualization: `Stat` or `Time series`
- Query:

```promql
up{job="kubernetes-pods", app="kafka-producer"}
```

Expected result:

- one series per pod
- value should be `1`

## Panel 8: Send Duration

- Title: `Send Duration Avg`
- Visualization: `Time series`
- Query:

```promql
rate(kafka_message_send_duration_seconds_sum[1m])
/
rate(kafka_message_send_duration_seconds_count[1m])
```

## Optional Detailed Queries

### Sent count by pod

```promql
sum by (pod) (kafka_messages_sent_total)
```

### Sent count by event type and pod

```promql
sum by (pod, event_type) (kafka_messages_sent_total)
```

### Received count by event type

```promql
sum by (event_type) (kafka_messages_received_total)
```

### List all Kafka-related metrics

```promql
{__name__=~"kafka_.*"}
```

## Suggested Layout

Top row:

- `Total Messages Sent`
- `Total Messages Received`
- `Scrape Health`

Second row:

- `Send Rate`
- `Receive Rate`
- `Send Duration Avg`

Third row:

- `Messages Sent By Event Type`
- `Messages Received By Pod`

## Prometheus Quick Checks

If you want to verify the metrics in Prometheus first:

```powershell
kubectl port-forward -n bow svc/prometheus-service 9090:9090
```

Open:

```text
http://localhost:9090
```

Try:

```promql
sum(kafka_messages_sent_total)
```

```promql
sum(kafka_messages_received_total)
```

```promql
up{job="kubernetes-pods", app="kafka-producer"}
```

## If The Dashboard Shows No Data

1. Confirm the data source URL is:

```text
http://prometheus-service:9090
```

2. Confirm Prometheus is scraping the pods:

```promql
up{job="kubernetes-pods", app="kafka-producer"}
```

3. Use `Code` mode instead of `Builder` mode
4. Make sure the dashboard time range includes recent traffic
5. Send a few test events to the app

## Test Event

If the app is port-forwarded:

```powershell
kubectl port-forward -n bow svc/kafka-producer-service 8080:8080
```

Then send a test event:

```powershell
Invoke-RestMethod -Method Post `
  -Uri http://localhost:8080/kafka/send-event `
  -ContentType "application/json" `
  -InFile k8s/test-event.json
```
