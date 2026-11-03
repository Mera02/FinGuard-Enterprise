
export function csrfHeaders(): Record<string, string> {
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
      "CSRF token unavailable. Check the existing authentication CSRF integration."
    );
  }

  const headerName =
    document.querySelector<HTMLMetaElement>(
      'meta[name="_csrf_header"]'
    )?.content ||
    "X-XSRF-TOKEN";

  return { [headerName]: token };
}
