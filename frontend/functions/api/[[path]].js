/**
 * Cloudflare Pages Function reverse proxy for /api/*.
 *
 * Keeps frontend requests, HttpOnly refresh cookies (worksphere_refresh), and
 * CSRF cookies (XSRF-TOKEN) strictly same-origin with the Cloudflare Pages site.
 *
 * Required server-side environment variable (Cloudflare Pages dashboard / wrangler):
 * - BACKEND_ORIGIN: e.g. https://worksphere-api.onrender.com (no trailing path/query)
 *
 * Security properties:
 * - Strictly proxies only /api/* to the single configured BACKEND_ORIGIN (not an open proxy).
 * - Preserves HTTP method, request body, and explicit allowlisted auth/CSRF headers.
 * - Preserves multiple Set-Cookie headers independently via Headers.getSetCookie().
 * - Prevents redirect loops via redirect: 'manual' and origin/loop checks.
 * - Never exposes backend secrets or upstream stack traces to the browser.
 */

const ALLOWED_REQUEST_HEADERS = [
  'accept',
  'accept-language',
  'authorization',
  'content-type',
  'cookie',
  'origin',
  'x-requested-with',
  'x-xsrf-token',
];

const HOP_BY_HOP_RESPONSE_HEADERS = new Set([
  'connection',
  'keep-alive',
  'proxy-authenticate',
  'proxy-authorization',
  'te',
  'trailer',
  'transfer-encoding',
  'upgrade',
  'set-cookie',
]);

function jsonError(status, error, message, path) {
  return new Response(
    JSON.stringify({
      timestamp: new Date().toISOString(),
      status,
      error,
      message,
      path,
      fieldErrors: {},
    }),
    {
      status,
      headers: {
        'Content-Type': 'application/json; charset=utf-8',
        'Cache-Control': 'no-store',
      },
    }
  );
}

function parseBackendOrigin(rawOrigin) {
  if (!rawOrigin || typeof rawOrigin !== 'string') {
    return null;
  }
  const trimmed = rawOrigin.trim().replace(/\/+$/, '');
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }

  const isLocalHttp =
    parsed.protocol === 'http:' &&
    (parsed.hostname === 'localhost' || parsed.hostname === '127.0.0.1');

  if (parsed.protocol !== 'https:' && !isLocalHttp) {
    return null;
  }
  if (parsed.pathname !== '/' || parsed.search || parsed.hash || parsed.username || parsed.password) {
    return null;
  }
  return parsed;
}

function extractSetCookieHeaders(headers) {
  if (typeof headers.getSetCookie === 'function') {
    return headers.getSetCookie();
  }
  const cookies = [];
  for (const [key, value] of headers.entries()) {
    if (key.toLowerCase() === 'set-cookie') {
      cookies.push(value);
    }
  }
  return cookies;
}

function buildTargetUrl(incomingUrl, backendUrl, paramsPath) {
  let pathSuffix = '';
  if (Array.isArray(paramsPath)) {
    pathSuffix = paramsPath.join('/');
  } else if (typeof paramsPath === 'string') {
    pathSuffix = paramsPath;
  }

  // Reject path traversal or backslash tricks before URL resolution
  const decodedSuffix = (() => {
    try {
      return decodeURIComponent(pathSuffix);
    } catch {
      return null;
    }
  })();

  if (decodedSuffix === null) {
    return null;
  }
  if (decodedSuffix.includes('\\') || decodedSuffix.split('/').includes('..')) {
    return null;
  }

  const targetPath = pathSuffix ? `/api/${pathSuffix}` : '/api';
  const targetUrl = new URL(`${targetPath}${incomingUrl.search}`, backendUrl.origin);

  // Enforce strict origin & /api prefix locking (no open proxy)
  if (targetUrl.origin !== backendUrl.origin) {
    return null;
  }
  if (targetUrl.pathname !== '/api' && !targetUrl.pathname.startsWith('/api/')) {
    return null;
  }
  return targetUrl;
}

export async function onRequest(context) {
  const { request, env, params } = context;
  const incomingUrl = new URL(request.url);

  const backendUrl = parseBackendOrigin(env?.BACKEND_ORIGIN);
  if (!backendUrl) {
    return jsonError(
      500,
      'Internal Server Error',
      'API proxy is not properly configured.',
      incomingUrl.pathname
    );
  }

  // Prevent forwarding loops if BACKEND_ORIGIN accidentally points to this same origin
  if (incomingUrl.origin === backendUrl.origin) {
    return jsonError(
      508,
      'Loop Detected',
      'API proxy configuration would cause a request loop.',
      incomingUrl.pathname
    );
  }

  const targetUrl = buildTargetUrl(incomingUrl, backendUrl, params?.path);
  if (!targetUrl) {
    return jsonError(
      400,
      'Bad Request',
      'Invalid API request path.',
      incomingUrl.pathname
    );
  }

  const upstreamHeaders = new Headers();
  for (const name of ALLOWED_REQUEST_HEADERS) {
    const value = request.headers.get(name);
    if (value !== null) {
      upstreamHeaders.set(name, value);
    }
  }
  upstreamHeaders.set('X-Forwarded-Host', incomingUrl.host);
  upstreamHeaders.set('X-Forwarded-Proto', incomingUrl.protocol.replace(':', ''));

  const method = request.method.toUpperCase();
  const hasBody = method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS';

  const fetchInit = {
    method,
    headers: upstreamHeaders,
    redirect: 'manual',
  };

  if (hasBody) {
    fetchInit.body = request.body;
    // Required by Node/standard Fetch streams when forwarding a ReadableStream request body
    fetchInit.duplex = 'half';
  }

  let upstreamResponse;
  try {
    upstreamResponse = await fetch(targetUrl.toString(), fetchInit);
  } catch {
    return jsonError(
      502,
      'Bad Gateway',
      'Unable to reach the WorkSphere backend service. Please try again shortly.',
      incomingUrl.pathname
    );
  }

  const responseHeaders = new Headers();
  for (const [key, value] of upstreamResponse.headers.entries()) {
    if (!HOP_BY_HOP_RESPONSE_HEADERS.has(key.toLowerCase())) {
      responseHeaders.append(key, value);
    }
  }

  // Preserve each Set-Cookie header independently (never collapse into a single comma-joined header)
  const setCookies = extractSetCookieHeaders(upstreamResponse.headers);
  for (const cookie of setCookies) {
    responseHeaders.append('Set-Cookie', cookie);
  }

  // Rewrite backend-origin Location headers back to this same origin so browser redirects stay proxied
  const location = responseHeaders.get('location');
  if (location) {
    try {
      const locUrl = new URL(location, backendUrl.origin);
      if (locUrl.origin === backendUrl.origin) {
        responseHeaders.set('location', `${incomingUrl.origin}${locUrl.pathname}${locUrl.search}${locUrl.hash}`);
      }
    } catch {
      // Leave non-URL Location values untouched
    }
  }

  return new Response(upstreamResponse.body, {
    status: upstreamResponse.status,
    statusText: upstreamResponse.statusText,
    headers: responseHeaders,
  });
}
