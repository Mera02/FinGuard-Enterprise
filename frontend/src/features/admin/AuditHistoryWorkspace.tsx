
import { useEffect, useState } from "react";
import type { FormEvent } from "react";

interface AuditEvent {
  eventId: string;
  actorUserId: string | null;
  eventType: string;
  occurredAt: string;
  resourceType: string | null;
  resourceIdentifier: string | null;
  outcomeCode: string | null;
}

interface AuditFilters {
  eventType: string;
  outcomeCode: string;
}

const API = "/api/v1/audit/history";

function formatDate(value: string): string {
  const date = new Date(value);

  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleString("bs-BA");
}

export default function AuditHistoryWorkspace() {
  const [events, setEvents] = useState<AuditEvent[]>([]);

  const [eventType, setEventType] = useState("");
  const [outcomeCode, setOutcomeCode] = useState("");

  const [filters, setFilters] = useState<AuditFilters>({
    eventType: "",
    outcomeCode: "",
  });

  const [refreshKey, setRefreshKey] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    const controller = new AbortController();

    async function loadHistory() {
      setLoading(true);
      setError("");

      const query = new URLSearchParams();

      if (filters.eventType) {
        query.set("eventType", filters.eventType);
      }

      if (filters.outcomeCode) {
        query.set("outcomeCode", filters.outcomeCode);
      }

      const url = query.size > 0
        ? `${API}?${query.toString()}`
        : API;

      try {
        const response = await fetch(url, {
          method: "GET",
          credentials: "include",
          cache: "no-store",
          signal: controller.signal,
        });

        if (!response.ok) {
          const body: { message?: string } =
            await response.json().catch(() => ({}));

          const fallback =
            response.status === 401
              ? "Session expired. Please sign in again."
              : response.status === 403
                ? "Administrator permission is required."
                : response.status === 503
                  ? "Audit history is temporarily unavailable."
                  : `Audit request failed (HTTP ${response.status}).`;

          throw new Error(body.message || fallback);
        }

        const result: unknown = await response.json();

        if (!Array.isArray(result)) {
          throw new Error("Invalid audit history response.");
        }

        if (!controller.signal.aborted) {
          setEvents(result as AuditEvent[]);
        }
      } catch (err) {
        if (!controller.signal.aborted) {
          setEvents([]);
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load audit history."
          );
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    void loadHistory();

    return () => controller.abort();
  }, [filters, refreshKey]);

  function applyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    setFilters({
      eventType: eventType.trim().toUpperCase(),
      outcomeCode,
    });
  }

  function clearFilters() {
    setEventType("");
    setOutcomeCode("");

    setFilters({
      eventType: "",
      outcomeCode: "",
    });

    setRefreshKey((value) => value + 1);
  }

  const deniedCount = events.filter(
    (event) => event.outcomeCode === "DENIED"
  ).length;

  const successCount = events.filter(
    (event) => event.outcomeCode === "SUCCESS"
  ).length;

  return (
    <section className="mt-10 rounded-2xl border border-slate-800 bg-slate-900 p-6 text-slate-100 sm:p-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
            Security & Compliance
          </p>

          <h2 className="mt-3 text-2xl font-bold">
            Audit History
          </h2>

          <p className="mt-2 text-sm text-slate-400">
            Review recorded authentication, authorization,
            administration, alert, and investigation events.
          </p>
        </div>

        <button
          type="button"
          disabled={loading}
          onClick={() =>
            setRefreshKey((value) => value + 1)
          }
          className="rounded-lg border border-slate-700 px-4 py-2 text-sm hover:bg-slate-800 disabled:opacity-50"
        >
          {loading ? "Loading..." : "Refresh History"}
        </button>
      </div>

      <div className="mt-7 grid gap-4 sm:grid-cols-3">
        {[
          ["Events Shown", events.length],
          ["Successful Events Shown", successCount],
          ["Denied Events Shown", deniedCount],
        ].map(([title, value]) => (
          <div
            key={String(title)}
            className="rounded-xl border border-slate-700 bg-slate-950/60 p-5"
          >
            <p className="text-sm text-slate-400">
              {title}
            </p>

            <p className="mt-3 text-3xl font-bold">
              {loading || error ? "—" : value}
            </p>
          </div>
        ))}
      </div>

      <div className="mt-7 rounded-xl border border-slate-800 bg-slate-950/50 p-5">
        <h3 className="font-semibold">
          Filter Audit Events
        </h3>

        <form
          onSubmit={applyFilters}
          className="mt-5 flex flex-wrap items-end gap-4"
        >
          <label className="flex min-w-[220px] flex-1 flex-col gap-2 text-sm text-slate-400">
            Event Type

            <input
              type="text"
              value={eventType}
              maxLength={80}
              onChange={(event) =>
                setEventType(event.target.value)
              }
              placeholder="e.g. AUTHORIZATION_DENIED"
              className="rounded-lg border border-slate-700 bg-slate-950 px-3 py-3 text-sm text-white"
            />
          </label>

          <label className="flex min-w-[170px] flex-col gap-2 text-sm text-slate-400">
            Outcome

            <select
              value={outcomeCode}
              onChange={(event) =>
                setOutcomeCode(event.target.value)
              }
              className="rounded-lg border border-slate-700 bg-slate-950 px-3 py-3 text-sm text-white"
            >
              <option value="">All Outcomes</option>
              <option value="SUCCESS">SUCCESS</option>
              <option value="DENIED">DENIED</option>
              <option value="FAILED">FAILED</option>
              <option value="FAILURE">FAILURE</option>
            </select>
          </label>

          <button
            type="submit"
            disabled={loading}
            className="rounded-lg bg-cyan-600 px-5 py-3 text-sm font-semibold text-white hover:bg-cyan-500 disabled:opacity-50"
          >
            Apply Filters
          </button>

          <button
            type="button"
            disabled={loading}
            onClick={clearFilters}
            className="rounded-lg border border-slate-700 px-5 py-3 text-sm hover:bg-slate-800 disabled:opacity-50"
          >
            Clear
          </button>
        </form>
      </div>

      <div className="mt-7 overflow-hidden rounded-xl border border-slate-800 bg-slate-950/50">
        <div className="border-b border-slate-800 p-5">
          <h3 className="font-semibold">
            Recorded Events
          </h3>

          <p className="mt-2 text-xs text-slate-500">
            Up to 100 most recent matching events.
            Read-only audit review.
          </p>
        </div>

        {loading ? (
          <p
            role="status"
            className="p-6 text-sm text-slate-400"
          >
            Loading audit events...
          </p>
        ) : error ? (
          <p
            role="alert"
            className="p-6 text-sm text-red-300"
          >
            {error}
          </p>
        ) : events.length === 0 ? (
          <div className="p-10 text-center">
            <p className="font-semibold">
              No matching audit events
            </p>

            <p className="mt-2 text-sm text-slate-400">
              No stored events match the selected filters.
            </p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[900px] text-left text-sm">
              <thead className="bg-slate-800/60 text-xs uppercase text-slate-400">
                <tr>
                  <th className="p-4">Date & Time</th>
                  <th className="p-4">Event</th>
                  <th className="p-4">Outcome</th>
                  <th className="p-4">Actor</th>
                  <th className="p-4">Resource</th>
                </tr>
              </thead>

              <tbody>
                {events.map((event) => (
                  <tr
                    key={event.eventId}
                    className="border-t border-slate-800 align-top"
                  >
                    <td className="whitespace-nowrap p-4 text-xs text-slate-400">
                      {formatDate(event.occurredAt)}
                    </td>

                    <td className="p-4 font-medium">
                      {event.eventType}
                    </td>

                    <td className="p-4">
                      <span
                        className={
                          event.outcomeCode === "SUCCESS"
                            ? "text-emerald-300"
                            : event.outcomeCode === "DENIED"
                              ? "text-red-300"
                              : "text-amber-300"
                        }
                      >
                        {event.outcomeCode || "—"}
                      </span>
                    </td>

                    <td className="p-4">
                      <span
                        title={event.actorUserId || undefined}
                        className="break-all font-mono text-xs text-slate-400"
                      >
                        {event.actorUserId
                          ? `${event.actorUserId.slice(0, 12)}…`
                          : "System / Unknown"}
                      </span>
                    </td>

                    <td className="p-4">
                      <p className="text-xs font-medium">
                        {event.resourceType || "—"}
                      </p>

                      {event.resourceIdentifier && (
                        <p className="mt-1 break-all font-mono text-xs text-slate-500">
                          {event.resourceIdentifier}
                        </p>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <p className="mt-5 text-xs text-slate-500">
        Audit records are read-only. This interface does not
        support editing or deleting recorded events.
      </p>
    </section>
  );
}
