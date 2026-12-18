export async function api(path, { token, method = "GET", body, raw = false } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers["Content-Type"] = "application/json";

  const response = await fetch(path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  });

  if (raw) return response;

  const text = await response.text();
  const data = text ? safeJson(text) : null;
  if (!response.ok) {
    const message = data?.message || data?.detail || data?.error || `Erreur ${response.status}`;
    const error = new Error(message);
    error.status = response.status;
    error.payload = data;
    throw error;
  }
  return data;
}

function safeJson(text) {
  try {
    return JSON.parse(text);
  } catch {
    return { message: text };
  }
}

export function money(cents, currency = "MAD") {
  return new Intl.NumberFormat("fr-MA", { style: "currency", currency, maximumFractionDigits: 0 }).format(
    (cents || 0) / 100
  );
}

export function when(iso) {
  if (!iso) return "Date à confirmer";
  return new Intl.DateTimeFormat("fr-MA", {
    weekday: "short",
    day: "numeric",
    month: "long",
    hour: "2-digit",
    minute: "2-digit"
  }).format(new Date(iso));
}

export function statusLabel(status) {
  return (
    {
      DRAFT: "Brouillon",
      SUBMITTED: "En revue",
      PUBLISHED: "Publié",
      SUSPENDED: "Suspendu",
      CANCELLED: "Annulé",
      HELD: "Places retenues",
      PAYMENT_PENDING: "Paiement en cours",
      FULFILLED: "Confirmé",
      FAILED: "Échoué",
      EXPIRED: "Expiré",
      REFUND_PENDING: "Remboursement",
      REFUNDED: "Remboursé"
    }[status] || status
  );
}
