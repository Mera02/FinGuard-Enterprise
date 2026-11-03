
import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import AdminDatasetWorkspace from "./features/datasets/AdminDatasetWorkspace";
import FraudEvaluationReview from "./features/evaluations/FraudEvaluationReview";
import FraudAlertWorkspace from "./features/alerts/FraudAlertWorkspace";
import InvestigationWorkspace from "./features/investigations/InvestigationWorkspace";
import MonitoringDashboard from "./features/monitoring/MonitoringDashboard";
import UserAdministrationWorkspace from "./features/admin/UserAdministrationWorkspace";

import {
  getCurrentUser,
  loginUser,
  logoutUser,
} from "./features/auth/authApi";

import type {
  AuthUser,
  Role,
} from "./features/auth/authApi";

import TransactionFeature from "./features/transactions/TransactionFeature";

const roleNames: Record<Role, string> = {
  ADMINISTRATOR: "Administrator",
  FRAUD_ANALYST: "Fraud Analyst",
  SUPERVISOR: "Supervisor",
};

const plannedSections: Record<Role, string[]> = {
  ADMINISTRATOR: [
    "Audit History",
  ],
  FRAUD_ANALYST: [],
  SUPERVISOR: [],
};

function App() {
  const [user, setUser] = useState<AuthUser | null>(null);

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;

    getCurrentUser()
      .then((account) => {
        if (active) {
          setUser(account);
        }
      })
      .catch(() => {
        if (active) {
          setError(
            "Nije moguće povezati se sa serverom."
          );
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, []);

  async function handleLogin(
    event: FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    setBusy(true);
    setError("");

    try {
      await loginUser(username, password);

      const account = await getCurrentUser();

      if (!account) {
        throw new Error(
          "Prijava nije potvrđena. Pokušaj ponovo."
        );
      }

      setUser(account);
      setPassword("");
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Prijava nije uspjela."
      );
    } finally {
      setBusy(false);
    }
  }

  async function handleLogout() {
    setBusy(true);
    setError("");

    try {
      await logoutUser();

      setUser(null);
      setUsername("");
      setPassword("");
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Odjava nije uspjela."
      );
    } finally {
      setBusy(false);
    }
  }

  if (loading) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-slate-950 text-white">
        <p className="text-sm text-slate-400">
          Provjera sesije...
        </p>
      </main>
    );
  }

  if (!user) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-slate-950 px-6 text-white">
        <div className="w-full max-w-md">

          <div className="mb-10 text-center">
            <div className="mx-auto mb-5 flex h-16 w-16 items-center justify-center rounded-2xl border border-cyan-500/30 bg-cyan-500/10 text-2xl font-bold text-cyan-400">
              FG
            </div>

            <h1 className="text-3xl font-bold tracking-tight">
              FinGuard Enterprise
            </h1>

            <p className="mt-3 text-sm text-slate-400">
              Intelligent Fraud Detection &
              Financial Monitoring
            </p>
          </div>

          <div className="rounded-2xl border border-slate-800 bg-slate-900 p-8 shadow-2xl">
            <h2 className="text-xl font-semibold">
              Welcome back
            </h2>

            <p className="mt-2 text-sm text-slate-400">
              Sign in to your account
            </p>

            <form
              onSubmit={handleLogin}
              className="mt-8 space-y-5"
            >
              <div>
                <label
                  htmlFor="username"
                  className="mb-2 block text-sm text-slate-300"
                >
                  Username
                </label>

                <input
                  id="username"
                  type="text"
                  autoComplete="username"
                  required
                  value={username}
                  onChange={(e) =>
                    setUsername(e.target.value)
                  }
                  placeholder="Enter your username"
                  className="w-full rounded-lg border border-slate-700 bg-slate-950 px-4 py-3 text-sm text-white outline-none focus:border-cyan-500"
                />
              </div>

              <div>
                <label
                  htmlFor="password"
                  className="mb-2 block text-sm text-slate-300"
                >
                  Password
                </label>

                <input
                  id="password"
                  type="password"
                  autoComplete="current-password"
                  required
                  value={password}
                  onChange={(e) =>
                    setPassword(e.target.value)
                  }
                  placeholder="Enter your password"
                  className="w-full rounded-lg border border-slate-700 bg-slate-950 px-4 py-3 text-sm text-white outline-none focus:border-cyan-500"
                />
              </div>

              {error && (
                <p
                  role="alert"
                  className="rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-sm text-red-300"
                >
                  {error}
                </p>
              )}

              <button
                type="submit"
                disabled={busy}
                className="w-full rounded-lg bg-cyan-500 px-4 py-3 font-semibold text-slate-950 transition hover:bg-cyan-400 disabled:opacity-50"
              >
                {busy ? "Signing in..." : "Sign In"}
              </button>
            </form>
          </div>

          <p className="mt-8 text-center text-xs text-slate-500">
            FinGuard Enterprise · Secure Access
          </p>
        </div>
      </main>
    );
  }

  return (
    <main className="min-h-screen bg-slate-950 text-white">

      {/* Application Header */}
      <header className="border-b border-slate-800 bg-slate-900">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-6 py-5">

          <div>
            <h1 className="text-xl font-bold text-cyan-400">
              FinGuard Enterprise
            </h1>

            <p className="mt-1 text-xs text-slate-400">
              Financial Monitoring Platform
            </p>
          </div>

          <button
            onClick={handleLogout}
            disabled={busy}
            className="rounded-lg border border-slate-700 px-4 py-2 text-sm hover:bg-slate-800 disabled:opacity-50"
          >
            {busy ? "Signing out..." : "Sign Out"}
          </button>

        </div>
      </header>

      <div className="mx-auto max-w-6xl px-6 py-12">

        {/* Authenticated User Information */}
        <div className="rounded-2xl border border-slate-800 bg-slate-900 p-8">

          <p className="mb-3 text-xs font-semibold uppercase tracking-widest text-cyan-400">
            Secure Workspace
          </p>

          <h2 className="text-3xl font-bold">
            Welcome to FinGuard
          </h2>

          <p className="mt-3 text-slate-400">
            You are authenticated as{" "}
            <span className="font-semibold text-white">
              {roleNames[user.role]}
            </span>
            .
          </p>

          <div className="mt-6 inline-block rounded-lg border border-cyan-500/30 bg-cyan-500/10 px-4 py-2 text-sm text-cyan-300">
            {user.role}
          </div>

          <p className="mt-5 break-all text-xs text-slate-500">
            Account ID: {user.userId}
          </p>

          {error && (
            <p
              role="alert"
              className="mt-5 text-sm text-red-300"
            >
              {error}
            </p>
          )}
        </div>

        {/* Real Transaction List and Details */}
        {/* Available only to Fraud Analyst */}
        {(user.role === "ADMINISTRATOR" ||
          user.role === "FRAUD_ANALYST") && (
          <TransactionFeature role={user.role} />
        )}

        {/* Fraud Evaluation Review — Fraud Analyst only */}
        {user.role === "FRAUD_ANALYST" && (
          <FraudEvaluationReview />
        )}

        {user.role === "ADMINISTRATOR" && (
          <AdminDatasetWorkspace />
        )}


        {/* TASK-046 — Investigation Management */}
        {(user.role === "FRAUD_ANALYST" ||
          user.role === "SUPERVISOR") && (
          <InvestigationWorkspace role={user.role} />
        )}

        {/* TASK-052 — Administrator User Management */}
        {user.role === "ADMINISTRATOR" && (
          <UserAdministrationWorkspace />
        )}

        {/* TASK-049 — Monitoring Dashboard */}
        {(user.role === "FRAUD_ANALYST" ||
          user.role === "SUPERVISOR") && (
          <MonitoringDashboard role={user.role} />
        )}

        {/* TASK-040 — Fraud Alert Management */}
        {(user.role === "FRAUD_ANALYST" ||
          user.role === "SUPERVISOR") && (
          <FraudAlertWorkspace role={user.role} />
        )}

        {/* Upcoming Role-Based Modules */}
        <div className="mt-10">

          <h3 className="text-xl font-semibold">
            Your Workspace
          </h3>

          <p className="mt-2 text-sm text-slate-400">
            Planned modules for your role.
            Functionality will be added in the
            next implementation tasks.
          </p>

          <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {plannedSections[user.role].map(
              (section) => (
                <div
                  key={section}
                  className="rounded-xl border border-slate-800 bg-slate-900 p-6"
                >
                  <div className="mb-5 h-2 w-2 rounded-full bg-cyan-400" />

                  <h4 className="font-semibold">
                    {section}
                  </h4>

                  <p className="mt-3 text-xs text-slate-500">
                    Coming soon
                  </p>
                </div>
              )
            )}
          </div>
        </div>

      </div>
    </main>
  );
}

export default App;
