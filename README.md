# HostelHub — Smart Hostel Complaint & Community Management System

A modern full-stack web platform engineered to digitize hostel complaint workflows, streamline maintenance task assignment, and foster real-time student community communication.

---

## Overview

Traditional hostel administration often relies on physical registers, manual phone calls, or fragmented messaging groups, leading to unresolved complaints, poor tracking, and delayed maintenance. 

**HostelHub** provides an integrated, role-based platform that centralizes hostel operations:
- **Students** can submit categorized complaints, track resolution lifecycles, view official notices, and chat with peers or staff.
- **Wardens** can monitor room issues, prioritize tickets, broadcast hostel announcements, and participate in assigned group discussions.
- **Administrators** possess system-wide oversight to manage user groups, delegate complaints to wardens, and ensure hostel safety and facility upkeep.

---

## Key Features

### 1. Authentication & Role-Based Access Control (RBAC)
- **JWT-Secured Sessions:** Stateless authentication with token verification on all protected endpoints.
- **Three Dedicated Roles:** Granular permissions across `STUDENT`, `WARDEN`, and `ADMIN` users.
- **Role-Aware Navigation:** Dynamic frontend routing directing users directly to their designated dashboard.

### 2. Complaint Submission & Lifecycle Tracking
- **Standardized Categories:** `ELECTRICAL`, `PLUMBING`, `INTERNET`, `CLEANLINESS`, `FURNITURE`, and `OTHER`.
- **Status Progression:** Clear status pipeline: `PENDING` &rarr; `IN_PROGRESS` &rarr; `RESOLVED` (or `REJECTED`).
- **Staff Assignment:** Administrators and wardens can assign tickets to specific staff members, adjust priority levels (`LOW`, `MEDIUM`, `HIGH`), and mark complaints resolved.

### 3. Hostel Groups & Announcements
- **Group Organization:** Organize hostels by blocks, wings, and sections (e.g., *A Block*, *Block B Wing 1*).
- **Official Notices:** Staff can broadcast priority announcements (`LOW`, `NORMAL`, `HIGH`, `URGENT`) to specific hostel groups.
- **Group Privacy:** Students receive official notices tailored strictly to their registered hostel block.

### 4. Real-Time Chat & Community Messaging
- **Dual Chat Modes:** Start 1-on-1 private direct conversations or engage in group discussion channels.
- **STOMP over WebSocket:** Real-time message streaming with SockJS fallback support.
- **Live Read Receipts:** Instant updates indicating when messages have been viewed (`✓✓ Read`).
- **Unread Indicators & Badges:** Real-time notifications and message previews across active conversations.

### 5. Profile & Account Overview
- Review account details, role badges, and active hostel group memberships.

---

## Technology Stack

### Frontend
- **Framework:** [React 18](https://react.dev/)
- **Build Tool:** [Vite 5](https://vitejs.dev/)
- **Routing:** [React Router 6](https://reactrouter.com/)
- **Real-Time Client:** [@stomp/stompjs 7](https://github.com/stomp-js/stompjs) with [sockjs-client 1](https://github.com/sockjs/sockjs-client)
- **Styling:** Custom responsive CSS design system with CSS custom properties

### Backend
- **Framework:** [Spring Boot 3.2.4](https://spring.io/projects/spring-boot)
- **Language / Runtime:** Java 21 (LTS target)
- **Security:** Spring Security 6 with BCrypt password hashing
- **Token Management:** JJWT (JSON Web Token 0.11.5)
- **Data Persistence:** Spring Data JPA with Hibernate ORM 6.4
- **Real-Time Messaging:** Spring WebSocket with in-memory STOMP message broker
- **Build Tool:** Apache Maven 3.9+

### Database
- **Local Development:** MySQL 8.0+
- **Automated Testing:** H2 In-Memory Database (`MODE=MySQL`)

---

## Architecture

HostelHub follows a decoupled client-server architecture. The browser communicates with the Spring Boot backend via both RESTful HTTP endpoints and bidirectional STOMP/WebSocket connections.

```mermaid
flowchart TD
    subgraph Client ["Client Tier (Browser)"]
        UI["React 18 SPA (Vite)"]
        WSClient["STOMP Client (SockJS)"]
    end

    subgraph Server ["Backend Tier (Spring Boot)"]
        Tomcat["Embedded Tomcat (Port 8080)"]
        SecurityFilter["Spring Security (JWT Filter)"]
        RESTControllers["REST Controllers (/api/*)"]
        STOMPBroker["STOMP Broker (/topic, /queue, /app)"]
        ChannelInterceptor["WebSocket Channel Interceptor"]
        ServiceLayer["Transactional Services"]
    end

    subgraph Database ["Persistence Tier"]
        DB[(MySQL 8.0 / H2)]
    end

    UI -->|"HTTP REST Requests"| Tomcat
    WSClient -->|"WebSocket / SockJS (/ws)"| Tomcat
    Tomcat --> SecurityFilter
    SecurityFilter --> RESTControllers
    SecurityFilter --> ChannelInterceptor
    ChannelInterceptor --> STOMPBroker
    RESTControllers --> ServiceLayer
    STOMPBroker --> ServiceLayer
    ServiceLayer --> DB
```

---

## Repository Structure

The project is structured as a unified monorepo:

```text
Hostel-Hub/
├── .gitignore                  # Monorepo root ignore rules (Node, Java, Secrets, OS)
├── README.md                   # Project documentation
├── Frontend/                   # React 18 / Vite single-page application
│   ├── Dockerfile              # Frontend container specification
│   ├── nginx.conf              # Nginx reverse proxy configuration
│   ├── package.json            # Frontend dependencies & scripts
│   ├── vite.config.js          # Vite configuration with /api & /ws development proxies
│   └── src/
│       ├── AuthContext.jsx     # Authentication state & session storage
│       ├── WebSocketContext.jsx# STOMP/SockJS real-time connection provider
│       ├── api.js              # Fetch client with Bearer token injection
│       ├── components.jsx      # Reusable UI badges, modals, layouts, toasts
│       ├── main.jsx            # Application entry point
│       ├── styles.css          # Core stylesheet
│       └── pages/              # Role dashboards, chat, complaints, announcements
└── Backend/                    # Spring Boot 3 full-stack backend
    ├── pom.xml                 # Maven build descriptor & dependency tree
    ├── README.md               # Backend-specific overview
    └── src/
        ├── main/
        │   ├── java/com/hostelhub/
        │   │   ├── config/     # Security, WebSocket, and JPA configuration
        │   │   ├── controller/ # REST & WebSocket controller endpoints
        │   │   ├── dto/        # Request & Response Data Transfer Objects
        │   │   ├── event/      # Application domain events (Transactional)
        │   │   ├── exception/  # Global exception handlers & custom errors
        │   │   ├── model/      # JPA Entity definitions (User, Complaint, Group, etc.)
        │   │   ├── repository/ # Spring Data JPA repositories
        │   │   ├── security/   # JWT utilities, interceptors, authentication filters
        │   │   ├── service/    # Business logic & transaction boundaries
        │   │   └── websocket/  # STOMP controllers & event broadcasters
        │   └── resources/
        │       ├── application.properties      # Local dev configuration
        │       └── application-prod.properties # Strict environment-driven prod profile
        └── test/
            ├── java/com/hostelhub/             # 169 unit, integration, & security tests
            └── resources/                      # H2 in-memory test configuration
```

---

## Prerequisites

Ensure the following runtimes and tools are installed on your system:

| Tool | Minimum Version | Verification Command |
|---|---|---|
| **Docker Engine** | `20.10+` | `docker --version` |
| **Docker Compose**| `v2.0+` | `docker compose version` |
| **Node.js** | `v18.0.0+` (LTS recommended) | `node -v` |
| **npm** | `v9.0.0+` | `npm -v` |
| **Java JDK** | `21` (LTS) | `java -version` |
| **Apache Maven** | `3.8.0+` | `mvn -version` |
| **MySQL Server** | `8.0+` | `mysql --version` |

---

## Docker & Docker Compose Setup (Recommended)

HostelHub can be executed as a coordinated multi-container stack with a single entry point:
- **`frontend`**: React 18 production build served by Nginx on port 80 (mapped to host port `8080`).
- **`backend`**: Spring Boot 3 service running with the strict `prod` profile on internal port 8080.
- **`db`**: MySQL 8.0 relational database with persistent storage on the named volume `db_data`.

### 1. Environment Preparation
Copy the environment template to create your local `.env` file:
```bash
cp .env.example .env
```
*(Customize values in `.env` as desired. The `.env` file is excluded from Git.)*

### 2. Build and Launch
Build the container images and start all services:
```bash
# Foreground launch (streams logs)
docker compose up --build

# Or background daemon launch
docker compose up --build -d
```

### 3. Verify Service Health
Monitor running containers and health checks:
```bash
docker compose ps
```
The startup sequence automatically ensures MySQL becomes healthy before the backend launches, and the backend passes its `/api/health` check before the frontend starts routing traffic.

### 4. Access the Application
Open your browser and navigate to:
```text
http://localhost:8080
```
- **Single Entrypoint:** Nginx serves the React SPA, proxies `/api/` REST requests to `backend:8080`, and proxies `/ws` WebSocket/STOMP streams.
- **Backend Health Check:** Verify directly via `curl http://localhost:8080/api/health`.

### 5. Managing the Stack
- **View Live Logs:**
  ```bash
  docker compose logs -f
  ```
- **Stop Containers:**
  ```bash
  docker compose down
  ```
  > **Note on Data Persistence:** Running `docker compose down` stops and removes the containers and networks, but **preserves all database records** in the named volume `db_data`. To restart later, simply run `docker compose up -d`.

### Troubleshooting Common Docker Issues
- **Port 8080 Already in Use:** If another process (e.g., local Tomcat or another web server) is bound to port 8080, find and terminate it with `lsof -i :8080` before starting Docker Compose.
- **Missing Environment File:** Ensure `.env` exists in the repository root (`cp .env.example .env`) before running `docker compose up`.
- **Database Connection Retries:** On first launch, MySQL initializes the system tables. The backend container waits for `db` to reach `service_healthy` before attempting JDBC connections.

---

## Production Cloud Deployment (Vercel + AWS EC2 + Cloudflare Tunnel)

HostelHub supports a hybrid cloud deployment model designed for zero-domain-cost hosting, strong network isolation, and global edge performance:

```mermaid
flowchart LR
    Client["User Browser"] -->|"HTTPS / WSS"| Vercel["Vercel Edge (React SPA)"]
    Client -->|"HTTPS / WSS API Requests"| CF["Cloudflare Edge (Quick Tunnel)"]
    
    subgraph EC2 ["AWS EC2 Instance (Zero Inbound Ports)"]
        Tunnel["cloudflared tunnel"]
        Nginx["Internal Nginx Gateway (Port 80)"]
        Backend["Spring Boot Backend (Port 8080, Profile: prod)"]
        DB[("MySQL 8.0 (prod_db_data)")]
        
        CF -->|"Outbound Encrypted Tunnel"| Tunnel
        Tunnel -->|"HTTP Proxy"| Nginx
        Nginx -->|"REST /api"| Backend
        Nginx -->|"STOMP /ws"| Backend
        Backend -->|"JDBC"| DB
    end
```

### Key Deployment Benefits
1. **Zero Domain Cost:** Cloudflare Quick Tunnel provisions a public HTTPS endpoint (`https://<random>.trycloudflare.com`) without purchasing a custom domain or configuring DNS records.
2. **Maximum Network Hardening:** The EC2 Security Group requires **NO inbound ports open** (port 80, 443, 8080, and 3306 remain completely closed). Only port 22 (SSH) is required for administrative access. The tunnel connects outbound to Cloudflare.
3. **Decoupled Frontend:** The React frontend is deployed to Vercel's global CDN edge, providing fast load times and SPA routing via `Frontend/vercel.json`.

---

### Step-by-Step EC2 Setup Guide

#### 1. EC2 Security Group Configuration
In the AWS Console, configure the EC2 Security Group with:
- **Port 22 (SSH):** Inbound allowed only from your administrative IP.
- **All other inbound ports (80, 443, 8080, 3306):** **CLOSED / REJECTED**.

#### 2. Clone Repository & Prepare Environment on EC2
```bash
git clone https://github.com/rudraprataps038/Hostel-Hub.git
cd Hostel-Hub
cp .env.example .env
```
Edit `.env` to configure secure passwords and secrets:
```bash
nano .env
```
Ensure the following variables are configured:
```properties
SPRING_PROFILES_ACTIVE=prod
MYSQL_PASSWORD=your_strong_mysql_password
MYSQL_ROOT_PASSWORD=your_strong_root_password
JWT_SECRET=your_32_character_cryptographically_secure_jwt_secret
```

#### 3. Fresh Database Initial Schema Bootstrap
When deploying on an empty EC2 instance, MySQL starts with no tables. Hibernate must be instructed to generate tables on the first launch:
1. In `.env`, set:
   ```properties
   SPRING_JPA_HIBERNATE_DDL_AUTO=update
   ```
2. Launch the stack:
   ```bash
   docker compose -f docker-compose.prod.yml up -d
   ```
3. Verify that the backend initialized successfully:
   ```bash
   docker compose -f docker-compose.prod.yml logs backend
   ```
4. Once tables are generated, switch immediately back to strict production validation mode in `.env`:
   ```properties
   SPRING_JPA_HIBERNATE_DDL_AUTO=validate
   ```
5. Restart the backend:
   ```bash
   docker compose -f docker-compose.prod.yml restart backend
   ```

#### 4. Retrieve the Cloudflare Public HTTPS Tunnel URL
View the tunnel logs to discover the assigned public HTTPS address:
```bash
docker compose -f docker-compose.prod.yml logs tunnel | grep -o 'https://.*\.trycloudflare\.com'
```
*Example Output:* `https://friendly-elephant-random.trycloudflare.com`

Verify the gateway is live:
```bash
curl https://friendly-elephant-random.trycloudflare.com/api/health
# Expected Output: {"service":"HostelHub Complaint Management API","status":"UP"}
```

---

### Step-by-Step Vercel Frontend Setup Guide

1. Log in to [Vercel](https://vercel.com/) and click **Add New Project**.
2. Import your GitHub repository: `rudraprataps038/Hostel-Hub`.
3. In **Project Settings**:
   - **Framework Preset:** `Vite`
   - **Root Directory:** Click Edit and select `Frontend`
   - **Build Command:** `npm run build`
   - **Output Directory:** `dist`
4. In **Environment Variables**, add:
   - `VITE_API_URL` = `https://<your-subdomain>.trycloudflare.com`
   - *(Optional)* `VITE_WS_URL` = `https://<your-subdomain>.trycloudflare.com`
5. Click **Deploy**. Vercel will build the frontend and provide your public frontend URL (e.g., `https://hostel-hub.vercel.app`).

---

### Connecting Frontend and Backend (CORS & WebSocket Allowlist)

Once you know your Vercel URL:
1. Return to the EC2 terminal and edit `.env`:
   ```properties
   CORS_ALLOWED_ORIGINS=https://hostel-hub.vercel.app
   WS_ALLOWED_ORIGINS=https://hostel-hub.vercel.app
   ```
   *(Note: Enter your actual Vercel domain; do NOT use wildcards or the backend tunnel URL).*
2. Restart the backend container to apply the updated origin allowlist:
   ```bash
   docker compose -f docker-compose.prod.yml restart backend
   ```

> **Important Operational Note on Quick Tunnels:** Quick Tunnels (`trycloudflare.com`) assign an ephemeral URL that changes whenever the `tunnel` container is restarted. When restarting a Quick Tunnel, update `VITE_API_URL` in Vercel Project Settings and trigger a redeployment. For permanent production setups, connect `cloudflared` to a named Cloudflare Tunnel backed by a custom domain using a Cloudflare Tunnel Token.

---

## Manual Local Development Setup (Without Docker)

### 1. Database Setup
Create a dedicated MySQL database for the project:
```sql
CREATE DATABASE hostelhub;
```
Ensure your local MySQL service is running and accessible on port `3306`.

---

### 2. Backend Setup
1. Open a terminal and navigate to the backend directory:
   ```bash
   cd Backend
   ```

2. *(Optional)* Configure environment variables if your local MySQL credentials differ from the defaults (`hostelhub_user` / `hostelhub_pass`):
   ```bash
   export DB_URL="jdbc:mysql://localhost:3306/hostelhub?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
   export DB_USERNAME="your_mysql_username"
   export DB_PASSWORD="your_mysql_password"
   ```

3. Run the Spring Boot application using Maven:
   ```bash
   mvn spring-boot:run
   ```
   *Alternatively, build and run the executable JAR:*
   ```bash
   mvn package -DskipTests
   java -jar target/hostelhub-0.0.1-SNAPSHOT.jar
   ```

4. Verify backend health by checking:
   ```bash
   curl http://localhost:8080/api/health
   # Expected output: {"service":"HostelHub Complaint Management API","status":"UP"}
   ```

---

### 3. Frontend Setup
1. Open a separate terminal and navigate to the frontend directory:
   ```bash
   cd Frontend
   ```

2. Install dependencies:
   ```bash
   npm install
   ```

3. Start the Vite development server:
   ```bash
   npm run dev
   ```

4. Open your browser and navigate to:
   ```text
   http://localhost:5173
   ```
   *Note: In development mode, Vite automatically proxies `/api` and `/ws` requests to `http://localhost:8080`, eliminating browser CORS issues.*

---

## Environment Configuration

In production environments, all sensitive values and service endpoints are strictly managed through environment variables without hardcoded fallbacks.

| Variable Name | Description | Example / Typical Format |
|---|---|---|
| `PORT` | HTTP server port | `8080` |
| `DB_URL` | JDBC connection URL for MySQL | `jdbc:mysql://host:3306/hostelhub?useSSL=true` |
| `DB_USERNAME` | Database user account | `hostelhub_prod` |
| `DB_PASSWORD` | Database user password | *(Secret)* |
| `JWT_SECRET` | 256-bit+ HMAC-SHA key for signing tokens | *(Secret, minimum 32 characters)* |
| `JWT_EXPIRATION_MS`| JWT validity duration in milliseconds | `86400000` (24 hours) |
| `WS_ALLOWED_ORIGINS`| Comma-separated allowed CORS & WebSocket origins | `https://yourdomain.com` |

To run the backend with strict production validation:
```bash
java -jar -Dspring.profiles.active=prod target/hostelhub-0.0.1-SNAPSHOT.jar
```

### Database Schema & Migration Strategy
- **Current Development & Docker Behavior:** The local Docker Compose configuration specifies `SPRING_JPA_HIBERNATE_DDL_AUTO: update` to bootstrap database tables automatically upon first launch against a fresh volume.
- **Production Migration Policy:** Dynamic schema updates (`ddl-auto=update`) are intended strictly for local development and initial testing. They are **not** the recommended long-term production migration strategy.
- **Roadmap Requirement:** True production environments must enforce `spring.jpa.hibernate.ddl-auto=validate` (as configured in `application-prod.properties`) combined with a versioned database migration framework (such as Flyway or Liquibase) or pre-approved migration scripts before final cloud deployment.

---

## API & Real-Time Communication

### Core REST Endpoints

| Category | Endpoint | Method | Role Access | Description |
|---|---|---|---|---|
| **Auth** | `/api/auth/register` | `POST` | Public | Student account registration |
| **Auth** | `/api/auth/login` | `POST` | Public | Authenticate and obtain JWT token |
| **System** | `/api/health` | `GET` | Public | Service health verification |
| **Complaints** | `/api/complaints` | `GET` | Authenticated | List visible complaints |
| **Complaints** | `/api/complaints` | `POST` | Authenticated | Submit a new complaint |
| **Complaints** | `/api/complaints/{id}/assign/{wardenId}` | `PATCH` | Warden, Admin | Assign ticket to a warden |
| **Complaints** | `/api/complaints/{id}/status` | `PATCH` | Warden, Admin | Update complaint status |
| **Groups** | `/api/groups` | `GET` | Authenticated | List all hostel groups |
| **Groups** | `/api/users/me/groups` | `GET` | Authenticated | Retrieve current user's groups |
| **Notices** | `/api/groups/{id}/announcements` | `GET` | Authenticated | List announcements for group |
| **Notices** | `/api/groups/{id}/announcements` | `POST` | Warden, Admin | Publish a new group announcement |
| **Chat** | `/api/conversations` | `GET` | Authenticated | List user's active conversations |
| **Chat** | `/api/conversations/private` | `POST` | Authenticated | Open or create direct message thread |
| **Chat** | `/api/conversations/{id}/messages` | `GET` | Authenticated | Retrieve conversation message history |
| **Chat** | `/api/conversations/{id}/messages` | `POST` | Authenticated | Send message via REST |
| **Chat** | `/api/conversations/{id}/read` | `PATCH` | Authenticated | Mark conversation messages as read |

### WebSocket & STOMP Channels

- **Connection Endpoint:** `/ws` (supports native WebSocket and SockJS fallbacks)
- **STOMP Connect Header:** `Authorization: Bearer <jwt-token>`
- **Broker Prefixes:**
  - `/topic` — Pub/Sub broadcast topics
  - `/queue`, `/user` — Point-to-point private queues
  - `/app` — Client-to-server destination prefix

| Action | Destination | Direction | Description |
|---|---|---|---|
| **Send Message** | `/app/chat/{conversationId}/send` | Client &rarr; Server | Dispatches chat message via STOMP |
| **Mark as Read** | `/app/chat/{conversationId}/read` | Client &rarr; Server | Emits read receipt via STOMP |
| **Live Messages** | `/topic/conversations/{conversationId}` | Server &rarr; Client | Real-time chat message broadcast |
| **Read Receipts** | `/topic/conversations/{conversationId}/read`| Server &rarr; Client | Real-time read receipt event broadcast |
| **Announcements** | `/topic/groups/{groupId}/announcements` | Server &rarr; Client | Real-time group alert broadcast |

---

## Testing

HostelHub includes a comprehensive automated test suite covering unit logic, integration flows, domain security rules, and real-time WebSocket interactions.

### Running Backend Tests
Execute the Maven test suite from the `Backend` directory:
```bash
cd Backend
mvn test
```

- **Current Verified Test Count:** **169 tests**
- **Test Results:** `0 failures, 0 errors, 0 skipped`
- **Database Engine for Tests:** Automated H2 in-memory database (zero changes or impact to local MySQL data).
- *Note: Test counts may expand as new features or tests are added in subsequent releases.*

### Running Frontend Production Build Test
Verify frontend bundle packaging from the `Frontend` directory:
```bash
cd Frontend
npm run build
```

---

## Security Notes

- **Password Storage:** Passwords are encrypted using Spring Security's `BCryptPasswordEncoder` with a strong cryptographic salt.
- **Stateless Authorization:** REST endpoints validate incoming JSON Web Tokens (`Bearer <token>`) via `JwtAuthenticationFilter`.
- **WebSocket Channel Interception:** The `WebSocketAuthChannelInterceptor` enforces token authenticity on `CONNECT` and verifies participant permissions on all `SUBSCRIBE` actions before allowing topic access.
- **Transactional Event Broadcasting:** Domain events are broadcast to WebSocket destinations only after the surrounding database transaction commits successfully (`TransactionPhase.AFTER_COMMIT`), avoiding ghost messages on rollbacks.
- **Origin Validation:** In production mode, WebSocket connections reject localhost and require strictly whitelisted production origins.

---

## Current Project Status

- [x] **Frontend:** Production build verified cleanly with Vite.
- [x] **Backend:** 100% test suite pass rate across 169 automated test cases.
- [x] **Consolidation:** Frontend and Backend merged into a clean, unified monorepo layout.
- [x] **Integration:** Full-stack REST endpoints and live STOMP messaging locally verified.
- [x] **Containerization:** Complete Docker Compose multi-container stack (`frontend`, `backend`, `db`) verified with persistent database storage.
- [ ] **Deployment:** Cloud hosting and CI/CD automation are currently in development.

---

## Future Roadmap

The following tasks are planned for upcoming milestones:

1. **Cloud Deployment:** Deploy the containerized application to cloud infrastructure (e.g. AWS, Render, DigitalOcean).
2. **CI/CD Pipeline:** Implement GitHub Actions for automated pull request builds, tests, and deployment smoke tests.
3. **Production SSL / HTTPS:** Automated certificate management via Let's Encrypt / Certbot.

---

## License

Licensing terms have not yet been specified for this project. All rights are reserved by the project maintainers.
