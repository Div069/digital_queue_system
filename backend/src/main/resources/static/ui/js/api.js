async function dqFetch(path, options = {}) {
  let res;
  try {
    res = await fetch(DQ.API_BASE + path, { credentials: "omit", ...options });
  } catch (err) {
    throw new Error(
      "Cannot reach the queue server at " +
        (location.origin || "this host") +
        ". Is the backend running? (./gradlew bootRun --args='--spring.profiles.active=local')"
    );
  }
  if (!res.ok) {
    let msg = res.statusText;
    try {
      const b = await res.json();
      msg = b.message || b.error || msg;
    } catch (_) {}
    const err = new Error(msg);
    err.status = res.status;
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

function adminAuth() {
  return sessionStorage.getItem(DQ.ADMIN_KEY);
}

function basicHeader(user, pass) {
  return "Basic " + btoa(user + ":" + pass);
}

const api = {
  enroll(queueId, displayName, phone, serviceNote) {
    return dqFetch(`/api/v1/queues/${queueId}/tokens`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ displayName, phone, serviceNote }),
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
  board(queueId) {
    return dqFetch(`/api/v1/staff/queues/${queueId}/board`, {
      headers: { Authorization: staffAuth() },
    });
  },
  clearQueue(queueId) {
    return dqFetch(`/api/v1/staff/queues/${queueId}/clear`, {
      method: "POST",
      headers: { Authorization: staffAuth() },
    });
  },
  callNext(queueId, counterId) {
    return dqFetch(`/api/v1/staff/queues/${queueId}/call-next`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: staffAuth(),
      },
      body: JSON.stringify({ counterId }),
    });
  },
  setAssignedCounter(tokenId, counterId) {
    return dqFetch(`/api/v1/staff/tokens/${tokenId}/assigned-counter`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: staffAuth(),
      },
      body: JSON.stringify({ counterId }),
    });
  },
  publishWait(tokenId, minutes) {
    return dqFetch(`/api/v1/staff/tokens/${tokenId}/publish-wait`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: staffAuth(),
      },
      body: JSON.stringify({ minutes }),
    });
  },
  verifyCustomerCode(code) {
    return dqFetch(`/api/v1/staff/verify-code`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: staffAuth(),
      },
      body: JSON.stringify({ code: String(code).trim().toUpperCase() }),
    });
  },
  getCounterCount(queueId, authHeader) {
    const auth = authHeader || adminAuth();
    if (!auth) {
      return Promise.reject(Object.assign(new Error("Unauthorized"), { status: 401 }));
    }
    return dqFetch(`/api/v1/admin/queues/${queueId}/counters/count`, {
      headers: { Authorization: auth },
    });
  },
  setCounterCount(queueId, count, authHeader) {
    const auth = authHeader || adminAuth();
    if (!auth) {
      return Promise.reject(Object.assign(new Error("Unauthorized"), { status: 401 }));
    }
    return dqFetch(`/api/v1/admin/queues/${queueId}/counters/count`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: auth,
      },
      body: JSON.stringify({ count }),
    });
  },
  streamUrl(queueId) {
    return DQ.API_BASE + `/api/v1/queues/${queueId}/stream`;
  },
  displayBoard(queueId) {
    return dqFetch(`/api/v1/queues/${queueId}/display`);
  },
};