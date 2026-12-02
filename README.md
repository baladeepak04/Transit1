# TransitOps — Intelligent Fleet Dispatch & Profit Optimization Platform

TransitOps is a full-stack fleet decision-support platform built with **React 19 + Vite**, **Spring Boot 3.5 (Java 21)**, and **MySQL**. It transforms conventional fleet tracking into an explainable dispatch optimization, trip profitability, scenario simulation, maintenance intelligence, and eco-fleet analytics system.

---

## 1. Core Capabilities

1. **Intelligent Dispatch Optimizer (`/dispatch` · `POST /api/dispatch/recommend`)**
   - Evaluates every vehicle (`AVAILABLE`, capacity, active maintenance, fuel efficiency, odometer risk) and every driver (`AVAILABLE`, license expiry vs departure date, distance limit, vehicle-type certifications).
   - Scores every eligible vehicle-driver pair across 6 weighted sub-scores (`0–100`):
     - `costScore` (lower estimated total cost → higher score)
     - `profitScore` (higher expected profit & margin → higher score)
     - `fuelScore` (higher load-adjusted km/L → higher score)
     - `utilizationScore` (optimal payload band 65%–95%)
     - `maintenanceSafetyScore` (`100 - vehicleRiskScore`)
     - `driverScore` (driver safety score minus expiry warning penalty)
   - Formula:
     `Score = w_cost * costScore + w_profit * profitScore + w_fuel * fuelScore + w_util * utilizationScore + w_risk * maintenanceSafetyScore + w_driver * driverScore`
   - Supports 5 preset objectives (`BALANCED`, `HIGHEST_PROFIT`, `LOWEST_COST`, `BEST_FUEL_EFFICIENCY`, `LOWEST_RISK`) plus custom weight overrides.
   - Displays exact rejection reasons for every excluded vehicle and driver, break-even & minimum freight quote calculator (`15%–30%` margins), city fuel rate presets, and corridor traffic/weather buffer toggles.

2. **Trip Profitability Engine & Print Manifest (`/analytics`, `/trips` · `GET /api/analytics/profitability`)**
   - Formula: `Profit = Revenue - Total Trip Cost`
   - Distinguishes **actual recorded costs** (trip-linked `FuelLog` + `Expense` rows: `TOLL`, `DRIVER_ALLOWANCE`, `PARKING`, etc.) from **pre-dispatch estimates**, preventing double-counting.
   - Supports one-click **Print / Save Manifest PDF** and an immutable per-trip **Audit Trail**.
   - Computes profit/loss, profit margin %, cost/km, revenue/km, profit/km, most/least profitable routes, vehicle ROI, monthly trends, and loss-making trips.

3. **What-If Trip Simulator (`/simulator` · `POST /api/simulator/compare`)**
   - Compares multiple pre-dispatch scenarios (e.g., vehicle swap, fuel price increase, longer route, revenue change) in a comparison table + Recharts charts with baseline deltas.
   - All results are clearly labeled as estimates and are **never** persisted as trips unless explicitly created from Dispatch.

4. **Maintenance Intelligence & Operational Risk Alerts (`/maintenance`, `/` · `GET /api/maintenance/intelligence`, `GET /api/alerts`)**
   - Rule-based alerts using configurable thresholds: `ACTIVE_MAINTENANCE`, `MAINTENANCE_OVERDUE`, `SERVICE_DUE_SOON`, `INSPECTION_OVERDUE_TIME`, `FREQUENT_MAINTENANCE`, and `FUEL_EFFICIENCY_DECLINING` (compares recent vs earlier fuel logs).
   - Backend validation prevents dispatching vehicles in maintenance, over-capacity loads, or expired-license drivers.

5. **Route Intelligence & Eco-Fleet Analytics (`POST /api/routes/estimate`, `GET /api/analytics/eco`)**
   - English Esri World Street Map + OSRM multi-corridor driving route estimation (`?alternatives=true`) with Leaflet interactive visualization and deterministic local geodesic fallback.
   - Estimates CO₂ emissions using configurable fuel-type emission factors (Diesel `2.68 kg/L`, Petrol `2.31 kg/L`, CNG `1.96 kg/L`, Electric `0.0 kg/L` tailpipe) and highlights green dispatch savings.

6. **Stateless JWT Security, Role Workspaces & Immutable Audit Trail**
   - HMAC-SHA256 JWT tokens (`JwtService` + `JwtAuthenticationFilter`), BCrypt password hashing, environment-driven secrets, tailored workspaces for `ADMIN`, `FLEET_MANAGER`, `SAFETY_OFFICER`, `FINANCIAL_ANALYST`, and row-scoped `DRIVER`, plus `/api/audit-logs` operational event timeline.

---

## 2. Database & Environment Setup (MySQL)

1. Copy `.env.example` and configure your MySQL password and JWT secret:
   ```bash
   # Set environment variables in your shell or IDE run configuration:
   DB_URL=jdbc:mysql://localhost:3306/transitops_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata
   DB_USERNAME=root
   DB_PASSWORD=your_mysql_password
   JWT_SECRET=replace_with_a_strong_random_secret_at_least_32_chars
   ```
2. Hibernate (`spring.jpa.hibernate.ddl-auto=update`) automatically creates/updates all tables (`vehicles`, `drivers`, `trips`, `fuel_logs`, `maintenance_logs`, `expenses`, `users`, `roles`) with indexes and foreign keys.
3. On first startup with `SEED_DEMO_DATA=true`, `DataSeeder` seeds all 5 roles, demo accounts (default password `TransitOps#2026` unless `ADMIN_SEED_PASSWORD` is overridden), and realistic vehicles, drivers, fuel logs, maintenance work orders, expenses, and trips.

---

## 3. Running Locally

### Backend (Spring Boot on port 8081)
```bash
cd backend
mvn spring-boot:run
```
Swagger UI: `http://localhost:8081/swagger-ui.html`

### Frontend (React + Vite on port 5173)
```bash
cd frontend
npm install
npm run dev
```

### Verification Commands
```bash
# Backend JUnit + Mockito + MockMvc tests (uses isolated H2 test profile)
cd backend && mvn test

# Frontend lint & production build
cd frontend && npm run lint && npm run build
```

---

## 4. Placement Demo Walkthrough (15 Steps)

1. Open `http://localhost:5173/login` and sign in as **Fleet Manager** (`manager@transitops.io` / `TransitOps#2026`) or pick any of the 5 role quick-access buttons.
2. Inspect the **Control Room** (`/`) KPIs, revenue/cost trend chart, vehicle comparison chart, live routes, and actionable alerts.
3. Navigate to **Dispatch Optimizer** (`/dispatch`).
4. Enter Source (`Coimbatore`), Destination (`Chennai`), Cargo weight (`2200` kg), Planned distance (`505` km — or click **Estimate Route via Map**), Expected revenue (`32000` ₹).
5. Select an Optimization Objective (e.g., `Highest Expected Profit`).
6. Click **Generate Recommendations**.
7. Compare the top recommended Vehicle-Driver pair with alternatives in the ranked table.
8. Inspect the **Sub-Score Breakdown** and **Why this combination was recommended** explanation bullets (plus rejected vehicles/drivers & reasons).
9. Click **Compare in What-If Simulator** (or open `/simulator`) to compare Vehicle A vs Vehicle B vs a fuel hike (`₹110/L`) / detour (`+20 km`).
10. Review the side-by-side comparison table, baseline profit deltas, and Recharts cost/profit/CO₂ charts.
11. Return to Dispatch Optimizer and click **Confirm & Dispatch Trip**.
12. Open **Trips & Ledger** (`/trips`) and click **Profit & Map** on the dispatched trip to inspect the interactive Leaflet route map and pre-dispatch cost estimate.
13. Click **Complete** on the dispatched trip, enter actual distance, final odometer, fuel consumed, fuel cost, toll, and driver allowance, and submit.
14. Reopen **Profit & Map** on the completed trip to verify actual recorded cost vs estimate, profit, margin %, and cost/km.
15. Visit **Profit & Eco Analytics** (`/analytics`) and **Maintenance & Fuel** (`/maintenance`) to review updated fleet profitability, CO₂ metrics, and vehicle health alerts.

