
import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { csrfHeaders } from "../../shared/security/csrf";

type Role =
  | "ADMINISTRATOR"
  | "FRAUD_ANALYST"
  | "SUPERVISOR";

interface UserView {
  id: string;
  loginIdentifier: string;
  roleCode: Role;
  eligibilityCode: string | null;
}

const API = "/api/v1/admin/users";

async function apiError(response: Response): Promise<string> {
  const body: { message?: string } = await response
    .json()
    .catch(() => ({}));

  if (response.status === 401) {
    return "Session expired. Please sign in again.";
  }

  if (response.status === 403) {
    return "Administrator permission or CSRF verification failed.";
  }

  return body.message || `Request failed (${response.status}).`;
}

export default function UserAdministrationWorkspace() {
  const [users, setUsers] = useState<UserView[]>([]);
  const [refreshKey, setRefreshKey] = useState(0);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  const [login, setLogin] = useState("");
  const [password, setPassword] = useState("");
  const [role, setRole] = useState<Role>("FRAUD_ANALYST");

  const [error, setError] = useState("");
  const [formError, setFormError] = useState("");
  const [success, setSuccess] = useState("");

  useEffect(() => {
    const controller = new AbortController();

    async function loadUsers() {
      setLoading(true);
      setError("");

      try {
        const response = await fetch(API, {
          credentials: "include",
          cache: "no-store",
          signal: controller.signal,
        });

        if (!response.ok) {
          throw new Error(await apiError(response));
        }

        const result: UserView[] = await response.json();

        if (!Array.isArray(result)) {
          throw new Error("Invalid user list response.");
        }

        if (!controller.signal.aborted) {
          setUsers(result);
        }
      } catch (err) {
        if (!controller.signal.aborted) {
          setUsers([]);
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load users."
          );
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    void loadUsers();

    return () => controller.abort();
  }, [refreshKey]);

  async function createUser(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    if (saving) return;

    setFormError("");
    setSuccess("");

    const normalizedLogin = login.trim();

    if (!normalizedLogin || !password.trim()) {
      setFormError("Login and password are required.");
      return;
    }

    setSaving(true);

    try {
      const response = await fetch(API, {
        method: "POST",
        credentials: "include",
        headers: {
          "Content-Type": "application/json",
          ...csrfHeaders(),
        },
        body: JSON.stringify({
          loginIdentifier: normalizedLogin,
          password,
          roleCode: role,
        }),
      });

      if (!response.ok) {
        throw new Error(await apiError(response));
      }

      const created: UserView = await response.json();

      setLogin("");
      setRole("FRAUD_ANALYST");
      setSuccess(
        `User ${created.loginIdentifier} created successfully.`
      );

      setRefreshKey((value) => value + 1);
    } catch (err) {
      setFormError(
        err instanceof Error
          ? err.message
          : "Unable to create user."
      );
    } finally {
      setPassword("");
      setSaving(false);
    }
  }

  return (
    <section className="mt-10 rounded-2xl border border-slate-800 bg-slate-900 p-6 text-slate-100 sm:p-8">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-widest text-cyan-400">
            Administration
          </p>
          <h2 className="mt-3 text-2xl font-bold">
            User Administration
          </h2>
          <p className="mt-2 text-sm text-slate-400">
            Review authorized user accounts and create
            new accounts with approved system roles.
          </p>
        </div>

        <button
          type="button"
          onClick={() => setRefreshKey((value) => value + 1)}
          disabled={loading || saving}
          className="rounded-lg border border-slate-700 px-4 py-2 text-sm hover:bg-slate-800 disabled:opacity-50"
        >
          Refresh Users
        </button>
      </div>

      <div className="mt-7 grid gap-4 sm:grid-cols-2">
        <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-5">
          <p className="text-sm text-slate-400">
            Users Shown
          </p>
          <p className="mt-3 text-3xl font-bold">
            {loading || error ? "—" : users.length}
          </p>
          <p className="mt-2 text-xs text-slate-500">
            Up to 100 accounts
          </p>
        </div>

        <div className="rounded-xl border border-slate-700 bg-slate-950/60 p-5">
          <p className="text-sm text-slate-400">
            Approved Roles
          </p>
          <p className="mt-3 text-3xl font-bold text-cyan-400">
            3
          </p>
          <p className="mt-2 text-xs text-slate-500">
            Administrator, Fraud Analyst, Supervisor
          </p>
        </div>
      </div>

      <div className="mt-7 rounded-xl border border-slate-800 bg-slate-950/50 p-6">
        <h3 className="text-lg font-semibold">
          Registered Users
        </h3>

        {loading ? (
          <p className="mt-5 text-sm text-slate-400">
            Loading user accounts...
          </p>
        ) : error ? (
          <p role="alert" className="mt-5 text-sm text-red-300">
            {error}
          </p>
        ) : users.length === 0 ? (
          <p className="mt-5 text-sm text-slate-400">
            No user accounts available.
          </p>
        ) : (
          <div className="mt-5 overflow-x-auto">
            <table className="w-full min-w-[550px] text-left text-sm">
              <thead className="border-b border-slate-700 text-xs uppercase text-slate-400">
                <tr>
                  <th className="p-3">Login</th>
                  <th className="p-3">Role</th>
                  <th className="p-3">Eligibility</th>
                </tr>
              </thead>

              <tbody>
                {users.map((user) => (
                  <tr
                    key={user.id}
                    className="border-b border-slate-800"
                  >
                    <td className="p-3 font-medium">
                      {user.loginIdentifier}
                    </td>
                    <td className="p-3 text-cyan-300">
                      {user.roleCode}
                    </td>
                    <td className="p-3 text-slate-300">
                      {user.eligibilityCode || "—"}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div className="mt-7 rounded-xl border border-slate-800 bg-slate-950/50 p-6">
        <h3 className="text-lg font-semibold">
          Create User Account
        </h3>

        <p className="mt-2 text-sm text-slate-400">
          Create an account with one approved role.
          Existing account roles cannot be edited here.
        </p>

        <form
          onSubmit={(event) => void createUser(event)}
          className="mt-6 space-y-5"
        >
          <div>
            <label
              htmlFor="admin-new-login"
              className="mb-2 block text-sm text-slate-300"
            >
              Login Identifier
            </label>
            <input
              id="admin-new-login"
              type="text"
              required
              autoComplete="off"
              value={login}
              onChange={(event) => setLogin(event.target.value)}
              className="w-full rounded-lg border border-slate-700 bg-slate-900 p-3 text-sm text-white"
              placeholder="new.analyst"
            />
          </div>

          <div>
            <label
              htmlFor="admin-new-password"
              className="mb-2 block text-sm text-slate-300"
            >
              Initial Password
            </label>
            <input
              id="admin-new-password"
              type="password"
              required
              autoComplete="new-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              className="w-full rounded-lg border border-slate-700 bg-slate-900 p-3 text-sm text-white"
              placeholder="Enter initial password"
            />
          </div>

          <div>
            <label
              htmlFor="admin-new-role"
              className="mb-2 block text-sm text-slate-300"
            >
              User Role
            </label>
            <select
              id="admin-new-role"
              value={role}
              onChange={(event) =>
                setRole(event.target.value as Role)
              }
              className="w-full rounded-lg border border-slate-700 bg-slate-900 p-3 text-sm text-white"
            >
              <option value="FRAUD_ANALYST">
                Fraud Analyst
              </option>
              <option value="SUPERVISOR">
                Supervisor
              </option>
              <option value="ADMINISTRATOR">
                Administrator
              </option>
            </select>
          </div>

          {formError && (
            <p role="alert" className="text-sm text-red-300">
              {formError}
            </p>
          )}

          {success && (
            <p role="status" className="text-sm text-emerald-300">
              {success}
            </p>
          )}

          <button
            type="submit"
            disabled={saving || loading || Boolean(error)}
            className="rounded-lg bg-cyan-600 px-6 py-3 text-sm font-semibold text-white hover:bg-cyan-500 disabled:opacity-50"
          >
            {saving ? "Creating..." : "Create User"}
          </button>
        </form>
      </div>
    </section>
  );
}
