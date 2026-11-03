
import { useEffect, useState } from "react";

type Role = "FRAUD_ANALYST" | "SUPERVISOR";
type AlertStatus = "NEW" | "IN_REVIEW" | "CLOSED";

interface AlertSummary {
  alertId: string;
  evaluationId: string;
  transactionId: string;
  statusCode: AlertStatus;
  severityCode: string;
  createdAt: string;
  riskScore: number;
  riskCategoryCode: string;
}

interface RuleOutcome {
  ruleCode: string;
  triggered: boolean;
  scoreContribution: number;
  explanation: string;
}

interface AlertDetails {
  alertId: string;
  evaluationId: string;
  transactionId: string;
  statusCode: AlertStatus;
  severityCode: string;
  createdAt: string;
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
}

const API = "/api/v1/alerts";

function displayDate(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleString("bs-BA");
}

function displayNumber(value: number) {
  return new Intl.NumberFormat("bs-BA", {
    maximumFractionDigits: 4,
  }).format(value);
}

function severityStyle(value: string) {
  return value === "CRITICAL"
    ? "border-red-500/40 bg-red-500/10 text-red-300"
    : "border-amber-500/40 bg-amber-500/10 text-amber-300";
}

function statusStyle(value: AlertStatus) {
  if (value === "NEW") {
    return "border-blue-500/40 bg-blue-500/10 text-blue-300";
  }
  if (value === "IN_REVIEW") {
    return "border-amber-500/40 bg-amber-500/10 text-amber-300";
  }
  return "border-emerald-500/40 bg-emerald-500/10 text-emerald-300";
}

async function responseError(response: Response) {
  if (response.status === 401) {
    return "Session expired. Please sign in again.";
  }

  if (response.status === 403) {
    return "Access denied or CSRF verification failed.";
  }

  if (response.status === 404) {
    return "The requested alert was not found.";
  }

  const body: { message?: string } = await response
    .json()
    .catch(() => ({}));

  return body.message || `Request failed (${response.status}).`;
}

/*
 * Uses the standard Spring Security SPA CSRF cookie.
 * If the project's existing authentication module uses
 * another CSRF mechanism, reuse that helper here.
 */
function csrfHeaders(): Record<string, string> {
  const cookie = document.cookie
    .split("; ")
    .find((part) => part.startsWith("XSRF-TOKEN="));

  const cookieToken = cookie
    ? decodeURIComponent(
        cookie.substring("XSRF-TOKEN=".length)
      )
    : null;

  const metaToken =
    document.querySelector<HTMLMetaElement>(
      'meta[name="_csrf"]'
    )?.content;

  const token = cookieToken || metaToken;

  if (!token) {
    throw new Error(
      "CSRF token is unavailable. Check the existing authentication CSRF integration."
    );
  }

  const headerName =
    document.querySelector<HTMLMetaElement>(
      'meta[name="_csrf_header"]'
    )?.content ||
    "X-XSRF-TOKEN";

  return { [headerName]: token };
}

export default function FraudAlertWorkspace({
  role,
}: {
  role: Role;
}) {
  const [alerts, setAlerts] = useState<AlertSummary[]>([]);
  const [statusFilter, setStatusFilter] = useState("");
  const [severityFilter, setSeverityFilter] = useState("");
  const [refreshKey, setRefreshKey] = useState(0);

  const [selected, setSelected] =
    useState<AlertDetails | null>(null);

  const [loading, setLoading] = useState(true);
  const [detailsLoading, setDetailsLoading] = useState(false);
  const [saving, setSaving] = useState(false);

  const [error, setError] = useState("");
  const [detailsError, setDetailsError] = useState("");
  const [actionError, setActionError] = useState("");

  useEffect(() => {
    const controller = new AbortController();

    async function loadAlerts() {
      setLoading(true);
      setError("");

      try {
        const params = new URLSearchParams();

        if (statusFilter) {
          params.set("status", statusFilter);
        }

        if (severityFilter) {
          params.set("severity", severityFilter);
        }

        const query = params.toString();
        const url = `${API}/search${query ? `?${query}` : ""}`;

        const response = await fetch(url, {
          credentials: "include",
          cache: "no-store",
          signal: controller.signal,
        });

        if (!response.ok) {
          throw new Error(await responseError(response));
        }

        const data: AlertSummary[] = await response.json();

        if (!Array.isArray(data)) {
          throw new Error("Invalid alert list response.");
        }

        if (!controller.signal.aborted) {
          setAlerts(data);
        }
      } catch (err) {
        if (!controller.signal.aborted) {
          setAlerts([]);
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load alerts."
          );
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    void loadAlerts();
    return () => controller.abort();
  }, [statusFilter, severityFilter, refreshKey]);

  async function openDetails(alertId: string) {
    if (detailsLoading || saving) return;

    setSelected(null);
    setActionError("");
    setDetailsError("");
    setDetailsLoading(true);

    try {
      const response = await fetch(
        `${API}/${encodeURIComponent(alertId)}`,
        {
          credentials: "include",
          cache: "no-store",
        }
      );

      if (!response.ok) {
        throw new Error(await responseError(response));
      }

      const data: AlertDetails = await response.json();
      setSelected(data);
    } catch (err) {
      setDetailsError(
        err instanceof Error
          ? err.message
          : "Unable to load alert details."
      );
    } finally {
      setDetailsLoading(false);
    }
  }

  async function updateStatus(nextStatus: AlertStatus) {
    if (!selected || saving) return;

    setSaving(true);
    setActionError("");

    try {
      const headers = csrfHeaders();

      const response = await fetch(
        `${API}/${encodeURIComponent(selected.alertId)}/status`,
        {
          method: "PATCH",
          credentials: "include",
          headers: {
            "Content-Type": "application/json",
            ...headers,
          },
          body: JSON.stringify({
            statusCode: nextStatus,
          }),
        }
      );

      if (!response.ok) {
        throw new Error(await responseError(response));
      }

      const updated = await response.json();

      if (
        updated.alertId !== selected.alertId ||
        updated.currentStatus !== nextStatus
      ) {
        throw new Error("Unexpected status update response.");
      }

      setSelected(null);
      setRefreshKey((previous) => previous + 1);
    } catch (err) {
      setActionError(
        err instanceof Error
          ? err.message
          : "Unable to update alert status."
      );
    } finally {
      setSaving(false);
    }
  }

  const nextStatus: AlertStatus | null =
    selected?.statusCode === "NEW"
      ? "IN_REVIEW"
      : selected?.statusCode === "IN_REVIEW" &&
          role === "SUPERVISOR"
        ? "CLOSED"
        : null;

  return (
    <section className="mt-10 rounded-2xl border border-slate-800 bg-slate-900 p-6 text-slate-100 sm:p-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
            Fraud Monitoring
          </p>
          <h2 className="mt-2 text-2xl font-bold">
            Fraud Alert Management
          </h2>
          <p className="mt-2 text-sm text-slate-400">
            Review stored fraud alerts, risk assessments,
            and investigation progress.
          </p>
        </div>

        <button
          type="button"
          disabled={loading || saving}
          onClick={() =>
            setRefreshKey((previous) => previous + 1)
          }
          className="rounded-lg border border-slate-700 px-4 py-2 text-sm hover:bg-slate-800 disabled:opacity-50"
        >
          Refresh Alerts
        </button>
      </div>

      <div className="mt-6 grid gap-4 sm:grid-cols-3">
        <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-4">
          <p className="text-xs text-slate-400">
            Alerts Shown
          </p>
          <p className="mt-2 text-2xl font-bold">
            {loading || error ? "—" : alerts.length}
          </p>
        </div>

        <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-4">
          <p className="text-xs text-slate-400">
            Critical Alerts Shown
          </p>
          <p className="mt-2 text-2xl font-bold text-red-300">
            {loading || error
              ? "—"
              : alerts.filter(
                  (a) => a.severityCode === "CRITICAL"
                ).length}
          </p>
        </div>

        <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-4">
          <p className="text-xs text-slate-400">
            Active Reviews Shown
          </p>
          <p className="mt-2 text-2xl font-bold text-amber-300">
            {loading || error
              ? "—"
              : alerts.filter(
                  (a) => a.statusCode === "IN_REVIEW"
                ).length}
          </p>
        </div>
      </div>

      <div className="mt-6 flex flex-wrap gap-4">
        <label className="flex flex-col gap-2 text-sm text-slate-400">
          Alert Status
          <select
            value={statusFilter}
            onChange={(event) =>
              setStatusFilter(event.target.value)
            }
            className="rounded-lg border border-slate-700 bg-slate-950 px-4 py-2 text-slate-100"
          >
            <option value="">All Statuses</option>
            <option value="NEW">NEW</option>
            <option value="IN_REVIEW">IN_REVIEW</option>
            <option value="CLOSED">CLOSED</option>
          </select>
        </label>

        <label className="flex flex-col gap-2 text-sm text-slate-400">
          Severity
          <select
            value={severityFilter}
            onChange={(event) =>
              setSeverityFilter(event.target.value)
            }
            className="rounded-lg border border-slate-700 bg-slate-950 px-4 py-2 text-slate-100"
          >
            <option value="">All Severities</option>
            <option value="ELEVATED">ELEVATED</option>
            <option value="CRITICAL">CRITICAL</option>
          </select>
        </label>
      </div>

      <div className="mt-6 overflow-x-auto rounded-xl border border-slate-800">
        {loading ? (
          <p className="p-6 text-sm text-slate-400">
            Loading alerts...
          </p>
        ) : error ? (
          <p role="alert" className="p-6 text-red-300">
            {error}
          </p>
        ) : alerts.length === 0 ? (
          <div className="p-10 text-center">
            <p className="font-semibold">
              No matching fraud alerts
            </p>
            <p className="mt-2 text-sm text-slate-400">
              No stored alerts match the selected filters.
            </p>
          </div>
        ) : (
          <table className="w-full min-w-[780px] text-left text-sm">
            <thead className="bg-slate-800/60 text-xs uppercase text-slate-400">
              <tr>
                <th className="p-4">Transaction</th>
                <th className="p-4">Severity</th>
                <th className="p-4">Status</th>
                <th className="p-4">Risk Score</th>
                <th className="p-4">Created</th>
                <th className="p-4">Action</th>
              </tr>
            </thead>

            <tbody>
              {alerts.map((alert) => (
                <tr
                  key={alert.alertId}
                  className="border-t border-slate-800 hover:bg-slate-800/40"
                >
                  <td
                    title={alert.transactionId}
                    className="p-4 font-mono text-xs"
                  >
                    {alert.transactionId.slice(0, 12)}…
                  </td>

                  <td className="p-4">
                    <span
                      className={`rounded-lg border px-3 py-1 text-xs ${severityStyle(alert.severityCode)}`}
                    >
                      {alert.severityCode}
                    </span>
                  </td>

                  <td className="p-4">
                    <span
                      className={`rounded-lg border px-3 py-1 text-xs ${statusStyle(alert.statusCode)}`}
                    >
                      {alert.statusCode}
                    </span>
                  </td>

                  <td className="p-4 font-semibold">
                    {displayNumber(alert.riskScore)} / 100
                  </td>

                  <td className="p-4 text-xs text-slate-400">
                    {displayDate(alert.createdAt)}
                  </td>

                  <td className="p-4">
                    <button
                      type="button"
                      disabled={detailsLoading || saving}
                      onClick={() =>
                        void openDetails(alert.alertId)
                      }
                      className="rounded-lg border border-cyan-500/40 px-3 py-2 text-xs text-cyan-300 hover:bg-cyan-500/10 disabled:opacity-50"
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

      {detailsLoading && (
        <p className="mt-5 text-sm text-slate-400">
          Loading alert details...
        </p>
      )}

      {detailsError && (
        <p role="alert" className="mt-5 text-sm text-red-300">
          {detailsError}
        </p>
      )}

      {selected && (
        <div className="mt-7 rounded-xl border border-cyan-500/20 bg-slate-950/60 p-6">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div>
              <p className="text-xs uppercase tracking-widest text-cyan-400">
                Alert Details
              </p>
              <h3 className="mt-2 text-xl font-bold">
                Fraud Alert Review
              </h3>
            </div>

            <button
              type="button"
              onClick={() => setSelected(null)}
              disabled={saving}
              className="text-sm text-slate-400 hover:text-white"
            >
              Close Details
            </button>
          </div>

          <div className="mt-5 grid gap-4 sm:grid-cols-2">
            <div>
              <p className="text-xs text-slate-500">
                Alert ID
              </p>
              <p className="mt-1 break-all font-mono text-xs">
                {selected.alertId}
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">
                Transaction ID
              </p>
              <p className="mt-1 break-all font-mono text-xs">
                {selected.transactionId}
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">
                Source Account
              </p>
              <p className="mt-1 break-all text-sm">
                {selected.sourceAccountIdentifier}
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">
                Destination Account
              </p>
              <p className="mt-1 break-all text-sm">
                {selected.destinationAccountIdentifier}
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">
                Amount
              </p>
              <p className="mt-1 font-semibold">
                {displayNumber(selected.amount)}{" "}
                {selected.currencyCode}
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">
                Transaction Time
              </p>
              <p className="mt-1 text-sm">
                {displayDate(selected.transactionTimestamp)}
              </p>
            </div>
          </div>

          <div className="mt-6 rounded-xl border border-slate-700 bg-slate-900 p-5">
            <p className="text-xs text-slate-400">
              Recorded Risk Assessment
            </p>
            <p className="mt-2 text-3xl font-bold">
              {displayNumber(selected.evaluation.riskScore)}
              <span className="text-base text-slate-500">
                {" "}/ 100
              </span>
            </p>
            <p className="mt-2 text-sm text-slate-300">
              Risk category:{" "}
              <strong>
                {selected.evaluation.riskCategoryCode}
              </strong>
            </p>
            <p className="mt-3 whitespace-pre-wrap text-sm text-slate-400">
              {selected.evaluation.riskExplanation}
            </p>
          </div>

          <h4 className="mt-7 font-semibold">
            Fraud Rule Outcomes
          </h4>

          <div className="mt-3 space-y-3">
            {selected.evaluation.ruleOutcomes.map((rule) => (
              <div
                key={rule.ruleCode}
                className="rounded-lg border border-slate-700 p-4"
              >
                <div className="flex flex-wrap justify-between gap-3">
                  <strong className="text-sm">
                    {rule.ruleCode}
                  </strong>
                  <span
                    className={
                      rule.triggered
                        ? "text-sm text-amber-300"
                        : "text-sm text-emerald-300"
                    }
                  >
                    {rule.triggered
                      ? "TRIGGERED"
                      : "NOT TRIGGERED"}
                  </span>
                </div>
                <p className="mt-2 text-sm text-slate-300">
                  Contribution: +
                  {displayNumber(rule.scoreContribution)}
                </p>
                <p className="mt-2 text-sm text-slate-400">
                  {rule.explanation}
                </p>
              </div>
            ))}
          </div>

          <div className="mt-6 border-t border-slate-800 pt-5">
            <p className="text-sm text-slate-400">
              Current Status:{" "}
              <strong className="text-slate-100">
                {selected.statusCode}
              </strong>
            </p>

            {nextStatus && (
              <button
                type="button"
                disabled={saving}
                onClick={() => void updateStatus(nextStatus)}
                className="mt-4 rounded-lg bg-cyan-600 px-5 py-3 text-sm font-semibold text-white hover:bg-cyan-500 disabled:opacity-50"
              >
                {saving
                  ? "Updating..."
                  : nextStatus === "IN_REVIEW"
                    ? "Move to In Review"
                    : "Close Alert"}
              </button>
            )}

            {!nextStatus && (
              <p className="mt-3 text-xs text-slate-500">
                No further status transitions are permitted
                for your role and this alert.
              </p>
            )}

            {actionError && (
              <p
                role="alert"
                className="mt-4 text-sm text-red-300"
              >
                {actionError}
              </p>
            )}
          </div>
        </div>
      )}
    </section>
  );
}
