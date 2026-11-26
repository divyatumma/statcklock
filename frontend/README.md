# StockLock frontend

Responsive React + TypeScript client for the StockLock Spring Boot API. The UI uses the real API for authentication, product discovery, inventory availability, reservations, and administrator product/stock management.

## Run locally

From the repository root:

```powershell
npm --prefix frontend install
npm --prefix frontend run dev
```

The development server uses port `5173`, which is permitted by the backend's development CORS configuration. By default, API requests go to `http://localhost:8080/api/v1`. To use another backend URL, create `frontend/.env.local`:

```env
VITE_API_BASE_URL=http://localhost:8080/api/v1
```

Do not put credentials or secrets in this client-side environment file; Vite exposes `VITE_*` values to the browser.

## Checks

```powershell
npm --prefix frontend run lint
npm --prefix frontend test
npm --prefix frontend run build
```

## API usage

- Public: `POST /auth/register`, `POST /auth/login`, `GET /products`, `GET /products/{id}`, and `GET /products/{id}/inventory`.
- Signed-in users: `GET /reservations`, `POST /reservations` (with an `Idempotency-Key` header), and `POST /reservations/{id}/confirm` or `/cancel`.
- Administrators: `POST /products`, `PUT /products/{id}`, and `PUT /products/{id}/inventory`.

The client unwraps the backend `ApiResponse` envelope, sends bearer tokens for authenticated requests, and signs the user out on `401`. Product search filters the currently loaded catalogue page; pagination is provided by the API response.
