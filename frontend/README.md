# ArtCenter Frontend

The ArtCenter frontend is a web application built with Next.js, React, and TypeScript. It communicates with the ArtCenter Spring Boot backend through a centralized API client and a Next.js API proxy.

The frontend is responsible for the user interface and communication with backend APIs. It does not connect directly to the database or access private backend storage credentials.

## 1. Technology Stack

| Technology      | Purpose                                 |
| --------------- | --------------------------------------- |
| Next.js 16      | React framework and application routing |
| React 19        | User interface                          |
| TypeScript      | Static typing                           |
| Tailwind CSS 4  | Styling                                 |
| TanStack Query  | Server-state and API data management    |
| React Hook Form | Form state management                   |
| Zod             | Data validation                         |
| Three.js        | 3D graphics and immersive experiences   |
| ESLint          | Code quality and linting                |
| Prettier        | Code formatting                         |

## 2. Project Structure

The application uses the Next.js App Router and organizes routes using route groups.

```text
frontend/
├── public/                         # Static assets
├── src/
│   ├── app/
│   │   ├── (auth)/                 # Authentication pages
│   │   │   ├── login/
│   │   │   ├── signup/
│   │   │   ├── verify/
│   │   │   └── reset-password/
│   │   │
│   │   ├── (public)/               # Public-facing pages
│   │   │   ├── artists/
│   │   │   ├── artworks/
│   │   │   ├── auctions/
│   │   │   ├── exhibitions/
│   │   │   └── explore/
│   │   │
│   │   ├── (workspace)/            # Authenticated workspace pages
│   │   │   ├── apply/
│   │   │   ├── dashboard/
│   │   │   ├── feed/
│   │   │   ├── messages/
│   │   │   └── studio/
│   │   │
│   │   ├── (immersive)/            # Immersive application pages
│   │   ├── api/
│   │   │   └── [...path]/          # Backend API proxy
│   │   ├── globals.css
│   │   └── layout.tsx
│   │
│   ├── components/
│   │   ├── gallery3d/              # 3D gallery components
│   │   └── layout/                 # Shared layout components
│   │
│   ├── lib/
│   │   ├── api/
│   │   │   ├── client.ts           # Shared API client and error handling
│   │   │   └── auth.ts             # Authentication API functions
│   │   ├── theme/                  # Theme configuration
│   │   └── utils/                  # Shared utility functions
│   │
│   └── types/
│       └── api.ts                  # API request and response types
│
├── .env.example                    # Example environment configuration
├── .env.local                      # Local environment variables (not committed)
├── package.json
├── next.config.ts
├── tsconfig.json
└── README.md
```

### Main directories

- `app/`: Application routes, layouts, and API route handlers.
- `components/`: Reusable UI components.
- `lib/api/`: Centralized backend communication and API functions.
- `lib/theme/`: Theme provider and related configuration.
- `lib/utils/`: Reusable utility functions.
- `types/`: Shared TypeScript definitions for API requests and responses.

The route groups `(auth)`, `(public)`, `(workspace)`, and `(immersive)` organize related pages without adding the group names to the resulting URLs.

## 3. Environment Configuration

The frontend uses environment variables to separate application configuration from source code.

Create a local environment file named `.env.local` using `.env.example` as a reference.

Example:

```env
NEXT_PUBLIC_APP_URL=http://localhost:3000
BACKEND_INTERNAL_URL=http://localhost:8080
```

| Variable               | Purpose                                                            |
| ---------------------- | ------------------------------------------------------------------ |
| `NEXT_PUBLIC_APP_URL`  | Frontend application URL                                           |
| `BACKEND_INTERNAL_URL` | Internal Spring Boot backend URL used by the server-side API proxy |

`BACKEND_INTERNAL_URL` is intentionally not prefixed with `NEXT_PUBLIC_`. It must remain server-side because it identifies the internal backend address.

Do not commit `.env.local` or place database credentials, private storage credentials, or other backend secrets in frontend environment variables.

## 4. Frontend-to-Backend Communication

The frontend communicates with Spring Boot through a Next.js API proxy.

### Request flow

```text
Browser
   |
   | Request to /api/...
   v
Next.js API Proxy
src/app/api/[...path]/route.ts
   |
   | Forwards request to BACKEND_INTERNAL_URL
   v
Spring Boot Backend
   |
   v
Backend API Response
   |
   v
Next.js Proxy
   |
   v
Browser
```

The catch-all API route receives requests under `/api/...` and forwards them to the configured backend.

For example:

```text
Frontend request:
POST http://localhost:3000/api/v1/auth/register

Forwarded backend request:
POST http://localhost:8080/api/v1/auth/register
```

The proxy forwards the HTTP method, request headers, request body when applicable, and query parameters. It returns the backend response to the frontend.

If the backend cannot be reached, the proxy returns a `503 Service Unavailable` response with the error code `BACKEND_UNREACHABLE`.

This approach keeps the internal backend URL out of browser-side API calls and provides one consistent entry point for backend communication.

## 5. Shared API Client

The shared API client is located at:

`src/lib/api/client.ts`

All API service functions use `apiFetch<T>()` to communicate with backend endpoints.

Its responsibilities include:

- Sending HTTP requests using the Fetch API.
- Including credentials with requests through `credentials: "include"`.
- Setting the JSON content type when appropriate.
- Avoiding JSON content-type handling for `FormData` requests.
- Parsing JSON responses.
- Supporting plain-text responses.
- Handling empty responses and HTTP `204 No Content`.
- Converting unsuccessful HTTP responses into a consistent `ApiClientError`.

### API error handling

The client defines:

- `ApiErrorPayload`: Structure for backend error information.
- `ApiClientError`: Custom error class containing the HTTP status, error code, and field-level validation errors when provided.

This allows frontend components to handle API errors consistently instead of implementing response parsing separately in every page.

## 6. Authentication API

Authentication-related API functions are centralized in:

`src/lib/api/auth.ts`

The module uses the shared API client and defines the authentication endpoint functions.

| Function                | Backend endpoint               | Method |
| ----------------------- | ------------------------------ | ------ |
| `register()`            | `/api/v1/auth/register`        | POST   |
| `verifyEmail()`         | `/api/v1/auth/verify-email`    | POST   |
| `sendSmsVerification()` | `/api/v1/auth/sms/send`        | POST   |
| `verifySms()`           | `/api/v1/auth/sms/verify`      | POST   |
| `login()`               | `/api/v1/auth/login`           | POST   |
| `refreshSession()`      | `/api/v1/auth/refresh`         | POST   |
| `logout()`              | `/api/v1/auth/logout`          | POST   |
| `getCurrentUser()`      | `/api/v1/auth/me`              | GET    |
| `forgotPassword()`      | `/api/v1/auth/password/forgot` | POST   |
| `resetPassword()`       | `/api/v1/auth/password/reset`  | POST   |

Request and response types are defined in:

`src/types/api.ts`

Centralizing these functions keeps endpoint definitions and request handling out of individual UI components.

## 7. Application Providers

Shared application providers are configured in:

`src/components/layout/Providers.tsx`

The current provider hierarchy includes:

- **QueryClientProvider:** Makes the TanStack Query client available throughout the application.
- **ThemeProvider:** Provides application theme functionality.
- **ThemeCustomizer:** Renders the theme customization interface.

The React Query client is initialized once and uses the following defaults:

- Query stale time: 30 seconds.
- Query retry count: 1.

## 8. Running the Frontend Locally

### Prerequisites

- Node.js and npm.
- The ArtCenter frontend repository.
- The Spring Boot backend running locally.

### Installation

From the frontend directory:

```powershell
npm install
```

### Environment setup

Create `.env.local` using `.env.example` and configure the frontend and backend URLs.

### Start the development server

```powershell
npm run dev
```

The frontend is available at:

```text
http://localhost:3000
```

Ensure the Spring Boot backend is running at the configured `BACKEND_INTERNAL_URL`.

## 9. Available Scripts

| Command             | Description                                         |
| ------------------- | --------------------------------------------------- |
| `npm run dev`       | Starts the development server                       |
| `npm run build`     | Builds the production application                   |
| `npm run start`     | Starts the production server                        |
| `npm run lint`      | Runs ESLint                                         |
| `npm run typecheck` | Runs the TypeScript compiler without emitting files |

## 10. Integration and Security Principles

The frontend-backend integration follows these principles:

1. **Centralized API communication:** API requests use the shared API client.
2. **Environment-based configuration:** Backend URLs are configured through environment variables.
3. **Server-side proxying:** Browser requests use the Next.js API proxy rather than exposing the internal backend URL.
4. **Consistent error handling:** API failures are normalized through `ApiClientError`.
5. **Typed communication:** TypeScript interfaces define API request and response structures.
6. **Credential handling:** Requests include credentials where required by the backend.
7. **Separation of responsibilities:** The frontend communicates with backend APIs and does not access the database or private storage credentials directly.

## 11. Integration Verification

The frontend-to-backend integration can be verified by:

- Starting the Spring Boot backend.
- Starting the Next.js development server.
- Confirming that the backend health endpoint is reachable through the frontend proxy.
- Submitting a registration request through the frontend.
- Confirming that the request reaches Spring Boot and that the frontend handles the returned response.

The registration flow has been tested successfully through the frontend, demonstrating that the Next.js application can communicate with the Spring Boot backend through the configured API integration.
