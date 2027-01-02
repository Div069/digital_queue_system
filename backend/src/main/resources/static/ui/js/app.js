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

/** Prices are kept in paise. */
function money(minor) {
  return "₹" + (minor / 100).toLocaleString("en-IN", { minimumFractionDigits: minor % 100 ? 2 : 0, maximumFractionDigits: 2 });
}

/** Null when nothing chosen has a price. */
function orderTotal(items) {
  const priced = items.filter((i) => i.priceMinor != null);
  return priced.length ? priced.reduce((sum, i) => sum + i.priceMinor * i.quantity, 0) : null;
}

function itemText(i) {
  return escHtml((i.quantity > 1 ? i.quantity + " × " : "") + i.name);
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

/** Customer pages carry the business's name; everything else carries the product's. */
function topBar(links, business) {
  return `<header class="bar">
    ${
      business
        ? `<a class="brand" href="/b/${escHtml(business.slug)}">${escHtml(business.name)}</a>`
        : `<a class="brand" href="/">${DQ.PROJECT_NAME}</a>`
    }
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

function streamBoard(queueId, onBoard) {
  const sse = new EventSource(api.streamUrl(queueId));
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
  const old = location.pathname.match(/^\/(join|tv|staff|admin|token)(?:\/(.*))?$/);
  if (old) {
    const demo = "/b/" + DQ.DEMO_SLUG;
    const now = { join: demo, tv: demo + "/tv", staff: "/dashboard/queue", admin: "/dashboard", token: demo + "/ticket/" + old[2] };
    history.replaceState(null, "", now[old[1]]);
  }
  const [page, first, second, third] = location.pathname.slice(1).split("/");
  let screen = ["home on-enamel", "", renderHome];
  if (page === "setup") screen = ["", "Set up your business", () => renderSetup(first)];
  if (page === "dashboard") screen = ["", "Dashboard", () => renderDashboard(first)];
  if (page === "b" && first) {
    screen = ["", "", () => renderBusiness(first)];
    if (second === "tv") screen = ["tv on-enamel", "Now serving", () => renderTv(first)];
    if (second === "ticket") screen = ["", "Your number", () => renderTicket(first, third)];
  }
  const [bodyClass, title, render] = screen;
  document.body.className = bodyClass;
  setTitle(title);
  window.scrollTo(0, 0);
  render();
}

function setTitle(title) {
  document.title = title ? title + " | " + DQ.PROJECT_NAME : DQ.PROJECT_NAME;
}

/** False once the person has moved to another screen; check it after waiting on the network. */
function screenGuard() {
  let here = true;
  onLeave(() => (here = false));
  return () => here;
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

/* ---------- Home: for business owners ---------- */

const EXAMPLES = {
  CAFE: { label: "Café", number: "A-14", items: ["2 × Filter coffee", "Veg sandwich"], note: "Ready in about 8 minutes" },
  SALON: { label: "Hairdresser", number: "A-6", items: ["Haircut", "Beard trim"], note: "Chair 1 in about 25 minutes" },
  MART: { label: "Shop", number: "A-31", items: ["Paying by UPI"], note: "Counter 2, 3 people ahead" },
};

function renderHome() {
  app.innerHTML = `
    ${topBar(`<a href="/dashboard">${staffAuth() ? "Your dashboard" : "Sign in"}</a>`)}
    <main>
      <div class="hero">
        <div>
          <h1>Your queue, on their phones.</h1>
          <p class="lead">Set up your business once. Customers scan your QR code, choose what they need and wait wherever they like.</p>
          <a class="btn btn-ticket btn-big" href="/setup">Set up your business</a>
        </div>
        <div>
          <div class="dispenser">
            <div class="slot"></div>
            <div class="feed" id="sample" aria-live="polite"></div>
          </div>
          <fieldset class="sample-pick">
            <legend class="visually-hidden">Show an example ticket for</legend>
            ${Object.entries(EXAMPLES)
              .map(([type, e], i) => `<label><input type="radio" name="sample" value="${type}" ${i ? "" : "checked"}><span>${e.label}</span></label>`)
              .join("")}
          </fieldset>
        </div>
      </div>
      <ol class="steps">
        <li><span class="number" aria-hidden="true">1</span><h2>Add what you offer</h2><p>A menu, your services or how people pay. Say which counter handles what.</p></li>
        <li><span class="number" aria-hidden="true">2</span><h2>Put up your QR code</h2><p>It opens your own page. Customers choose, join and get a number.</p></li>
        <li><span class="number" aria-hidden="true">3</span><h2>Call the next number</h2><p>Staff see every order and call people from one board.</p></li>
      </ol>
    </main>`;
  const sample = document.getElementById("sample");
  const show = (type) => {
    const e = EXAMPLES[type];
    sample.innerHTML = `<div class="ticket"><p>Your number</p><p class="number">${e.number}</p>${e.items.map((i) => `<p><strong>${i}</strong></p>`).join("")}<hr class="tear"><p>${e.note}</p></div>`;
  };
  show("CAFE");
  app.querySelector(".sample-pick").onchange = (e) => show(e.target.value);
}

/* ---------- A business's own page ---------- */

/** Loads the business or explains why it can't; resolves to null in that case or if the person left. */
async function loadBusiness(slug) {
  const here = screenGuard();
  try {
    const b = await api.business(slug);
    return here() ? b : null;
  } catch (ex) {
    if (here()) {
      app.innerHTML = `${topBar()}<main class="page login">
        <h1 class="page-title">${ex.status === 404 ? "No business here" : "This page didn’t load"}</h1>
        <p class="lead">${ex.status === 404 ? "Check the address, or scan the QR code again. The business may not be open for tickets yet." : escHtml(ex.message)}</p>
      </main>`;
    }
    return null;
  }
}

function choiceHtml(q, c) {
  const name = `<span class="choice-name">${escHtml(c.name)}${c.available ? "" : "<small>Not available</small>"}</span>
    ${c.priceMinor != null ? `<span class="choice-price">${money(c.priceMinor)}</span>` : ""}`;
  const off = c.available ? "" : "disabled";
  if (q.multiple && q.quantities) {
    return `<div class="choice ${off}">${name}
      <span class="stepper">
        <button type="button" data-step="-1" aria-label="One less ${escHtml(c.name)}" ${off}>−</button>
        <input type="number" inputmode="numeric" min="0" max="20" value="0" data-choice="${c.id}" aria-label="How many ${escHtml(c.name)}" ${off} />
        <button type="button" data-step="1" aria-label="One more ${escHtml(c.name)}" ${off}>+</button>
      </span></div>`;
  }
  return `<label class="choice ${off}"><input type="${q.multiple ? "checkbox" : "radio"}" name="q-${q.id}" data-choice="${c.id}" ${off} />${name}</label>`;
}

async function renderBusiness(slug) {
  app.innerHTML = `${topBar()}<main class="page"><p>Loading…</p></main>`;
  const b = await loadBusiness(slug);
  if (!b) return;
  setTitle(b.name);
  const asks = b.questions.length > 0;
  const joinWords = b.type === "CAFE" ? "Place my order" : "Get my number";
  const savedTicket = localStorage.getItem(DQ.TICKET_PREFIX + b.slug);
  const open = b.live && b.accepting;
  const line = b.waiting ? plural(b.waiting, "person", "people") + " waiting right now." : "No one is waiting right now.";

  app.innerHTML = `
    ${topBar("", b)}
    <main class="page join">
      <div>
        <h1 class="page-title">${escHtml(b.name)}</h1>
        <p class="lead">${!b.live ? "This is a preview. Customers can’t see it until you go live." : open ? line : "Not taking new tickets right now. Please check with staff."}</p>
        ${savedTicket ? `<p class="notice">You already have a ticket here. <a href="/b/${escHtml(b.slug)}/ticket/${escHtml(savedTicket)}">Open my ticket</a></p>` : ""}
        ${b.live && !open ? "" : `<form id="joinForm">
          ${b.questions
            .map(
              (q) => `<fieldset class="question" data-question="${q.id}">
            <legend>${escHtml(q.prompt)}${q.required ? "" : " <small>Optional</small>"}</legend>
            ${q.choices.map((c) => choiceHtml(q, c)).join("")}
          </fieldset>`
            )
            .join("")}
          <label class="field">
            <span>${asks ? "Anything to add? <small>Optional</small>" : "What do you need?"}</span>
            <textarea name="service" ${asks ? "" : "required"} rows="${asks ? 2 : 3}" maxlength="500" class="input"></textarea>
          </label>
          <label class="field">
            <span>Your name</span>
            <input name="name" required maxlength="256" autocomplete="name" class="input" />
          </label>
          <label class="field">
            <span>Mobile number</span>
            <input name="phone" required type="tel" inputmode="tel" autocomplete="tel" minlength="10" maxlength="20" class="input" />
            <small>One ticket per number.</small>
          </label>
          <p id="joinErr" class="error" role="alert" hidden></p>
          <p class="order-total" id="orderTotal" aria-live="polite" hidden></p>
          <button type="submit" id="joinBtn" class="btn btn-solid btn-big btn-wide" ${open ? "" : "disabled"}>${joinWords}</button>
        </form>`}
      </div>
      <aside class="ticket preview" aria-hidden="true">
        <p>Your number</p>
        <p class="number">A-?</p>
        <hr class="tear">
        <ul id="previewItems"></ul>
        <p data-from="name"></p>
      </aside>
    </main>`;

  const form = document.getElementById("joinForm");
  if (!form) return;
  const byId = new Map(b.questions.flatMap((q) => q.choices).map((c) => [c.id, c]));

  function picks() {
    return [...form.querySelectorAll("[data-choice]")]
      .map((el) => ({ choiceId: el.dataset.choice, quantity: el.type === "number" ? Number(el.value) || 0 : Number(el.checked) }))
      .filter((p) => p.quantity > 0);
  }

  function update() {
    const items = picks().map((p) => ({ ...byId.get(p.choiceId), quantity: p.quantity }));
    const total = orderTotal(items);
    const totalEl = document.getElementById("orderTotal");
    totalEl.hidden = total == null;
    totalEl.innerHTML = total == null ? "" : `<span>Total, pay at the counter</span><strong>${money(total)}</strong>`;
    document.getElementById("previewItems").innerHTML = items.map((i) => `<li>${itemText(i)}</li>`).join("");
    app.querySelector('[data-from="name"]').textContent = form.elements.name.value;
  }

  form.addEventListener("click", (e) => {
    const step = e.target.closest("[data-step]");
    if (!step) return;
    const input = step.parentElement.querySelector("input");
    input.value = Math.min(20, Math.max(0, (Number(input.value) || 0) + Number(step.dataset.step)));
    update();
  });
  form.addEventListener("input", (e) => {
    if (e.target.name === "phone") e.target.value = e.target.value.replace(/[^\d+\s-]/g, "");
    document.getElementById("joinErr").hidden = true;
    update();
  });
  form.onsubmit = async (e) => {
    e.preventDefault();
    const fd = new FormData(form);
    const err = document.getElementById("joinErr");
    const btn = document.getElementById("joinBtn");
    const here = screenGuard();
    const chosen = picks();
    const missed = b.questions.find((q) => q.required && !q.choices.some((c) => chosen.some((p) => p.choiceId === c.id)));
    err.hidden = true;
    if (missed) {
      err.textContent = "Choose an answer for: " + missed.prompt;
      err.hidden = false;
      form.querySelector(`[data-question="${missed.id}"] input:not(:disabled)`)?.focus();
      return;
    }
    btn.disabled = true;
    btn.textContent = "Getting your number…";
    try {
      const res = await api.enroll(b.queueId, {
        displayName: String(fd.get("name")).trim(),
        phone: String(fd.get("phone")).replace(/[\s-]/g, ""),
        serviceNote: String(fd.get("service")).trim(),
        choices: chosen,
      });
      localStorage.setItem(DQ.SECRET_PREFIX + res.tokenId, res.accessSecret);
      localStorage.setItem(DQ.TICKET_PREFIX + b.slug, res.tokenId);
      if (here()) navigate(`/b/${b.slug}/ticket/${res.tokenId}`);
    } catch (ex) {
      err.textContent = ex.message || "Could not join the queue. Try again.";
      err.hidden = false;
    } finally {
      btn.disabled = false;
      btn.textContent = joinWords;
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

const ACTIVE_STATUSES = ["WAITING", "CALLED", "IN_SERVICE"];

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

function chosenHtml(t) {
  const total = orderTotal(t.choices);
  return `${t.choices.length ? `<ul class="token-items">${t.choices.map((i) => `<li>${itemText(i)}</li>`).join("")}</ul>` : ""}
    ${t.serviceNote ? `<p class="token-service">${escHtml(t.serviceNote)}</p>` : ""}
    ${total != null ? `<p class="token-total">${money(total)}, pay at the counter</p>` : ""}`;
}

function tokenHtml(t, alertMode) {
  const number = `<p class="number">${escHtml(t.displayNumber)}</p>`;
  const service = chosenHtml(t);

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

  if (t.status === "IN_SERVICE") {
    return `<div class="ticket"><h1>You’re with ${escHtml(t.assignedCounterLabel || "staff")} now.</h1>${number}${service}</div>`;
  }

  const ended = {
    SERVED: "All done. Thanks for waiting.",
    CANCELLED: "This number is no longer in the queue.",
    NO_SHOW: "You were called but didn’t reach the counter.",
  };
  return `<div class="ticket ticket-spent"><h1>${ended[t.status] || "This number is closed."}</h1>${number}${service}</div>
    <div class="token-actions"><a class="btn btn-solid btn-big btn-wide" href="/b/${escHtml(t.businessSlug)}">Join again</a></div>`;
}

function renderTicket(slug, tokenId) {
  // Tickets from before this version kept their key in sessionStorage.
  const secret = localStorage.getItem(DQ.SECRET_PREFIX + tokenId) || sessionStorage.getItem(DQ.SECRET_PREFIX + tokenId);
  app.innerHTML = `
    ${topBar()}
    <main class="page token">
      <p id="tokenErr" class="error" role="alert" hidden></p>
      <div id="tokenBody"><p>Finding your number…</p></div>
    </main>`;
  const body = document.getElementById("tokenBody");
  const err = document.getElementById("tokenErr");
  if (!secret) {
    body.innerHTML = `<h1 class="page-title">This ticket is on another phone</h1>
      <p class="lead">Open it in the browser you joined with. If you can’t, tell staff your name and they’ll still see you in line.</p>
      <div class="token-actions"><a class="btn btn-big btn-wide" href="/b/${escHtml(slug)}">Go to the business page</a></div>`;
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

  /** The saved ticket is only useful while it's in the queue. */
  function forget() {
    const key = DQ.TICKET_PREFIX + latest.businessSlug;
    if (localStorage.getItem(key) === tokenId) localStorage.removeItem(key);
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
        forget();
        navigate("/b/" + latest.businessSlug);
      }
    );
  }

  async function refresh() {
    if (lastStatus && !ACTIVE_STATUSES.includes(lastStatus)) return;
    try {
      const t = await api.getToken(tokenId, secret);
      if (!body.isConnected) return;
      fetchedAt = Date.now();
      latest = t;
      if (lastStatus === "WAITING" && t.status === "CALLED") notifyCalled(t);
      lastStatus = t.status;
      if (!ACTIVE_STATUSES.includes(t.status)) forget();
      const brand = app.querySelector(".brand");
      brand.textContent = t.businessName;
      brand.href = "/b/" + t.businessSlug;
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

/* ---------- Staff board ---------- */

function personHead(t, right) {
  return `<div class="person-top"><p class="number">${escHtml(t.displayNumber)}</p>${right}</div>
    <p class="person-name">${escHtml(t.displayName)}</p>
    ${t.choices.length ? `<ul class="person-items">${t.choices.map((i) => `<li>${itemText(i)}</li>`).join("")}</ul>` : ""}
    ${t.serviceNote ? `<p class="person-note">${escHtml(t.serviceNote)}</p>` : ""}
    ${orderTotal(t.choices) != null ? `<p class="person-total">${money(orderTotal(t.choices))} to pay</p>` : ""}`;
}

function inServiceHtml(t) {
  const left = t.waitRemainingSeconds;
  return `<li class="person person-serving">
    ${personHead(t, `<p>${left == null ? "In progress" : left > 0 ? countdown(left) + " left" : "Time’s up"}</p>`)}
    <button type="button" class="btn btn-solid" data-visit="finish" data-id="${escHtml(t.tokenId)}" data-dn="${escHtml(t.displayNumber)}">Finish</button>
  </li>`;
}

function calledHtml(t, timing) {
  return `<li class="person person-called">
    ${personHead(t, "<p>Called</p>")}
    <form class="inline-form verify-form" data-action="verify" data-dn="${escHtml(t.displayNumber)}">
      <label>Customer’s code<input name="code" required minlength="6" maxlength="12" autocomplete="off" autocapitalize="characters" spellcheck="false" class="input counter-code" /></label>
      <button class="btn btn-solid">${timing === "TIMED_SERVICE" ? "Start" : "Complete"}</button>
    </form>
    <p class="person-more">
      <button type="button" class="link" data-visit="arrive" data-id="${escHtml(t.tokenId)}" data-dn="${escHtml(t.displayNumber)}">They can’t show a code</button>
      <button type="button" class="link" data-visit="no-show" data-id="${escHtml(t.tokenId)}" data-dn="${escHtml(t.displayNumber)}">They didn’t come</button>
    </p>
  </li>`;
}

function waitingHtml(t, counters, defaultMinutes, timing) {
  const timed = timing !== "CALL_ONLY";
  const wait = !timed
    ? ""
    : t.waitRemainingSeconds != null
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
      ${!timed ? "" : `<form class="inline-form" data-action="time" ${ids}>
        <label>Minutes needed<input name="minutes" type="number" required min="1" max="240" step="1" value="${t.orderMinutes ?? defaultMinutes}" class="input wait-min" /></label>
        <button class="btn">${t.orderMinutes != null ? "Update time" : "Set time"}</button>
      </form>`}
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

function laneHtml(lane, counters, defaultMinutes, timing) {
  const people =
    lane.inService.map(inServiceHtml).join("") +
    lane.called.map((t) => calledHtml(t, timing)).join("") +
    lane.waiting.map((t) => waitingHtml(t, counters, defaultMinutes, timing)).join("");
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
  const lanes = (board.counters || []).map((c) => ({ ...c, inService: [], called: [], waiting: [] }));
  const other = { label: "No counter yet", inService: [], called: [], waiting: [] };
  const laneFor = (id) => lanes.find((l) => l.counterId === id) || other;
  board.inService.forEach((t) => laneFor(t.counterId).inService.push(t));
  board.called.forEach((t) => laneFor(t.counterId).called.push(t));
  board.waiting.forEach((t) => laneFor(t.assignedCounterId).waiting.push(t));
  return other.inService.length || other.called.length || other.waiting.length ? [...lanes, other] : lanes;
}

function renderStaffBoard(me) {
  app.innerHTML = `
    ${dashboardBar(me, "queue")}
    <main class="page">
      <div class="staff-head">
        <div>
          <h1 class="page-title">${escHtml(me.businessName)}</h1>
          <p id="meta" class="lead">Loading the queue…</p>
        </div>
        <div class="staff-tools">
          <label class="field" ${me.timing === "CALL_ONLY" ? "hidden" : ""}><span>Usual minutes</span><input id="waitTemplateMin" type="number" min="1" max="240" step="1" value="3" class="input" /></label>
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
    const status = board.queueStatus === "OPEN" ? "Taking tickets" : "Not taking new tickets";
    document.getElementById("meta").textContent =
      `${status}. ${board.waiting.length} waiting, ${board.called.length + board.inService.length} at a counter.`;
    const lanes = lanesFromBoard(board);
    boardEl.classList.toggle("single", lanes.length === 1);
    const minutes = parseInt(template.value, 10) || 3;
    boardEl.innerHTML = lanes.map((l) => laneHtml(l, board.counters || [], minutes, board.timing)).join("");
    tickLiveCountdowns("#board .live-countdown", fetchedAt);
  }

  /** Live updates redraw the board, so hold them while someone is filling in a row. */
  function staffIsEditing() {
    return !!document.activeElement?.closest("#board form, #waitTemplateMin");
  }

  async function loadBoard() {
    if (staffIsEditing()) return;
    try {
      const board = await api.board(me.queueId);
      if (!staffIsEditing()) paint(board);
    } catch (ex) {
      if (!boardEl.isConnected) return;
      if (ex.status === 401) {
        signOut();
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

  function changeVisit(button) {
    const { visit, id, dn } = button.dataset;
    if (visit === "finish") {
      return act(button, async () => {
        await api.visit(id, "finish");
        return dn + " finished";
      });
    }
    const arrived = visit === "arrive";
    openDialog(
      {
        title: arrived ? `Continue without ${dn}’s code?` : `${dn} didn’t come?`,
        body: arrived
          ? "<p>Check their name first. The code is how you know it’s the right person.</p>"
          : "<p>They’ll be taken off the queue and will have to join again.</p>",
        confirm: arrived ? "It’s them, continue" : "Take them off",
        danger: !arrived,
      },
      async () => {
        await api.visit(id, visit);
        toast(arrived ? dn + " is at the counter" : dn + " taken off the queue");
        loadBoard();
      }
    );
  }

  boardEl.addEventListener("click", (e) => {
    const visit = e.target.closest("[data-visit]");
    if (visit) return changeVisit(visit);
    const call = e.target.closest("[data-call]");
    if (!call) return;
    act(call, async () => "Called " + (await api.callNext(me.queueId, call.dataset.call)).displayNumber);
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
        return me.timing === "TIMED_SERVICE" ? "Code accepted. Service started." : "Code accepted. Visit completed.";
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
        const r = await api.clearQueue(me.queueId);
        toast("Queue cleared. " + plural(r.cleared ?? 0, "customer", "customers") + " removed.");
        loadBoard();
      }
    );

  loadBoard();
  every(DQ_POLL_MS, loadBoard);
  every(DQ_TICK_MS, () => tickLiveCountdowns("#board .live-countdown", fetchedAt));
  // The stream is public and carries no customer details, so use it as a cue to refetch.
  streamBoard(me.queueId, loadBoard);
}

/* ---------- TV ---------- */

async function renderTv(slug) {
  app.innerHTML = "";
  const b = await loadBusiness(slug);
  if (!b) return;
  app.innerHTML = `
    <header class="bar">
      <a class="brand" href="/b/${escHtml(b.slug)}">${escHtml(b.name)}</a>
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

  function paint(board) {
    if (!nowEl.isConnected) return;
    fetchedAt = Date.now();

    const ids = board.called.map((t) => t.displayNumber);
    if (!shown || ids.join() !== shown.join()) {
      const n = ids.length;
      nowEl.className = n ? "tv-now " + (n === 1 ? "one" : n > 4 ? "many" : "") : "tv-idle";
      nowEl.innerHTML = n
        ? board.called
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
      board.waiting
        .slice(0, 7)
        .map(
          (t) => `<li>
            <div><span class="number">${escHtml(t.displayNumber)}</span>${t.assignedCounterLabel ? `<small>${escHtml(t.assignedCounterLabel)}</small>` : ""}</div>
            ${t.waitRemainingSeconds == null ? '<span class="unset">Time not set yet</span>' : countdown(t.waitRemainingSeconds)}
          </li>`
        )
        .join("") || "<li>No one waiting</li>";
    if (board.waiting.length > 7) nextEl.insertAdjacentHTML("beforeend", `<li>${board.waiting.length - 7} more waiting</li>`);
    tickLiveCountdowns("#next .live-countdown", fetchedAt);
  }

  async function refresh() {
    try {
      paint(await api.displayBoard(b.queueId));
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
  streamBoard(b.queueId, paint);
}

route();
