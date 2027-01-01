const app = document.getElementById("app");

const DQ_POLL_MS = 5000;
const DQ_TICK_MS = 1000;

/* ---------- Helpers ---------- */

/** Hide dev defaults / demo passwords on Render and other public hosts. */
function isLocalDev() {
  return /^(localhost|127\.0\.0\.1)$/.test(location.hostname);
}

function formatMmSs(totalSeconds) {
  const m = Math.floor(totalSeconds / 60);
  const s = totalSeconds % 60;
  return m + ":" + String(s).padStart(2, "0");
}

function decaySeconds(serverSeconds, fetchedAt) {
  const elapsed = Math.floor((Date.now() - fetchedAt) / 1000);
  return Math.max(0, serverSeconds - elapsed);
}

function countdown(seconds) {
  return `<span class="live-countdown" data-rem="${Number(seconds)}"></span>`;
}

function tickLiveCountdowns(selector, fetchedAt) {
  document.querySelectorAll(selector).forEach((el) => {
    const left = decaySeconds(parseInt(el.dataset.rem, 10), fetchedAt);
    el.textContent = left > 0 ? "~" + formatMmSs(left) : "Any moment";
  });
}

function escHtml(s) {
  return String(s ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function plural(n, one, many) {
  return n + " " + (n === 1 ? one : many);
}

/** The QR library comes from a CDN; the screens still work if it is blocked. */
function drawQr(box, text, size) {
  if (!box) return;
  if (typeof QRCode === "undefined") {
    box.hidden = true;
    return;
  }
  box.innerHTML = "";
  new QRCode(box, { text, width: size, height: size, colorDark: "#10201d" });
}

function toast(message, isError) {
  const t = document.createElement("p");
  t.className = "toast" + (isError ? " toast-error" : "");
  t.textContent = message;
  document.getElementById("toasts").replaceChildren(t);
  setTimeout(() => t.remove(), isError ? 7000 : 4000);
}

/**
 * Modal form. onSubmit gets the FormData; if it throws, the message is shown in the
 * dialog and the dialog stays open.
 */
function openDialog({ title, body, confirm, cancel = "Cancel", danger }, onSubmit) {
  const d = document.createElement("dialog");
  d.setAttribute("aria-labelledby", "dialogTitle");
  d.innerHTML = `
    <form>
      <h2 id="dialogTitle">${title}</h2>
      ${body}
      <p class="error" role="alert" hidden></p>
      <div class="actions">
        <button type="button" class="btn" data-cancel>${cancel}</button>
        <button class="btn btn-solid ${danger ? "btn-danger" : ""}">${confirm}</button>
      </div>
    </form>`;
  const form = d.querySelector("form");
  const err = d.querySelector(".error");
  const submit = form.querySelector("button:not([type])");
  d.querySelector("[data-cancel]").onclick = () => d.close();
  d.addEventListener("close", () => d.remove());
  form.onsubmit = async (e) => {
    e.preventDefault();
    err.hidden = true;
    submit.disabled = true;
    try {
      await onSubmit(new FormData(form));
      d.close();
    } catch (ex) {
      err.textContent = ex.message;
      err.hidden = false;
    } finally {
      submit.disabled = false;
    }
  };
  document.body.append(d);
  d.showModal();
}

function topBar(links) {
  return `<header class="bar">
    <a class="brand" href="/">${DQ.PROJECT_NAME}</a>
    <nav class="bar-links">${links || ""}</nav>
  </header>`;
}

/* ---------- Routing ---------- */

/** Work to undo when the current screen goes away: timers, streams, dialogs. */
let cleanups = [];

function onLeave(fn) {
  cleanups.push(fn);
}

function every(ms, fn) {
  const id = setInterval(fn, ms);
  onLeave(() => clearInterval(id));
}

function streamBoard(onBoard) {
  const sse = new EventSource(api.streamUrl(DQ.QUEUE_ID));
  sse.addEventListener("board", (ev) => onBoard(JSON.parse(ev.data)));
  onLeave(() => sse.close());
}

function route() {
  cleanups.forEach((fn) => fn());
  cleanups = [];
  document.querySelectorAll("dialog").forEach((d) => d.close());
  // Links from before clean URLs, such as printed QR codes: /ui/index.html#/join
  if (location.hash.startsWith("#/") || location.pathname.startsWith("/ui/")) {
    history.replaceState(null, "", "/" + location.hash.replace(/^#\/?/, ""));
  }
  const [page, ...rest] = location.pathname.slice(1).split("/");
  const screens = {
    join: ["", "Join the queue", renderJoin],
    token: ["", "Your number", () => renderToken(rest.join("/"))],
    staff: ["", "Staff board", renderStaff],
    tv: ["tv on-enamel", "Now serving", renderTv],
    admin: ["", "Entrance QR", renderAdmin],
  };
  const [bodyClass, title, render] = screens[page] || ["home on-enamel", "", renderHome];
  document.body.className = bodyClass;
  document.title = title ? title + " | " + DQ.PROJECT_NAME : DQ.PROJECT_NAME;
  window.scrollTo(0, 0);
  render();
}

function navigate(path) {
  history.pushState(null, "", path);
  route();
}

window.addEventListener("popstate", route);

/** Switch screens without reloading. New-tab clicks and other links keep their normal behaviour. */
document.addEventListener("click", (e) => {
  const link = e.target.closest('a[href^="/"]');
  if (!link || link.target || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
  e.preventDefault();
  navigate(link.getAttribute("href"));
});

/* ---------- Home ---------- */

function renderHome() {
  app.innerHTML = `
    ${topBar(`<a href="/staff">Staff board</a><a href="/tv">TV display</a><a href="/admin">Entrance QR</a>`)}
    <main>
      <div class="hero">
        <div>
          <h1>Get a number. <span>Wait anywhere.</span></h1>
          <p class="lead">Join the line from your phone, watch your wait, and come up when you’re called. No app to install.</p>
          <a class="btn btn-ticket btn-big" href="/join">Join the queue</a>
        </div>
        <div class="dispenser">
          <div class="slot"></div>
          <div class="feed">
            <div class="ticket" id="homeTicket" aria-live="polite" hidden></div>
          </div>
        </div>
      </div>
      <ol class="steps">
        <li><span class="number" aria-hidden="true">1</span><h2>Say what you need</h2><p>Your name, mobile number and order or service.</p></li>
        <li><span class="number" aria-hidden="true">2</span><h2>Watch your place</h2><p>Your phone shows who’s ahead and the time left.</p></li>
        <li><span class="number" aria-hidden="true">3</span><h2>Show your code</h2><p>When you’re called, give the code to staff at the counter.</p></li>
      </ol>
    </main>`;

  const ticket = document.getElementById("homeTicket");
  async function refresh() {
    let html;
    try {
      const b = await api.displayBoard(DQ.QUEUE_ID);
      const now = b.called[0];
      const waiting = b.waiting.length ? plural(b.waiting.length, "person", "people") + " waiting" : "No one waiting";
      html = now
        ? `<p>Now serving</p><p class="number">${escHtml(now.displayNumber)}</p><p>${escHtml(now.assignedCounterLabel || "")}</p><hr class="tear"><p>${waiting}</p>`
        : `<p>In line right now</p><p class="number">${b.waiting.length}</p><p>${b.waiting.length ? "waiting to be called" : "Join now and you’re first"}</p>`;
    } catch (_) {
      html = `<p>Your number</p><p class="number">A-?</p><p>Join to get yours</p>`;
    }
    if (!ticket.isConnected) return;
    if (ticket.innerHTML !== html) ticket.innerHTML = html;
    ticket.hidden = false;
  }
  refresh();
  every(DQ_POLL_MS, refresh);
}

/* ---------- Join ---------- */

function renderJoin() {
  app.innerHTML = `
    ${topBar()}
    <main class="page join">
      <div>
        <h1 class="page-title">Join the queue</h1>
        <p class="lead">Fill this in and your number appears on this screen.</p>
        <form id="joinForm">
          <label class="field">
            <span>What do you need?</span>
            <textarea name="service" required rows="3" maxlength="500" placeholder="Haircut and colour, table for 4, document pickup" class="input"></textarea>
            <small>Staff use this to estimate your time.</small>
          </label>
          <label class="field">
            <span>Your name</span>
            <input name="name" required maxlength="256" autocomplete="name" class="input" />
          </label>
          <label class="field">
            <span>Mobile number</span>
            <input name="phone" required type="tel" inputmode="tel" autocomplete="tel" minlength="10" maxlength="20" class="input" id="joinPhone" />
            <small>Lost this page? Join again with the same number to get your place back.</small>
          </label>
          <p id="joinErr" class="error" role="alert" hidden></p>
          <button type="submit" id="joinBtn" class="btn btn-solid btn-big btn-wide">Get my number</button>
        </form>
      </div>
      <aside class="ticket preview" aria-hidden="true">
        <p>Your number</p>
        <p class="number">A-?</p>
        <hr class="tear">
        <dl>
          <div><dt>Name</dt><dd data-from="name"></dd></div>
          <div><dt>For</dt><dd data-from="service"></dd></div>
        </dl>
      </aside>
    </main>`;

  const form = document.getElementById("joinForm");
  form.addEventListener("input", (e) => {
    if (e.target.name === "phone") e.target.value = e.target.value.replace(/[^\d+\s-]/g, "");
    const line = app.querySelector(`[data-from="${e.target.name}"]`);
    if (line) line.textContent = e.target.value;
  });
  form.onsubmit = async (e) => {
    e.preventDefault();
    const fd = new FormData(form);
    const err = document.getElementById("joinErr");
    const btn = document.getElementById("joinBtn");
    const phone = String(fd.get("phone")).replace(/[\s-]/g, "");
    err.hidden = true;
    btn.disabled = true;
    btn.textContent = "Getting your number…";
    try {
      const res = await api.enroll(DQ.QUEUE_ID, String(fd.get("name")).trim(), phone, String(fd.get("service")).trim());
      sessionStorage.setItem(DQ.SECRET_PREFIX + res.tokenId, res.accessSecret);
      localStorage.setItem(DQ.PHONE_ACTIVE_PREFIX + DQ.QUEUE_ID + ":" + phone, res.tokenId);
      navigate("/token/" + res.tokenId);
    } catch (ex) {
      err.textContent = ex.message || "Could not join the queue. Try again.";
      err.hidden = false;
    } finally {
      btn.disabled = false;
      btn.textContent = "Get my number";
    }
  };
}

/* ---------- Customer token ---------- */

function urlBase64ToUint8Array(base64String) {
  const padding = "=".repeat((4 - (base64String.length % 4)) % 4);
  const base64 = (base64String + padding).replace(/-/g, "+").replace(/_/g, "/");
  return Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));
}

/** Returns "push" (works with the tab closed), "tab" (page must stay open) or "denied". */
async function enableTurnAlerts(tokenId, secret) {
  if (typeof Notification === "undefined") return "unsupported";
  if (Notification.permission === "default") {
    try {
      await Notification.requestPermission();
    } catch (_) {}
  }
  const fallback = Notification.permission === "granted" ? "tab" : "denied";
  if (!("serviceWorker" in navigator) || !("PushManager" in window)) return fallback;
  try {
    const reg = await navigator.serviceWorker.register("/ui/sw.js");
    const vk = await api.getVapidPublicKey();
    if (!vk || !vk.publicKey) return fallback;
    const sub = await reg.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: urlBase64ToUint8Array(vk.publicKey),
    });
    await api.savePushSubscription(tokenId, secret, sub.toJSON());
    return "push";
  } catch (_) {
    return fallback;
  }
}

const ALERT_MESSAGES = {
  push: "Alerts are on. You can close this page.",
  tab: "Alerts are on. Keep this page open.",
  denied: "Notifications are blocked. Allow them in your browser settings, or keep this page open.",
  unsupported: "This browser can’t send alerts. Keep this page open.",
};

function lineAhead(n) {
  const shown = Math.min(n, 9);
  return `<div class="line" aria-hidden="true">${n > shown ? `<span>+${n - shown}</span>` : ""}${"<i></i>".repeat(shown)}<i class="me"></i></div>`;
}

function tokenHtml(t, alertMode) {
  const number = `<p class="number">${escHtml(t.displayNumber)}</p>`;
  const service = t.serviceNote ? `<p class="token-service">${escHtml(t.serviceNote)}</p>` : "";

  if (t.status === "CALLED") {
    const counter = t.activeClaim?.counterLabel || t.assignedCounterLabel || "the counter";
    return `<div class="ticket ticket-called">
        <h1>It’s your turn. Go to ${escHtml(counter)}.</h1>
        ${number}${service}
        ${
          t.activeClaim?.verificationCode
            ? `<hr class="tear"><p>Show staff this code</p><p class="code">${escHtml(t.activeClaim.verificationCode)}</p><div id="claimQr" class="qr"></div>`
            : ""
        }
      </div>`;
  }

  if (t.status === "WAITING") {
    const ahead = Number(t.peopleAhead) || 0;
    const where = t.assignedCounterLabel ? " at " + escHtml(t.assignedCounterLabel) : "";
    return `<div class="ticket">
        <h1>Your number</h1>
        ${number}${service}
        <hr class="tear">
        ${t.waitRemainingSeconds != null ? `<p>Estimated wait</p><p class="wait">${countdown(t.waitRemainingSeconds)}</p>` : ""}
        <p><strong>${ahead ? plural(ahead, "person", "people") + " ahead of you" : "You’re next"}${where}</strong></p>
        ${ahead ? lineAhead(ahead) : ""}
      </div>
      <div class="token-actions">
        ${t.customerHint ? `<p class="notice">${escHtml(t.customerHint)}</p>` : ""}
        ${
          alertMode
            ? `<p class="notice" role="status">${ALERT_MESSAGES[alertMode]}</p>`
            : `<button type="button" id="enableAlerts" class="btn btn-solid btn-big btn-wide">Alert me when I’m called</button>`
        }
        <button type="button" id="cancelBtn" class="btn btn-wide">Leave the queue</button>
      </div>`;
  }

  const ended = {
    SERVED: "All done. Thanks for waiting.",
    CANCELLED: "This number is no longer in the queue.",
    NO_SHOW: "You were called but didn’t reach the counter.",
  };
  return `<div class="ticket ticket-spent"><h1>${ended[t.status] || "This number is closed."}</h1>${number}${service}</div>
    <div class="token-actions"><a class="btn btn-solid btn-big btn-wide" href="/join">Join the queue again</a></div>`;
}

function renderToken(tokenId) {
  const secret = sessionStorage.getItem(DQ.SECRET_PREFIX + tokenId);
  app.innerHTML = `
    ${topBar()}
    <main class="page token">
      <p id="tokenErr" class="error" role="alert" hidden></p>
      <div id="tokenBody"><p>Finding your number…</p></div>
    </main>`;
  const body = document.getElementById("tokenBody");
  const err = document.getElementById("tokenErr");
  if (!secret) {
    body.innerHTML = `<h1 class="page-title">Get your place back</h1>
      <p class="lead">This browser no longer has the key to this number. Join again with the same mobile number and you’ll keep your place.</p>
      <div class="token-actions"><a class="btn btn-solid btn-big btn-wide" href="/join">Join with my number</a></div>`;
    return;
  }

  let fetchedAt = Date.now();
  let lastStatus = null;
  let lastHtml = "";
  let alertMode = null;
  let latest = null;

  function notifyCalled(t) {
    if (typeof Notification === "undefined" || Notification.permission !== "granted") return;
    const counter = t.activeClaim?.counterLabel || t.assignedCounterLabel || "your counter";
    try {
      new Notification("It’s your turn, " + t.displayNumber, {
        body: "Go to " + counter + " and show your code.",
        tag: "called-" + tokenId,
      });
    } catch (_) {}
  }

  function paint() {
    const html = tokenHtml(latest, alertMode);
    // Only touch the page when something changed, so focus and the QR code survive polling.
    if (html !== lastHtml) {
      lastHtml = html;
      body.innerHTML = html;
      drawQr(document.getElementById("claimQr"), latest.activeClaim?.verificationCode, 180);
      const cancel = document.getElementById("cancelBtn");
      if (cancel) cancel.onclick = askToLeave;
      const alerts = document.getElementById("enableAlerts");
      if (alerts) {
        alerts.onclick = async () => {
          alerts.disabled = true;
          alerts.textContent = "Turning on alerts…";
          alertMode = await enableTurnAlerts(tokenId, secret);
          if (body.isConnected) paint();
        };
      }
    }
    tickLiveCountdowns("#tokenBody .live-countdown", fetchedAt);
  }

  function askToLeave() {
    openDialog(
      {
        title: "Leave the queue?",
        body: "<p>You’ll lose your place. To come back you’ll join at the end of the line.</p>",
        confirm: "Leave the queue",
        cancel: "Keep my place",
        danger: true,
      },
      async () => {
        await api.cancel(tokenId, secret);
        sessionStorage.removeItem(DQ.SECRET_PREFIX + tokenId);
        navigate("/join");
      }
    );
  }

  async function refresh() {
    if (lastStatus && lastStatus !== "WAITING" && lastStatus !== "CALLED") return;
    try {
      const t = await api.getToken(tokenId, secret);
      if (!body.isConnected) return;
      fetchedAt = Date.now();
      latest = t;
      if (lastStatus === "WAITING" && t.status === "CALLED") notifyCalled(t);
      lastStatus = t.status;
      document.title = (t.status === "CALLED" ? "Your turn: " : "") + t.displayNumber + " | " + DQ.PROJECT_NAME;
      err.hidden = true;
      paint();
    } catch (ex) {
      if (!body.isConnected) return;
      err.textContent = latest ? "Can’t update your place right now. Retrying…" : ex.message;
      err.hidden = false;
      if (!latest) body.innerHTML = "";
    }
  }

  refresh();
  every(DQ_POLL_MS, refresh);
  every(DQ_TICK_MS, () => tickLiveCountdowns("#tokenBody .live-countdown", fetchedAt));
}

/* ---------- Staff ---------- */

function signInError(role) {
  const hint = isLocalDev() ? "" : ` On Render, they’re set in ${role}_USERNAME and ${role}_PASSWORD.`;
  return "That username or password isn’t right." + hint;
}

function renderStaffLogin() {
  app.innerHTML = `
    ${topBar()}
    <main class="page login">
      <h1 class="page-title">Staff sign in</h1>
      <form id="loginForm">
        <label class="field"><span>Username</span><input name="user" required autocomplete="username" autocapitalize="none" class="input" /></label>
        <label class="field"><span>Password</span><input name="pass" required type="password" autocomplete="current-password" class="input" /></label>
        <p id="loginErr" class="error" role="alert" hidden></p>
        <button class="btn btn-solid btn-big btn-wide">Sign in</button>
      </form>
    </main>`;
  document.getElementById("loginForm").onsubmit = async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    const header = basicHeader(String(fd.get("user")).trim(), fd.get("pass"));
    const err = document.getElementById("loginErr");
    const btn = e.target.querySelector("button");
    err.hidden = true;
    btn.disabled = true;
    try {
      await api.board(DQ.QUEUE_ID, header);
      sessionStorage.setItem(DQ.STAFF_KEY, header);
      route();
    } catch (ex) {
      err.textContent = ex.status === 401 ? signInError("STAFF") : ex.message;
      err.hidden = false;
    } finally {
      btn.disabled = false;
    }
  };
}

function personHead(t, right) {
  return `<div class="person-top"><p class="number">${escHtml(t.displayNumber)}</p>${right}</div>
    <p class="person-name">${escHtml(t.displayName)}</p>
    <p class="person-note">${escHtml(t.serviceNote || "No service note")}</p>`;
}

function calledHtml(t) {
  return `<li class="person person-called">
    ${personHead(t, "<p>At the counter</p>")}
    <form class="inline-form verify-form" data-action="verify" data-dn="${escHtml(t.displayNumber)}">
      <label>Customer’s code<input name="code" required minlength="6" maxlength="12" autocomplete="off" autocapitalize="characters" spellcheck="false" class="input counter-code" /></label>
      <button class="btn btn-solid">Complete</button>
    </form>
  </li>`;
}

function waitingHtml(t, counters, defaultMinutes) {
  const wait =
    t.waitRemainingSeconds != null
      ? `<p class="person-wait">${countdown(t.waitRemainingSeconds)}</p>`
      : `<p class="person-wait unset">Time not set</p>`;
  const options = counters
    .map(
      (c) =>
        `<option value="${escHtml(c.counterId)}" ${c.counterId === t.assignedCounterId ? "selected" : ""}>${escHtml(c.label)}</option>`
    )
    .join("");
  const ids = `data-id="${escHtml(t.tokenId)}" data-dn="${escHtml(t.displayNumber)}"`;
  return `<li class="person">
    ${personHead(t, wait)}
    <div class="person-controls">
      <form class="inline-form" data-action="time" ${ids}>
        <label>Minutes needed<input name="minutes" type="number" required min="1" max="240" step="1" value="${t.orderMinutes ?? defaultMinutes}" class="input wait-min" /></label>
        <button class="btn">${t.orderMinutes != null ? "Update time" : "Set time"}</button>
      </form>
      ${
        counters.length > 1
          ? `<form class="inline-form" data-action="move" ${ids}>
        <label>Counter<select name="counter" class="input">${options}</select></label>
        <button class="btn" disabled>Move</button>
      </form>`
          : ""
      }
    </div>
  </li>`;
}

function laneHtml(lane, counters, defaultMinutes) {
  const people =
    lane.called.map(calledHtml).join("") +
    lane.waiting.map((t) => waitingHtml(t, counters, defaultMinutes)).join("");
  return `<section class="lane">
    <div class="lane-head">
      <div><h2>${escHtml(lane.label)}</h2><p>${lane.waiting.length} waiting</p></div>
      ${
        lane.counterId
          ? `<button type="button" class="btn btn-solid" data-call="${escHtml(lane.counterId)}" ${lane.waiting.length ? "" : "disabled"}>Call next</button>`
          : ""
      }
    </div>
    ${people ? `<ul>${people}</ul>` : `<p class="lane-empty">No one in this line. New customers appear here when they join.</p>`}
  </section>`;
}

/** One lane per counter; anyone on no known counter goes in a last lane so they stay visible. */
function lanesFromBoard(board) {
  const lanes = (board.counters || []).map((c) => ({ ...c, called: [], waiting: [] }));
  const other = { label: "No counter yet", called: [], waiting: [] };
  const laneFor = (id) => lanes.find((l) => l.counterId === id) || other;
  board.called.forEach((t) => laneFor(t.counterId).called.push(t));
  board.waiting.forEach((t) => laneFor(t.assignedCounterId).waiting.push(t));
  return other.called.length || other.waiting.length ? [...lanes, other] : lanes;
}

function renderStaff() {
  if (!staffAuth()) return renderStaffLogin();

  app.innerHTML = `
    ${topBar(`<a href="/tv">TV display</a><a href="/admin">Entrance QR</a><button type="button" id="logout">Sign out</button>`)}
    <main class="page">
      <div class="staff-head">
        <div>
          <h1 class="page-title">Staff board</h1>
          <p id="meta" class="lead">Loading the queue…</p>
        </div>
        <div class="staff-tools">
          <label class="field"><span>Usual minutes</span><input id="waitTemplateMin" type="number" min="1" max="240" step="1" value="3" class="input" /></label>
          <button type="button" id="countersAdminBtn" class="btn">Change counters</button>
          <button type="button" id="clearQueueBtn" class="btn btn-danger">Clear the queue</button>
        </div>
      </div>
      <p id="staffAlert" class="error" role="alert" hidden></p>
      <div id="board" class="lanes"></div>
    </main>`;

  const boardEl = document.getElementById("board");
  const alertEl = document.getElementById("staffAlert");
  const template = document.getElementById("waitTemplateMin");
  let fetchedAt = Date.now();

  function paint(board) {
    if (!boardEl.isConnected) return;
    fetchedAt = Date.now();
    alertEl.hidden = true;
    const status = { OPEN: "Open", PAUSED: "Paused", CLOSED: "Closed" }[board.queueStatus] || board.queueStatus;
    document.getElementById("meta").textContent =
      `${status}. ${board.waiting.length} waiting, ${board.called.length} at a counter.`;
    const lanes = lanesFromBoard(board);
    boardEl.classList.toggle("single", lanes.length === 1);
    const minutes = parseInt(template.value, 10) || 3;
    boardEl.innerHTML = lanes.map((l) => laneHtml(l, board.counters || [], minutes)).join("");
    tickLiveCountdowns("#board .live-countdown", fetchedAt);
  }

  /** Live updates redraw the board, so hold them while someone is filling in a row. */
  function staffIsEditing() {
    return !!document.activeElement?.closest("#board form, #waitTemplateMin");
  }

  async function loadBoard() {
    if (staffIsEditing()) return;
    try {
      const board = await api.board(DQ.QUEUE_ID);
      if (!staffIsEditing()) paint(board);
    } catch (ex) {
      if (!boardEl.isConnected) return;
      if (ex.status === 401) {
        sessionStorage.removeItem(DQ.STAFF_KEY);
        route();
        return;
      }
      alertEl.textContent = "The board isn’t updating. " + ex.message;
      alertEl.hidden = false;
    }
  }

  /** Run a staff action, confirm it, then redraw with the editing hold released. */
  async function act(button, fn) {
    button.disabled = true;
    try {
      toast(await fn());
      if (boardEl.contains(document.activeElement)) document.activeElement.blur();
      await loadBoard();
    } catch (ex) {
      toast(ex.message, true);
    } finally {
      button.disabled = false;
    }
  }

  boardEl.addEventListener("click", (e) => {
    const call = e.target.closest("[data-call]");
    if (!call) return;
    act(call, async () => "Called " + (await api.callNext(DQ.QUEUE_ID, call.dataset.call)).displayNumber);
  });

  boardEl.addEventListener("change", (e) => {
    if (e.target.name !== "counter") return;
    const unchanged = e.target.selectedOptions[0].defaultSelected;
    e.target.form.querySelector("button").disabled = unchanged;
  });

  boardEl.addEventListener("submit", (e) => {
    e.preventDefault();
    const form = e.target;
    const { action, id, dn } = form.dataset;
    const fd = new FormData(form);
    act(form.querySelector("button"), async () => {
      if (action === "verify") {
        const code = String(fd.get("code")).trim();
        if (!code) throw new Error("Enter the code shown on the customer’s phone.");
        await api.verifyCustomerCode(code);
        return "Code accepted. Visit completed.";
      }
      if (action === "time") {
        const minutes = parseInt(fd.get("minutes"), 10);
        await api.publishWait(id, minutes);
        return `${dn} set to ${plural(minutes, "minute", "minutes")}`;
      }
      const select = form.elements.counter;
      await api.setAssignedCounter(id, select.value);
      return `${dn} moved to ${select.selectedOptions[0].textContent}`;
    });
  });

  document.getElementById("logout").onclick = () => {
    sessionStorage.removeItem(DQ.STAFF_KEY);
    route();
  };

  document.getElementById("clearQueueBtn").onclick = () =>
    openDialog(
      {
        title: "Clear the queue?",
        body: `<p>Everyone waiting or at a counter loses their place and has to join again. You can’t undo this.</p>
          <label class="field"><span>Type CLEAR to confirm</span><input name="word" required autocomplete="off" class="input" /></label>`,
        confirm: "Clear the queue",
        danger: true,
      },
      async (fd) => {
        if (fd.get("word") !== "CLEAR") throw new Error("Type CLEAR in capitals to confirm.");
        const r = await api.clearQueue(DQ.QUEUE_ID);
        toast("Queue cleared. " + plural(r.cleared ?? 0, "customer", "customers") + " removed.");
        loadBoard();
      }
    );

  function askCounterCount(current, adminHeader) {
    openDialog(
      {
        title: "How many counters are open?",
        body: `<p>You can only change this while the queue is empty.</p>
          <label class="field"><span>Open counters</span><input name="count" type="number" required min="1" max="12" value="${Number(current)}" class="input" /></label>`,
        confirm: "Save counters",
      },
      async (fd) => {
        const r = await api.setCounterCount(DQ.QUEUE_ID, parseInt(fd.get("count"), 10), adminHeader);
        toast(plural(r.count, "counter", "counters") + " open");
        loadBoard();
      }
    );
  }

  document.getElementById("countersAdminBtn").onclick = () =>
    openDialog(
      {
        title: "Admin sign in",
        body: `<p>Changing the number of counters needs the admin login.</p>
          <label class="field"><span>Username</span><input name="user" required autocomplete="off" autocapitalize="none" class="input" /></label>
          <label class="field"><span>Password</span><input name="pass" type="password" required autocomplete="off" class="input" /></label>`,
        confirm: "Continue",
      },
      async (fd) => {
        const header = basicHeader(String(fd.get("user")).trim(), fd.get("pass"));
        try {
          askCounterCount((await api.getCounterCount(DQ.QUEUE_ID, header)).count, header);
        } catch (ex) {
          if (ex.status === 403) throw new Error("That login can’t change counters. Use the admin login.");
          if (ex.status === 401) throw new Error(signInError("ADMIN"));
          throw ex;
        }
      }
    );

  loadBoard();
  every(DQ_POLL_MS, loadBoard);
  every(DQ_TICK_MS, () => tickLiveCountdowns("#board .live-countdown", fetchedAt));
  // The stream is public and carries no customer details, so use it as a cue to refetch.
  streamBoard(loadBoard);
}

/* ---------- TV ---------- */

function renderTv() {
  app.innerHTML = `
    <header class="bar">
      <a class="brand" href="/">${DQ.PROJECT_NAME}</a>
      <span id="clock" class="tv-clock"></span>
    </header>
    <main class="tv-board">
      <section aria-live="polite"><h2>Now serving</h2><div id="now" class="tv-now"></div></section>
      <section><h2>Up next</h2><ul id="next" class="tv-next"></ul></section>
    </main>`;

  const nowEl = document.getElementById("now");
  const nextEl = document.getElementById("next");
  const clock = document.getElementById("clock");
  const tick = () => {
    clock.textContent = new Date().toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
  };
  let fetchedAt = Date.now();
  let shown = null;

  function paint(b) {
    if (!nowEl.isConnected) return;
    fetchedAt = Date.now();

    const ids = b.called.map((t) => t.displayNumber);
    if (!shown || ids.join() !== shown.join()) {
      const n = ids.length;
      nowEl.className = n ? "tv-now " + (n === 1 ? "one" : n > 4 ? "many" : "") : "tv-idle";
      nowEl.innerHTML = n
        ? b.called
            .map(
              (t) => `<div class="ticket ticket-called tv-call ${shown && !shown.includes(t.displayNumber) ? "fresh" : ""}">
                <span class="number">${escHtml(t.displayNumber)}</span><span>${escHtml(t.assignedCounterLabel || "Counter")}</span>
              </div>`
            )
            .join("")
        : "<p>Numbers appear here when they’re called</p>";
      shown = ids;
    }

    nextEl.innerHTML =
      b.waiting
        .slice(0, 7)
        .map(
          (t) => `<li>
            <div><span class="number">${escHtml(t.displayNumber)}</span>${t.assignedCounterLabel ? `<small>${escHtml(t.assignedCounterLabel)}</small>` : ""}</div>
            ${t.waitRemainingSeconds == null ? '<span class="unset">Time not set yet</span>' : countdown(t.waitRemainingSeconds)}
          </li>`
        )
        .join("") || "<li>No one waiting</li>";
    if (b.waiting.length > 7) nextEl.insertAdjacentHTML("beforeend", `<li>${b.waiting.length - 7} more waiting</li>`);
    tickLiveCountdowns("#next .live-countdown", fetchedAt);
  }

  async function refresh() {
    try {
      paint(await api.displayBoard(DQ.QUEUE_ID));
    } catch (_) {
      // Keep the last board on screen; the next poll retries.
    }
  }

  tick();
  refresh();
  every(DQ_TICK_MS, () => {
    tick();
    tickLiveCountdowns("#next .live-countdown", fetchedAt);
  });
  every(DQ_POLL_MS, refresh);
  streamBoard(paint);
}

/* ---------- Entrance QR ---------- */

function renderAdmin() {
  const joinUrl = location.origin + "/join";
  app.innerHTML = `
    ${topBar(`<a href="/staff">Staff board</a><a href="/tv">TV display</a>`)}
    <main class="page entrance">
      <div class="ticket poster">
        <h2>Scan to get your number</h2>
        <div id="entranceQr" class="qr"></div>
        <p>No app needed. Your phone shows your place in line.</p>
      </div>
      <div class="entrance-info">
        <h1 class="page-title">Entrance QR</h1>
        <p class="lead">Print this and put it by the door. Customers scan it to join the queue on their own phone.</p>
        <p class="join-link" id="joinUrlText">${escHtml(joinUrl)}</p>
        <div class="actions">
          <button type="button" id="printQr" class="btn btn-solid">Print the sign</button>
          <button type="button" id="copyJoinUrl" class="btn">Copy link</button>
          <a href="/join" class="btn">Open join page</a>
        </div>
        ${isLocalDev() ? `<p class="notice" style="margin-top:1.25rem">This link only works on this computer. Open this page on your hosted address before printing.</p>` : ""}
        <h2>Who uses what</h2>
        <ul>
          <li><strong>Customers</strong> use the QR code or join link.</li>
          <li><strong>Staff</strong> use the <a href="/staff">staff board</a> to set times, call numbers and check codes.</li>
          <li><strong>The waiting area</strong> shows the <a href="/tv">TV display</a>.</li>
        </ul>
        ${
          isLocalDev()
            ? `<details>
          <summary>Local demo logins and IDs</summary>
          <dl>
            <dt>Staff login</dt><dd>staff / staff-dev</dd>
            <dt>Admin login (counter count)</dt><dd>admin / admin-dev</dd>
            <dt>Queue ID</dt><dd>${DQ.QUEUE_ID}</dd>
            <dt>Default counter ID</dt><dd>${DQ.COUNTER_ID}</dd>
          </dl>
        </details>`
            : ""
        }
      </div>
    </main>`;
  drawQr(document.getElementById("entranceQr"), joinUrl, 240);
  document.getElementById("printQr").onclick = () => window.print();
  document.getElementById("copyJoinUrl").onclick = async () => {
    try {
      await navigator.clipboard.writeText(joinUrl);
      toast("Link copied");
    } catch (_) {
      toast("Couldn’t copy. Select the link above and copy it.", true);
    }
  };
}

route();
