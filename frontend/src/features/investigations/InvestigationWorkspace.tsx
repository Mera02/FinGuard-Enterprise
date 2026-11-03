
import { useEffect, useState } from "react";
import { csrfHeaders } from "../../shared/security/csrf";

type Role = "FRAUD_ANALYST" | "SUPERVISOR";
type InvestigationStatus = "OPEN" | "IN_PROGRESS" | "CLOSED";

interface InvestigationSummary {
  investigationId: string;
  originatingAlertId: string;
  statusCode: InvestigationStatus;
  createdAt: string;
  updatedAt: string | null;
  alertStatusCode: string;
  alertSeverityCode: string;
  riskScore: number;
  riskCategoryCode: string;
}

interface AlertCandidate {
  alertId: string;
  transactionId: string;
  severityCode: string;
  statusCode: string;
}

interface RuleOutcome {
  ruleCode: string;
  triggered: boolean;
  scoreContribution: number;
  explanation: string;
}

interface InvestigationDetails {
  investigationId: string;
  originatingAlertId: string;
  statusCode: InvestigationStatus;
  createdAt: string;
  updatedAt: string | null;
  alert: {
    alertId: string;
    transactionId: string;
    severityCode: string;
    statusCode: string;
    sourceAccountIdentifier: string;
    destinationAccountIdentifier: string;
    amount: number;
    currencyCode: string;
    transactionTimestamp: string;
    evaluation: {
      riskScore: number;
      riskCategoryCode: string;
      riskExplanation: string;
      ruleOutcomes: RuleOutcome[];
    };
  };
}

interface Note {
  noteId: string;
  investigationId: string;
  authorUserId: string;
  content: string;
  createdAt: string;
}

interface DecisionEntry {
  decisionId: string;
  investigationId: string;
  actorUserId: string | null;
  decisionType: string;
  occurredAt: string;
  details: string | null;
}

const API = "/api/v1/investigations";

function formatDate(value: string | null) {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleString("bs-BA");
}

function formatNumber(value: number) {
  return new Intl.NumberFormat("bs-BA", {
    maximumFractionDigits: 4,
  }).format(value);
}

async function request<T>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  const response = await fetch(path, {
    credentials: "include",
    cache: "no-store",
    ...options,
  });

  if (!response.ok) {
    const body: { message?: string } = await response
      .json()
      .catch(() => ({}));

    const fallback =
      response.status === 401
        ? "Session expired. Please sign in again."
        : response.status === 403
          ? "Access denied or CSRF verification failed."
          : response.status === 404
            ? "Requested record was not found."
            : response.status === 409
              ? "Operation conflicts with the current record state."
              : `Request failed (HTTP ${response.status}).`;

    throw new Error(body.message || fallback);
  }

  return response.json() as Promise<T>;
}

export default function InvestigationWorkspace({
  role,
}: {
  role: Role;
}) {
  const [items, setItems] = useState<InvestigationSummary[]>([]);
  const [availableAlerts, setAvailableAlerts] =
    useState<AlertCandidate[]>([]);

  const [selectedAlertId, setSelectedAlertId] = useState("");
  const [selected, setSelected] =
    useState<InvestigationDetails | null>(null);

  const [notes, setNotes] = useState<Note[]>([]);
  const [history, setHistory] = useState<DecisionEntry[]>([]);
  const [noteContent, setNoteContent] = useState("");

  const [statusFilter, setStatusFilter] = useState("");
  const [refreshKey, setRefreshKey] = useState(0);

  const [loading, setLoading] = useState(true);
  const [detailsLoading, setDetailsLoading] = useState(false);
  const [saving, setSaving] = useState(false);

  const [error, setError] = useState("");
  const [detailsError, setDetailsError] = useState("");
  const [actionError, setActionError] = useState("");
  const [message, setMessage] = useState("");

  useEffect(() => {
    const controller = new AbortController();

    async function load() {
      setLoading(true);
      setError("");

      try {
        const [investigations, alerts] = await Promise.all([
          request<InvestigationSummary[]>(API, {
            signal: controller.signal,
          }),
          role === "FRAUD_ANALYST"
            ? request<AlertCandidate[]>(
                "/api/v1/alerts/search?status=IN_REVIEW",
                { signal: controller.signal }
              )
            : Promise.resolve([]),
        ]);

        if (!controller.signal.aborted) {
          setItems(investigations);
          setAvailableAlerts(alerts);
        }
      } catch (err) {
        if (!controller.signal.aborted) {
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load investigations."
          );
          setItems([]);
          setAvailableAlerts([]);
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    void load();
    return () => controller.abort();
  }, [role, refreshKey]);

  async function openDetails(investigationId: string) {
    if (saving || detailsLoading) return;

    setSelected(null);
    setDetailsError("");
    setActionError("");
    setMessage("");
    setDetailsLoading(true);

    try {
      const [details, storedNotes, decisionHistory] =
        await Promise.all([
          request<InvestigationDetails>(
            `${API}/${encodeURIComponent(investigationId)}`
          ),
          request<Note[]>(
            `${API}/${encodeURIComponent(investigationId)}/notes`
          ),
          role === "SUPERVISOR"
            ? request<DecisionEntry[]>(
                `${API}/${encodeURIComponent(investigationId)}/decision-history`
              )
            : Promise.resolve([]),
        ]);

      setSelected(details);
      setNotes(storedNotes);
      setHistory(decisionHistory);
      setNoteContent("");
    } catch (err) {
      setDetailsError(
        err instanceof Error
          ? err.message
          : "Unable to load investigation details."
      );
    } finally {
      setDetailsLoading(false);
    }
  }

  async function createInvestigation() {
    if (!selectedAlertId || role !== "FRAUD_ANALYST" || saving)
      return;

    setSaving(true);
    setActionError("");
    setMessage("");

    try {
      const created = await request<{
        investigationId: string;
        alertId: string;
        statusCode: string;
      }>(API, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          ...csrfHeaders(),
        },
        body: JSON.stringify({
          alertId: selectedAlertId,
        }),
      });

      setSelectedAlertId("");
      setMessage("Investigation created successfully.");
      setRefreshKey((previous) => previous + 1);

      // The new investigation is now stored in PostgreSQL.
      // The list will reload automatically.
      if (!created.investigationId) {
        throw new Error("Unexpected creation response.");
      }
    } catch (err) {
      setActionError(
        err instanceof Error
          ? err.message
          : "Unable to create investigation."
      );
    } finally {
      setSaving(false);
    }
  }

  async function updateStatus(nextStatus: InvestigationStatus) {
    if (!selected || saving) return;

    const id = selected.investigationId;

    setSaving(true);
    setActionError("");

    try {
      await request<{
        investigationId: string;
        previousStatus: string;
        currentStatus: string;
      }>(`${API}/${encodeURIComponent(id)}/status`, {
        method: "PATCH",
        headers: {
          "Content-Type": "application/json",
          ...csrfHeaders(),
        },
        body: JSON.stringify({
          statusCode: nextStatus,
        }),
      });

      setSelected(null);
      setMessage("Investigation status updated successfully.");
      setRefreshKey((previous) => previous + 1);
    } catch (err) {
      setActionError(
        err instanceof Error
          ? err.message
          : "Unable to update status."
      );
    } finally {
      setSaving(false);
    }
  }

  async function addNote() {
    if (
      !selected ||
      role !== "FRAUD_ANALYST" ||
      !noteContent.trim() ||
      saving
    ) {
      return;
    }

    const id = selected.investigationId;

    setSaving(true);
    setActionError("");

    try {
      await request<Note>(
        `${API}/${encodeURIComponent(id)}/notes`,
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            ...csrfHeaders(),
          },
          body: JSON.stringify({
            content: noteContent,
          }),
        }
      );

      const updatedNotes = await request<Note[]>(
        `${API}/${encodeURIComponent(id)}/notes`
      );

      setNotes(updatedNotes);
      setNoteContent("");
      setMessage("Investigation note saved.");
    } catch (err) {
      setActionError(
        err instanceof Error
          ? err.message
          : "Unable to save note."
      );
    } finally {
      setSaving(false);
    }
  }

  const visibleItems = items.filter(
    (item) => !statusFilter || item.statusCode === statusFilter
  );

  const eligibleAlerts = availableAlerts.filter(
    (alert) =>
      !items.some(
        (item) => item.originatingAlertId === alert.alertId
      )
  );

  const nextStatus: InvestigationStatus | null =
    selected?.statusCode === "OPEN"
      ? "IN_PROGRESS"
      : selected?.statusCode === "IN_PROGRESS" &&
          role === "SUPERVISOR"
        ? "CLOSED"
        : null;

  const canAddNote =
    role === "FRAUD_ANALYST" &&
    selected !== null &&
    selected.statusCode !== "CLOSED";

  return (
    <section className="mt-10 rounded-2xl border border-slate-800 bg-slate-900 p-6 text-slate-100 sm:p-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
            Case Management
          </p>
          <h2 className="mt-2 text-2xl font-bold">
            Investigation Management
          </h2>
          <p className="mt-2 text-sm text-slate-400">
            Review fraud investigations, record findings,
            and manage approved case transitions.
          </p>
        </div>

        <button
          type="button"
          disabled={loading || saving}
          onClick={() =>
            setRefreshKey((value) => value + 1)
          }
          className="rounded-lg border border-slate-700 px-4 py-2 text-sm hover:bg-slate-800 disabled:opacity-50"
        >
          Refresh Investigations
        </button>
      </div>

      <div className="mt-7 grid gap-3 sm:grid-cols-3">
        {[
          ["Investigations Shown", items.length],
          [
            "Open Cases Shown",
            items.filter((item) => item.statusCode === "OPEN").length,
          ],
          [
            "In Progress Shown",
            items.filter(
              (item) => item.statusCode === "IN_PROGRESS"
            ).length,
          ],
        ].map(([title, count]) => (
          <div
            key={String(title)}
            className="rounded-xl border border-slate-700 bg-slate-950/60 p-4"
          >
            <p className="text-xs text-slate-400">{title}</p>
            <p className="mt-2 text-2xl font-bold">
              {loading || error ? "—" : count}
            </p>
          </div>
        ))}
      </div>

      {role === "FRAUD_ANALYST" && (
        <div className="mt-7 rounded-xl border border-cyan-500/20 bg-slate-950/50 p-5">
          <h3 className="font-semibold">
            Open Investigation from Alert
          </h3>

          <p className="mt-2 text-sm text-slate-400">
            Select an eligible IN_REVIEW fraud alert.
            Only one investigation is permitted per alert.
          </p>

          <div className="mt-4 flex flex-wrap gap-3">
            <select
              value={selectedAlertId}
              onChange={(event) =>
                setSelectedAlertId(event.target.value)
              }
              disabled={loading || saving}
              className="min-w-[220px] flex-1 rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm"
            >
              <option value="">Select an eligible alert</option>

              {eligibleAlerts.map((alert) => (
                <option key={alert.alertId} value={alert.alertId}>
                  {alert.severityCode} —{" "}
                  {alert.transactionId.slice(0, 12)}…
                </option>
              ))}
            </select>

            <button
              type="button"
              disabled={
                !selectedAlertId ||
                saving ||
                loading ||
                Boolean(error)
              }
              onClick={() => void createInvestigation()}
              className="rounded-lg bg-cyan-600 px-5 py-2 text-sm font-semibold text-white hover:bg-cyan-500 disabled:opacity-50"
            >
              {saving ? "Saving..." : "Open Investigation"}
            </button>
          </div>

          {!loading && !error && eligibleAlerts.length === 0 && (
            <p className="mt-3 text-xs text-slate-500">
              No eligible IN_REVIEW alerts are currently available.
            </p>
          )}
        </div>
      )}

      <div className="mt-7 flex flex-wrap items-end justify-between gap-4">
        <h3 className="font-semibold">Investigation List</h3>

        <label className="flex flex-col gap-2 text-xs text-slate-400">
          Status
          <select
            value={statusFilter}
            onChange={(event) =>
              setStatusFilter(event.target.value)
            }
            className="rounded-lg border border-slate-700 bg-slate-950 px-4 py-2 text-sm text-white"
          >
            <option value="">All Statuses</option>
            <option value="OPEN">OPEN</option>
            <option value="IN_PROGRESS">IN_PROGRESS</option>
            <option value="CLOSED">CLOSED</option>
          </select>
        </label>
      </div>

      <div className="mt-4 overflow-x-auto rounded-xl border border-slate-800 bg-slate-950/50">
        {loading ? (
          <p className="p-6 text-sm text-slate-400">
            Loading investigations...
          </p>
        ) : error ? (
          <p className="p-6 text-sm text-red-300" role="alert">
            {error}
          </p>
        ) : visibleItems.length === 0 ? (
          <div className="p-10 text-center">
            <p className="font-semibold">
              No matching investigations
            </p>
            <p className="mt-2 text-sm text-slate-400">
              No stored investigations match this view.
            </p>
          </div>
        ) : (
          <table className="w-full min-w-[740px] text-left text-sm">
            <thead className="bg-slate-800/60 text-xs uppercase text-slate-400">
              <tr>
                <th className="p-4">Investigation</th>
                <th className="p-4">Status</th>
                <th className="p-4">Alert Severity</th>
                <th className="p-4">Risk Score</th>
                <th className="p-4">Created</th>
                <th className="p-4">Action</th>
              </tr>
            </thead>
            <tbody>
              {visibleItems.map((item) => (
                <tr
                  key={item.investigationId}
                  className="border-t border-slate-800"
                >
                  <td className="p-4 font-mono text-xs">
                    {item.investigationId.slice(0, 12)}…
                  </td>
                  <td className="p-4">
                    {item.statusCode}
                  </td>
                  <td className="p-4">
                    {item.alertSeverityCode}
                  </td>
                  <td className="p-4 font-semibold">
                    {formatNumber(item.riskScore)} / 100
                  </td>
                  <td className="p-4 text-xs text-slate-400">
                    {formatDate(item.createdAt)}
                  </td>
                  <td className="p-4">
                    <button
                      type="button"
                      disabled={detailsLoading || saving}
                      onClick={() =>
                        void openDetails(item.investigationId)
                      }
                      className="rounded-lg border border-cyan-500/30 px-3 py-2 text-xs text-cyan-300 hover:bg-cyan-500/10 disabled:opacity-50"
                    >
                      View Details
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {message && (
        <p
          role="status"
          className="mt-5 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-sm text-emerald-300"
        >
          {message}
        </p>
      )}

      {detailsLoading && (
        <p className="mt-5 text-sm text-slate-400">
          Loading investigation details...
        </p>
      )}

      {detailsError && (
        <p role="alert" className="mt-5 text-sm text-red-300">
          {detailsError}
        </p>
      )}

      {actionError && (
        <p role="alert" className="mt-5 text-sm text-red-300">
          {actionError}
        </p>
      )}

      {selected && (
        <div className="mt-7 rounded-xl border border-cyan-500/20 bg-slate-950/60 p-5 sm:p-6">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div>
              <p className="text-xs uppercase tracking-widest text-cyan-400">
                Investigation Details
              </p>
              <h3 className="mt-2 text-xl font-bold">
                Investigation Review
              </h3>
            </div>

            <button
              type="button"
              disabled={saving}
              onClick={() => setSelected(null)}
              className="text-sm text-slate-400 hover:text-white"
            >
              Close Details
            </button>
          </div>

          <div className="mt-5 grid gap-4 sm:grid-cols-2">
            <div>
              <p className="text-xs text-slate-500">
                Investigation ID
              </p>
              <p className="mt-1 break-all font-mono text-xs">
                {selected.investigationId}
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">
                Originating Alert ID
              </p>
              <p className="mt-1 break-all font-mono text-xs">
                {selected.originatingAlertId}
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">
                Investigation Status
              </p>
              <p className="mt-1 font-semibold">
                {selected.statusCode}
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">
                Last Updated
              </p>
              <p className="mt-1 text-sm">
                {formatDate(selected.updatedAt)}
              </p>
            </div>
          </div>

          <div className="mt-6 rounded-xl border border-slate-700 bg-slate-900 p-5">
            <h4 className="font-semibold">
              Related Fraud Alert & Transaction
            </h4>
            <p className="mt-3 break-all text-xs text-slate-400">
              Transaction: {selected.alert.transactionId}
            </p>
            <p className="mt-2 text-sm text-slate-300">
              Severity: {selected.alert.severityCode}
            </p>
            <p className="mt-2 text-sm text-slate-300">
              Amount: {formatNumber(selected.alert.amount)}{" "}
              {selected.alert.currencyCode}
            </p>
            <p className="mt-2 text-sm text-slate-300">
              Risk Score:{" "}
              {formatNumber(selected.alert.evaluation.riskScore)}
              {" "}/ 100
            </p>
            <p className="mt-3 whitespace-pre-wrap text-sm text-slate-400">
              {selected.alert.evaluation.riskExplanation}
            </p>

            <div className="mt-4 space-y-2">
              {selected.alert.evaluation.ruleOutcomes.map(
                (rule) => (
                  <div
                    key={rule.ruleCode}
                    className="rounded-lg border border-slate-700 p-3"
                  >
                    <p className="text-sm font-medium">
                      {rule.ruleCode} —{" "}
                      {rule.triggered
                        ? "TRIGGERED"
                        : "NOT TRIGGERED"}
                    </p>
                    <p className="mt-1 text-xs text-slate-400">
                      +{formatNumber(rule.scoreContribution)}
                      {" "}— {rule.explanation}
                    </p>
                  </div>
                )
              )}
            </div>
          </div>

          <div className="mt-7 border-t border-slate-800 pt-5">
            <h4 className="font-semibold">
              Investigation Status
            </h4>

            {nextStatus ? (
              <button
                type="button"
                disabled={saving}
                onClick={() => void updateStatus(nextStatus)}
                className="mt-3 rounded-lg bg-cyan-600 px-5 py-3 text-sm font-semibold hover:bg-cyan-500 disabled:opacity-50"
              >
                {saving
                  ? "Updating..."
                  : nextStatus === "IN_PROGRESS"
                    ? "Move to In Progress"
                    : "Close Investigation"}
              </button>
            ) : (
              <p className="mt-3 text-sm text-slate-400">
                No status transition is permitted for
                your role and this investigation.
              </p>
            )}
          </div>

          <div className="mt-7 border-t border-slate-800 pt-5">
            <h4 className="font-semibold">
              Investigation Notes
            </h4>

            <div className="mt-4 space-y-3">
              {notes.length === 0 ? (
                <p className="text-sm text-slate-400">
                  No investigation notes recorded yet.
                </p>
              ) : (
                notes.map((note) => (
                  <div
                    key={note.noteId}
                    className="rounded-lg border border-slate-700 bg-slate-900 p-4"
                  >
                    <p className="whitespace-pre-wrap text-sm">
                      {note.content}
                    </p>
                    <p className="mt-3 text-xs text-slate-500">
                      {formatDate(note.createdAt)}
                    </p>
                  </div>
                ))
              )}
            </div>

            {canAddNote && (
              <div className="mt-5">
                <label
                  htmlFor="investigation-note-content"
                  className="text-sm text-slate-400"
                >
                  Add Investigation Note
                </label>

                <textarea
                  id="investigation-note-content"
                  value={noteContent}
                  onChange={(event) =>
                    setNoteContent(event.target.value)
                  }
                  rows={4}
                  placeholder="Describe the investigation findings..."
                  className="mt-2 w-full rounded-lg border border-slate-700 bg-slate-950 p-3 text-sm text-white"
                />

                <button
                  type="button"
                  disabled={!noteContent.trim() || saving}
                  onClick={() => void addNote()}
                  className="mt-3 rounded-lg bg-cyan-600 px-5 py-2 text-sm font-semibold hover:bg-cyan-500 disabled:opacity-50"
                >
                  {saving ? "Saving..." : "Save Note"}
                </button>
              </div>
            )}
          </div>

          {role === "SUPERVISOR" && (
            <div className="mt-7 border-t border-slate-800 pt-5">
              <h4 className="font-semibold">
                Decision History
              </h4>
              <p className="mt-2 text-xs text-slate-500">
                Supervisor-only investigation history.
              </p>

              <div className="mt-4 space-y-3">
                {history.length === 0 ? (
                  <p className="text-sm text-slate-400">
                    No decision history recorded.
                  </p>
                ) : (
                  history.map((entry) => (
                    <div
                      key={entry.decisionId}
                      className="rounded-lg border border-slate-700 bg-slate-900 p-4"
                    >
                      <p className="text-sm font-semibold">
                        {entry.decisionType}
                      </p>
                      <p className="mt-2 text-sm text-slate-400">
                        {entry.details || "No additional details."}
                      </p>
                      <p className="mt-2 text-xs text-slate-500">
                        {formatDate(entry.occurredAt)}
                      </p>
                    </div>
                  ))
                )}
              </div>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
