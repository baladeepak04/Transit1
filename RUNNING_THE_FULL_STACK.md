# Running TransitOps End-to-End (Backend + React Frontend)

See [README.md](./README.md) for the complete platform overview, scoring formula documentation, and 15-step Placement Demo Walkthrough.

## 1. Environment & MySQL Setup

1. Ensure MySQL 8+ is running on `localhost:3306`.
2. Copy `.env.example` variables into your shell or IDE configuration:
   - `DB_URL` (defaults to `jdbc:mysql://localhost:3306/transitops_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata`)
   - `DB_USERNAME` (defaults to `root`)
   - `DB_PASSWORD` (your MySQL password — never commit real passwords)
   - `JWT_SECRET` (at least 32 characters for HS256 signing)
3. `frontend/.env` sets `VITE_API_BASE_URL=http://localhost:8081/api`.

## 2. Start Backend

```bash
cd backend
mvn spring-boot:run
```

## 3. Start Frontend

```bash
cd frontend
npm install
npm run dev
```

## 4. API Overview

| Domain | Endpoints |
|---|---|
| Auth | `POST /api/auth/login`, `GET /api/auth/me`, `POST /api/auth/logout` |
| Dispatch Optimizer | `POST /api/dispatch/recommend` |
| What-If Simulator | `POST /api/simulator/compare` |
| Route Intelligence | `POST /api/routes/estimate` |
| Profitability & Eco Analytics | `GET /api/analytics/dashboard`, `GET /api/analytics/profitability`, `GET /api/analytics/trips/{id}/profitability`, `GET /api/analytics/eco` |
| Maintenance & Risk Alerts | `GET /api/maintenance/intelligence`, `GET /api/alerts` |
| Core Operations | `/api/vehicles`, `/api/drivers`, `/api/trips` (+ `/{id}/dispatch`, `/{id}/complete`, `/{id}/cancel`), `/api/fuel-logs`, `/api/maintenance-logs`, `/api/expenses`, `/api/users`, `/api/roles` |
