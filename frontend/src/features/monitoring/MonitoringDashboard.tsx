
import { useEffect, useState } from "react";

type Role = "FRAUD_ANALYST" | "SUPERVISOR";

interface Summary {
  totalTransactions: number;
  completedEvaluations: number;
  totalAlerts: number;
  activeInvestigations: number;
}

interface RiskDistribution {
  low: number;
  medium: number;
  high: number;
}

interface SeverityDistribution {
  elevated: number;
  critical: number;
}

interface DailyTrend {
  dayUtc: string;
  transactionCount: number;
  alertCount: number;
}

interface SuspiciousTransaction {
  transactionId: string;
  transactionTimestamp: string;
  amount: number;
  currencyCode: string;
  riskScore: number;
  riskCategoryCode: string;
}

interface DashboardData {
  summary: Summary;
  risk: RiskDistribution;
  severity: SeverityDistribution;
  trends: DailyTrend[];
  suspicious: SuspiciousTransaction[];
}

const API = "/api/v1/monitoring";

function formatNumber(value: number): string {
  return new Intl.NumberFormat("bs-BA", {
    maximumFractionDigits: 4,
  }).format(value);
}

function formatDay(value: string): string {
  return new Date(`${value}T00:00:00Z`).toLocaleDateString(
    "bs-BA",
    {
      day: "2-digit",
      month: "short",
      timeZone: "UTC",
    }
  );
}

function formatDateTime(value: string): string {
  return new Date(value).toLocaleString("bs-BA");
}

async function loadJson<T>(
  path: string,
  signal: AbortSignal
): Promise<T> {
  const response = await fetch(`${API}${path}`, {
    credentials: "include",
    cache: "no-store",
    signal,
  });

  if (!response.ok) {
    const body: { message?: string } = await response
      .json()
      .catch(() => ({}));

    const fallback =
      response.status === 401
        ? "Session expired. Please sign in again."
        : response.status === 403
          ? "You do not have permission to view monitoring data."
          : `Monitoring request failed (HTTP ${response.status}).`;

    throw new Error(body.message || fallback);
  }

  return response.json() as Promise<T>;
}

function MetricCard({
  title,
  value,
  description,
}: {
  title: string;
  value: number;
  description: string;
}) {
  return (
    <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-5">
      <p className="text-sm text-slate-400">{title}</p>

      <p className="mt-3 text-3xl font-bold text-white">
        {formatNumber(value)}
      </p>

      <p className="mt-2 text-xs text-slate-500">
        {description}
      </p>
    </div>
  );
}

function DistributionCard({
  title,
  rows,
}: {
  title: string;
  rows: {
    label: string;
    value: number;
    color: string;
  }[];
}) {
  const total = rows.reduce(
    (sum, row) => sum + row.value,
    0
  );

  return (
    <div className="rounded-xl border border-slate-700 bg-slate-950/50 p-6">
      <h3 className="text-lg font-semibold text-white">
        {title}
      </h3>

      <p className="mt-2 text-xs text-slate-400">
        {formatNumber(total)} stored records
      </p>

      <div className="mt-6 space-y-5">
        {rows.map((row) => {
          const percentage =
            total > 0 ? (row.value / total) * 100 : 0;

          return (
            <div key={row.label}>
              <div className="flex items-center justify-between gap-3 text-sm">
                <span className="text-slate-300">
                  {row.label}
                </span>

                <span className="font-semibold text-white">
                  {formatNumber(row.value)}
                  <span className="ml-2 text-xs font-normal text-slate-500">
                    {percentage.toFixed(1)}%
                  </span>
                </span>
              </div>

              <div className="mt-2 h-3 overflow-hidden rounded-full bg-slate-800">
                <div
                  className={`h-full rounded-full ${row.color}`}
                  style={{
                    width: `${percentage}%`,
                  }}
                />
              </div>
            </div>
          );
        })}
      </div>

      {total === 0 && (
        <p className="mt-5 text-xs text-slate-500">
          No recorded data available for this distribution.
        </p>
      )}
    </div>
  );
}

export default function MonitoringDashboard({
  role,
}: {
  role: Role;
}) {
  const [data, setData] =
    useState<DashboardData | null>(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [refreshKey, setRefreshKey] = useState(0);

  useEffect(() => {
    const controller = new AbortController();

    async function loadDashboard() {
      setLoading(true);
      setError("");

      try {
        const [
          summary,
          risk,
          severity,
          trends,
          suspicious,
        ] = await Promise.all([
          loadJson<Summary>(
            "/summary",
            controller.signal
          ),
          loadJson<RiskDistribution>(
            "/risk-distribution",
            controller.signal
          ),
          loadJson<SeverityDistribution>(
            "/severity-distribution",
            controller.signal
          ),
          loadJson<DailyTrend[]>(
            "/trends",
            controller.signal
          ),
          role === "FRAUD_ANALYST"
            ? loadJson<SuspiciousTransaction[]>(
                "/recent-suspicious",
                controller.signal
              )
            : Promise.resolve([] as SuspiciousTransaction[]),
        ]);

        if (!controller.signal.aborted) {
          setData({
            summary,
            risk,
            severity,
            trends,
            suspicious,
          });
        }
      } catch (err) {
        if (!controller.signal.aborted) {
          setData(null);
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load monitoring dashboard."
          );
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    void loadDashboard();

    return () => controller.abort();
  }, [role, refreshKey]);

  const trendMaximum = Math.max(
    1,
    ...(data?.trends.flatMap((item) => [
      item.transactionCount,
      item.alertCount,
    ]) ?? [])
  );

  return (
    <section className="mt-10 rounded-2xl border border-slate-800 bg-slate-900 p-6 text-slate-100 sm:p-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
            Monitoring & Analytics
          </p>

          <h2 className="mt-3 text-2xl font-bold text-white">
            Monitoring Dashboard
          </h2>

          <p className="mt-2 text-sm text-slate-400">
            Real-time on-request summaries of stored
            synthetic transaction and fraud monitoring data.
          </p>
        </div>

        <button
          type="button"
          disabled={loading}
          onClick={() =>
            setRefreshKey((previous) => previous + 1)
          }
          className="rounded-lg border border-slate-700 px-4 py-2 text-sm hover:bg-slate-800 disabled:opacity-50"
        >
          {loading ? "Loading..." : "Refresh Dashboard"}
        </button>
      </div>

      {loading && (
        <p className="mt-8 text-sm text-slate-400" role="status">
          Loading monitoring metrics...
        </p>
      )}

      {!loading && error && (
        <div
          role="alert"
          className="mt-8 rounded-xl border border-red-500/30 bg-red-500/10 p-5 text-sm text-red-300"
        >
          {error}
        </div>
      )}

      {!loading && !error && data && (
        <>
          <div className="mt-8 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <MetricCard
              title="Total Transactions"
              value={data.summary.totalTransactions}
              description="Stored synthetic transactions"
            />

            <MetricCard
              title="Completed Evaluations"
              value={data.summary.completedEvaluations}
              description="Persisted fraud evaluations"
            />

            <MetricCard
              title="Total Fraud Alerts"
              value={data.summary.totalAlerts}
              description="All alert lifecycle statuses"
            />

            <MetricCard
              title="Active Investigations"
              value={data.summary.activeInvestigations}
              description="OPEN and IN_PROGRESS cases"
            />
          </div>

          <div className="mt-7 grid gap-5 xl:grid-cols-2">
            <DistributionCard
              title="Risk Distribution"
              rows={[
                {
                  label: "LOW",
                  value: data.risk.low,
                  color: "bg-emerald-500",
                },
                {
                  label: "MEDIUM",
                  value: data.risk.medium,
                  color: "bg-amber-500",
                },
                {
                  label: "HIGH",
                  value: data.risk.high,
                  color: "bg-red-500",
                },
              ]}
            />

            <DistributionCard
              title="Alert Severity Distribution"
              rows={[
                {
                  label: "ELEVATED",
                  value: data.severity.elevated,
                  color: "bg-amber-500",
                },
                {
                  label: "CRITICAL",
                  value: data.severity.critical,
                  color: "bg-red-500",
                },
              ]}
            />
          </div>

          <div className="mt-7 rounded-xl border border-slate-700 bg-slate-950/50 p-6">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <h3 className="text-lg font-semibold text-white">
                  Monitoring Trends
                </h3>
                <p className="mt-2 text-sm text-slate-400">
                  Transaction and alert counts across
                  the last 7 UTC calendar days.
                </p>
              </div>

              <div className="flex flex-wrap gap-4 text-xs text-slate-300">
                <span>
                  <span className="mr-2 inline-block h-3 w-3 rounded-sm bg-cyan-500" />
                  Transactions
                </span>
                <span>
                  <span className="mr-2 inline-block h-3 w-3 rounded-sm bg-amber-500" />
                  Alerts
                </span>
              </div>
            </div>

            <div className="mt-8 grid grid-cols-7 gap-2 sm:gap-4">
              {data.trends.map((item) => (
                <div
                  key={item.dayUtc}
                  className="flex min-w-0 flex-col items-center"
                >
                  <div className="flex h-44 w-full max-w-20 items-end justify-center gap-1 border-b border-slate-700 pb-1">
                    <div
                      title={`${item.transactionCount} transactions`}
                      className="w-2/5 rounded-t bg-cyan-500"
                      style={{
                        height: `${
                          (item.transactionCount /
                            trendMaximum) *
                          100
                        }%`,
                      }}
                    />

                    <div
                      title={`${item.alertCount} alerts`}
                      className="w-2/5 rounded-t bg-amber-500"
                      style={{
                        height: `${
                          (item.alertCount /
                            trendMaximum) *
                          100
                        }%`,
                      }}
                    />
                  </div>

                  <p className="mt-3 text-center text-[10px] text-slate-400 sm:text-xs">
                    {formatDay(item.dayUtc)}
                  </p>

                  <p className="mt-1 text-center text-[10px] text-slate-500">
                    {item.transactionCount} /{" "}
                    {item.alertCount}
                  </p>
                </div>
              ))}
            </div>

            <p className="mt-5 text-xs text-slate-500">
              Daily values represent stored records, not
              predicted transaction or fraud activity.
            </p>
          </div>

          {role === "FRAUD_ANALYST" && (
            <div className="mt-7 rounded-xl border border-slate-700 bg-slate-950/50 p-6">
              <h3 className="text-lg font-semibold text-white">
                Recent Suspicious Transactions
              </h3>

              <p className="mt-2 text-sm text-slate-400">
                Up to 10 recent evaluated transactions
                with risk scores of 50 or higher.
              </p>

              {data.suspicious.length === 0 ? (
                <p className="mt-6 text-sm text-slate-400">
                  No recent qualifying transactions.
                </p>
              ) : (
                <div className="mt-6 overflow-x-auto">
                  <table className="w-full min-w-[620px] text-left text-sm">
                    <thead className="border-b border-slate-700 text-xs uppercase text-slate-400">
                      <tr>
                        <th className="p-3">Transaction</th>
                        <th className="p-3">Amount</th>
                        <th className="p-3">Risk Score</th>
                        <th className="p-3">Category</th>
                        <th className="p-3">Time</th>
                      </tr>
                    </thead>

                    <tbody>
                      {data.suspicious.map((item) => (
                        <tr
                          key={item.transactionId}
                          className="border-b border-slate-800"
                        >
                          <td className="p-3 font-mono text-xs">
                            <span title={item.transactionId}>
                              {item.transactionId.slice(0, 12)}…
                            </span>
                          </td>

                          <td className="p-3">
                            {formatNumber(item.amount)}{" "}
                            {item.currencyCode}
                          </td>

                          <td className="p-3 font-semibold">
                            {formatNumber(item.riskScore)}
                          </td>

                          <td className="p-3 text-amber-300">
                            {item.riskCategoryCode}
                          </td>

                          <td className="p-3 text-xs text-slate-400">
                            {formatDateTime(
                              item.transactionTimestamp
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}

          <p className="mt-7 text-xs leading-5 text-slate-500">
            FinGuard Enterprise processes synthetic
            financial records only. Risk scores and alert
            severities are monitoring indicators, not
            confirmed cases of fraud.
          </p>
        </>
      )}
    </section>
  );
}
