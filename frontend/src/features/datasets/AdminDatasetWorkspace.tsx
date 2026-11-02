
import { useState } from "react";
import type { FormEvent } from "react";

interface PopulationResult {
  seed: number;
  createdCount: number;
  startTimestamp: string;
  firstTransactionId: string;
}

interface ApiError {
  code?: string;
  message?: string;
}

interface CsrfResponse {
  token: string;
  headerName: string;
}

const API_URL = "/api/v1";

export default function AdminDatasetWorkspace() {
  const [count, setCount] = useState(20);
  const [seed, setSeed] = useState("42");

  const [startTimestamp, setStartTimestamp] =
    useState(() => new Date().toISOString());

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [result, setResult] =
    useState<PopulationResult | null>(null);

  function refreshTimestamp() {
    setStartTimestamp(new Date().toISOString());
    setResult(null);
    setError("");
  }

  async function handleGenerate(
    event: FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    if (busy) return;

    setError("");
    setResult(null);

    const seedText = seed.trim();
    const parsedSeed = Number(seedText);

    if (
      !/^-?\d+$/.test(seedText) ||
      !Number.isSafeInteger(parsedSeed)
    ) {
      setError("Seed must be a valid whole number.");
      return;
    }

    setBusy(true);

    try {
      const csrfResponse = await fetch(
        `${API_URL}/auth/csrf`,
        {
          credentials: "include",
          cache: "no-store",
        }
      );

      if (!csrfResponse.ok) {
        throw new Error("Unable to obtain CSRF token.");
      }

      const csrf: CsrfResponse =
        await csrfResponse.json();

      const response = await fetch(
        `${API_URL}/datasets/populate`,
        {
          method: "POST",
          credentials: "include",
          headers: {
            "Content-Type": "application/json",
            [csrf.headerName]: csrf.token,
          },
          body: JSON.stringify({
            seed: parsedSeed,
            count,
            startTimestamp,
          }),
        }
      );

      if (!response.ok) {
        const details: ApiError = await response
          .json()
          .catch(() => ({}));

        if (response.status === 409) {
          throw new Error(
            "This dataset overlaps existing records. Use a different seed."
          );
        }

        if (response.status === 403) {
          throw new Error(
            "Administrator permission is required."
          );
        }

        if (response.status === 401) {
          throw new Error(
            "Your session has expired. Please sign in again."
          );
        }

        throw new Error(
          details.message ||
          `Dataset generation failed (HTTP ${response.status}).`
        );
      }

      const data: PopulationResult =
        await response.json();

      setResult(data);

    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to generate dataset."
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="mt-10 rounded-2xl border border-slate-800 bg-slate-900 p-6 sm:p-8">
      <div className="mb-7">
        <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
          Administrator Tools
        </p>

        <h3 className="mt-3 text-2xl font-bold">
          Synthetic Dataset Generator
        </h3>

        <p className="mt-2 text-sm text-slate-400">
          Generate reproducible synthetic transactions
          and store them in PostgreSQL.
        </p>
      </div>

      <form onSubmit={handleGenerate}>
        <div>
          <p className="mb-3 text-sm font-medium text-slate-300">
            Number of Transactions
          </p>

          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            {[10, 20, 50, 100].map((value) => (
              <button
                key={value}
                type="button"
                aria-pressed={count === value}
                onClick={() => setCount(value)}
                className={`rounded-xl border px-4 py-4 font-semibold transition ${
                  count === value
                    ? "border-cyan-500 bg-cyan-500/10 text-cyan-300"
                    : "border-slate-700 bg-slate-950 text-slate-400 hover:border-slate-500"
                }`}
              >
                {value}
              </button>
            ))}
          </div>
        </div>

        <div className="mt-6">
          <label
            htmlFor="dataset-seed"
            className="text-sm font-medium text-slate-300"
          >
            Generation Seed
          </label>

          <input
            id="dataset-seed"
            type="text"
            inputMode="numeric"
            required
            value={seed}
            onChange={(e) => setSeed(e.target.value)}
            className="mt-2 w-full rounded-lg border border-slate-700 bg-slate-950 px-4 py-3 text-sm text-white outline-none focus:border-cyan-500"
          />

          <p className="mt-2 text-xs text-slate-500">
            The same seed produces the same generated
            values. Use a new seed for another dataset.
          </p>
        </div>

        <div className="mt-6 rounded-xl border border-slate-700 bg-slate-950/60 p-5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <p className="text-sm font-medium text-white">
                Dataset Start Time
              </p>

              <p className="mt-2 text-sm text-cyan-300">
                {new Date(startTimestamp).toLocaleString(
                  "bs-BA",
                  {
                    dateStyle: "medium",
                    timeStyle: "medium",
                  }
                )}
              </p>
            </div>

            <button
              type="button"
              onClick={refreshTimestamp}
              className="rounded-lg border border-slate-700 px-4 py-2 text-sm text-slate-300 hover:bg-slate-800"
            >
              Use Current Time
            </button>
          </div>

          <p className="mt-3 text-xs text-slate-500">
            This timestamp remains fixed until you
            select a new one, allowing reproducible
            generation with the same inputs.
          </p>
        </div>

        <div className="mt-6 rounded-xl border border-cyan-500/20 bg-cyan-500/5 p-5">
          <p className="font-semibold text-cyan-300">
            Ready to generate {count} transactions
          </p>

          <p className="mt-2 text-sm text-slate-400">
            All records are validated before
            persistence. The batch is committed
            atomically.
          </p>
        </div>

        {error && (
          <div
            role="alert"
            className="mt-6 rounded-lg border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-300"
          >
            {error}
          </div>
        )}

        {result && (
          <div
            role="status"
            className="mt-6 rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-5"
          >
            <p className="font-semibold text-emerald-300">
              Dataset generated successfully!
            </p>

            <p className="mt-3 text-sm text-slate-200">
              Transactions created: {result.createdCount}
            </p>

            <p className="mt-2 break-all text-xs text-slate-400">
              First Transaction ID: {result.firstTransactionId}
            </p>
          </div>
        )}

        <button
          type="submit"
          disabled={busy}
          className="mt-7 w-full rounded-lg bg-cyan-500 px-6 py-3 font-semibold text-slate-950 transition hover:bg-cyan-400 disabled:opacity-50 sm:w-auto"
        >
          {busy ? "Generating Dataset..." : "Generate Dataset"}
        </button>
      </form>
    </section>
  );
}
