
export type Role =
  | "ADMINISTRATOR"
  | "FRAUD_ANALYST"
  | "SUPERVISOR";

export interface AuthUser {
  userId: string;
  role: Role;
}

interface CsrfResponse {
  token: string;
  headerName: string;
}

const AUTH_URL = "/api/v1/auth";

async function requestError(
  response: Response
): Promise<Error> {
  if (response.status === 401) {
    return new Error(
      "Neispravno korisničko ime ili lozinka."
    );
  }

  if (response.status === 403) {
    return new Error(
      "Pristup je odbijen. Pokušaj ponovo."
    );
  }

  return new Error(
    `Server je vratio HTTP ${response.status}.`
  );
}

async function getCsrfToken(): Promise<CsrfResponse> {
  const response = await fetch(
    `${AUTH_URL}/csrf`,
    {
      credentials: "include",
      cache: "no-store",
    }
  );

  if (!response.ok) {
    throw await requestError(response);
  }

  return response.json();
}

export async function getCurrentUser():
  Promise<AuthUser | null> {

  const response = await fetch(
    `${AUTH_URL}/me`,
    {
      credentials: "include",
      cache: "no-store",
    }
  );

  if (response.status === 401) {
    return null;
  }

  if (!response.ok) {
    throw await requestError(response);
  }

  return response.json();
}

export async function loginUser(
  loginIdentifier: string,
  password: string
): Promise<AuthUser> {

  const csrf = await getCsrfToken();

  const response = await fetch(
    `${AUTH_URL}/login`,
    {
      method: "POST",
      credentials: "include",
      headers: {
        "Content-Type": "application/json",
        [csrf.headerName]: csrf.token,
      },
      body: JSON.stringify({
        loginIdentifier,
        password,
      }),
    }
  );

  if (!response.ok) {
    throw await requestError(response);
  }

  const user: AuthUser = await response.json();

  // Session changed: obtain a fresh CSRF token.
  await getCsrfToken();

  return user;
}

export async function logoutUser(): Promise<void> {
  const csrf = await getCsrfToken();

  const response = await fetch(
    `${AUTH_URL}/logout`,
    {
      method: "POST",
      credentials: "include",
      headers: {
        [csrf.headerName]: csrf.token,
      },
    }
  );

  // An expired session is already unauthenticated.
  if (!response.ok && response.status !== 401) {
    throw await requestError(response);
  }

  await getCsrfToken();
}
