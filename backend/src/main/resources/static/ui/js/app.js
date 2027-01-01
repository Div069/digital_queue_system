const app = document.getElementById("app");
let sse = null;
let staffPollId = null;
let staffLiveId = null;
let staffBoardGen = 0;

function clearStaffTimers() {
  clearDqInterval(staffPollId);
  clearDqInterval(staffLiveId);
  staffPollId = null;
  staffLiveId = null;
  staffBoardGen += 1;
}

function isStaffBoardDom() {
  return !!document.getElementById("board") && !!document.getElementById("meta");
}

const DQ_POLL_MS = 5000;
const DQ_TICK_MS = 1000;

/** Hide dev defaults / demo passwords on Render and other public hosts. */
function isLocalDev() {
  return /^(localhost|127\.0\.0\.1)$/.test(location.hostname);
}

function formatMmSs(totalSeconds) {
  if (totalSeconds == null) return "—";
  const m = Math.floor(totalSeconds / 60);
  const s = totalSeconds % 60;
  return m + ":" + String(s).padStart(2, "0");
}

function decaySeconds(serverSeconds, fetchedAt) {
  if (serverSeconds == null || fetchedAt == null) return null;
  const elapsed = Math.floor((Date.now() - fetchedAt) / 1000);
  return Math.max(0, serverSeconds - elapsed);
}

function clearDqInterval(id) {
  if (id != null) clearInterval(id);
}

function tickLiveCountdowns(selector, fetchedAt) {
  document.querySelectorAll(selector).forEach((el) => {
    const base = el.dataset.rem;
    if (base === "" || base == null) return;
    const left = decaySeconds(parseInt(base, 10), fetchedAt);
    if (left == null) return;
    const prefix = el.dataset.prefix || "~";
    el.textContent = prefix + formatMmSs(left);
  });
}

function route() {
  if (sse) {
    sse.close();
    sse = null;
  }
  clearStaffTimers();
  document.body.className = "text-slate-900 min-h-screen antialiased";
  const raw = location.hash.replace(/^#\/?/, "").trim();
  const hash = raw || "home";
  const parts = hash.split("/");
  const page = parts[0];
  const arg = parts.slice(1).join("/");
  switch (page) {
    case "join":
      return renderJoin();
    case "token":
      return renderToken(arg);
    case "staff":
      return renderStaff();
    case "tv":
      return renderTv();
    case "admin":
      return renderAdmin();
    default:
      return renderHome();
  }
}

window.addEventListener("hashchange", route);

function el(html) {
  const d = document.createElement("div");
  d.innerHTML = html.trim();
  return d.firstElementChild;
}

function escHtml(s) {
  return String(s ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/"/g, "&quot;");
}

function staffTokenHead(t) {
  const name = t.displayName && String(t.displayName).trim();
  const svc = t.serviceNote && String(t.serviceNote).trim();
  const nameLine = name
    ? `<span class="text-sm font-medium text-slate-700 truncate block" title="${escHtml(name)}">${escHtml(name)}</span>`
    : "";
  const svcLine = svc
    ? `<span class="text-[10px] text-blue-900 bg-blue-50 border border-blue-200 rounded px-1.5 py-1 block max-w-[14rem] mt-1 leading-snug" title="${escHtml(svc)}"><span class="font-semibold">Service:</span> ${escHtml(svc)}</span>`
    : `<span class="text-[10px] text-slate-400 block mt-1">No service note</span>`;
  return `<div class="min-w-[6rem] max-w-[14rem] shrink-0 basis-full sm:basis-auto">
      <span class="text-lg font-bold leading-tight block">${escHtml(t.displayNumber)}</span>
      ${nameLine}
      ${svcLine}
    </div>`;
}

function badge(status) {
  const map = {
    WAITING: "bg-amber-100 text-amber-900",
    CALLED: "bg-emerald-100 text-emerald-900",
    SERVED: "bg-slate-200",
    CANCELLED: "bg-slate-100 text-slate-500",
    NO_SHOW: "bg-red-100 text-red-900",
  };
  return `<span class="text-xs font-semibold uppercase px-3 py-1 rounded-full ${map[status] || ""}">${status}</span>`;
}

function renderHome() {
  document.body.classList.add("dq-body-home");
  app.innerHTML = `
    <header class="mb-8 sm:mb-10 flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
      <div class="flex gap-4 items-start">
        <div class="dq-logo shrink-0" aria-hidden="true">T</div>
        <div>
          <p class="text-xs font-semibold uppercase tracking-widest text-blue-600">Walk-in · no app</p>
          <h1 class="text-3xl sm:text-4xl font-bold text-slate-900 tracking-tight">${DQ.PROJECT_NAME}</h1>
          <p class="text-slate-600 mt-1 text-sm sm:text-base max-w-md">${DQ.TAGLINE}</p>
        </div>
      </div>
    </header>
    <div class="grid sm:grid-cols-2 gap-3 sm:gap-4" id="homeGrid"></div>
    <p class="mt-8 text-center text-xs text-slate-400 sm:hidden">Tap a role to continue</p>
  `;
  const grid = document.getElementById("homeGrid");
  const cards = [
    { t: "Join queue", d: "Get your token in seconds", href: "#/join", icon: "🎫", dark: false, primary: true },
    { t: "Staff console", d: "Counters · timers · verify codes", href: "#/staff", icon: "👤", dark: false },
    { t: "TV display", d: "Now serving & wait times", href: "#/tv", icon: "📺", dark: true },
    { t: "Admin", d: "Entrance QR & queue IDs", href: "#/admin", icon: "⚙️", dark: false },
  ];
  cards.forEach(({ t, d, href, icon, dark, primary }) => {
    const ring = primary ? "ring-2 ring-blue-200 ring-offset-2" : "";
    const a = el(`<a href="${href}" class="dq-card ${dark ? "dq-card-dark" : ""} ${ring} flex gap-3 items-start group focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:ring-offset-2">
      <span class="text-2xl leading-none mt-0.5" aria-hidden="true">${icon}</span>
      <span class="flex-1 min-w-0">
        <h2 class="font-semibold text-lg leading-tight flex items-center gap-2">${t}
          <span class="dq-card-arrow text-blue-500 text-sm">→</span>
        </h2>
        <p class="text-sm mt-1 ${dark ? "text-slate-300" : "text-slate-600"}">${d}</p>
      </span>
    </a>`);
    grid.appendChild(a);
  });
}

function renderJoin() {
  document.body.classList.add("dq-body-join");
  app.innerHTML = `
    <a href="#/" class="inline-flex items-center gap-1 text-sm font-medium text-blue-600 hover:text-blue-800 py-2">← Back</a>
  <div class="mt-2 max-w-lg mx-auto">
    <div class="flex gap-3 items-center mb-6">
      <div class="dq-logo shrink-0 text-base">T</div>
      <div>
        <h1 class="text-2xl sm:text-3xl font-bold text-slate-900">Join the queue</h1>
        <p class="text-slate-600 text-sm mt-0.5">We’ll text your place in line on this phone.</p>
      </div>
    </div>
    <form id="joinForm" class="space-y-5 bg-white/90 backdrop-blur border border-slate-200/80 rounded-2xl p-5 sm:p-7 shadow-lg shadow-blue-900/5">
      <label class="block ring-2 ring-blue-100 rounded-xl p-3 bg-blue-50/40">
        <span class="text-sm font-bold text-blue-900">What do you need? (order / service) *</span>
        <textarea name="service" required rows="3" maxlength="500" placeholder="Describe your order or service — e.g. Haircut + colour, Table for 4, Document pickup…" class="dq-input mt-2 resize-y min-h-[5rem] bg-white"></textarea>
        <span class="text-xs text-blue-800/80 mt-1 block">Shown to staff when they set your prep time.</span>
      </label>
      <label class="block">
        <span class="text-sm font-semibold text-slate-800">Your name *</span>
        <input name="name" required autocomplete="name" placeholder="e.g. Alex" class="dq-input mt-2" />
      </label>
      <label class="block">
        <span class="text-sm font-semibold text-slate-800">Mobile number</span>
        <input name="phone" required inputmode="tel" autocomplete="tel" minlength="10" maxlength="15" placeholder="10-digit mobile" class="dq-input mt-2" id="joinPhone" />
        <span class="text-xs text-slate-500 mt-1 block">Used to resume your token if you refresh.</span>
      </label>
      <p id="joinErr" class="text-red-800 text-sm bg-red-50 border border-red-200 rounded-xl px-3 py-2.5" style="display:none" role="alert"></p>
      <button type="submit" id="joinBtn" class="dq-btn-primary">Get my token</button>
    </form>
    <details class="mt-6 text-sm text-slate-600 bg-white/60 border border-slate-200 rounded-xl px-4 py-3">
      <summary class="font-medium cursor-pointer select-none py-1">What happens next?</summary>
      <ol class="mt-2 space-y-1.5 list-decimal list-inside text-slate-600 pb-1">
        <li>You receive a token number (e.g. A-25).</li>
        <li>Watch live wait time on your phone.</li>
        <li>When called, show your code at the counter.</li>
      </ol>
    </details>
  </div>
  `;
  const phoneInput = document.getElementById("joinPhone");
  if (phoneInput) {
    phoneInput.addEventListener("input", () => {
      phoneInput.value = phoneInput.value.replace(/[^\d+\s-]/g, "");
    });
  }
  document.getElementById("joinForm").onsubmit = async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    const err = document.getElementById("joinErr");
    const btn = document.getElementById("joinBtn");
    const phone = String(fd.get("phone") || "").replace(/\s/g, "");
    err.style.display = "none";
    btn.disabled = true;
    btn.textContent = "Reserving your token…";
    try {
      const res = await api.enroll(
        DQ.QUEUE_ID,
        String(fd.get("name")).trim(),
        phone,
        String(fd.get("service")).trim()
      );
      sessionStorage.setItem(DQ.SECRET_PREFIX + res.tokenId, res.accessSecret);
      localStorage.setItem(DQ.PHONE_ACTIVE_PREFIX + DQ.QUEUE_ID + ":" + phone, res.tokenId);
      location.hash = "#/token/" + res.tokenId;
      route();
    } catch (ex) {
      err.textContent = ex.message || "Join failed";
      err.style.display = "block";
    } finally {
      btn.disabled = false;
      btn.textContent = "Get my token";
    }
  };
}

function renderToken(tokenId) {
  const secret = sessionStorage.getItem(DQ.SECRET_PREFIX + tokenId);
  app.innerHTML = `
    <a href="#/" class="text-sm text-blue-600">← Home</a>
    <div id="tokenBody" class="mt-4 max-w-md"><p class="text-slate-500">Loading…</p></div>
  `;
  if (!secret) {
    document.getElementById("tokenBody").innerHTML =
      '<p class="text-amber-800 bg-amber-50 p-4 rounded-xl">Missing access key. <a class="underline" href="#/join">Join again</a>.</p>';
    return;
  }
  let tokenFetchedAt = Date.now();
  let lastStatus = null;

  function notifyCalled(t) {
    const title = "You're up — " + t.displayNumber;
    const body = "Go to " + (t.assignedCounterLabel || t.activeClaim?.counterLabel || "your counter") + " and show your code.";
    if (typeof Notification !== "undefined" && Notification.permission === "granted") {
      try {
        new Notification(title, { body, tag: "called-" + tokenId });
      } catch (_) {}
    }
  }

  async function enableTurnAlerts(tokenId, secret) {
    if (typeof Notification !== "undefined" && Notification.permission === "default") {
      try {
        await Notification.requestPermission();
      } catch (_) {}
    }
    if (!("serviceWorker" in navigator) || !("PushManager" in window)) return;
    try {
      const reg = await navigator.serviceWorker.register("/ui/sw.js");
      let vapid = null;
      try {
        const vk = await api.getVapidPublicKey();
        vapid = vk && vk.publicKey;
      } catch (_) {}
      if (!vapid) {
        return Notification.permission === "granted" ? "tab" : "denied";
      }
      const sub = await reg.pushManager.subscribe({
        userVisibleOnly: true,
        applicationServerKey: urlBase64ToUint8Array(vapid),
      });
      await api.savePushSubscription(tokenId, secret, sub.toJSON());
      return "push";
    } catch (_) {
      return Notification.permission === "granted" ? "tab" : "denied";
    }
  }

  function urlBase64ToUint8Array(base64String) {
    const padding = "=".repeat((4 - (base64String.length % 4)) % 4);
    const base64 = (base64String + padding).replace(/-/g, "+").replace(/_/g, "/");
    const raw = atob(base64);
    const out = new Uint8Array(raw.length);
    for (let i = 0; i < raw.length; ++i) out[i] = raw.charCodeAt(i);
    return out;
  }

  const refresh = async () => {
    try {
      tokenFetchedAt = Date.now();
      const t = await api.getToken(tokenId, secret);
      if (lastStatus === "WAITING" && t.status === "CALLED") {
        notifyCalled(t);
      }
      lastStatus = t.status;
      const claim =
        t.activeClaim &&
        `<div class="mt-4 bg-emerald-50 border border-emerald-200 rounded-2xl p-6 text-center">
          <p class="font-semibold text-emerald-900">Show staff this code</p>
          <p class="text-3xl font-mono font-bold tracking-widest text-emerald-900 mt-2">${t.activeClaim.verificationCode || "—"}</p>
          <p class="text-sm text-emerald-800 mt-1">${t.activeClaim.counterLabel || "Counter"}</p>
          <div id="claimQr" class="qr-box flex justify-center mt-3"></div>
        </div>`;
      document.getElementById("tokenBody").innerHTML = `
        <div class="bg-white border rounded-2xl p-6 text-center shadow-sm">
          <p class="text-sm uppercase text-slate-500">Your number</p>
          <p class="text-5xl font-bold text-blue-900 mt-1">${t.displayNumber}</p>
          <div class="mt-3">${badge(t.status)}</div>
          ${t.serviceNote ? `<p class="mt-2 text-sm text-slate-600 text-left border-t pt-2"><span class="text-slate-500">Service:</span> ${escHtml(t.serviceNote)}</p>` : ""}
          ${t.assignedCounterLabel ? `<p class="mt-2 text-sm text-slate-600">Assigned: <strong>${t.assignedCounterLabel}</strong></p>` : ""}
          ${t.status === "WAITING" ? `<p class="mt-3 text-lg"><strong>${t.peopleAhead}</strong> ahead at your counter</p>` : ""}
          ${t.customerHint ? `<p class="mt-3 text-blue-900 bg-blue-50 border border-blue-200 rounded-xl px-3 py-2 text-sm text-left">${escHtml(t.customerHint)}</p>` : ""}
          ${t.waitRemainingSeconds != null ? `<p class="mt-3 text-2xl font-bold text-blue-700"><span class="live-countdown" data-rem="${t.waitRemainingSeconds}" data-prefix="~"></span> remaining</p><p class="text-xs text-slate-500">Approx. order prep + line ahead</p>` : ""}
          ${t.status === "WAITING" ? `<button type="button" id="enableAlerts" class="mt-4 w-full text-sm border border-slate-300 rounded-xl py-2.5 font-medium text-slate-700 hover:bg-slate-50">Notify me when I&apos;m called</button>` : ""}
          ${t.status === "CALLED" ? `<p class="mt-4 text-emerald-800 font-medium text-lg">Go to ${t.activeClaim?.counterLabel || t.assignedCounterLabel || "the counter"} — give staff your code below</p>` : ""}
        </div>
        ${claim || ""}
        ${t.status === "WAITING" ? '<button id="cancelBtn" class="mt-4 w-full border rounded-xl py-2 text-slate-600">Leave queue</button>' : ""}
      `;
      if (t.activeClaim && t.activeClaim.verificationCode) {
        const box = document.getElementById("claimQr");
        box.innerHTML = "";
        new QRCode(box, {
          text: t.activeClaim.verificationCode,
          width: 180,
          height: 180,
        });
      }
      const cancel = document.getElementById("cancelBtn");
      if (cancel)
        cancel.onclick = async () => {
          if (!confirm("Leave queue?")) return;
          await api.cancel(tokenId, secret);
          sessionStorage.removeItem(DQ.SECRET_PREFIX + tokenId);
          location.hash = "#/join";
        };
      const alertsBtn = document.getElementById("enableAlerts");
      if (alertsBtn) {
        alertsBtn.onclick = async () => {
          alertsBtn.disabled = true;
          alertsBtn.textContent = "Enabling…";
          const mode = await enableTurnAlerts(tokenId, secret);
          if (mode === "push") {
            alertsBtn.textContent = "Push alerts on (can close tab after permission)";
          } else if (mode === "tab" || Notification.permission === "granted") {
            alertsBtn.textContent = "Tab alerts on — keep this page open until called";
          } else {
            alertsBtn.textContent = "Allow notifications in browser settings";
          }
        };
      }
      tickLiveCountdowns("#tokenBody .live-countdown", tokenFetchedAt);
    } catch (ex) {
      document.getElementById("tokenBody").innerHTML = `<p class="text-red-800">${ex.message}</p>`;
    }
  };
  refresh();
  const pollTimer = setInterval(refresh, DQ_POLL_MS);
  const liveTimer = setInterval(
    () => tickLiveCountdowns("#tokenBody .live-countdown", tokenFetchedAt),
    DQ_TICK_MS
  );
  window.addEventListener(
    "hashchange",
    () => {
      clearDqInterval(pollTimer);
      clearDqInterval(liveTimer);
    },
    { once: true }
  );
}

function renderStaff() {
  const auth = staffAuth();
  if (!auth) {
    app.innerHTML = `
      <a href="#/" class="text-sm text-blue-600">← Home</a>
      <h1 class="text-2xl font-bold mt-2">Staff login</h1>
      <form id="loginForm" class="mt-4 max-w-sm space-y-3 bg-white border rounded-2xl p-6">
        <input name="user" autocomplete="username" placeholder="staff" class="w-full border rounded-lg px-3 py-2" />
        <input name="pass" type="password" autocomplete="current-password" placeholder="Staff password" class="w-full border rounded-lg px-3 py-2" />
        <p id="loginErr" class="hidden text-sm text-red-700"></p>
        <button class="w-full bg-blue-600 text-white py-2 rounded-xl font-semibold">Sign in</button>
      </form>
    `;
    document.getElementById("loginForm").onsubmit = async (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      const user = String(fd.get("user") || "").trim();
      const pass = String(fd.get("pass") || "");
      const errEl = document.getElementById("loginErr");
      if (!user || !pass) {
        if (errEl) {
          errEl.textContent = "Enter staff username and password.";
          errEl.classList.remove("hidden");
        }
        return;
      }
      const header = basicHeader(user, pass);
      const signInBtn = e.target.querySelector("button");
      if (signInBtn) signInBtn.disabled = true;
      let loginPageActive = true;
      try {
        await api.board(DQ.QUEUE_ID, header);
        sessionStorage.setItem(DQ.STAFF_KEY, header);
        loginPageActive = false;
        route();
      } catch (ex) {
        sessionStorage.removeItem(DQ.STAFF_KEY);
        const msg =
          ex.status === 401 || ex.message === "Unauthorized"
            ? "Staff login failed — check username and password (on Render: STAFF_USERNAME / STAFF_PASSWORD)."
            : ex.message || "Login failed";
        const errLive = loginPageActive && document.getElementById("loginErr");
        if (errLive) {
          errLive.textContent = msg;
          errLive.classList.remove("hidden");
        } else if (loginPageActive) {
          alert(msg);
        }
      } finally {
        if (loginPageActive && signInBtn && document.body.contains(signInBtn)) {
          signInBtn.disabled = false;
        }
      }
    };
    return;
  }

  app.innerHTML = `
    <div class="flex justify-between items-center">
      <a href="#/" class="text-sm text-blue-600">← Home</a>
      <button id="logout" class="text-sm text-slate-500">Log out</button>
    </div>
    <header class="mt-4 flex flex-wrap gap-4 items-center justify-between">
      <div><h1 class="text-2xl font-bold">Staff board</h1><p id="meta" class="text-sm text-slate-600"></p></div>
      <button id="callNext" class="bg-emerald-600 text-white font-bold text-lg px-6 py-3 rounded-xl shadow hover:bg-emerald-700" title="Call when their order is ready">Call next</button>
    </header>
    <p class="text-sm text-slate-600 mt-2">Assigned counter stays fixed when timers run out (even if all counters are busy). Change it manually per row below. Auto-call only when <em>your</em> counter is free.</p>
    <p id="msg" class="mt-2 text-emerald-800"></p>
    <div class="mt-4 flex flex-wrap items-end gap-3 bg-white border rounded-xl p-4">
      <label class="text-xs text-slate-500">Template min (suggested order / prep time per row)
        <input id="waitTemplateMin" type="number" min="1" max="240" step="1" value="3" class="block mt-1 w-20 border rounded-lg px-2 py-1 text-sm" />
      </label>
      <button type="button" id="countersAdminBtn" class="text-sm border px-3 py-2 rounded-lg">Counters (admin)</button>
      <button type="button" id="clearQueueBtn" class="text-sm border border-red-300 text-red-800 px-3 py-2 rounded-lg hover:bg-red-50">Clear whole queue</button>
      <p class="text-xs text-slate-500 w-full">Enter each customer&apos;s code in their <strong>At counter</strong> box (one field per counter).</p>
    </div>
    <div id="board" class="grid md:grid-cols-2 gap-6 mt-6"></div>
    <p class="text-[10px] text-slate-400 mt-4">Order min per row; total wait auto (ahead on same counter).</p>
  `;
  function parseMinutesInput(raw) {
    const minutes = parseInt(String(raw), 10);
    if (!Number.isFinite(minutes) || minutes < 1) {
      throw new Error("Enter order time as whole minutes (1 or more).");
    }
    return minutes;
  }

  document.getElementById("clearQueueBtn").onclick = async () => {
    if (
      !confirm(
        "Release ALL customers in the queue (waiting + at counter)? They will be cancelled and can join again. This cannot be undone."
      )
    ) {
      return;
    }
    if (prompt('Type CLEAR to confirm') !== "CLEAR") {
      return;
    }
    try {
      const r = await api.clearQueue(DQ.QUEUE_ID);
      document.getElementById("msg").textContent =
        "Cleared " + (r.cleared ?? 0) + " customer(s) from the queue";
      loadBoard();
    } catch (ex) {
      alert(ex.message);
    }
  };
  document.getElementById("countersAdminBtn").onclick = async () => {
    const user = String(prompt("Admin username", "admin") || "").trim();
    if (!user) return;
    const passRaw = prompt("Admin password", "");
    if (passRaw == null) return;
    const pass = String(passRaw);
    if (!pass) {
      alert("Enter admin password.");
      return;
    }
    const adminHeader = basicHeader(user, pass);
    let count = 1;
    try {
      const cur = await api.getCounterCount(DQ.QUEUE_ID, adminHeader);
      sessionStorage.setItem(DQ.ADMIN_KEY, adminHeader);
      count = parseInt(prompt("Active counters (pipeline must be empty)", String(cur.count)), 10);
    } catch (ex) {
      sessionStorage.removeItem(DQ.ADMIN_KEY);
      const msg =
        ex.status === 401 || ex.message === "Unauthorized"
          ? "Admin login failed — check username and password (on Render: ADMIN_USERNAME / ADMIN_PASSWORD)."
          : ex.message;
      alert(msg);
      return;
    }
    if (!Number.isFinite(count)) return;
    try {
      const r = await api.setCounterCount(DQ.QUEUE_ID, count, adminHeader);
      document.getElementById("msg").textContent = "Counters set to " + r.count;
    } catch (ex) {
      if (ex.status === 401 || ex.message === "Unauthorized") {
        sessionStorage.removeItem(DQ.ADMIN_KEY);
        alert("Admin session expired or invalid. Try again.");
      } else {
        alert(ex.message);
      }
    }
  };
  document.getElementById("logout").onclick = () => {
    sessionStorage.removeItem(DQ.STAFF_KEY);
    route();
  };
  document.getElementById("callNext").onclick = async () => {
    try {
      const r = await api.callNext(DQ.QUEUE_ID, DQ.COUNTER_ID);
      document.getElementById("msg").textContent = "Called " + r.displayNumber;
      loadBoard();
    } catch (ex) {
      alert(ex.message);
    }
  };

  let staffFetchedAt = Date.now();

  function paint(board) {
    if (!isStaffBoardDom()) return;
    staffFetchedAt = Date.now();
    const meta = document.getElementById("meta");
    meta.textContent = "Status " + board.queueStatus + " · v" + board.queueVersion;
    const col = (title, list, actions) => `
      <div class="bg-white border rounded-2xl p-4 shadow-sm">
        <h2 class="font-semibold mb-3">${title} (${list.length})</h2>
        <ul class="space-y-2">${list
          .map(
            (t, i) => `
          <li class="flex flex-wrap items-center gap-2 bg-slate-50 rounded-xl px-3 py-2">
            ${staffTokenHead(t)}
            ${badge(t.status)}
            ${actions ? actions(t, i) : ""}
          </li>`
          )
          .join("") || '<li class="text-slate-400 text-sm">Empty</li>'}
        </ul>
      </div>`;
    document.getElementById("board").innerHTML =
      col("Waiting", board.waiting, (t, i) => {
        const tpl = parseInt(document.getElementById("waitTemplateMin")?.value || "3", 10);
        const suggested = tpl;
        const mins = t.orderMinutes != null ? t.orderMinutes : suggested;
        const counterOpts = (board.counters || [])
          .map(
            (c) =>
              `<option value="${c.counterId}" ${c.counterId === t.assignedCounterId ? "selected" : ""}>${c.label}</option>`
          )
          .join("");
        const counter = `<select class="counter-pick text-[10px] border rounded px-1 max-w-[7rem]" data-id="${t.tokenId}">${counterOpts}</select>
               <button type="button" class="set-counter text-[10px] border px-1 rounded" data-id="${t.tokenId}">Set</button>`;
        const live =
          t.waitRemainingSeconds != null
            ? `<span class="staff-wait-live live-countdown text-xs font-bold text-blue-700" data-rem="${t.waitRemainingSeconds}" data-prefix="~"></span><span class="text-xs text-slate-500"> left approx.</span>`
            : `<span class="text-xs text-slate-500">not published</span>`;
        return `${counter}
        <label class="text-[10px] text-slate-500">order min<input type="number" min="1" max="240" step="1" value="${mins}" class="wait-min block w-14 text-xs border rounded px-1 mt-0.5" /></label>
        <button type="button" class="override-wait text-xs bg-blue-600 text-white px-2 py-1 rounded" data-id="${t.tokenId}" data-dn="${t.displayNumber}">Set order</button>
        ${live}`;
      }) +
      col("At counter", board.called, (t) => {
        const label = t.assignedCounterLabel || "Counter";
        return `<div class="w-full basis-full mt-1 border border-emerald-200 rounded-lg bg-white p-2 flex flex-wrap items-center gap-2">
          <span class="text-xs font-semibold text-emerald-800 w-full">${label}</span>
          <input type="text" maxlength="12" placeholder="Customer code" class="counter-code uppercase font-mono tracking-wider flex-1 min-w-[6rem] border rounded px-2 py-1 text-sm" data-dn="${t.displayNumber}" />
          <button type="button" class="verify-row-code text-xs bg-emerald-700 text-white px-3 py-1.5 rounded font-semibold">Verify &amp; complete</button>
        </div>`;
      });
    tickLiveCountdowns("#board .live-countdown", staffFetchedAt);
    document.querySelectorAll(".verify-row-code").forEach((b) =>
      (b.onclick = async () => {
        const row = b.closest("li");
        const input = row.querySelector(".counter-code");
        const code = input?.value || "";
        if (!code.trim()) {
          alert("Enter the customer code for this counter");
          return;
        }
        try {
          await api.verifyCustomerCode(code);
          if (input) input.value = "";
          const dn = input?.dataset.dn || "";
          document.getElementById("msg").textContent =
            "Completed " + dn + " at " + (row.querySelector(".font-semibold")?.textContent || "counter");
          loadBoard();
        } catch (ex) {
          alert(ex.message);
        }
      })
    );
    document.querySelectorAll(".set-counter").forEach((b) =>
      (b.onclick = async () => {
        const row = b.closest("li");
        const counterId = row.querySelector(".counter-pick").value;
        try {
          await api.setAssignedCounter(b.dataset.id, counterId);
          document.getElementById("msg").textContent = "Counter updated — allocation kept until you change it";
          loadBoard();
        } catch (ex) {
          alert(ex.message);
        }
      })
    );
    document.querySelectorAll(".override-wait").forEach((b) =>
      (b.onclick = async () => {
        const row = b.closest("li");
        let minutes;
        try {
          minutes = parseMinutesInput(row.querySelector(".wait-min").value);
        } catch (ex) {
          alert(ex.message);
          return;
        }
        try {
          await api.publishWait(b.dataset.id, minutes);
          document.getElementById("msg").textContent =
            "Order ~" + minutes + " min for " + b.dataset.dn + " — total wait updates for everyone behind on that counter";
          loadBoard();
        } catch (ex) {
          alert(ex.message);
        }
      })
    );
  }

  function staffEditingTimer() {
    const el = document.activeElement;
    return el && el.matches("#waitTemplateMin, .wait-min, .counter-code, .counter-pick");
  }

  const boardGen = staffBoardGen;
  async function loadBoard() {
    if (boardGen !== staffBoardGen) return;
    if (!isStaffBoardDom()) return;
    if (staffEditingTimer()) return;
    try {
      const board = await api.board(DQ.QUEUE_ID);
      if (boardGen !== staffBoardGen || !isStaffBoardDom()) return;
      paint(board);
    } catch (ex) {
      if (boardGen !== staffBoardGen) return;
      if (ex.status === 401 || ex.message === "Unauthorized") {
        sessionStorage.removeItem(DQ.STAFF_KEY);
        route();
        return;
      }
      alert(ex.message);
    }
  }
  loadBoard();
  staffPollId = setInterval(loadBoard, DQ_POLL_MS);
  staffLiveId = setInterval(() => {
    if (boardGen !== staffBoardGen || !isStaffBoardDom()) return;
    tickLiveCountdowns("#board .live-countdown", staffFetchedAt);
  }, DQ_TICK_MS);
  sse = new EventSource(api.streamUrl(DQ.QUEUE_ID));
  sse.addEventListener("board", (ev) => {
    if (boardGen !== staffBoardGen) return;
    if (staffEditingTimer()) return;
    paint(JSON.parse(ev.data));
  });
}

function renderTv() {
  document.body.className = "tv-dark";
  app.innerHTML = `
    <div class="flex justify-between px-6 py-4 text-slate-400 text-sm">
      <span>TV display</span><span id="clock"></span><a href="#/" class="hover:text-white">Exit</a>
    </div>
    <div class="mx-auto max-w-4xl px-6 py-10 flex flex-col lg:flex-row gap-12 lg:gap-16 items-start justify-center">
      <section class="text-center flex-1 w-full">
        <p class="text-emerald-400 uppercase tracking-[0.3em] text-xl">Now serving</p>
        <p id="now" class="text-[7rem] font-black leading-none mt-4">—</p>
        <p class="text-slate-500 text-sm mt-4 max-w-xs mx-auto">Call from staff when the order is ready at the counter</p>
      </section>
      <section class="w-full flex-1 max-w-md lg:max-w-lg">
        <p class="text-slate-400 uppercase tracking-widest text-sm">Up next</p>
        <p class="text-slate-500 text-sm mt-1 leading-snug">
          Approx. wait shown for each customer — set and updated on the <span class="text-slate-400">staff board</span> (may change).
        </p>
        <ul id="next" class="mt-5 flex flex-col gap-3"></ul>
      </section>
    </div>
  `;
  const tick = () => {
    document.getElementById("clock").textContent = new Date().toLocaleTimeString();
  };
  tick();
  const clockTimer = setInterval(tick, 30000);

  let tvSnapshot = null;

  function paintTv(b, fetchedAt) {
    tvSnapshot = { board: b, fetchedAt: fetchedAt || Date.now() };
    renderTvFromSnapshot();
  }

  function renderTvFromSnapshot() {
    if (!tvSnapshot) return;
    const b = tvSnapshot.board;
    const at = tvSnapshot.fetchedAt;
    const cur = b.called[0];
    document.getElementById("now").textContent = cur?.displayNumber || "—";
    const list = b.waiting.slice(0, 8);
    const nextEl = document.getElementById("next");
    if (!list.length) {
      nextEl.innerHTML =
        '<li class="text-slate-600 text-lg py-6 text-center">No one waiting</li>';
      return;
    }
    nextEl.innerHTML = list
      .map((t) => {
        const pending = t.waitRemainingSeconds == null;
        const remAttr = pending ? "" : ` data-rem="${t.waitRemainingSeconds}"`;
        const display = pending
          ? '<span class="tv-wait-pending text-slate-500 text-lg">Pending</span>'
          : '<span class="tv-wait-live live-countdown text-blue-300 text-2xl font-mono font-bold"' +
            remAttr +
            ' data-prefix="~"></span>';
        const cl = t.assignedCounterLabel
          ? `<span class="text-xs text-slate-400 block">${t.assignedCounterLabel}</span>`
          : "";
        return `<li class="flex items-center justify-between gap-4 bg-slate-800/90 border border-slate-700 rounded-2xl px-5 py-4">
          <span class="text-3xl font-black">${t.displayNumber}${cl}</span>
          <div class="text-right">
            <span class="block text-[10px] uppercase tracking-wider text-slate-500">approx. wait</span>
            ${display}
          </div>
        </li>`;
      })
      .join("");
    tickLiveCountdowns("#next .live-countdown", at);
  }

  async function refreshTvBoard() {
    try {
      paintTv(await api.displayBoard(DQ.QUEUE_ID), Date.now());
    } catch (_) {
      if (tvSnapshot) renderTvFromSnapshot();
    }
  }

  sse = new EventSource(api.streamUrl(DQ.QUEUE_ID));
  sse.addEventListener("board", (ev) => paintTv(JSON.parse(ev.data), Date.now()));

  refreshTvBoard();
  const pollTimer = setInterval(refreshTvBoard, DQ_POLL_MS);
  const liveTimer = setInterval(() => {
    if (tvSnapshot) tickLiveCountdowns("#next .live-countdown", tvSnapshot.fetchedAt);
  }, DQ_TICK_MS);

  window.addEventListener(
    "hashchange",
    () => {
      clearInterval(clockTimer);
      clearInterval(pollTimer);
      clearInterval(liveTimer);
    },
    { once: true }
  );
}

function renderAdmin() {
  const joinUrl = location.origin + "/ui/index.html#/join";
  app.innerHTML = `
    <a href="#/" class="inline-flex text-sm font-medium text-blue-600 py-2">← Home</a>
    <header class="mt-2 mb-6 max-w-2xl">
      <h1 class="text-2xl sm:text-3xl font-bold">Setup &amp; entrance</h1>
      <p class="text-slate-600 mt-2 text-sm sm:text-base">Print or display the QR at the door. Customers scan it, enter <strong>name + phone</strong> on the join page, and get a token — no app install.</p>
    </header>
    <div class="grid md:grid-cols-2 gap-6">
      <div class="bg-white border rounded-2xl p-6 shadow-sm">
        <h2 class="font-semibold text-lg">Customer entrance</h2>
        <p class="text-sm text-slate-600 mt-1">When you host TokenLine on a public URL, this link updates automatically (uses your site’s domain).</p>
        <div id="entranceQr" class="qr-box flex justify-center my-5"></div>
        <p class="text-xs font-medium text-slate-500 uppercase tracking-wide">Join link</p>
        <code id="joinUrlText" class="text-xs break-all text-slate-700 block mt-1">${escHtml(joinUrl)}</code>
        <div class="flex flex-wrap gap-2 mt-4">
          <button type="button" id="copyJoinUrl" class="text-sm font-medium bg-blue-600 text-white px-4 py-2 rounded-lg hover:bg-blue-700">Copy link</button>
          <a href="#/join" class="text-sm font-medium border px-4 py-2 rounded-lg">Preview join page</a>
        </div>
      </div>
      <div class="space-y-4">
        <div class="bg-slate-50 border rounded-2xl p-6 text-sm">
          <h2 class="font-semibold text-slate-900">Who uses what</h2>
          <ul class="mt-3 space-y-2 text-slate-700 list-disc list-inside">
            <li><strong>Customers</strong> — QR / join link only</li>
            <li><strong>Staff</strong> — <a href="#/staff" class="text-blue-600 underline">Staff console</a> (call, timers, codes)</li>
            <li><strong>TV</strong> — <a href="#/tv" class="text-blue-600 underline">Display board</a> in the waiting area</li>
          </ul>
        </div>
        ${
          isLocalDev()
            ? `<details class="bg-white border rounded-2xl p-6 text-sm">
          <summary class="font-semibold cursor-pointer select-none">Local demo IDs &amp; logins</summary>
          <div class="mt-3 font-mono text-xs space-y-3 text-slate-600">
            <p><span class="text-slate-500 font-sans text-[11px] uppercase">Queue id (backend)</span><br>${DQ.QUEUE_ID}</p>
            <p><span class="text-slate-500 font-sans text-[11px] uppercase">Default counter id</span><br>${DQ.COUNTER_ID}</p>
            <p><span class="text-slate-500 font-sans text-[11px] uppercase">Staff login</span><br>staff / staff-dev</p>
            <p><span class="text-slate-500 font-sans text-[11px] uppercase">Admin login (counter count)</span><br>admin / admin-dev</p>
          </div>
          <p class="text-slate-600 font-sans mt-3 pt-3 border-t text-xs">Local dev only — hidden on hosted URLs.</p>
        </details>`
            : ""
        }
      </div>
    </div>
  `;
  new QRCode(document.getElementById("entranceQr"), { text: joinUrl, width: 220, height: 220 });
  document.getElementById("copyJoinUrl").onclick = async () => {
    try {
      await navigator.clipboard.writeText(joinUrl);
      document.getElementById("copyJoinUrl").textContent = "Copied!";
      setTimeout(() => {
        document.getElementById("copyJoinUrl").textContent = "Copy link";
      }, 2000);
    } catch (_) {
      alert("Copy failed — select the URL below and copy manually.");
    }
  };
}

route();