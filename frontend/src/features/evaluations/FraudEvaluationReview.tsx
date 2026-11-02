
import { useEffect, useState } from "react";

interface EvaluationSummary {
  evaluationId: string;
  transactionId: string;
  evaluatedAt: string;
  riskScore: number;
  riskCategoryCode: string;
  riskExplanation: string;
}

interface RuleOutcome {
  ruleCode: string;
  triggered: boolean;
  scoreContribution: number;
  explanation: string;
}

interface EvaluationDetails extends EvaluationSummary {
  ruleOutcomes: RuleOutcome[];
}

const API_URL = "/api/v1/evaluations";

const RULE_NAMES: Record<string, string> = {
  HIGH_AMOUNT_BAM: "High Transaction Amount",
  SOURCE_VELOCITY_60M: "Source Account Velocity",
  OFF_HOURS_UTC: "Off-Hours Transaction",
};

function formatDate(value: string): string {
  const date = new Date(value);

  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleString("bs-BA", {
        dateStyle: "medium",
        timeStyle: "medium",
      });
}

function formatScore(value: number): string {
  return new Intl.NumberFormat("bs-BA", {
    maximumFractionDigits: 4,
  }).format(value);
}

function riskColor(category: string): string {
  switch (category) {
    case "HIGH":
      return "border-red-500/30 bg-red-500/10 text-red-300";
    case "MEDIUM":
      return "border-amber-500/30 bg-amber-500/10 text-amber-300";
    case "LOW":
      return "border-emerald-500/30 bg-emerald-500/10 text-emerald-300";
    default:
      return "border-slate-600 bg-slate-800 text-slate-300";
  }
}

async function errorMessage(
  response: Response,
  fallback: string
): Promise<string> {
  if (response.status === 401) {
    return "Your session has expired. Please sign in again.";
  }

  if (response.status === 403) {
    return "Fraud Analyst permission is required.";
  }

  if (response.status === 404) {
    return "The requested evaluation was not found.";
  }

  const body: { message?: string } = await response
    .json()
    .catch(() => ({}));

  return body.message || `${fallback} (HTTP ${response.status})`;
}

export default function FraudEvaluationReview() {
  const [evaluations, setEvaluations] =
    useState<EvaluationSummary[]>([]);

  const [selected, setSelected] =
    useState<EvaluationDetails | null>(null);

  const [loading, setLoading] = useState(true);
  const [detailsLoading, setDetailsLoading] = useState(false);

  const [error, setError] = useState("");
  const [detailsError, setDetailsError] = useState("");

  const [refreshKey, setRefreshKey] = useState(0);

  useEffect(() => {
    const controller = new AbortController();

    async function loadEvaluations() {
      setLoading(true);
      setError("");

      try {
        const response = await fetch(API_URL, {
          credentials: "include",
          cache: "no-store",
          signal: controller.signal,
        });

        if (!response.ok) {
          throw new Error(
            await errorMessage(
              response,
              "Unable to load fraud evaluations"
            )
          );
        }

        const data: EvaluationSummary[] =
          await response.json();

        if (!Array.isArray(data)) {
          throw new Error("Unexpected evaluation response.");
        }

        if (!controller.signal.aborted) {
          setEvaluations(data);
        }
      } catch (err) {
        if (!controller.signal.aborted) {
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load fraud evaluations."
          );
          setEvaluations([]);
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    void loadEvaluations();

    return () => controller.abort();
  }, [refreshKey]);

  async function openDetails(evaluationId: string) {
    if (detailsLoading) return;

    setSelected(null);
    setDetailsError("");
    setDetailsLoading(true);

    try {
      const response = await fetch(
        `${API_URL}/${encodeURIComponent(evaluationId)}`,
        {
          credentials: "include",
          cache: "no-store",
        }
      );

      if (!response.ok) {
        throw new Error(
          await errorMessage(
            response,
            "Unable to load evaluation details"
          )
        );
      }

      const data: EvaluationDetails = await response.json();
      setSelected(data);
    } catch (err) {
      setDetailsError(
        err instanceof Error
          ? err.message
          : "Unable to load evaluation details."
      );
    } finally {
      setDetailsLoading(false);
    }
  }

  function refresh() {
    if (loading || detailsLoading) return;

    setSelected(null);
    setDetailsError("");
    setRefreshKey((current) => current + 1);
  }

  return (
    <section className="mt-10 rounded-2xl border border-slate-800 bg-slate-900 p-6 sm:p-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
            Fraud Monitoring
          </p>

          <h3 className="mt-3 text-2xl font-bold text-white">
            Fraud Evaluation Results
          </h3>

          <p className="mt-2 max-w-2xl text-sm text-slate-400">
            Review completed transaction evaluations, risk
            scores, classifications, and deterministic
            fraud rule outcomes.
          </p>
        </div>

        <button
          type="button"
          disabled={loading || detailsLoading}
          onClick={refresh}
          className="rounded-lg border border-slate-700 px-4 py-2 text-sm text-slate-300 transition hover:bg-slate-800 disabled:opacity-50"
        >
          Refresh Results
        </button>
      </div>

      <div className="mt-7 grid gap-3 sm:grid-cols-3">
        <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-4">
          <p className="text-xs text-slate-400">
            Completed Evaluations Shown
          </p>
          <p className="mt-2 text-2xl font-semibold text-white">
            {loading || error ? "—" : evaluations.length}
          </p>
        </div>

        <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-4">
          <p className="text-xs text-slate-400">
            Risk Model
          </p>
          <p className="mt-2 text-lg font-semibold text-cyan-300">
            3 Deterministic Rules
          </p>
        </div>

        <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-4">
          <p className="text-xs text-slate-400">
            Maximum Risk Score
          </p>
          <p className="mt-2 text-2xl font-semibold text-white">
            100
          </p>
        </div>
      </div>

      <div className="mt-7 overflow-x-auto rounded-xl border border-slate-800 bg-slate-950/50">
        {loading ? (
          <p className="p-6 text-sm text-slate-400" role="status">
            Loading completed evaluations...
          </p>
        ) : error ? (
          <p className="p-6 text-sm text-red-300" role="alert">
            {error}
          </p>
        ) : evaluations.length === 0 ? (
          <div className="px-6 py-12 text-center">
            <p className="text-lg font-semibold text-slate-200">
              No completed evaluations yet
            </p>
            <p className="mx-auto mt-3 max-w-lg text-sm leading-6 text-slate-400">
              No completed fraud evaluations are currently
              stored in PostgreSQL. The evaluation workflow
              is not automatically running at this stage.
            </p>
          </div>
        ) : (
          <table className="w-full min-w-[760px] text-left text-sm">
            <thead className="border-b border-slate-800 bg-slate-800/50 text-xs uppercase text-slate-400">
              <tr>
                <th className="px-5 py-4">Transaction</th>
                <th className="px-5 py-4">Risk Score</th>
                <th className="px-5 py-4">Category</th>
                <th className="px-5 py-4">Evaluated At</th>
                <th className="px-5 py-4">Action</th>
              </tr>
            </thead>

            <tbody>
              {evaluations.map((item) => (
                <tr
                  key={item.evaluationId}
                  className="border-b border-slate-800/70 hover:bg-slate-800/40"
                >
                  <td className="px-5 py-4 font-mono text-xs text-slate-300">
                    <span title={item.transactionId}>
                      {item.transactionId.slice(0, 12)}…
                    </span>
                  </td>

                  <td className="px-5 py-4 font-semibold text-white">
                    {formatScore(item.riskScore)} / 100
                  </td>

                  <td className="px-5 py-4">
                    <span
                      className={`inline-block rounded-lg border px-3 py-1 text-xs font-semibold ${riskColor(
                        item.riskCategoryCode
                      )}`}
                    >
                      {item.riskCategoryCode}
                    </span>
                  </td>

                  <td className="px-5 py-4 text-slate-400">
                    {formatDate(item.evaluatedAt)}
                  </td>

                  <td className="px-5 py-4">
                    <button
                      type="button"
                      disabled={detailsLoading}
                      onClick={() =>
                        void openDetails(item.evaluationId)
                      }
                      className="rounded-lg border border-cyan-500/30 px-3 py-2 text-xs text-cyan-300 hover:bg-cyan-500/10 disabled:opacity-50"
                    >
                      View Evaluation
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {detailsLoading && (
        <p className="mt-5 text-sm text-slate-400" role="status">
          Loading evaluation details...
        </p>
      )}

      {detailsError && (
        <p
          role="alert"
          className="mt-5 rounded-lg border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-300"
        >
          {detailsError}
        </p>
      )}

      {selected && (
        <div className="mt-7 rounded-xl border border-cyan-500/20 bg-slate-950/60 p-5 sm:p-6">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <p className="text-xs uppercase tracking-wider text-cyan-400">
                Stored Evaluation Details
              </p>

              <h4 className="mt-2 text-xl font-semibold text-white">
                Risk Assessment
              </h4>
            </div>

            <button
              type="button"
              onClick={() => setSelected(null)}
              className="text-sm text-slate-400 hover:text-white"
            >
              Close
            </button>
          </div>

          <div className="mt-6 grid gap-4 sm:grid-cols-2">
            <div>
              <p className="text-xs text-slate-500">
                Transaction ID
              </p>
              <p className="mt-2 break-all font-mono text-xs text-slate-200">
                {selected.transactionId}
              </p>
            </div>

            <div>
              <p className="text-xs text-slate-500">
                Evaluation ID
              </p>
              <p className="mt-2 break-all font-mono text-xs text-slate-200">
                {selected.evaluationId}
              </p>
            </div>
          </div>

          <div className="mt-6 flex flex-wrap items-center gap-4 rounded-xl border border-slate-700 bg-slate-900 p-5">
            <div>
              <p className="text-xs text-slate-400">
                Risk Score
              </p>
              <p className="mt-2 text-3xl font-bold text-white">
                {formatScore(selected.riskScore)}
                <span className="text-lg text-slate-500">
                  {" "}/ 100
                </span>
              </p>
            </div>

            <span
              className={`rounded-lg border px-3 py-2 text-sm font-semibold ${riskColor(
                selected.riskCategoryCode
              )}`}
            >
              {selected.riskCategoryCode}
            </span>
          </div>

          <div className="mt-6">
            <h5 className="font-semibold text-white">
              Risk Explanation
            </h5>

            <p className="mt-3 whitespace-pre-wrap text-sm leading-6 text-slate-300">
              {selected.riskExplanation}
            </p>
          </div>

          <div className="mt-7">
            <h5 className="font-semibold text-white">
              Fraud Rule Outcomes
            </h5>

            <div className="mt-4 space-y-3">
              {selected.ruleOutcomes.map((rule) => (
                <div
                  key={rule.ruleCode}
                  className="rounded-xl border border-slate-700 bg-slate-900 p-5"
                >
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <p className="font-medium text-slate-100">
                        {RULE_NAMES[rule.ruleCode] ||
                          rule.ruleCode}
                      </p>

                      <p className="mt-1 font-mono text-xs text-slate-500">
                        {rule.ruleCode}
                      </p>
                    </div>

                    <span
                      className={
                        rule.triggered
                          ? "text-sm font-semibold text-amber-300"
                          : "text-sm font-medium text-emerald-300"
                      }
                    >
                      {rule.triggered
                        ? "TRIGGERED"
                        : "NOT TRIGGERED"}
                    </span>
                  </div>

                  <p className="mt-4 text-sm text-slate-300">
                    Score Contribution:{" "}
                    <span className="font-semibold text-white">
                      +{formatScore(rule.scoreContribution)}
                    </span>
                  </p>

                  <p className="mt-3 text-sm leading-6 text-slate-400">
                    {rule.explanation}
                  </p>
                </div>
              ))}
            </div>
          </div>

          <p className="mt-6 text-xs text-slate-500">
            Risk scores are deterministic indicators,
            not verified probabilities of fraud.
          </p>
        </div>
      )}
    </section>
  );
}
