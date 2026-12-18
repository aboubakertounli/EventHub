import { Navigate, NavLink, Route, Routes, useLocation, useNavigate, useParams } from "react-router-dom";
import { useEffect, useMemo, useState } from "react";
import { api, money, statusLabel, when } from "./api.js";
import { useAuth } from "./auth.jsx";

const CATEGORIES = ["music", "theatre", "sport", "conference", "festival"];

export default function App() {
  return (
    <div className="shell">
      <Header />
      <main>
        <Routes>
          <Route path="/" element={<DiscoverPage />} />
          <Route path="/events/:id" element={<EventPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/tickets" element={<Guard role="attendee"><TicketsPage /></Guard>} />
          <Route path="/orders/:id" element={<Guard><OrderPage /></Guard>} />
          <Route path="/organizer" element={<Guard role="organizer"><OrganizerPage /></Guard>} />
          <Route path="/organizer/new" element={<Guard role="organizer"><EventFormPage /></Guard>} />
          <Route path="/organizer/events/:id" element={<Guard role="organizer"><OrganizerEventPage /></Guard>} />
          <Route path="/checkin" element={<Guard role="organizer"><CheckInPage /></Guard>} />
          <Route path="/admin" element={<Guard role="admin"><AdminPage /></Guard>} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
      <footer className="footer">
        <span>EventHub</span>
        <span>Réservation, paiement et contrôle d’accès en un seul parcours.</span>
      </footer>
    </div>
  );
}

function Header() {
  const { session, logout, isOrganizer, isAdmin, isAttendee } = useAuth();
  return (
    <header className="topbar">
      <NavLink to="/" className="brand">
        <span className="brand-mark" />
        EventHub
      </NavLink>
      <nav>
        <NavLink to="/">Agenda</NavLink>
        {isAttendee && <NavLink to="/tickets">Mes billets</NavLink>}
        {isOrganizer && <NavLink to="/organizer">Studio</NavLink>}
        {isOrganizer && <NavLink to="/checkin">Check-in</NavLink>}
        {isAdmin && <NavLink to="/admin">Modération</NavLink>}
      </nav>
      <div className="topbar-actions">
        {session ? (
          <>
            <span className="who">{session.name}</span>
            <button className="ghost" onClick={logout}>Sortir</button>
          </>
        ) : (
          <NavLink className="button" to="/login">Connexion</NavLink>
        )}
      </div>
    </header>
  );
}

function Guard({ role, children }) {
  const { session } = useAuth();
  const location = useLocation();
  if (!session) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  if (role && !session.roles.includes(role)) return <Navigate to="/" replace />;
  return children;
}

function DiscoverPage() {
  const [events, setEvents] = useState([]);
  const [keyword, setKeyword] = useState("");
  const [city, setCity] = useState("");
  const [category, setCategory] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const params = new URLSearchParams({ size: "50" });
    if (keyword) params.set("keyword", keyword);
    if (city) params.set("city", city);
    if (category) params.set("category", category);
    setLoading(true);
    api(`/api/events?${params}`)
      .then(setEvents)
      .catch((e) => setError(e.message))
      .finally(() => setLoading(false));
  }, [keyword, city, category]);

  const featured = events[0];

  return (
    <>
      <section className="hero">
        <p className="eyebrow">Saison en cours</p>
        <h1>Les soirs qui comptent, réservés en quelques secondes.</h1>
        <p className="lede">
          Parcourez les événements publiés, retenez vos places et récupérez un billet QR dès que le paiement est confirmé.
        </p>
        {featured && (
          <NavLink to={`/events/${featured.id}`} className="hero-card">
            <span>{featured.city || "Maroc"} · {featured.category || "événement"}</span>
            <strong>{featured.title}</strong>
            <em>{when(featured.startsAt)}</em>
          </NavLink>
        )}
      </section>

      <section className="filters">
        <input value={keyword} onChange={(e) => setKeyword(e.target.value)} placeholder="Rechercher un titre" />
        <input value={city} onChange={(e) => setCity(e.target.value)} placeholder="Ville" />
        <select value={category} onChange={(e) => setCategory(e.target.value)}>
          <option value="">Toutes catégories</option>
          {CATEGORIES.map((item) => <option key={item} value={item}>{item}</option>)}
        </select>
      </section>

      {error && <p className="banner error">{error}</p>}
      {loading ? <p className="muted">Chargement de l’agenda…</p> : (
        <div className="grid">
          {events.map((event) => <EventCard key={event.id} event={event} />)}
          {!events.length && <p className="muted">Aucun événement publié pour ces filtres.</p>}
        </div>
      )}
    </>
  );
}

function EventCard({ event }) {
  const price = event.ticketTypes?.[0]?.priceCents;
  return (
    <NavLink to={`/events/${event.id}`} className="card">
      <div className="card-date">
        <b>{event.startsAt ? new Date(event.startsAt).getDate() : "—"}</b>
        <span>{event.startsAt ? new Date(event.startsAt).toLocaleString("fr-MA", { month: "short" }) : ""}</span>
      </div>
      <div>
        <p className="eyebrow">{event.city} · {event.category}</p>
        <h2>{event.title}</h2>
        <p>{event.venue}</p>
      </div>
      <strong>{price != null ? money(price) : "—"}</strong>
    </NavLink>
  );
}

function EventPage() {
  const { id } = useParams();
  const { token, session, isAttendee } = useAuth();
  const navigate = useNavigate();
  const [event, setEvent] = useState(null);
  const [ticketTypeId, setTicketTypeId] = useState("");
  const [quantity, setQuantity] = useState(1);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    api(`/api/events/${id}`, { token }).then((data) => {
      setEvent(data);
      setTicketTypeId(data.ticketTypes?.[0]?.id || "");
    }).catch((e) => setError(e.message));
  }, [id, token]);

  const selected = event?.ticketTypes?.find((t) => t.id === ticketTypeId);

  async function reserve() {
    if (!session) return navigate("/login", { state: { from: `/events/${id}` } });
    setBusy(true);
    setError("");
    try {
      const hold = await api("/api/reservations", {
        token,
        method: "POST",
        body: { eventId: id, ticketTypeId, quantity: Number(quantity) }
      });
      navigate(`/orders/${hold.orderId}`);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  if (error && !event) return <p className="banner error">{error}</p>;
  if (!event) return <p className="muted">Chargement…</p>;

  return (
    <article className="detail">
      <p className="eyebrow">{event.city} · {event.venue}</p>
      <h1>{event.title}</h1>
      <p className="lede">{event.description || "Aucune description fournie."}</p>
      <p className="meta">{when(event.startsAt)} · {statusLabel(event.status)}</p>

      <div className="ticket-box">
        <h2>Billets</h2>
        <div className="ticket-types">
          {event.ticketTypes.map((type) => (
            <button
              key={type.id}
              className={type.id === ticketTypeId ? "chip active" : "chip"}
              onClick={() => setTicketTypeId(type.id)}
            >
              {type.name} · {money(type.priceCents, type.currency)}
            </button>
          ))}
        </div>
        <label>
          Quantité
          <input type="number" min="1" max={selected?.capacity || 10} value={quantity}
                 onChange={(e) => setQuantity(e.target.value)} />
        </label>
        {error && <p className="banner error">{error}</p>}
        {event.status === "PUBLISHED" ? (
          <button className="button" disabled={busy || (session && !isAttendee)} onClick={reserve}>
            {!session ? "Se connecter pour réserver" : isAttendee ? "Réserver ces places" : "Compte spectateur requis"}
          </button>
        ) : (
          <p className="muted">Cet événement n’est pas ouvert à la vente.</p>
        )}
      </div>
    </article>
  );
}

function LoginPage() {
  const { login, session } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [username, setUsername] = useState("attendee1");
  const [password, setPassword] = useState("att123");
  const [error, setError] = useState("");

  if (session) return <Navigate to={location.state?.from || "/"} replace />;

  async function submit(event) {
    event.preventDefault();
    setError("");
    try {
      await login(username, password);
      navigate(location.state?.from || "/");
    } catch (e) {
      setError(e.message);
    }
  }

  const demos = [
    ["attendee1", "att123", "Spectateur"],
    ["organizer1", "org123", "Organisateur"],
    ["admin", "admin123", "Admin"]
  ];

  return (
    <section className="login">
      <div>
        <p className="eyebrow">Accès Keycloak</p>
        <h1>Entrez dans la salle.</h1>
        <p className="lede">Utilisez un compte de démonstration ou vos identifiants EventHub.</p>
        <div className="demo-row">
          {demos.map(([user, pass, label]) => (
            <button key={user} className="chip" type="button" onClick={() => { setUsername(user); setPassword(pass); }}>
              {label}
            </button>
          ))}
        </div>
      </div>
      <form onSubmit={submit} className="panel">
        <label>Identifiant<input value={username} onChange={(e) => setUsername(e.target.value)} /></label>
        <label>Mot de passe<input type="password" value={password} onChange={(e) => setPassword(e.target.value)} /></label>
        {error && <p className="banner error">{error}</p>}
        <button className="button" type="submit">Se connecter</button>
      </form>
    </section>
  );
}

function TicketsPage() {
  const { token } = useAuth();
  const [orders, setOrders] = useState([]);
  const [error, setError] = useState("");

  useEffect(() => {
    api("/api/reservations", { token }).then(setOrders).catch((e) => setError(e.message));
  }, [token]);

  return (
    <section>
      <p className="eyebrow">Portefeuille</p>
      <h1>Mes billets</h1>
      {error && <p className="banner error">{error}</p>}
      <div className="stack">
        {orders.map((order) => (
          <NavLink key={order.orderId} to={`/orders/${order.orderId}`} className="order-row">
            <div>
              <strong>{statusLabel(order.status)}</strong>
              <p>{order.quantity} place{order.quantity > 1 ? "s" : ""} · {money(order.totalCents, order.currency)}</p>
            </div>
            <span>{order.ticketCodes?.[0] || order.orderId.slice(0, 8)}</span>
          </NavLink>
        ))}
        {!orders.length && !error && <p className="muted">Aucune réservation pour le moment.</p>}
      </div>
    </section>
  );
}

function OrderPage() {
  const { id } = useParams();
  const { token } = useAuth();
  const [order, setOrder] = useState(null);
  const [event, setEvent] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function refresh() {
    const data = await api(`/api/reservations/${id}`, { token });
    setOrder(data);
    if (data.catalogEventId) {
      api(`/api/events/${data.catalogEventId}`, { token }).then(setEvent).catch(() => {});
    }
    return data;
  }

  useEffect(() => {
    refresh().catch((e) => setError(e.message));
  }, [id, token]);

  useEffect(() => {
    if (!order || !["HELD", "PAYMENT_PENDING"].includes(order.status)) return undefined;
    const timer = setInterval(() => refresh().catch(() => {}), 1500);
    return () => clearInterval(timer);
  }, [order?.status]);

  async function pay() {
    setBusy(true);
    setError("");
    try {
      await api(`/api/reservations/${id}/pay`, { token, method: "POST" });
      await refresh();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function cancel() {
    setBusy(true);
    setError("");
    try {
      await api(`/api/reservations/${id}/cancel`, { token, method: "POST" });
      await refresh();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  if (error && !order) return <p className="banner error">{error}</p>;
  if (!order) return <p className="muted">Chargement de la commande…</p>;

  return (
    <section className="detail">
      <p className="eyebrow">Commande</p>
      <h1>{event?.title || "Votre réservation"}</h1>
      <p className="meta">{statusLabel(order.status)} · {money(order.totalCents, order.currency)}</p>
      {order.heldUntil && order.status === "HELD" && <p>Places retenues jusqu’à {when(order.heldUntil)}</p>}
      {error && <p className="banner error">{error}</p>}
      <div className="actions">
        {order.status === "HELD" && <button className="button" disabled={busy} onClick={pay}>Payer maintenant</button>}
        {["HELD", "FULFILLED"].includes(order.status) && (
          <button className="ghost" disabled={busy} onClick={cancel}>Annuler</button>
        )}
      </div>
      <div className="qr-grid">
        {(order.ticketCodes || []).map((code) => <TicketQr key={code} code={code} token={token} />)}
      </div>
    </section>
  );
}

function TicketQr({ code, token }) {
  const [src, setSrc] = useState("");
  useEffect(() => {
    let url;
    let cancelled = false;
    async function load() {
      for (let i = 0; i < 20; i++) {
        const response = await api(`/api/tickets/${code}/qr`, { token, raw: true });
        if (response.ok) {
          const blob = await response.blob();
          url = URL.createObjectURL(blob);
          if (!cancelled) setSrc(url);
          return;
        }
        await new Promise((r) => setTimeout(r, 800));
      }
    }
    load();
    return () => {
      cancelled = true;
      if (url) URL.revokeObjectURL(url);
    };
  }, [code, token]);

  return (
    <figure className="qr-card">
      {src ? <img src={src} alt={`QR ${code}`} /> : <div className="qr-wait">Génération du QR…</div>}
      <figcaption>{code}</figcaption>
    </figure>
  );
}

function OrganizerPage() {
  const { token } = useAuth();
  const [events, setEvents] = useState([]);
  const [error, setError] = useState("");

  useEffect(() => {
    api("/api/events/mine", { token }).then(setEvents).catch((e) => setError(e.message));
  }, [token]);

  return (
    <section>
      <div className="section-head">
        <div>
          <p className="eyebrow">Organisateur</p>
          <h1>Studio</h1>
        </div>
        <NavLink className="button" to="/organizer/new">Nouvel événement</NavLink>
      </div>
      {error && <p className="banner error">{error}</p>}
      <div className="stack">
        {events.map((event) => (
          <NavLink key={event.id} to={`/organizer/events/${event.id}`} className="order-row">
            <div>
              <strong>{event.title}</strong>
              <p>{when(event.startsAt)} · {event.city}</p>
            </div>
            <span className={`pill ${event.status.toLowerCase()}`}>{statusLabel(event.status)}</span>
          </NavLink>
        ))}
        {!events.length && !error && <p className="muted">Aucun événement pour ce compte.</p>}
      </div>
    </section>
  );
}

function EventFormPage() {
  const { token } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({
    title: "",
    description: "",
    venue: "",
    city: "Rabat",
    category: "music",
    startsAt: "",
    ticketName: "Standard",
    price: 150,
    capacity: 80
  });
  const [error, setError] = useState("");

  function set(field, value) {
    setForm((current) => ({ ...current, [field]: value }));
  }

  async function submit(event) {
    event.preventDefault();
    setError("");
    try {
      const created = await api("/api/events", {
        token,
        method: "POST",
        body: {
          title: form.title,
          description: form.description,
          venue: form.venue,
          city: form.city,
          category: form.category,
          startsAt: new Date(form.startsAt).toISOString(),
          ticketTypes: [{ name: form.ticketName, priceCents: Math.round(Number(form.price) * 100), capacity: Number(form.capacity), currency: "MAD" }]
        }
      });
      navigate(`/organizer/events/${created.id}`);
    } catch (e) {
      setError(e.message);
    }
  }

  return (
    <form className="panel wide" onSubmit={submit}>
      <p className="eyebrow">Création</p>
      <h1>Nouvel événement</h1>
      <label>Titre<input required value={form.title} onChange={(e) => set("title", e.target.value)} /></label>
      <label>Description<textarea value={form.description} onChange={(e) => set("description", e.target.value)} /></label>
      <div className="two">
        <label>Lieu<input value={form.venue} onChange={(e) => set("venue", e.target.value)} /></label>
        <label>Ville<input value={form.city} onChange={(e) => set("city", e.target.value)} /></label>
      </div>
      <div className="two">
        <label>Catégorie
          <select value={form.category} onChange={(e) => set("category", e.target.value)}>
            {CATEGORIES.map((item) => <option key={item}>{item}</option>)}
          </select>
        </label>
        <label>Début<input required type="datetime-local" value={form.startsAt} onChange={(e) => set("startsAt", e.target.value)} /></label>
      </div>
      <div className="three">
        <label>Billet<input value={form.ticketName} onChange={(e) => set("ticketName", e.target.value)} /></label>
        <label>Prix MAD<input type="number" min="0" value={form.price} onChange={(e) => set("price", e.target.value)} /></label>
        <label>Capacité<input type="number" min="1" value={form.capacity} onChange={(e) => set("capacity", e.target.value)} /></label>
      </div>
      {error && <p className="banner error">{error}</p>}
      <button className="button" type="submit">Enregistrer le brouillon</button>
    </form>
  );
}

function OrganizerEventPage() {
  const { id } = useParams();
  const { token } = useAuth();
  const [event, setEvent] = useState(null);
  const [stats, setStats] = useState(null);
  const [error, setError] = useState("");

  async function load() {
    const data = await api(`/api/events/${id}`, { token });
    setEvent(data);
    if (data.status === "PUBLISHED") {
      api(`/api/organizer/events/${id}/stats`, { token }).then(setStats).catch(() => setStats(null));
    }
  }

  useEffect(() => { load().catch((e) => setError(e.message)); }, [id, token]);

  async function submit() {
    try {
      await api(`/api/events/${id}/submit`, { token, method: "POST" });
      await load();
    } catch (e) {
      setError(e.message);
    }
  }

  async function cancel() {
    try {
      await api(`/api/events/${id}/cancel`, { token, method: "POST", body: { reason: "Annulé depuis le studio" } });
      await load();
    } catch (e) {
      setError(e.message);
    }
  }

  if (!event) return <p className="muted">{error || "Chargement…"}</p>;

  return (
    <section className="detail">
      <p className="eyebrow">{statusLabel(event.status)}</p>
      <h1>{event.title}</h1>
      <p className="lede">{event.description}</p>
      <p className="meta">{when(event.startsAt)} · {event.venue}, {event.city}</p>
      {error && <p className="banner error">{error}</p>}
      <div className="actions">
        {event.status === "DRAFT" && <button className="button" onClick={submit}>Soumettre à validation</button>}
        {event.status !== "CANCELLED" && <button className="ghost" onClick={cancel}>Annuler l’événement</button>}
      </div>
      {stats && (
        <div className="stats">
          <Stat label="Capacité" value={stats.totalCapacity} />
          <Stat label="Retenues" value={stats.totalHeld} />
          <Stat label="Vendues" value={stats.totalSold} />
          <Stat label="Recettes" value={money(stats.totalRevenueCents)} />
        </div>
      )}
    </section>
  );
}

function Stat({ label, value }) {
  return <div className="stat"><span>{label}</span><strong>{value}</strong></div>;
}

function CheckInPage() {
  const { token } = useAuth();
  const [code, setCode] = useState("");
  const [gate, setGate] = useState("A1");
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");

  async function submit(event) {
    event.preventDefault();
    setError("");
    setResult(null);
    try {
      const response = await api("/api/checkin", { token, method: "POST", body: { code, gate }, raw: true });
      const data = await response.json();
      if (!response.ok && !data.reason) throw new Error(data.message || "Check-in refusé");
      setResult(data);
    } catch (e) {
      setError(e.message);
    }
  }

  return (
    <form className="panel wide" onSubmit={submit}>
      <p className="eyebrow">Contrôle d’accès</p>
      <h1>Check-in</h1>
      <label>Code billet<input required value={code} onChange={(e) => setCode(e.target.value)} placeholder="TKT-…" /></label>
      <label>Porte<input value={gate} onChange={(e) => setGate(e.target.value)} /></label>
      {error && <p className="banner error">{error}</p>}
      {result && (
        <p className={result.accepted ? "banner ok" : "banner error"}>
          {result.accepted ? `Entrée acceptée · ${result.ticketCode}` : result.reason}
        </p>
      )}
      <button className="button" type="submit">Valider l’entrée</button>
    </form>
  );
}

function AdminPage() {
  const { token } = useAuth();
  const [status, setStatus] = useState("SUBMITTED");
  const [events, setEvents] = useState([]);
  const [error, setError] = useState("");

  async function load(next = status) {
    const query = next ? `?status=${next}` : "";
    setEvents(await api(`/api/admin/events${query}`, { token }));
  }

  useEffect(() => { load().catch((e) => setError(e.message)); }, [status, token]);

  async function decide(id, decision) {
    try {
      await api(`/api/admin/events/${id}/decision`, { token, method: "POST", body: { decision } });
      await load();
    } catch (e) {
      setError(e.message);
    }
  }

  const filters = useMemo(() => ["SUBMITTED", "PUBLISHED", "SUSPENDED", "DRAFT", ""], []);

  return (
    <section>
      <p className="eyebrow">Administration</p>
      <h1>Modération</h1>
      <div className="demo-row">
        {filters.map((item) => (
          <button key={item || "all"} className={status === item ? "chip active" : "chip"} onClick={() => setStatus(item)}>
            {item ? statusLabel(item) : "Tous"}
          </button>
        ))}
      </div>
      {error && <p className="banner error">{error}</p>}
      <div className="stack">
        {events.map((event) => (
          <div key={event.id} className="order-row static">
            <div>
              <strong>{event.title}</strong>
              <p>{event.city} · {when(event.startsAt)} · {statusLabel(event.status)}</p>
            </div>
            <div className="actions">
              {event.status !== "PUBLISHED" && <button className="button" onClick={() => decide(event.id, "APPROVE")}>Publier</button>}
              {["SUBMITTED", "PUBLISHED"].includes(event.status) && (
                <button className="ghost" onClick={() => decide(event.id, "SUSPEND")}>Suspendre</button>
              )}
              <button className="ghost" onClick={() => decide(event.id, "REMOVE")}>Retirer</button>
            </div>
          </div>
        ))}
        {!events.length && !error && <p className="muted">Rien à afficher pour ce filtre.</p>}
      </div>
    </section>
  );
}
