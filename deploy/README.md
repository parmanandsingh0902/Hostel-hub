# HostelHub — Production Cloud Deployment Guide (AWS EC2 + Cloudflare Quick Tunnel)

This directory contains the production infrastructure configuration and automation scripts for deploying the HostelHub backend and database on AWS EC2 with Cloudflare Quick Tunnel ingress.

---

## Architecture Overview

```
                      +-----------------------------+
                      |   Vercel Edge (React SPA)   |
                      +-----------------------------+
                                     |
                                     | HTTPS / WSS
                                     v
+---------------------------------------------------------------------------------+
|                               AWS EC2 Instance                                  |
|                                                                                 |
|  [Security Group: Port 22 (SSH) open; Ports 80, 443, 8080, 3306 all CLOSED]     |
|                                                                                 |
|  +---------------------------+       +---------------------------------------+  |
|  | hostelhub-prod-tunnel     | ----> | hostelhub-prod-nginx                  |  |
|  | (cloudflared Quick Tunnel)|       | (Internal reverse proxy, port 80)     |  |
|  +---------------------------+       +---------------------------------------+  |
|                                                          |                      |
|                                         +----------------+----------------+     |
|                                         |                                 |     |
|                                         v (REST /api)                     v (/ws|
|                              +-----------------------+                          |
|                              | hostelhub-prod-backend|                          |
|                              | (Spring Boot, p: 8080)|                          |
|                              +-----------------------+                          |
|                                         |                                       |
|                                         v (JDBC)                                |
|                              +-----------------------+                          |
|                              | hostelhub-prod-db     |                          |
|                              | (MySQL 8.0, p: 3306)  |                          |
|                              | Volume: prod_db_data  |                          |
|                              +-----------------------+                          |
+---------------------------------------------------------------------------------+
```

---

## Deployment Scripts

All scripts are located in `deploy/scripts/` and must be executed from the repository root:

| Script | Purpose |
| :--- | :--- |
| `deploy/scripts/install-docker.sh` | Installs official Docker Engine and Compose Plugin on Ubuntu 24.04 LTS. |
| `deploy/scripts/setup-env.sh` | Generates a secure `.env` file with random 256-bit JWT secret and DB passwords. |
| `deploy/scripts/bootstrap-db.sh` | Performs a controlled one-time database table creation on a fresh EC2 instance (`update` &rarr; `validate`). |
| `deploy/scripts/start-production.sh` | Builds Docker images and launches the production stack in the background. |
| `deploy/scripts/get-tunnel-url.sh` | Discovers and prints the assigned public HTTPS `trycloudflare.com` URL. |
| `deploy/scripts/check-health.sh` | Probes container healthchecks, internal gateway, and public tunnel accessibility. |
| `deploy/scripts/restart-production.sh` | Safely restarts containers without altering persistent volumes. |

---

## Step-by-Step Operator Runbook

### Step 1: Launch & Configure EC2 Instance
1. Launch an EC2 instance:
   - **AMI:** Ubuntu 24.04 LTS (HVM)
   - **Instance Type:** `t3.small` (recommended minimum: 2 GB RAM) or `t3.medium`
   - **Storage:** 20 GB gp3 EBS volume
2. In the AWS Console, configure the **EC2 Security Group**:
   - Inbound Rule: **Port 22 (SSH)** &rarr; Your specific IP only (`/32`).
   - Inbound Rule: **Ports 80, 443, 8080, 3306** &rarr; **DO NOT OPEN**. (Zero inbound ports required).
3. Connect to the EC2 instance via SSH:
   ```bash
   ssh -i your-key.pem ubuntu@your-ec2-ip
   ```

### Step 2: Install Docker & Docker Compose
```bash
git clone https://github.com/rudraprataps038/Hostel-Hub.git
cd Hostel-Hub
sudo ./deploy/scripts/install-docker.sh
```
Log out and log back in so group permissions take effect:
```bash
exit
ssh -i your-key.pem ubuntu@your-ec2-ip
cd Hostel-Hub
```

### Step 3: Configure Environment
Generate hardened credentials:
```bash
./deploy/scripts/setup-env.sh
```
Review the generated `.env` file:
```bash
cat .env
```

### Step 4: Fresh Database Initial Bootstrap
On an empty EC2 instance, MySQL starts with no tables. Run the controlled bootstrap script:
```bash
./deploy/scripts/bootstrap-db.sh
```
*What this script does:*
1. Starts MySQL service (`hostelhub-prod-db`).
2. Temporarily starts Spring Boot with `SPRING_JPA_HIBERNATE_DDL_AUTO=update` to generate relational tables.
3. Verifies `/api/health` returns HTTP 200.
4. Immediately switches `.env` to `SPRING_JPA_HIBERNATE_DDL_AUTO=validate`.
5. Restarts Spring Boot under strict production validation.

### Step 5: Start the Full Production Stack
```bash
./deploy/scripts/start-production.sh
```

### Step 6: Retrieve Cloudflare Public HTTPS URL
```bash
./deploy/scripts/get-tunnel-url.sh
```
*Example Output:*
```
PUBLIC CLOUDFLARE TUNNEL URL: https://friendly-elephant-random.trycloudflare.com
```

### Step 7: Deploy Frontend on Vercel
1. Log in to [Vercel](https://vercel.com/) &rarr; **Add New Project** &rarr; Import `rudraprataps038/Hostel-Hub`.
2. Configure Project Settings:
   - **Framework Preset:** `Vite`
   - **Root Directory:** `Frontend`
   - **Build Command:** `npm run build`
   - **Output Directory:** `dist`
3. In **Environment Variables**, set:
   - `VITE_API_URL` = `https://friendly-elephant-random.trycloudflare.com`
   - `VITE_WS_URL`  = `https://friendly-elephant-random.trycloudflare.com`
4. Click **Deploy**. Vercel will provide your frontend URL (e.g. `https://hostel-hub.vercel.app`).

### Step 8: Update Backend Origin Allowlist
Once you know your Vercel URL, update `.env` on EC2:
```bash
nano .env
```
Update these two lines with your exact Vercel frontend URL:
```properties
CORS_ALLOWED_ORIGINS=https://hostel-hub.vercel.app
WS_ALLOWED_ORIGINS=https://hostel-hub.vercel.app
```
Restart backend to apply:
```bash
./deploy/scripts/restart-production.sh backend
```

### Step 9: Verify Full System Health
```bash
./deploy/scripts/check-health.sh
```

---

## Operational Troubleshooting

- **Container Logs:**
  ```bash
  # Backend logs
  docker compose -f docker-compose.prod.yml logs -f backend

  # Nginx logs
  docker compose -f docker-compose.prod.yml logs -f nginx

  # Cloudflare Tunnel logs
  docker compose -f docker-compose.prod.yml logs -f tunnel
  ```
- **Quick Tunnel URL Changed After Reboot:**
  Quick Tunnels (`trycloudflare.com`) assign an ephemeral URL that changes if the `tunnel` container restarts. When restarted:
  1. Run `./deploy/scripts/get-tunnel-url.sh` to get the new URL.
  2. Update `VITE_API_URL` in Vercel Project Settings.
  3. Redeploy the frontend in Vercel.
- **Data Persistence:**
  MySQL data is stored in Docker volume `prod_db_data`. Restarting or recreating containers does NOT affect database records.
