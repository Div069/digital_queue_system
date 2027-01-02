function dqLog(level, ...args) {
  if (typeof console === "undefined") return;
  const fn = console[level] || console.log;
  fn.apply(console, ["[TokenLine]", ...args]);
}

async function dqFetch(path, options = {}) {
  const timeoutMs = options.timeoutMs != null ? options.timeoutMs : DQ.REQUEST_TIMEOUT_MS || 30000;
  const { timeoutMs: _drop, signal: _sig, ...fetchOptions } = options;
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  let res;
  try {
    res = await fetch(DQ.API_BASE + path, {
      credentials: "omit",
      signal: controller.signal,
      ...fetchOptions,
    });
  } catch (err) {
    if (err && err.name === "AbortError") {
      dqLog("error", "Request timed out", path, timeoutMs + "ms");
      const timeoutErr = new Error(
        "Request timed out — the server may be busy or a service (database) is down. Please try again in a moment."
      );
      timeoutErr.code = "TIMEOUT";
      throw timeoutErr;
    }
    dqLog("error", "Cannot reach API", path, err);
    throw new Error(
      "Cannot reach the queue server at " +
        (location.origin || "this host") +
        ". Is the backend running?"
    );
  } finally {
    clearTimeout(timer);
  }
  if (!res.ok) {
    let msg = res.statusText;
    let code = "";
    try {
      const b = await res.json();
      msg = b.message || b.error || msg;
      code = b.error || "";
    } catch (_) {}
    dqLog("error", "API error", path, res.status, code || msg);
    const err = new Error(msg);
    err.status = res.status;
    err.code = code;
    throw err;
  }
  if (res.status === 204) return null;
  const text = await res.text();
  if (!text || !text.trim()) return null;
  return JSON.parse(text);
}

function staffAuth() {
  return sessionStorage.getItem(DQ.STAFF_KEY);
}

/** UTF-8 safe, so passwords can use any characters. */
function basicHeader(user, pass) {
  const bytes = new TextEncoder().encode(user + ":" + pass);
  return "Basic " + btoa(String.fromCharCode(...bytes));
}

/** A request as the signed-in owner or staff member. */
function asStaff(method, path, body) {
  return dqFetch("/api/v1" + path, {
    method,
    headers: {
      Authorization: staffAuth(),
      ...(body === undefined ? {} : { "Content-Type": "application/json" }),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

const api = {
  signUp(details) {
    return dqFetch("/api/v1/signup", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(details),
    });
  },
  /** Signed-in people also see their own business before it goes live. */
  business(slug) {
    return dqFetch(`/api/v1/businesses/${encodeURIComponent(slug)}`, {
      headers: staffAuth() ? { Authorization: staffAuth() } : {},
    });
  },
  me(authorizationHeader) {
    return dqFetch("/api/v1/staff/me", { headers: { Authorization: authorizationHeader || staffAuth() } });
  },
  setup: () => asStaff("GET", "/admin/business"),
  saveBusiness: (details) => asStaff("PUT", "/admin/business", details),
  saveQuestions: (questions) => asStaff("PUT", "/admin/business/questions", { questions }),
  saveCounters: (counters) => asStaff("PUT", "/admin/business/counters", { counters }),
  goLive: () => asStaff("POST", "/admin/business/go-live"),
  setAccepting: (accepting) => asStaff("POST", "/admin/business/accepting", { accepting }),
  addStaff: (username, password) => asStaff("POST", "/admin/staff", { username, password }),
  removeStaff: (id) => asStaff("DELETE", `/admin/staff/${id}`),
  /** action: arrive, finish or no-show */
  visit: (tokenId, action) => asStaff("POST", `/staff/tokens/${tokenId}/${action}`),
  enroll(queueId, details) {
    return dqFetch(`/api/v1/queues/${queueId}/tokens`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(details),
      timeoutMs: DQ.ENROLL_TIMEOUT_MS || 35000,
    });
  },
  getVapidPublicKey() {
    return dqFetch("/api/v1/push/vapid-public-key");
  },
  savePushSubscription(tokenId, secret, subscription) {
    const keys = subscription.keys || {};
    return dqFetch(`/api/v1/tokens/${tokenId}/push-subscription`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Customer-Access-Secret": secret,
      },
      body: JSON.stringify({
        endpoint: subscription.endpoint,
        p256dh: keys.p256dh,
        auth: keys.auth,
      }),
    });
  },
  getToken(tokenId, secret) {
    return dqFetch(`/api/v1/tokens/${tokenId}`, {
      headers: { "X-Customer-Access-Secret": secret },
    });
  },
  cancel(tokenId, secret) {
    return dqFetch(`/api/v1/tokens/${tokenId}/cancel`, {
      method: "POST",
      headers: { "X-Customer-Access-Secret": secret },
    });
  },
  board: (queueId) => asStaff("GET", `/staff/queues/${queueId}/board`),
  clearQueue: (queueId) => asStaff("POST", `/staff/queues/${queueId}/clear`),
  callNext: (queueId, counterId) => asStaff("POST", `/staff/queues/${queueId}/call-next`, { counterId }),
  setAssignedCounter: (tokenId, counterId) => asStaff("POST", `/staff/tokens/${tokenId}/assigned-counter`, { counterId }),
  publishWait: (tokenId, minutes) => asStaff("POST", `/staff/tokens/${tokenId}/publish-wait`, { minutes }),
  verifyCustomerCode: (code) => asStaff("POST", "/staff/verify-code", { code: String(code).trim().toUpperCase() }),
  streamUrl(queueId) {
    return DQ.API_BASE + `/api/v1/queues/${queueId}/stream`;
  },
  displayBoard(queueId) {
    return dqFetch(`/api/v1/queues/${queueId}/display`);
  },
};
