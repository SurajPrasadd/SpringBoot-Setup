# Job Portal backend

Run all commands from the project folder. Needs Java 25, Maven and Docker.

## 1. Install tools
    # macOS
    brew install openjdk@25 maven
    brew install --cask docker
    # Ubuntu
    sudo apt update && sudo apt install -y openjdk-25-jdk maven docker.io docker-compose-v2
    sudo usermod -aG docker $USER      # then log out and in
    # Windows (PowerShell; Maven line needs Chocolatey)
    winget install EclipseAdoptium.Temurin.25.JDK
    winget install Docker.DockerDesktop
    choco install maven
    # check
    java -version && mvn -version && docker compose version

## 2. Docker: PostgreSQL and Redis (UAT / local)
    docker compose --env-file .env.uat up -d          # start both
    docker compose --env-file .env.uat up -d redis    # start Redis only
    docker compose --env-file .env.uat ps             # status
    docker compose --env-file .env.uat logs -f        # logs (Ctrl+C to exit)
    docker compose --env-file .env.uat restart
    docker compose --env-file .env.uat stop           # stop, keep containers
    docker compose --env-file .env.uat down           # remove containers, keep database

## 3. Redis commands
    docker compose exec redis redis-cli ping          # expect PONG
    docker compose exec redis redis-cli --scan        # list cache keys
    docker compose exec redis redis-cli monitor       # watch live commands
    docker compose exec redis redis-cli flushall      # DELETES all Redis data

## 4. PostgreSQL commands
    docker compose exec postgres psql -U jobportal -d jobportal_uat
    # inside psql: \dt  (tables), \q  (quit)
    #   select * from flyway_schema_history;
    #   select * from user_sessions;

## 5. Build and install
    mvn dependency:resolve              # download libraries
    mvn clean compile                   # compile
    mvn test                            # run tests (none written yet)
    mvn clean package -DskipTests       # build the jar in target/
    mvn clean install -DskipTests       # build and copy to ~/.m2

## 6. Run
    # UAT (default profile)
    mvn spring-boot:run
    # UAT from the jar
    java -jar target/jobportal-aws-deployment.jar
    # Prod: fill in .env.prod first (PostgreSQL and Redis must already be running)
    java -jar target/jobportal-aws-deployment.jar --spring.profiles.active=prod
    # generate a JWT_SECRET
    openssl rand -base64 48

Stop the app with Ctrl+C.

Here are **curl** examples for every API in the project.

Set a base URL and tokens as you go:

```bash
BASE=http://localhost:8080
```

---

### 1. Register (public)

```bash
curl -s -X POST "$BASE/api/v1/auth/register" \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Alice",
    "email": "alice@example.com",
    "password": "secret123",
    "roles": ["USER"]
  }'
```

---

### 2. Login (public)

```bash
curl -s -X POST "$BASE/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{
    "email": "alice@example.com",
    "password": "secret123"
  }'
```

Save tokens from the response:

```bash
ACCESS=<accessToken from login>
REFRESH=<refreshToken from login>
```

---

### 3. Refresh token (Basic Auth client required)

Default seeded client: `mobile-app` / `change-me-refresh-secret`

```bash
curl -s -X POST "$BASE/api/v1/auth/refresh" \
  -u "mobile-app:change-me-refresh-secret" \
  -H "Content-Type: application/json" \
  -d "{
    \"refreshToken\": \"$REFRESH\"
  }"
```

---

### 4. Current user – me (JWT)

```bash
curl -s -X GET "$BASE/api/v1/auth/me" \
  -H "Authorization: Bearer $ACCESS"
```

---

### 5. Logout current session (JWT)

```bash
curl -s -X POST "$BASE/api/v1/auth/logout" \
  -H "Authorization: Bearer $ACCESS"
```

---

### 6. Logout all sessions (JWT)

```bash
curl -s -X POST "$BASE/api/v1/auth/logout-all" \
  -H "Authorization: Bearer $ACCESS"
```

---

### 7. List users – paginated (JWT)

```bash
curl -s -X GET "$BASE/api/v1/users?page=0&size=10&sortBy=id&sortDir=asc&search=" \
  -H "Authorization: Bearer $ACCESS"
```

With search:

```bash
curl -s -X GET "$BASE/api/v1/users?page=0&size=10&sortBy=email&sortDir=asc&search=alice" \
  -H "Authorization: Bearer $ACCESS"
```

---

### 8. Get user by id (JWT)

```bash
curl -s -X GET "$BASE/api/v1/users/1" \
  -H "Authorization: Bearer $ACCESS"
```

---

### 9. Bulk import – upload CSV/XLSX (JWT)

```bash
curl -s -X POST "$BASE/api/v1/bulk-import/users" \
  -H "Authorization: Bearer $ACCESS" \
  -F "file=@./users.csv"
```

Example `users.csv`:

```text
name,email,password,roles
Bob,bob@example.com,secret123,USER
Carol,carol@example.com,secret456,USER,SELLER
```

Save `jobId` from the response:

```bash
JOB_ID=<jobId from upload response>
```

---

### 10. Bulk import – job status (JWT)

```bash
curl -s -X GET "$BASE/api/v1/bulk-import/users/$JOB_ID/status" \
  -H "Authorization: Bearer $ACCESS"
```

---

### 11. Bulk import – download pass/fail result CSV (JWT)

```bash
curl -s -X GET "$BASE/api/v1/bulk-import/users/$JOB_ID/result" \
  -H "Authorization: Bearer $ACCESS" \
  -OJ
```

(`-OJ` saves the file using the server `Content-Disposition` filename.)

---

### 12. Health (public)

```bash
curl -s -X GET "$BASE/actuator/health"
```

---

### 13. Swagger UI (browser)

```text
http://localhost:8080/swagger-ui.html
```

---

### Quick end-to-end script

```bash
BASE=http://localhost:8080

# Register + login
curl -s -X POST "$BASE/api/v1/auth/register" -H "Content-Type: application/json" \
  -d '{"name":"Alice","email":"alice@example.com","password":"secret123","roles":["USER"]}'

LOGIN=$(curl -s -X POST "$BASE/api/v1/auth/login" -H "Content-Type: application/json" \
  -d '{"email":"alice@example.com","password":"secret123"}')

ACCESS=$(echo "$LOGIN" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')
REFRESH=$(echo "$LOGIN" | sed -n 's/.*"refreshToken":"\([^"]*\)".*/\1/p')

echo "ACCESS=$ACCESS"

# Me
curl -s -X GET "$BASE/api/v1/auth/me" -H "Authorization: Bearer $ACCESS"

http://localhost:8080/public/results/<random-id>.csv

# Refresh (Basic client)
curl -s -X POST "$BASE/api/v1/auth/refresh" \
  -u "mobile-app:change-me-refresh-secret" \
  -H "Content-Type: application/json" \
  -d "{\"refreshToken\":\"$REFRESH\"}"

# Users
curl -s -X GET "$BASE/api/v1/users?page=0&size=10" -H "Authorization: Bearer $ACCESS"

# Bulk import (if users.csv exists)
# JOB=$(curl -s -X POST "$BASE/api/v1/bulk-import/users" -H "Authorization: Bearer $ACCESS" -F "file=@users.csv")
# JOB_ID=$(echo "$JOB" | sed -n 's/.*"jobId":"\([^"]*\)".*/\1/p')
# curl -s -X GET "$BASE/api/v1/bulk-import/users/$JOB_ID/status" -H "Authorization: Bearer $ACCESS"
```

http://localhost:8080/api/v1/auth/google