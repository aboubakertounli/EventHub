import { createContext, useContext, useMemo, useState } from "react";

const KEYCLOAK = import.meta.env.VITE_KEYCLOAK_URL || "http://localhost:8081";
const STORAGE = "eventhub.session";
const AuthContext = createContext(null);

function decodeJwt(token) {
  const payload = token.split(".")[1];
  const json = atob(payload.replace(/-/g, "+").replace(/_/g, "/"));
  return JSON.parse(json);
}

function sessionFromToken(accessToken, refreshToken) {
  const claims = decodeJwt(accessToken);
  const roles = claims.realm_access?.roles || [];
  return {
    accessToken,
    refreshToken,
    username: claims.preferred_username,
    name: [claims.given_name, claims.family_name].filter(Boolean).join(" ") || claims.preferred_username,
    roles,
    exp: claims.exp
  };
}

function readStored() {
  try {
    const raw = sessionStorage.getItem(STORAGE);
    if (!raw) return null;
    const session = JSON.parse(raw);
    if (!session?.accessToken || session.exp * 1000 < Date.now() + 5000) {
      sessionStorage.removeItem(STORAGE);
      return null;
    }
    return session;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }) {
  const [session, setSession] = useState(readStored);

  const value = useMemo(() => {
    const persist = (next) => {
      setSession(next);
      if (next) sessionStorage.setItem(STORAGE, JSON.stringify(next));
      else sessionStorage.removeItem(STORAGE);
    };

    return {
      session,
      token: session?.accessToken || null,
      isOrganizer: session?.roles?.includes("organizer"),
      isAdmin: session?.roles?.includes("admin"),
      isAttendee: session?.roles?.includes("attendee"),
      async login(username, password) {
        const body = new URLSearchParams({
          client_id: "eventhub-direct",
          username,
          password,
          grant_type: "password"
        });
        const response = await fetch(`${KEYCLOAK}/realms/eventhub/protocol/openid-connect/token`, {
          method: "POST",
          headers: { "Content-Type": "application/x-www-form-urlencoded" },
          body
        });
        if (!response.ok) {
          throw new Error("Identifiants invalides");
        }
        const data = await response.json();
        persist(sessionFromToken(data.access_token, data.refresh_token));
      },
      logout() {
        persist(null);
      }
    };
  }, [session]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  return useContext(AuthContext);
}
