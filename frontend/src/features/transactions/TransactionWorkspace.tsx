
import { useEffect, useState } from "react";

interface Transaction {
  id: string;
  sourceAccountIdentifier: string | null;
  destinationAccountIdentifier: string | null;
  amount: string;
  currencyCode: string;
  transactionTimestamp: string;
}

const API_URL = "/api/v1/transactions";

// Format money without losing decimal precision.
// Examples:
// 1250.5000 BAM -> 1.250,50 KM
// 25000.0000 EUR -> 25.000,00 EUR
// 12.3456 USD -> 12,3456 USD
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

  const currencyLabel =
    currency === "BAM" ? "KM" : currency;

  return `${formatted} ${currencyLabel}`;
}

function formatDate(timestamp: string): string {
  return new Date(timestamp).toLocaleString("bs-BA");
}

export default function TransactionWorkspace() {
  const [transactions, setTransactions] =
    useState<Transaction[]>([]);

  const [selected, setSelected] =
    useState<Transaction | null>(null);

  const [loading, setLoading] = useState(true);

  const [detailsLoading, setDetailsLoading] =
    useState(false);

  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;

    async function loadTransactions() {
      try {
        const response = await fetch(API_URL, {
          credentials: "include",
          cache: "no-store",
        });

        if (!response.ok) {
          throw new Error(
            `Unable to load transactions (HTTP ${response.status})`
          );
        }

        const data: Transaction[] =
          await response.json();

        if (active) {
          setTransactions(data);
        }
      } catch (err) {
        if (active) {
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load transactions"
          );
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }

    void loadTransactions();

    return () => {
      active = false;
    };
  }, []);

  async function openDetails(id: string) {
    setDetailsLoading(true);
    setError("");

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
          `Unable to load details (HTTP ${response.status})`
        );
      }

      const data: Transaction =
        await response.json();

      setSelected(data);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to load details"
      );
    } finally {
      setDetailsLoading(false);
    }
  }

  return (
    <section className="mt-10">
      <div className="mb-6">
        <h3 className="text-xl font-semibold">
          Transactions
        </h3>

        <p className="mt-2 text-sm text-slate-400">
          Recent synthetic transactions stored in PostgreSQL.
        </p>
      </div>

      {/* Transaction List */}
      <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-900">
        {loading ? (
          <p className="p-6 text-sm text-slate-400">
            Loading transactions...
          </p>
        ) : transactions.length === 0 && !error ? (
          <p className="p-6 text-sm text-slate-400">
            No transactions available.
          </p>
        ) : (
          <table className="w-full min-w-[650px] text-left text-sm">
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
                  className="border-b border-slate-800/70"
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
                      className="rounded-lg border border-cyan-500/30 px-3 py-2 text-xs text-cyan-400 hover:bg-cyan-500/10 disabled:opacity-50"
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

      {/* Error Feedback */}
      {error && (
        <p
          role="alert"
          className="mt-4 rounded-lg border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-300"
        >
          {error}
        </p>
      )}

      {/* Transaction Details */}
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
