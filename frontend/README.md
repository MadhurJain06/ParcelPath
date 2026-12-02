# ParcelPath Frontend

React 19 + Vite frontend foundation for Admin, Receptionist, and Student users. The app calls the backend only through API Gateway at `http://localhost:8080`.

## Start

```powershell
Set-Location frontend
Copy-Item .env.example .env.local
npm install
npm run dev
```

Open `http://localhost:5173`. The dev server pins this port to match the API Gateway's exact CORS allowlist and fails clearly if another process already owns it. Start PostgreSQL, Zipkin, Eureka, all business services, and API Gateway first. Login uses the university ID and password provisioned by User Service.

Set `VITE_API_BASE_URL` in `.env.local` to change the Gateway URL. This value is public client configuration; never put secrets in `VITE_*` variables.

## Structure

```text
src/
  api/          Axios client and endpoint functions
  components/   Shared shell, parcel tables, dialogs, toasts, and UI primitives
  features/     Authentication, dashboards, and Receptionist operations
  lib/          Formatting and class helpers
  routes/       Protected and role-based routes
  store/        Session-scoped Zustand auth state
```

Build for production with `npm run build`; preview that build with `npm run preview`.

The Receptionist workspace implements overview counts, paginated parcel search/filter, parcel registration, details/history, mark-ready, and pickup verification. It integrates with the existing public Parcel APIs through Gateway only. The overview gets exact status counts from filtered list totals; because no global updated-parcels feed exists, its activity panel is explicitly limited to the histories of the five newest parcels. Student OTP issuance remains on the Student workflow; this Receptionist interface never requests or stores OTPs beyond the active verification dialog's in-memory state.

The User Service does not provide an aggregate user list, so the Admin dashboard remains a placeholder. Parcel Service also stores `studentId` as an opaque UUID and does not check that it belongs to an existing Student account.
