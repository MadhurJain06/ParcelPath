# ParcelPath Frontend

React 19 + Vite frontend foundation for Admin, Receptionist, and Student users. The app calls the backend only through API Gateway at `http://localhost:8080`.

## Start

```powershell
Set-Location frontend
Copy-Item .env.example .env.local
npm install
npm run dev
```

Open the Vite URL printed in the terminal (normally `http://localhost:5173`). Start PostgreSQL, Zipkin, Eureka, all business services, and API Gateway first. Login uses the university ID and password provisioned by User Service.

Set `VITE_API_BASE_URL` in `.env.local` to change the Gateway URL. This value is public client configuration; never put secrets in `VITE_*` variables.

## Structure

```text
src/
  api/          Axios client and endpoint functions
  components/   Shared shell and small shadcn-style UI primitives
  features/     Authentication and role dashboards
  lib/          Formatting and class helpers
  routes/       Protected and role-based routes
  store/        Session-scoped Zustand auth state
```

Build for production with `npm run build`; preview that build with `npm run preview`.

The login, protected routes, and documented read-only parcel/notification dashboard data are implemented. Parcel intake, account administration, OTP collection, and other business workflows are intentionally outside this frontend foundation phase.
