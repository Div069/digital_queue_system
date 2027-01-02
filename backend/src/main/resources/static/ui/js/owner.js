/* Owner screens: sign-up, setup and the dashboard. Uses the helpers in app.js. */

const TYPE_WORDS = {
  CAFE: { label: "Café or restaurant", hint: "Customers order from your menu", choices: "Menu" },
  SALON: { label: "Salon or hairdresser", hint: "Customers pick services, and each takes time", choices: "Services" },
  MART: { label: "Shop or supermarket", hint: "Customers are sent to the right counter", choices: "Choices" },
  OTHER: { label: "Something else", hint: "Customers say what they need", choices: "Choices" },
};

const TIMING_WORDS = {
  PREPARE_FIRST: ["Get it ready, then call", "The order is made while they wait. They’re called when it’s ready."],
  TIMED_SERVICE: ["Call, then do the service", "The time starts when they sit down. You press Finish at the end."],
  CALL_ONLY: ["Just call the next person", "No times. Staff call when a counter is free."],
};

/* ---------- Signing in ---------- */

function signOut() {
  sessionStorage.removeItem(DQ.STAFF_KEY);
  navigate("/dashboard");
}

async function signIn(username, password) {
  const header = basicHeader(username, password);
  const me = await api.me(header);
  sessionStorage.setItem(DQ.STAFF_KEY, header);
  return me;
}

/** Shows an error inside a form while fn runs; the button is off meanwhile. */
function onSubmit(form, fn) {
  const err = form.querySelector(".error");
  const btn = form.querySelector("button:not([type])");
  form.onsubmit = async (e) => {
    e.preventDefault();
    err.hidden = true;
    btn.disabled = true;
    try {
      await fn(new FormData(form));
    } catch (ex) {
      if (ex.status === 401 && staffAuth()) return signOut();
      err.textContent = ex.message;
      err.hidden = false;
    } finally {
      btn.disabled = false;
    }
  };
}

function renderSignIn() {
  app.innerHTML = `
    ${topBar(`<a href="/setup">Set up a business</a>`)}
    <main class="page login">
      <h1 class="page-title">Sign in</h1>
      <p class="lead">For owners and staff.</p>
      <form>
        <label class="field"><span>Username</span><input name="user" required autocomplete="username" autocapitalize="none" class="input" /></label>
        <label class="field"><span>Password</span><input name="pass" required type="password" autocomplete="current-password" class="input" /></label>
        <p class="error" role="alert" hidden></p>
        <button class="btn btn-solid btn-big btn-wide">Sign in</button>
      </form>
    </main>`;
  onSubmit(app.querySelector("form"), async (fd) => {
    try {
      await signIn(String(fd.get("user")).trim(), fd.get("pass"));
    } catch (ex) {
      throw ex.status === 401 ? new Error("That username or password isn’t right.") : ex;
    }
    route();
  });
}

/** The signed-in account, or null after showing why not. */
async function loadAccount() {
  const here = screenGuard();
  app.innerHTML = `${topBar()}<main class="page"><p>Loading…</p></main>`;
  try {
    const me = await api.me();
    return here() ? me : null;
  } catch (ex) {
    if (!here()) return null;
    if (ex.status === 401) signOut();
    else app.querySelector("main").innerHTML = `<p class="error" role="alert">${escHtml(ex.message)}</p>`;
    return null;
  }
}

/* ---------- Setup ---------- */

const SETUP_STEPS = ["choices", "counters", "live"];

async function renderSetup(step) {
  if (!staffAuth()) return renderSignUp();
  const me = await loadAccount();
  if (!me) return;
  if (!me.owner || me.live) return navigate("/dashboard");
  if (!SETUP_STEPS.includes(step)) {
    history.replaceState(null, "", "/setup/choices");
    step = "choices";
  }
  const names = ["Your business", TYPE_WORDS[me.type].choices, "Counters", "Go live"];
  const at = SETUP_STEPS.indexOf(step) + 1;
  app.innerHTML = `
    ${topBar(`<button type="button" data-sign-out>Sign out</button>`)}
    <main class="page owner">
      <ol class="progress">${names
        .map((n, i) => `<li ${i === at ? 'aria-current="step"' : ""} class="${i < at ? "done" : ""}">${n}</li>`)
        .join("")}</ol>
      <div id="panel"></div>
    </main>`;
  wireSignOut();
  const panel = document.getElementById("panel");
  if (step === "choices") return choicesEditor(panel, me, "Save and continue", () => navigate("/setup/counters"));
  if (step === "counters") return countersEditor(panel, me, "Save and continue", () => navigate("/setup/live"));

  panel.innerHTML = `
    <h1 class="page-title">Ready to go live?</h1>
    <p class="lead">Your page will be at <strong>${escHtml(pageUrl(me))}</strong>. You can change everything else later.</p>
    <p class="error" role="alert" hidden></p>
    <div class="actions">
      <a class="btn" href="/b/${escHtml(me.slug)}" target="_blank" rel="opener">Preview my page</a>
      <button type="button" class="btn btn-solid" id="goLive">Go live</button>
    </div>`;
  document.getElementById("goLive").onclick = async (e) => {
    const err = panel.querySelector(".error");
    e.target.disabled = true;
    try {
      await api.goLive();
      toast(me.businessName + " is live");
      navigate("/dashboard/qr");
    } catch (ex) {
      err.textContent = ex.message;
      err.hidden = false;
      e.target.disabled = false;
    }
  };
}

function renderSignUp() {
  app.innerHTML = `
    ${topBar(`<a href="/dashboard">Sign in</a>`)}
    <main class="page owner">
      <h1 class="page-title">Set up your business</h1>
      <p class="lead">Takes a few minutes. Nothing is public until you go live.</p>
      <form class="stack narrow">
        <label class="field"><span>Business name</span><input name="businessName" required maxlength="80" autocomplete="organization" class="input" /></label>
        <fieldset class="question">
          <legend>What kind of business is it?</legend>
          ${Object.entries(TYPE_WORDS)
            .map(
              ([type, w]) => `<label class="choice"><input type="radio" name="type" value="${type}" required /><span class="choice-name">${w.label}<small>${w.hint}</small></span></label>`
            )
            .join("")}
        </fieldset>
        <label class="field"><span>Username</span><input name="username" required minlength="3" maxlength="64" pattern="[A-Za-z0-9._@\\-]+" title="Letters, numbers and . _ @ -" autocomplete="username" autocapitalize="none" class="input" /><small>You’ll sign in with this.</small></label>
        <label class="field"><span>Password</span><input name="password" type="password" required minlength="8" maxlength="72" autocomplete="new-password" class="input" /><small>At least 8 characters.</small></label>
        <label class="field"><span>Invite code</span><input name="inviteCode" required autocomplete="off" autocapitalize="none" class="input" /></label>
        <p class="error" role="alert" hidden></p>
        <button class="btn btn-solid btn-big btn-wide">Create my business</button>
      </form>
    </main>`;
  onSubmit(app.querySelector("form"), async (fd) => {
    const details = Object.fromEntries(fd);
    details.timezone = Intl.DateTimeFormat().resolvedOptions().timeZone || "UTC";
    await api.signUp(details);
    await signIn(details.username, details.password);
    navigate("/setup/choices");
  });
}

/* ---------- Dashboard ---------- */

function pageUrl(me) {
  return location.origin + "/b/" + me.slug;
}

function dashboardBar(me, current) {
  const links = me.owner
    ? [["", "Today"], ["queue", "Queue"], ["choices", TYPE_WORDS[me.type].choices], ["counters", "Counters"], ["staff", "Staff"], ["qr", "QR code"], ["settings", "Settings"]]
    : [["queue", "Queue"]];
  // The queue board builds its page after this returns.
  queueMicrotask(wireSignOut);
  return topBar(
    links
      .map(([path, label]) => `<a href="/dashboard${path && "/" + path}" ${path === current ? 'aria-current="page"' : ""}>${label}</a>`)
      .join("") + `<a href="/b/${escHtml(me.slug)}/tv" target="_blank" rel="noopener">TV display</a><button type="button" data-sign-out>Sign out</button>`
  );
}

function wireSignOut() {
  const button = app.querySelector("[data-sign-out]");
  if (button) button.onclick = signOut;
}

async function renderDashboard(section = "") {
  if (!staffAuth()) return renderSignIn();
  const me = await loadAccount();
  if (!me) return;
  if (me.owner && !me.live) return navigate("/setup/choices");
  if (section === "queue") return renderStaffBoard(me);
  if (!me.owner) return navigate("/dashboard/queue");

  const panels = {
    choices: (p) => choicesEditor(p, me, "Save changes", () => toast("Saved")),
    counters: (p) => countersEditor(p, me, "Save changes", () => toast("Saved")),
    staff: (p) => staffPanel(p),
    qr: (p) => qrPanel(p, me),
    settings: (p) => settingsPanel(p, me),
  };
  app.innerHTML = `${dashboardBar(me, section)}<main class="page owner" id="panel"></main>`;
  (panels[section] || ((p) => todayPanel(p, me)))(document.getElementById("panel"));
}

/** Loads the setup, or shows the error in the panel and resolves to null. */
async function loadSetup(panel) {
  panel.innerHTML = "<p>Loading…</p>";
  try {
    const setup = await api.setup();
    return panel.isConnected ? setup : null;
  } catch (ex) {
    if (panel.isConnected) panel.innerHTML = `<p class="error" role="alert">${escHtml(ex.message)}</p>`;
    return null;
  }
}

async function todayPanel(panel, me) {
  const setup = await loadSetup(panel);
  if (!setup) return;
  panel.innerHTML = `
    <h1 class="page-title">${escHtml(me.businessName)}</h1>
    <p class="lead">${me.accepting ? "You’re taking new tickets." : "You’ve stopped new tickets. People already in line can still be called."}</p>
    ${
      setup.uncovered.length
        ? `<p class="error">No counter handles ${escHtml(setup.uncovered.join(", "))}, so customers can’t join for that. <a href="/dashboard/counters">Fix counters</a></p>`
        : ""
    }
    <dl class="figures">
      <div><dt>Waiting</dt><dd class="number" id="nWaiting">–</dd></div>
      <div><dt>At a counter</dt><dd class="number" id="nCounter">–</dd></div>
    </dl>
    <div class="actions">
      <a class="btn btn-solid" href="/dashboard/queue">Open the queue</a>
      <button type="button" class="btn" id="accepting">${me.accepting ? "Stop new tickets" : "Take new tickets"}</button>
      <a class="btn" href="/b/${escHtml(me.slug)}" target="_blank" rel="opener">See my page</a>
    </div>`;
  document.getElementById("accepting").onclick = async () => {
    try {
      await api.setAccepting(!me.accepting);
      me.accepting = !me.accepting;
      todayPanel(panel, me);
    } catch (ex) {
      toast(ex.message, true);
    }
  };
  async function refresh() {
    try {
      const board = await api.board(me.queueId);
      const waiting = document.getElementById("nWaiting");
      if (!waiting) return;
      waiting.textContent = board.waiting.length;
      document.getElementById("nCounter").textContent = board.called.length + board.inService.length;
    } catch (_) {
      // Keep the last figures; the next poll retries.
    }
  }
  refresh();
  if (!panel.dataset.polling) {
    panel.dataset.polling = "1";
    every(DQ_POLL_MS, refresh);
  }
}

/* ---------- What customers choose ---------- */

async function choicesEditor(panel, me, saveWords, onSaved) {
  const setup = await loadSetup(panel);
  if (!setup) return;
  const timed = me.timing !== "CALL_ONLY";
  let questions = setup.questions;
  const blankChoice = () => ({ id: null, name: "", priceMinor: null, minutes: null, available: true });

  /** Pulls what's typed into `questions`, so adding or removing a row keeps it. */
  function read() {
    panel.querySelectorAll("[data-q]").forEach((el) => {
      const q = questions[el.dataset.q];
      const on = (name) => el.querySelector(`[name="${name}"]`).checked;
      q.prompt = el.querySelector('[name="prompt"]').value.trim();
      q.multiple = on("multiple");
      q.quantities = q.multiple && on("quantities");
      q.required = on("required");
      el.querySelectorAll("[data-c]").forEach((row) => {
        const c = q.choices[row.dataset.c];
        const value = (name) => row.querySelector(`[name="${name}"]`)?.value.trim();
        c.name = value("name");
        c.priceMinor = value("price") ? Math.round(parseFloat(value("price")) * 100) : null;
        if (timed) c.minutes = value("minutes") ? parseInt(value("minutes"), 10) : null;
        c.available = row.querySelector('[name="available"]').checked;
      });
    });
  }

  const choiceRow = (c, i) => `<li class="edit-row" data-c="${i}">
      <label class="grow">Name<input name="name" required maxlength="80" value="${escHtml(c.name)}" class="input" /></label>
      <label>Price, ₹<input name="price" type="number" min="0" max="100000" step="0.01" value="${c.priceMinor == null ? "" : c.priceMinor / 100}" class="input short" /></label>
      ${timed ? `<label>Minutes<input name="minutes" type="number" min="1" max="240" step="1" value="${c.minutes ?? ""}" class="input short" /></label>` : ""}
      <label class="tick"><input type="checkbox" name="available" ${c.available ? "checked" : ""} />Available</label>
      <button type="button" class="link danger" data-remove-choice="${i}" aria-label="Remove ${escHtml(c.name || "this choice")}">Remove</button>
    </li>`;

  const questionHtml = (q, i) => `<section class="edit-card" data-q="${i}">
      <label class="field"><span>Question customers see</span><input name="prompt" required maxlength="120" value="${escHtml(q.prompt)}" class="input" /></label>
      <div class="ticks">
        <label class="tick"><input type="checkbox" name="required" ${q.required ? "checked" : ""} />Must answer</label>
        <label class="tick"><input type="checkbox" name="multiple" ${q.multiple ? "checked" : ""} />Can pick more than one</label>
        <label class="tick"><input type="checkbox" name="quantities" ${q.quantities ? "checked" : ""} ${q.multiple ? "" : "disabled"} />Can choose how many</label>
      </div>
      <ul>${q.choices.map(choiceRow).join("")}</ul>
      <div class="actions">
        <button type="button" class="btn" data-add-choice>Add a choice</button>
        <button type="button" class="link danger" data-remove-question>Remove this question</button>
      </div>
    </section>`;

  function paint() {
    panel.innerHTML = `
      <h1 class="page-title">${TYPE_WORDS[me.type].choices}</h1>
      <p class="lead">What customers choose when they join. Price${timed ? " and minutes are" : " is"} optional.</p>
      <form class="stack">
        ${questions.map(questionHtml).join("") || `<p class="notice">No questions yet. Customers type what they need in their own words.</p>`}
        ${questions.length < 5 ? `<div><button type="button" class="btn" data-add-question>Add a question</button></div>` : ""}
        <p class="error" role="alert" hidden></p>
        <div class="save-bar"><button class="btn btn-solid btn-big">${saveWords}</button></div>
      </form>`;
    onSubmit(panel.querySelector("form"), async () => {
      read();
      const empty = questions.find((q) => !q.choices.length);
      if (empty) throw new Error(`Add a choice to “${empty.prompt}”, or remove the question.`);
      await api.saveQuestions(questions);
      onSaved();
      // New rows now have ids, which the next save needs.
      const fresh = await api.setup();
      if (!panel.isConnected) return;
      questions = fresh.questions;
      paint();
    });
  }

  /** Re-draws after a structural change and puts the cursor where it's useful. */
  function change(fn, focus) {
    read();
    fn();
    paint();
    if (focus) [...panel.querySelectorAll(focus)].at(-1)?.focus();
  }

  panel.onclick = (e) => {
    const at = e.target.closest("[data-q]")?.dataset.q;
    if (e.target.matches("[data-add-question]")) {
      change(
        () => questions.push({ id: null, prompt: "", multiple: false, quantities: false, required: true, choices: [blankChoice()] }),
        '[name="prompt"]'
      );
    } else if (e.target.matches("[data-remove-question]")) {
      change(() => questions.splice(at, 1));
    } else if (e.target.matches("[data-add-choice]")) {
      change(() => questions[at].choices.push(blankChoice()), `[data-q="${at}"] [name="name"]`);
    } else if (e.target.matches("[data-remove-choice]")) {
      change(() => questions[at].choices.splice(e.target.dataset.removeChoice, 1));
    }
  };
  panel.onchange = (e) => {
    if (e.target.name !== "multiple") return;
    const quantities = e.target.closest("[data-q]").querySelector('[name="quantities"]');
    quantities.disabled = !e.target.checked;
    if (!e.target.checked) quantities.checked = false;
  };
  paint();
}

/* ---------- Counters ---------- */

async function countersEditor(panel, me, saveWords, onSaved) {
  const setup = await loadSetup(panel);
  if (!setup) return;
  let { counters, uncovered } = setup;
  const { questions } = setup;

  function read() {
    panel.querySelectorAll("[data-k]").forEach((el) => {
      const c = counters[el.dataset.k];
      c.label = el.querySelector('[name="label"]').value.trim();
      c.choiceIds = [...el.querySelectorAll('[name="handles"]:checked')].map((i) => i.value);
    });
  }

  const counterHtml = (c, i) => `<section class="edit-card" data-k="${i}">
      <label class="field"><span>Counter name</span><input name="label" required maxlength="64" value="${escHtml(c.label)}" class="input" /></label>
      ${questions
        .map(
          (q) => `<fieldset class="ticks"><legend>${escHtml(q.prompt)}</legend>
        ${q.choices
          .map((ch) => `<label class="tick"><input type="checkbox" name="handles" value="${ch.id}" ${c.choiceIds.includes(ch.id) ? "checked" : ""} />${escHtml(ch.name)}</label>`)
          .join("")}</fieldset>`
        )
        .join("")}
      ${counters.length > 1 ? `<button type="button" class="link danger" data-remove-counter>Remove this counter</button>` : ""}
    </section>`;

  function paint() {
    panel.innerHTML = `
      <h1 class="page-title">Counters</h1>
      <p class="lead">A counter can be a till, a chair or a person.${questions.length ? " Tick what each one handles, or leave them all empty if it handles everything." : ""}</p>
      ${uncovered.length ? `<p class="error">No counter handles ${escHtml(uncovered.join(", "))}.</p>` : ""}
      <form class="stack">
        ${counters.map(counterHtml).join("")}
        ${counters.length < 12 ? `<div><button type="button" class="btn" data-add-counter>Add a counter</button></div>` : ""}
        <p class="error" role="alert" hidden></p>
        <div class="save-bar"><button class="btn btn-solid btn-big">${saveWords}</button></div>
      </form>`;
    onSubmit(panel.querySelector("form"), async () => {
      read();
      await api.saveCounters(counters);
      const fresh = await api.setup();
      if (!panel.isConnected) return;
      ({ counters, uncovered } = fresh);
      paint();
      // Stay here if something would leave customers with nowhere to go; the page says what.
      if (!uncovered.length) onSaved();
      else window.scrollTo(0, 0);
    });
  }

  panel.onclick = (e) => {
    const at = e.target.closest("[data-k]")?.dataset.k;
    if (e.target.matches("[data-add-counter]")) {
      read();
      counters.push({ id: null, label: "", choiceIds: [] });
      paint();
      [...panel.querySelectorAll('[name="label"]')].at(-1).focus();
    } else if (e.target.matches("[data-remove-counter]")) {
      read();
      counters.splice(at, 1);
      paint();
    }
  };
  paint();
}

/* ---------- Staff logins, QR code, settings ---------- */

async function staffPanel(panel) {
  const setup = await loadSetup(panel);
  if (!setup) return;
  panel.innerHTML = `
    <h1 class="page-title">Staff</h1>
    <p class="lead">Staff can run the queue. Only you can change the setup.</p>
    <ul class="people">${setup.staff
      .map(
        (s) => `<li><span>${escHtml(s.username)}</span>${s.owner ? "<small>Owner</small>" : `<button type="button" class="link danger" data-remove="${s.id}" data-name="${escHtml(s.username)}">Remove</button>`}</li>`
      )
      .join("")}</ul>
    <form class="stack narrow">
      <h2>Add a staff login</h2>
      <label class="field"><span>Username</span><input name="username" required minlength="3" maxlength="64" pattern="[A-Za-z0-9._@\\-]+" title="Letters, numbers and . _ @ -" autocomplete="off" autocapitalize="none" class="input" /></label>
      <label class="field"><span>Password</span><input name="password" type="password" required minlength="8" maxlength="72" autocomplete="new-password" class="input" /><small>At least 8 characters. Share it with them yourself.</small></label>
      <p class="error" role="alert" hidden></p>
      <button class="btn btn-solid">Add login</button>
    </form>`;
  onSubmit(panel.querySelector("form"), async (fd) => {
    await api.addStaff(fd.get("username"), fd.get("password"));
    toast(fd.get("username") + " can now sign in");
    staffPanel(panel);
  });
  panel.onclick = (e) => {
    const { remove, name } = e.target.dataset;
    if (!remove) return;
    openDialog(
      { title: `Remove ${escHtml(name)}?`, body: "<p>They won’t be able to sign in any more.</p>", confirm: "Remove", danger: true },
      async () => {
        await api.removeStaff(remove);
        staffPanel(panel);
      }
    );
  };
}

function qrPanel(panel, me) {
  const url = pageUrl(me);
  panel.className = "page entrance";
  panel.innerHTML = `
    <div class="ticket poster">
      <p class="poster-name">${escHtml(me.businessName)}</p>
      <h2>${me.type === "CAFE" ? "Scan to order" : "Scan to get your number"}</h2>
      <div id="entranceQr" class="qr"></div>
      <p>No app needed. Your phone shows your place in line.</p>
    </div>
    <div class="entrance-info">
      <h1 class="page-title">QR code</h1>
      <p class="lead">Print this and put it by the door. It opens your page on the customer’s phone.</p>
      <p class="join-link">${escHtml(url)}</p>
      <div class="actions">
        <button type="button" id="printQr" class="btn btn-solid">Print the sign</button>
        <button type="button" id="copyUrl" class="btn">Copy link</button>
      </div>
      ${isLocalDev() ? `<p class="notice local-note">This link only works on this computer. Open this page on your hosted address before printing.</p>` : ""}
    </div>`;
  drawQr(document.getElementById("entranceQr"), url, 240);
  document.getElementById("printQr").onclick = () => window.print();
  document.getElementById("copyUrl").onclick = async () => {
    try {
      await navigator.clipboard.writeText(url);
      toast("Link copied");
    } catch (_) {
      toast("Couldn’t copy. Select the link above and copy it.", true);
    }
  };
}

function settingsPanel(panel, me) {
  panel.innerHTML = `
    <h1 class="page-title">Settings</h1>
    <form class="stack narrow">
      <label class="field"><span>Business name</span><input name="name" required maxlength="80" value="${escHtml(me.businessName)}" class="input" /><small>Your page address stays the same, so printed QR codes keep working.</small></label>
      <fieldset class="question">
        <legend>How do visits run?</legend>
        ${Object.entries(TIMING_WORDS)
          .map(
            ([t, [label, hint]]) => `<label class="choice"><input type="radio" name="timing" value="${t}" ${t === me.timing ? "checked" : ""} /><span class="choice-name">${label}<small>${hint}</small></span></label>`
          )
          .join("")}
      </fieldset>
      <p class="error" role="alert" hidden></p>
      <button class="btn btn-solid btn-big">Save changes</button>
    </form>`;
  onSubmit(panel.querySelector("form"), async (fd) => {
    await api.saveBusiness(Object.fromEntries(fd));
    toast("Saved");
  });
}
