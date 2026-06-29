# Canfin API Gateway — Implementation Document

## Overview

The API Gateway is the **single entry point** for all client requests in the Canfin microservices platform.
It runs on **port 9000** and routes traffic to 7 downstream microservices registered in Eureka (port 9002).

```
Client (Mobile / Web / Postman)
              |
              ▼
     [ API Gateway :9000 ]
      |  |  |  |  |  |  |
      ▼  ▼  ▼  ▼  ▼  ▼  ▼
     Auth Branch Customer Deposit Loan Savings AI
     9001                                (Eureka-discovered)
```

---

## Package Structure

```
com.canfin.apigateway
├── ApiGatewayApplication.java
├── filter/
│   ├── JwtAuthenticationFilter.java     ← Authentication/Authorization
│   ├── RequestTransformationFilter.java ← Request/Response Transformation
│   └── LoggingFilter.java               ← Logging & Monitoring
├── controller/
│   └── FallbackController.java          ← Circuit Breaker Fallbacks
└── util/
    └── JwtUtil.java                     ← JWT token utility
```

---

## 1. Request Routing

**File:** `application.yml` → `spring.cloud.gateway.routes`

Each microservice has a dedicated route entry with path predicate and load-balanced URI.

| Route ID              | Path Pattern        | Downstream Service     | Port  |
|-----------------------|---------------------|------------------------|-------|
| auth-service          | /api/auth/**        | lb://auth-service      | 9001  |
| branch-service        | /api/branches/**    | lb://branch-service    | auto  |
| customer-service      | /api/customers/**   | lb://customer-service  | auto  |
| deposit-service       | /api/deposits/**    | lb://deposit-service   | auto  |
| loan-service          | /api/loans/**       | lb://loan-service      | auto  |
| savings-service       | /api/savings/**     | lb://savings-service   | auto  |
| ai-assistant-service  | /api/ai/**          | lb://ai-assistant-service | auto |

`lb://` prefix enables client-side load balancing via Spring Cloud LoadBalancer integrated with Eureka.

**How it works at runtime:**
```
GET http://localhost:9000/api/loans/123
  → Gateway checks route predicates
  → Matches loan-service route (Path=/api/loans/**)
  → Asks Eureka: "Where is loan-service?"
  → Eureka returns instance IP:PORT
  → Gateway forwards request to http://<ip>:<port>/api/loans/123
```

---

## 2. Authentication & Authorization

**File:** `filter/JwtAuthenticationFilter.java`
**Order:** -2 (runs first among all filters)

### Flow
```
Incoming Request
      |
      ▼
Is path /api/auth/**?
  YES → skip filter, forward directly
  NO  ↓
      ▼
Has Authorization: Bearer <token> header?
  NO  → 401 Unauthorized
  YES ↓
      ▼
jwtUtil.isTokenValid(token)
  INVALID → 401 Unauthorized
  VALID   ↓
      ▼
Extract username + role from token
Add headers: X-Auth-User, X-Auth-Role
Forward to downstream service
```

### Public endpoints (no JWT required)
- `POST /api/auth/login`
- `POST /api/auth/register`
- `POST /api/auth/refresh`

### Protected endpoints (JWT required)
- All `/api/branches/**`, `/api/customers/**`, `/api/deposits/**`, `/api/loans/**`, `/api/savings/**`, `/api/ai/**`

### Headers forwarded to downstream services
| Header       | Value                        |
|--------------|------------------------------|
| X-Auth-User  | username extracted from JWT  |
| X-Auth-Role  | role extracted from JWT      |

---

## 3. Load Balancing

**Configured via:** `lb://` URI scheme + Eureka service discovery

Spring Cloud Gateway uses Spring Cloud LoadBalancer (round-robin by default) to distribute requests across multiple instances of the same service.

```yaml
uri: lb://loan-service   # load-balanced — picks an instance from Eureka
```

### Eureka Configuration
```yaml
eureka:
  client:
    service-url:
      defaultZone: http://localhost:9002/eureka/
  instance:
    prefer-ip-address: true
```

### How it works when 2 instances of loan-service are running
```
Request 1 → loan-service instance @ 192.168.1.5:8085
Request 2 → loan-service instance @ 192.168.1.6:8085
Request 3 → loan-service instance @ 192.168.1.5:8085  (round-robin)
```

---

## 4. Rate Limiting

**Configured via:** `spring.cloud.gateway.default-filters.RequestRateLimiter`

Applied globally to all routes.

```yaml
default-filters:
  - name: RequestRateLimiter
    args:
      redis-rate-limiter.replenishRate: 10    # tokens added per second
      redis-rate-limiter.burstCapacity: 20    # max tokens in bucket
      redis-rate-limiter.requestedTokens: 1   # tokens consumed per request
```

### Token Bucket Algorithm
```
Each client gets a bucket of 20 tokens.
Every second, 10 tokens are added (up to max 20).
Each request consumes 1 token.
If bucket is empty → 429 Too Many Requests
```

| Setting          | Value | Meaning                          |
|------------------|-------|----------------------------------|
| replenishRate    | 10    | 10 requests/second steady state  |
| burstCapacity    | 20    | up to 20 requests in a burst     |
| requestedTokens  | 1     | 1 token per request              |

> Note: Production setup requires Redis. For local development, replace with in-memory rate limiter or remove the default-filter.

---

## 5. Circuit Breaker

**File:** `application.yml` → `resilience4j.circuitbreaker`
**Library:** Resilience4j (reactive)
**Fallback:** `controller/FallbackController.java`

### Circuit Breaker States
```
     ┌─────────────────────────────────┐
     │                                 │
  CLOSED ──(50% failures)──► OPEN ──(10s wait)──► HALF-OPEN
     ▲                                               │
     └──────────── (3 success calls) ────────────────┘
```

### Per-service configuration

| Service       | Window | Failure Threshold | Wait (Open) | Half-Open Calls |
|---------------|--------|-------------------|-------------|-----------------|
| auth          | 10     | 50%               | 10s         | 3               |
| branch        | 10     | 50%               | 10s         | 3               |
| customer      | 10     | 50%               | 10s         | 3               |
| deposit       | 10     | 50%               | 10s         | 3               |
| loan          | 10     | 50%               | 10s         | 3               |
| savings       | 10     | 50%               | 10s         | 3               |
| ai-assistant  | 5      | 60%               | 15s         | 2               |

### Timeout Limits (TimeLimiter)

| Service | Timeout |
|---------|---------|
| auth    | 5s      |
| loan    | 10s     |
| ai      | 30s     |

### Fallback Responses

When circuit is OPEN, the gateway returns:
```json
HTTP 503 Service Unavailable
{
  "service": "loan-service",
  "message": "Loan service is currently unavailable. Please try again later."
}
```

### Retry Filter
Each route retries up to **2 times** on `BAD_GATEWAY` or `SERVICE_UNAVAILABLE` before triggering the circuit breaker fallback.

---

## 6. Request/Response Transformation

**File:** `filter/RequestTransformationFilter.java`
**Order:** -1

### Headers added to every request (forwarded downstream)
| Header             | Value                          | Purpose                        |
|--------------------|--------------------------------|--------------------------------|
| X-Correlation-Id   | Random UUID                    | Trace request across services  |
| X-Request-Time     | Epoch milliseconds             | Request timestamp              |
| X-Gateway-Source   | canfin-api-gateway             | Identifies request origin      |

### Headers added to every response (returned to client)
| Header           | Value       | Purpose                       |
|------------------|-------------|-------------------------------|
| X-Correlation-Id | Same UUID   | Match request to response     |

### Example
```
Client sends:
  GET /api/loans/123
  Authorization: Bearer <token>

Gateway adds:
  X-Correlation-Id: a1b2c3d4-...
  X-Request-Time: 1718000000000
  X-Gateway-Source: canfin-api-gateway
  X-Auth-User: john.doe
  X-Auth-Role: CUSTOMER

loan-service receives all above headers.
```

---

## 7. Logging & Monitoring

### LoggingFilter (`filter/LoggingFilter.java`)

Logs every request and response:

```
[REQUEST]  correlationId=a1b2c3d4 method=GET path=/api/loans/123
[RESPONSE] correlationId=a1b2c3d4 method=GET path=/api/loans/123 status=200 duration=45ms
```

### Actuator Endpoints

| Endpoint                             | Description                          |
|--------------------------------------|--------------------------------------|
| GET /actuator/health                 | Gateway and downstream health status |
| GET /actuator/info                   | App name, version, description       |
| GET /actuator/metrics                | JVM, HTTP, circuit breaker metrics   |
| GET /actuator/gateway/routes         | All configured routes                |
| GET /actuator/circuitbreakers        | Circuit breaker states               |

### Logging Configuration
```yaml
logging:
  level:
    com.canfin.apigateway: INFO          # application logs
    org.springframework.cloud.gateway: INFO  # gateway routing logs
    io.github.resilience4j: INFO         # circuit breaker state changes
```

---

## Filter Execution Order

```
Incoming Request
      │
      ▼  (Order: -2)
JwtAuthenticationFilter      → validates Bearer token, adds X-Auth-User/Role
      │
      ▼  (Order: -1)
RequestTransformationFilter  → adds X-Correlation-Id, X-Request-Time, X-Gateway-Source
      │
      ▼  (Order: 0)
LoggingFilter                → logs [REQUEST]
      │
      ▼
Route Filters (per route)
  → RequestRateLimiter       → checks token bucket (429 if exceeded)
  → CircuitBreaker           → checks circuit state (fallback if OPEN)
  → Retry                    → retries on failure
      │
      ▼
Downstream Microservice
      │
      ▼ (response flows back up)
LoggingFilter                → logs [RESPONSE] with status + duration
RequestTransformationFilter  → adds X-Correlation-Id to response
      │
      ▼
Client receives response
```

---

## Running the Gateway

### Prerequisites
1. Start `service-registry` (port 9002) first
2. Start `auth-service` (port 9001)
3. Start other microservices
4. Start `api-gateway` (port 9000)

### Build & Run
```bash
cd api-gateway
mvn spring-boot:run
```

### Test JWT flow
```bash
# 1. Login (no token required)
POST http://localhost:9000/api/auth/login
Body: { "username": "john", "password": "pass" }
Response: { "token": "eyJ..." }

# 2. Use token on protected route
GET http://localhost:9000/api/loans/123
Headers: Authorization: Bearer eyJ...
Response: loan data from loan-service
```

### Test Circuit Breaker
```bash
# Stop loan-service, then call:
GET http://localhost:9000/api/loans/123
Response: HTTP 503 { "service": "loan-service", "message": "Loan service is currently unavailable..." }
```

### Monitor via Actuator
```bash
GET http://localhost:9000/actuator/health
GET http://localhost:9000/actuator/gateway/routes
GET http://localhost:9000/actuator/circuitbreakers
```
