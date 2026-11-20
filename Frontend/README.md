# HostelHub Frontend

React + Vite frontend for HostelHub, the hostel complaint and maintenance system.

## Run locally
```bash
npm install
npm run dev        # http://localhost:5173, /api is proxied to http://localhost:8080
```

## Build and run with Docker
```bash
docker build -t hostelhub-frontend .
docker run -p 80:80 hostelhub-frontend
```
`nginx.conf` proxies `/api/` to the `backend:8080` service, so run it in the same Docker Compose network as the Spring Boot container.

## Backend contract
| Endpoint | Used for |
|---|---|
| `POST /api/auth/register`, `POST /api/auth/login` | Auth. Login returns `{ token, user: { id, name, email, role, roomNumber } }` |
| `GET/POST /api/complaints`, `PUT/DELETE /api/complaints/{id}` | Student complaints |
| `PUT /api/admin/complaints/{id}/status` `{ status }` | Warden status update |
| `PUT /api/admin/complaints/{id}/assign` `{ assignedTo }` | Warden assignment |

Errors should return JSON `{ "message": "..." }`. Complaints are expected to include `studentName` for the admin table.

## Structure
`src/pages` (Login, Register, StudentDashboard, AdminDashboard), `src/components.jsx`, `src/api.js`, `src/AuthContext.jsx`, `src/styles.css`.
