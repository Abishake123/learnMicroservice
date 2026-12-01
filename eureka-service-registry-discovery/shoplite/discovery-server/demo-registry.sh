#!/usr/bin/env bash
# Plays the role of a service instance using Eureka's REST API, so you can watch the SERVER alone.
# Usage: ./demo-registry.sh register | heartbeat | query | deregister
BASE=http://localhost:8761/eureka
APP=DEMO-SERVICE
ID=demo-1

case "$1" in
  register)
    curl -s -o /dev/null -w "register -> %{http_code}\n" -X POST "$BASE/apps/$APP" \
      -H 'Content-Type: application/json' -d '{
        "instance": {
          "instanceId": "demo-1",
          "app": "DEMO-SERVICE",
          "hostName": "localhost",
          "ipAddr": "127.0.0.1",
          "vipAddress": "demo-service",
          "status": "UP",
          "port": {"$": 9001, "@enabled": "true"},
          "dataCenterInfo": {
            "@class": "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo",
            "name": "MyOwn"
          },
          "leaseInfo": {"renewalIntervalInSecs": 5, "durationInSecs": 10}
        }
      }' ;;
  heartbeat)  curl -s -o /dev/null -w "heartbeat -> %{http_code}\n" -X PUT "$BASE/apps/$APP/$ID" ;;
  query)      curl -s -w "\nquery -> %{http_code}\n" -H 'Accept: application/json' "$BASE/apps/$APP" ;;
  deregister) curl -s -o /dev/null -w "deregister -> %{http_code}\n" -X DELETE "$BASE/apps/$APP/$ID" ;;
  *) echo "usage: $0 register|heartbeat|query|deregister"; exit 1 ;;
esac
