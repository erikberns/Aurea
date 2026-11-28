export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "http://localhost:8080/api";
export class ApiError extends Error {
  constructor(message, status, data) { super(message); this.status = status; this.data = data; }
}

// Token JWT en memoria (respaldado por cookie HttpOnly AUREA_JWT, nunca en localStorage).
let bearerToken = null;

// Cada mutacion obtiene un token actual, incluso despues de logout o una sesion nueva.
export async function httpRequest(path, { method = "GET", body } = {}) {
  const headers = { "Content-Type": "application/json" };
  if (bearerToken) {
    headers["Authorization"] = bearerToken;
  }
  let response;
  try {
    if (!["GET", "HEAD"].includes(method)) {
      const csrfResponse = await fetch(`${API_BASE_URL}/csrf`, { credentials: "include", cache: "no-store" });
      if (!csrfResponse.ok) throw new ApiError("No se pudo iniciar la solicitud segura", csrfResponse.status);
      const csrf = await csrfResponse.json();
      headers[csrf.headerName] = csrf.token;
    }
    response = await fetch(`${API_BASE_URL}${path}`, {
      method, headers, credentials: "include", cache: "no-store",
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch (error) {
    if (error instanceof ApiError) throw error;
    throw new ApiError("No se pudo contactar al servidor de Áurea.", 0, null);
  }
  const authHeader = response.headers.get("Authorization");
  if (authHeader && authHeader.startsWith("Bearer ")) {
    bearerToken = authHeader;
  }
  if (path === "/usuarios/salir" && response.ok) {
    bearerToken = null;
  }
  const contentType = response.headers.get("content-type") || "";
  const data = contentType.includes("json")
    ? await response.json().catch(() => null) : null;
  if (!response.ok) {
    if (response.status === 401) {
      bearerToken = null;
      window.dispatchEvent(new Event("aurea:sesion-vencida"));
    }
    if (response.status === 403 && !data?.detail && !data?.mensaje) {
      throw new ApiError("No tenés permiso para realizar esta acción (403).", 403, data);
    }
    if (response.status === 401 && !data?.detail && !data?.mensaje) {
      throw new ApiError("Tu sesión venció. Iniciá sesión de nuevo: tu bolsa se conserva.", 401, data);
    }
    throw new ApiError(data?.detail || data?.mensaje || data?.message || `Error ${response.status}`, response.status, data);
  }
  return data;
}
