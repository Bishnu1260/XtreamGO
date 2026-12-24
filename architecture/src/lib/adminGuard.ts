/**
 * XtreamGO — Server-Verified Admin Guard & Session Cookie Helpers
 *
 * Design goals:
 *  - Eliminate /admin redirect loops by returning deterministic auth results
 *    instead of chaining redirects across middleware and page layouts.
 *  - Case-insensitive admin email/role evaluation via isAdminUser().
 *  - Safe session cookie attributes (HttpOnly; Secure; SameSite=None; Partitioned)
 *    plus Origin verification helper for cookie-authenticated mutating routes.
 *  - Zero hardcoded secrets or bypass passwords — allowlist comes strictly from process.env.ADMIN_EMAILS.
 */

export const SESSION_COOKIE_NAME = "xtreamgo_session";

export interface AuthenticatedSession {
  uid: string;
  email: string;
  role?: string | null;
  verifiedEmail?: boolean;
}

export interface AdminCheckResult {
  authorized: boolean;
  status: 200 | 401 | 403;
  reason?: string;
  session?: AuthenticatedSession;
}

function getConfiguredAdminEmails(): Set<string> {
  const raw = process.env.ADMIN_EMAILS || "";
  return new Set(
    raw
      .split(",")
      .map((entry) => entry.trim().toLowerCase())
      .filter(Boolean)
  );
}

/**
 * Case-insensitive check against verified admin role or configured ADMIN_EMAILS allowlist.
 * Always executes on the server with a verified session object.
 */
export function isAdminUser(
  userOrEmail: AuthenticatedSession | string | null | undefined
): boolean {
  if (!userOrEmail) return false;
  const allowlist = getConfiguredAdminEmails();

  if (typeof userOrEmail === "string") {
    const email = userOrEmail.trim().toLowerCase();
    return Boolean(email) && allowlist.has(email);
  }

  const normalizedRole = String(userOrEmail.role || "").trim().toLowerCase();
  if (normalizedRole === "admin" || normalizedRole === "super_admin") {
    return true;
  }

  const email = String(userOrEmail.email || "").trim().toLowerCase();
  if (!email || userOrEmail.verifiedEmail === false) return false;
  return allowlist.has(email);
}

/**
 * Evaluates a resolved server session for /admin pages and /api/admin/* endpoints.
 * Never returns a redirect loop — callers render an inline Unauthorized state or JSON 401/403.
 */
export function evaluateAdminAccess(
  session: AuthenticatedSession | null | undefined
): AdminCheckResult {
  if (!session || !session.uid || !session.email) {
    return {
      authorized: false,
      status: 401,
      reason: "Authentication required. Sign in with an authorized administrator account."
    };
  }
  if (!isAdminUser(session)) {
    return {
      authorized: false,
      status: 403,
      reason: "Forbidden. This account does not have administrator privileges."
    };
  }
  return {
    authorized: true,
    status: 200,
    session
  };
}

/**
 * Builds a consistent cross-context-safe Set-Cookie header value.
 */
export function buildSessionCookieHeader(token: string, maxAgeSeconds = 60 * 60 * 24 * 5): string {
  return [
    `${SESSION_COOKIE_NAME}=${encodeURIComponent(token)}`,
    "Path=/",
    "HttpOnly",
    "Secure",
    "SameSite=None",
    "Partitioned",
    `Max-Age=${Math.max(0, Math.floor(maxAgeSeconds))}`
  ].join("; ");
}

export function buildClearSessionCookieHeader(): string {
  return `${SESSION_COOKIE_NAME}=; Path=/; HttpOnly; Secure; SameSite=None; Partitioned; Max-Age=0`;
}

/**
 * Verifies Origin header on cookie-authenticated mutating routes (POST/PUT/PATCH/DELETE).
 */
export function isAllowedRequestOrigin(request: Request): boolean {
  const method = request.method.toUpperCase();
  if (method === "GET" || method === "HEAD" || method === "OPTIONS") return true;

  const origin = request.headers.get("origin");
  if (!origin) return false;

  const configuredOrigins = (process.env.ALLOWED_ORIGINS || "")
    .split(",")
    .map((o) => o.trim().toLowerCase())
    .filter(Boolean);

  try {
    const reqUrl = new URL(request.url);
    const originUrl = new URL(origin);
    if (originUrl.origin.toLowerCase() === reqUrl.origin.toLowerCase()) return true;
    return configuredOrigins.includes(originUrl.origin.toLowerCase());
  } catch {
    return false;
  }
}

/**
 * Reads the session token from cookies without mutating headers or redirecting.
 */
export function extractSessionCookie(cookieHeader: string | null | undefined): string | null {
  if (!cookieHeader) return null;
  const parts = cookieHeader.split(";");
  for (const part of parts) {
    const eqIdx = part.indexOf("=");
    if (eqIdx < 0) continue;
    const key = part.slice(0, eqIdx).trim();
    if (key === SESSION_COOKIE_NAME) {
      const rawVal = part.slice(eqIdx + 1).trim();
      try {
        return rawVal ? decodeURIComponent(rawVal) : null;
      } catch {
        return null;
      }
    }
  }
  return null;
}

/**
 * Helper for Next.js App Router API routes requiring admin access.
 * Returns a JSON Response on failure (never a 302 redirect loop) or null when authorized.
 */
export function requireAdminApiResponse(
  request: Request,
  session: AuthenticatedSession | null | undefined
): Response | null {
  if (!isAllowedRequestOrigin(request)) {
    return new Response(JSON.stringify({ error: "Cross-origin request blocked." }), {
      status: 403,
      headers: { "Content-Type": "application/json" }
    });
  }
  const result = evaluateAdminAccess(session);
  if (!result.authorized) {
    return new Response(JSON.stringify({ error: result.reason }), {
      status: result.status,
      headers: { "Content-Type": "application/json", "Cache-Control": "no-store" }
    });
  }
  return null;
}
