
import { useState } from "react";
import type { FormEvent } from "react";

import TransactionWorkspace from "./TransactionWorkspace";

type TransactionRole = "ADMINISTRATOR" | "FRAUD_ANALYST";

interface TransactionFeatureProps {
  role: TransactionRole;
}

interface ApiError {
  code?: string;
  message?: string;
  fieldErrors?: Record<string, string>;
}

interface CsrfResponse {
  token: string;
  headerName: string;
}

interface CreatedTransaction {
  id: string;
}

interface DateParts {
  day: number;
  month: number;
  year: number;
  hour: number;
  minute: number;
}

const MONTHS = [
  "Januar",
  "Februar",
  "Mart",
  "April",
  "Maj",
  "Juni",
  "Juli",
  "August",
  "Septembar",
  "Oktobar",
  "Novembar",
  "Decembar",
];

const inputClass =
  "mt-2 w-full rounded-lg border border-slate-700 " +
  "bg-slate-950 px-4 py-3 text-sm text-white " +
  "outline-none focus:border-cyan-500";

function currentDateParts(): DateParts {
  const now = new Date();

  return {
    day: now.getDate(),
    month: now.getMonth() + 1,
    year: now.getFullYear(),
    hour: now.getHours(),
    minute: now.getMinutes(),
  };
}

function createManualDate(
  parts: DateParts
): Date | null {
  if (
    !Number.isInteger(parts.year) ||
    parts.year < 1000 ||
    parts.year > 9999
  ) {
    return null;
  }

  const date = new Date(
    parts.year,
    parts.month - 1,
    parts.day,
    parts.hour,
    parts.minute,
    0,
    0
  );

  // Prevent invalid dates and DST normalization.
  if (
    date.getFullYear() !== parts.year ||
    date.getMonth() + 1 !== parts.month ||
    date.getDate() !== parts.day ||
    date.getHours() !== parts.hour ||
    date.getMinutes() !== parts.minute
  ) {
    return null;
  }

  return date;
}

function TransactionDateTimePicker({
  useCurrentTime,
  setUseCurrentTime,
  dateParts,
  setDateParts,
}: {
  useCurrentTime: boolean;
  setUseCurrentTime: (value: boolean) => void;
  dateParts: DateParts;
  setDateParts: (value: DateParts) => void;
}) {
  function updatePart(
    key: keyof DateParts,
    value: number
  ) {
    const next = {
      ...dateParts,
      [key]: value,
    };

    if (key === "month" || key === "year") {
      if (next.year >= 1000 && next.year <= 9999) {
        const maxDay = new Date(
          next.year,
          next.month,
          0
        ).getDate();

        next.day = Math.min(next.day, maxDay);
      }
    }

    setDateParts(next);
  }

  const validDate = createManualDate(dateParts);

  const daysInMonth =
    dateParts.year >= 1000 &&
    dateParts.year <= 9999
      ? new Date(
          dateParts.year,
          dateParts.month,
          0
        ).getDate()
      : 31;

  return (
    <div className="mt-6 rounded-xl border border-slate-700 bg-slate-950/60 p-5">
      <div className="mb-4">
        <h4 className="font-semibold text-white">
          Transaction Date & Time
        </h4>

        <p className="mt-1 text-xs text-slate-400">
          Choose when the synthetic transaction occurred.
        </p>
      </div>

      <div className="grid gap-3 sm:grid-cols-2">
        <button
          type="button"
          aria-pressed={useCurrentTime}
          onClick={() => setUseCurrentTime(true)}
          className={`rounded-lg border px-4 py-3 text-left text-sm transition ${
            useCurrentTime
              ? "border-cyan-500 bg-cyan-500/10 text-cyan-300"
              : "border-slate-700 text-slate-300 hover:border-slate-500"
          }`}
        >
          <span className="block font-semibold">
            Use Current Time
          </span>

          <span className="mt-1 block text-xs opacity-70">
            Recommended · Automatic
          </span>
        </button>

        <button
          type="button"
          aria-pressed={!useCurrentTime}
          onClick={() => {
            if (useCurrentTime) {
              setDateParts(currentDateParts());
            }
            setUseCurrentTime(false);
          }}
          className={`rounded-lg border px-4 py-3 text-left text-sm transition ${
            !useCurrentTime
              ? "border-cyan-500 bg-cyan-500/10 text-cyan-300"
              : "border-slate-700 text-slate-300 hover:border-slate-500"
          }`}
        >
          <span className="block font-semibold">
            Select Date & Time
          </span>

          <span className="mt-1 block text-xs opacity-70">
            Custom transaction timestamp
          </span>
        </button>
      </div>

      {useCurrentTime ? (
        <div className="mt-4 rounded-lg border border-emerald-500/20 bg-emerald-500/10 px-4 py-3">
          <p className="text-sm font-medium text-emerald-300">
            Current date and time selected
          </p>

          <p className="mt-1 text-xs text-slate-400">
            The exact time will be recorded when you
            click Create Transaction.
          </p>
        </div>
      ) : (
        <div className="mt-5">
          <div className="grid gap-3 sm:grid-cols-3">
            <div>
              <label
                htmlFor="tx-day"
                className="text-xs text-slate-300"
              >
                Day
              </label>

              <select
                id="tx-day"
                className={inputClass}
                value={dateParts.day}
                onChange={(e) =>
                  updatePart("day", Number(e.target.value))
                }
              >
                {Array.from(
                  { length: daysInMonth },
                  (_, i) => i + 1
                ).map((day) => (
                  <option key={day} value={day}>
                    {day}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label
                htmlFor="tx-month"
                className="text-xs text-slate-300"
              >
                Month
              </label>

              <select
                id="tx-month"
                className={inputClass}
                value={dateParts.month}
                onChange={(e) =>
                  updatePart("month", Number(e.target.value))
                }
              >
                {MONTHS.map((month, index) => (
                  <option
                    key={month}
                    value={index + 1}
                  >
                    {month}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label
                htmlFor="tx-year"
                className="text-xs text-slate-300"
              >
                Year
              </label>

              <input
                id="tx-year"
                type="number"
                min={1000}
                max={9999}
                required
                className={inputClass}
                value={dateParts.year}
                onChange={(e) =>
                  updatePart("year", Number(e.target.value))
                }
              />
            </div>
          </div>

          <div className="mt-4 grid grid-cols-2 gap-3">
            <div>
              <label
                htmlFor="tx-hour"
                className="text-xs text-slate-300"
              >
                Hour (24h)
              </label>

              <select
                id="tx-hour"
                className={inputClass}
                value={dateParts.hour}
                onChange={(e) =>
                  updatePart("hour", Number(e.target.value))
                }
              >
                {Array.from(
                  { length: 24 },
                  (_, i) => i
                ).map((hour) => (
                  <option key={hour} value={hour}>
                    {String(hour).padStart(2, "0")}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label
                htmlFor="tx-minute"
                className="text-xs text-slate-300"
              >
                Minute
              </label>

              <select
                id="tx-minute"
                className={inputClass}
                value={dateParts.minute}
                onChange={(e) =>
                  updatePart("minute", Number(e.target.value))
                }
              >
                {Array.from(
                  { length: 60 },
                  (_, i) => i
                ).map((minute) => (
                  <option key={minute} value={minute}>
                    {String(minute).padStart(2, "0")}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="mt-4 rounded-lg border border-cyan-500/20 bg-cyan-500/5 px-4 py-3">
            <p className="text-xs text-slate-400">
              Selected transaction time
            </p>

            <p className="mt-1 text-sm font-medium text-cyan-300">
              {validDate
                ? validDate.toLocaleString("bs-BA", {
                    dateStyle: "full",
                    timeStyle: "short",
                  })
                : "Please enter a valid date and time."}
            </p>
          </div>
        </div>
      )}
    </div>
  );
}

function CreateTransactionForm({
  onCreated,
}: {
  onCreated: () => void;
}) {
  const [source, setSource] = useState("");
  const [destination, setDestination] = useState("");
  const [amount, setAmount] = useState("");
  const [currency, setCurrency] = useState("BAM");

  const [useCurrentTime, setUseCurrentTime] =
    useState(true);

  const [dateParts, setDateParts] =
    useState<DateParts>(currentDateParts);

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [createdId, setCreatedId] = useState("");

  async function handleSubmit(
    event: FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    if (submitting) return;

    setSubmitting(true);
    setError("");
    setCreatedId("");

    try {
      const transactionDate = useCurrentTime
        ? new Date()
        : createManualDate(dateParts);

      if (!transactionDate) {
        throw new Error(
          "Please select a valid transaction date and time."
        );
      }

      const csrfResponse = await fetch(
        "/api/v1/auth/csrf",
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

      const transaction = {
        sourceAccountIdentifier: source.trim() || null,
        destinationAccountIdentifier:
          destination.trim() || null,

        // Keep exact decimal text, not floating point.
        amount: amount.trim(),

        currencyCode: currency,
        transactionTimestamp:
          transactionDate.toISOString(),
      };

      const response = await fetch(
        "/api/v1/transactions",
        {
          method: "POST",
          credentials: "include",
          headers: {
            "Content-Type": "application/json",
            [csrf.headerName]: csrf.token,
          },
          body: JSON.stringify(transaction),
        }
      );

      if (!response.ok) {
        const details: ApiError = await response
          .json()
          .catch(() => ({}));

        const fieldMessages = Object.entries(
          details.fieldErrors ?? {}
        ).map(
          ([field, message]) => `${field}: ${message}`
        );

        throw new Error(
          fieldMessages.join("; ") ||
          details.message ||
          `Request failed (HTTP ${response.status})`
        );
      }

      const created: CreatedTransaction =
        await response.json();

      setCreatedId(created.id);
      setAmount("");

      // Return to simple automatic date/time mode.
      setUseCurrentTime(true);
      setDateParts(currentDateParts());

      onCreated();

    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to create transaction."
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="mt-10 rounded-2xl border border-slate-800 bg-slate-900 p-6 sm:p-8">
      <div className="mb-7">
        <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
          Transaction Management
        </p>

        <h3 className="mt-3 text-2xl font-bold">
          Create Synthetic Transaction
        </h3>

        <p className="mt-2 text-sm text-slate-400">
          Create a test transaction for FinGuard monitoring.
          Use synthetic account identifiers only.
        </p>
      </div>

      <form onSubmit={handleSubmit}>
        <div className="grid gap-5 sm:grid-cols-2">
          <div>
            <label
              htmlFor="tx-source"
              className="text-sm text-slate-300"
            >
              Source Account
            </label>

            <input
              id="tx-source"
              className={inputClass}
              value={source}
              onChange={(e) =>
                setSource(e.target.value)
              }
              placeholder="SYNTH-ACC-001"
            />
          </div>

          <div>
            <label
              htmlFor="tx-destination"
              className="text-sm text-slate-300"
            >
              Destination Account
            </label>

            <input
              id="tx-destination"
              className={inputClass}
              value={destination}
              onChange={(e) =>
                setDestination(e.target.value)
              }
              placeholder="SYNTH-ACC-002"
            />
          </div>

          <div>
            <label
              htmlFor="tx-amount"
              className="text-sm text-slate-300"
            >
              Amount
            </label>

            <input
              id="tx-amount"
              type="text"
              inputMode="decimal"
              required
              className={inputClass}
              value={amount}
              onChange={(e) =>
                setAmount(e.target.value)
              }
              placeholder="1250.50"
            />
          </div>

          <div>
            <label
              htmlFor="tx-currency"
              className="text-sm text-slate-300"
            >
              Currency
            </label>

            <select
              id="tx-currency"
              className={inputClass}
              value={currency}
              onChange={(e) =>
                setCurrency(e.target.value)
              }
            >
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
        </div>

        <TransactionDateTimePicker
          useCurrentTime={useCurrentTime}
          setUseCurrentTime={setUseCurrentTime}
          dateParts={dateParts}
          setDateParts={setDateParts}
        />

        {error && (
          <div
            role="alert"
            className="mt-6 rounded-lg border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-300"
          >
            {error}
          </div>
        )}

        {createdId && (
          <div
            role="status"
            className="mt-6 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-4 text-sm text-emerald-300"
          >
            <p className="font-semibold">
              Transaction created successfully!
            </p>

            <p className="mt-2 break-all text-xs">
              Transaction ID: {createdId}
            </p>
          </div>
        )}

        <button
          type="submit"
          disabled={submitting}
          className="mt-7 rounded-lg bg-cyan-500 px-6 py-3 text-sm font-semibold text-slate-950 transition hover:bg-cyan-400 disabled:opacity-50"
        >
          {submitting
            ? "Creating transaction..."
            : "Create Transaction"}
        </button>
      </form>
    </section>
  );
}

export default function TransactionFeature({
  role,
}: TransactionFeatureProps) {
  const [refreshVersion, setRefreshVersion] =
    useState(0);

  return (
    <>
      <CreateTransactionForm
        onCreated={() =>
          setRefreshVersion((version) => version + 1)
        }
      />

      {role === "FRAUD_ANALYST" && (
        <TransactionWorkspace key={refreshVersion} />
      )}
    </>
  );
}
