
import { useEffect, useState } from "react";
import type { FormEvent } from "react";

interface Transaction {
  id: string;
  sourceAccountIdentifier: string | null;
  destinationAccountIdentifier: string | null;
  amount: string;
  currencyCode: string;
  transactionTimestamp: string;
}

interface SearchFilters {
  account: string;
  currency: string;
  minAmount: string;
  maxAmount: string;
}

interface ApiError {
  message?: string;
  fieldErrors?: Record<string, string>;
}

const API_URL = "/api/v1/transactions";

const EMPTY_FILTERS: SearchFilters = {
  account: "",
  currency: "",
  minAmount: "",
  maxAmount: "",
};

const inputClass =
  "w-full rounded-lg border border-slate-700 " +
  "bg-slate-950 px-4 py-3 text-sm text-white " +
  "outline-none focus:border-cyan-500";

// Format monetary values without losing decimal precision.
function formatMoney(
  amount: string,
  currency: string
): string {
  const negative = amount.startsWith("-");

  const unsigned = negative
    ? amount.slice(1)
    : amount;

  const [integerPart, decimalPart = ""] =
    unsigned.split(".");

  const grouped = integerPart.replace(
    /\B(?=(\d{3})+(?!\d))/g,
    "."
  );

  const decimals = decimalPart
    .replace(/0+$/, "")
    .padEnd(2, "0");

  const formatted =
    `${negative ? "-" : ""}${grouped},${decimals}`;

  const label = currency === "BAM" ? "KM" : currency;

  return `${formatted} ${label}`;
}

function formatDate(timestamp: string): string {
  return new Date(timestamp).toLocaleString("bs-BA");
}

// Build a safe URL using query parameters.
function buildSearchUrl(
  filters: SearchFilters | null
): string {
  if (!filters) {
    return API_URL;
  }

  const params = new URLSearchParams();

  if (filters.account.trim()) {
    params.set("account", filters.account.trim());
  }

  if (filters.currency) {
    params.set("currency", filters.currency);
  }

  if (filters.minAmount.trim()) {
    params.set("minAmount", filters.minAmount.trim());
  }

  if (filters.maxAmount.trim()) {
    params.set("maxAmount", filters.maxAmount.trim());
  }

  const query = params.toString();

  return query
    ? `${API_URL}/search?${query}`
    : API_URL;
}

export default function TransactionWorkspace() {
  const [transactions, setTransactions] =
    useState<Transaction[]>([]);

  const [selected, setSelected] =
    useState<Transaction | null>(null);

  const [filters, setFilters] =
    useState<SearchFilters>({ ...EMPTY_FILTERS });

  const [appliedFilters, setAppliedFilters] =
    useState<SearchFilters | null>(null);

  const [loading, setLoading] = useState(true);
  const [detailsLoading, setDetailsLoading] =
    useState(false);

  const [error, setError] = useState("");

  const hasActiveFilters =
    appliedFilters !== null &&
    Object.values(appliedFilters).some(
      (value) => value.trim() !== ""
    );

  // Load the latest transactions or server-filtered results.
  useEffect(() => {
    const controller = new AbortController();

    async function loadTransactions() {
      setLoading(true);
      setError("");
      setTransactions([]);

      try {
        const response = await fetch(
          buildSearchUrl(appliedFilters),
          {
            credentials: "include",
            cache: "no-store",
            signal: controller.signal,
          }
        );

        if (!response.ok) {
          const details: ApiError = await response
            .json()
            .catch(() => ({}));

          const fieldMessages = Object.entries(
            details.fieldErrors ?? {}
          ).map(
            ([field, message]) =>
              `${field}: ${message}`
          );

          throw new Error(
            fieldMessages.join("; ") ||
            details.message ||
            `Unable to load transactions (HTTP ${response.status})`
          );
        }

        const data: Transaction[] =
          await response.json();

        if (!controller.signal.aborted) {
          setTransactions(data);
        }
      } catch (err) {
        if (!controller.signal.aborted) {
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load transactions."
          );
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    void loadTransactions();

    return () => controller.abort();
  }, [appliedFilters]);

  function handleSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    setSelected(null);
    setAppliedFilters({ ...filters });
  }

  function clearFilters() {
    setFilters({ ...EMPTY_FILTERS });
    setAppliedFilters(null);
    setSelected(null);
    setError("");
  }

  async function openDetails(id: string) {
    setDetailsLoading(true);
    setError("");
    setSelected(null);

    try {
      const response = await fetch(
        `${API_URL}/${id}`,
        {
          credentials: "include",
          cache: "no-store",
        }
      );

      if (!response.ok) {
        throw new Error(
          `Unable to load transaction details (HTTP ${response.status})`
        );
      }

      const data: Transaction =
        await response.json();

      setSelected(data);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to load transaction details."
      );
    } finally {
      setDetailsLoading(false);
    }
  }

  return (
    <section className="mt-10">

      {/* Search and Filters */}
      <div className="mb-7 rounded-2xl border border-slate-800 bg-slate-900 p-6 sm:p-8">
        <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
          Transaction Discovery
        </p>

        <h3 className="mt-3 text-2xl font-bold">
          Search Transactions
        </h3>

        <p className="mt-2 text-sm text-slate-400">
          Search synthetic accounts and filter
          transactions stored in PostgreSQL.
        </p>

        <form
          onSubmit={handleSearch}
          className="mt-7"
        >
          <div className="grid gap-5 sm:grid-cols-2">

            {/* Account Search */}
            <div className="sm:col-span-2">
              <label
                htmlFor="search-account"
                className="mb-2 block text-sm text-slate-300"
              >
                Account Search
              </label>

              <input
                id="search-account"
                type="text"
                maxLength={80}
                value={filters.account}
                onChange={(event) =>
                  setFilters({
                    ...filters,
                    account: event.target.value,
                  })
                }
                placeholder="e.g. SYNTH-ACC-001"
                className={inputClass}
              />

              <p className="mt-2 text-xs text-slate-500">
                Searches source and destination
                accounts. Partial matches supported.
              </p>
            </div>

            {/* Currency */}
            <div>
              <label
                htmlFor="search-currency"
                className="mb-2 block text-sm text-slate-300"
              >
                Currency
              </label>

              <select
                id="search-currency"
                value={filters.currency}
                onChange={(event) =>
                  setFilters({
                    ...filters,
                    currency: event.target.value,
                  })
                }
                className={inputClass}
              >
                <option value="">
                  All Currencies
                </option>

                <option value="BAM">
                  BAM — Convertible Mark
                </option>

                <option value="EUR">
                  EUR — Euro
                </option>

                <option value="USD">
                  USD — US Dollar
                </option>
              </select>
            </div>

            <div className="rounded-lg border border-cyan-500/20 bg-cyan-500/5 px-4 py-3">
              <p className="text-sm font-medium text-cyan-300">
                Combined Filtering
              </p>

              <p className="mt-2 text-xs leading-5 text-slate-400">
                Apply multiple conditions together.
                Only matching transactions will be returned.
              </p>
            </div>

            {/* Minimum Amount */}
            <div>
              <label
                htmlFor="search-min-amount"
                className="mb-2 block text-sm text-slate-300"
              >
                Minimum Amount
              </label>

              <input
                id="search-min-amount"
                type="text"
                inputMode="decimal"
                value={filters.minAmount}
                onChange={(event) =>
                  setFilters({
                    ...filters,
                    minAmount: event.target.value,
                  })
                }
                placeholder="e.g. 100.00"
                className={inputClass}
              />
            </div>

            {/* Maximum Amount */}
            <div>
              <label
                htmlFor="search-max-amount"
                className="mb-2 block text-sm text-slate-300"
              >
                Maximum Amount
              </label>

              <input
                id="search-max-amount"
                type="text"
                inputMode="decimal"
                value={filters.maxAmount}
                onChange={(event) =>
                  setFilters({
                    ...filters,
                    maxAmount: event.target.value,
                  })
                }
                placeholder="e.g. 5000.00"
                className={inputClass}
              />
            </div>
          </div>

          {/* Actions */}
          <div className="mt-7 flex flex-wrap gap-3">
            <button
              type="submit"
              className="rounded-lg bg-cyan-500 px-6 py-3 text-sm font-semibold text-slate-950 transition hover:bg-cyan-400"
            >
              Search Transactions
            </button>

            <button
              type="button"
              onClick={clearFilters}
              className="rounded-lg border border-slate-700 px-6 py-3 text-sm font-medium text-slate-300 transition hover:bg-slate-800"
            >
              Clear Filters
            </button>
          </div>
        </form>
      </div>

      {/* Results Header */}
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-xl font-semibold">
            Transactions
          </h3>

          <p className="mt-2 text-sm text-slate-400">
            {hasActiveFilters
              ? "Filtered results from PostgreSQL."
              : "Recent synthetic transactions stored in PostgreSQL."}
          </p>
        </div>

        {!loading && !error && (
          <div className="rounded-lg border border-slate-700 bg-slate-900 px-4 py-2 text-sm text-slate-300">
            Showing {transactions.length} (max 100)
          </div>
        )}
      </div>

      {/* Results Table */}
      <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900">
        {loading ? (
          <p
            role="status"
            className="p-6 text-sm text-slate-400"
          >
            Loading transactions...
          </p>
        ) : error ? (
          <p
            role="alert"
            className="p-6 text-sm text-red-300"
          >
            {error}
          </p>
        ) : transactions.length === 0 ? (
          <div className="p-10 text-center">
            <p className="font-medium text-slate-200">
              No transactions found
            </p>

            <p className="mt-2 text-sm text-slate-400">
              Try different search criteria
              or clear your filters.
            </p>
          </div>
        ) : (
          <table className="w-full min-w-[680px] text-left text-sm">
            <thead className="border-b border-slate-800 bg-slate-800/50 text-xs uppercase text-slate-400">
              <tr>
                <th className="px-5 py-4">
                  Source
                </th>

                <th className="px-5 py-4">
                  Destination
                </th>

                <th className="px-5 py-4">
                  Amount
                </th>

                <th className="px-5 py-4">
                  Date
                </th>

                <th className="px-5 py-4">
                  Action
                </th>
              </tr>
            </thead>

            <tbody>
              {transactions.map((transaction) => (
                <tr
                  key={transaction.id}
                  className="border-b border-slate-800/70 transition hover:bg-slate-800/40"
                >
                  <td className="px-5 py-4 text-slate-300">
                    {transaction.sourceAccountIdentifier ?? "—"}
                  </td>

                  <td className="px-5 py-4 text-slate-300">
                    {transaction.destinationAccountIdentifier ?? "—"}
                  </td>

                  <td className="px-5 py-4 font-semibold text-cyan-400">
                    {formatMoney(
                      transaction.amount,
                      transaction.currencyCode
                    )}
                  </td>

                  <td className="px-5 py-4 text-slate-400">
                    {formatDate(
                      transaction.transactionTimestamp
                    )}
                  </td>

                  <td className="px-5 py-4">
                    <button
                      type="button"
                      disabled={detailsLoading}
                      onClick={() =>
                        void openDetails(transaction.id)
                      }
                      className="rounded-lg border border-cyan-500/30 px-3 py-2 text-xs text-cyan-400 transition hover:bg-cyan-500/10 disabled:opacity-50"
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

      {/* Selected Transaction Details */}
      {selected && (
        <div className="mt-6 rounded-xl border border-cyan-500/20 bg-slate-900 p-6">
          <div className="flex items-center justify-between gap-4">
            <h4 className="text-lg font-semibold">
              Transaction Details
            </h4>

            <button
              type="button"
              onClick={() => setSelected(null)}
              className="text-sm text-slate-400 hover:text-white"
            >
              Close
            </button>
          </div>

          <dl className="mt-6 grid gap-5 sm:grid-cols-2">
            {[
              ["Transaction ID", selected.id],
              [
                "Source",
                selected.sourceAccountIdentifier ?? "—",
              ],
              [
                "Destination",
                selected.destinationAccountIdentifier ?? "—",
              ],
              [
                "Amount",
                formatMoney(
                  selected.amount,
                  selected.currencyCode
                ),
              ],
              [
                "Timestamp",
                formatDate(
                  selected.transactionTimestamp
                ),
              ],
            ].map(([label, value]) => (
              <div key={label}>
                <dt className="text-xs text-slate-500">
                  {label}
                </dt>

                <dd className="mt-2 break-all text-sm text-slate-200">
                  {value}
                </dd>
              </div>
            ))}
          </dl>
        </div>
      )}
    </section>
  );
}
