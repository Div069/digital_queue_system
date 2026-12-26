#!/usr/bin/env python3
"""Convert DOCUMENTATION.md to styled HTML with tech highlighting."""
import re
from pathlib import Path

import markdown
from markdown.extensions.tables import TableExtension
from markdown.extensions.fenced_code import FencedCodeExtension
from markdown.extensions.toc import TocExtension

ROOT = Path(__file__).parent
MD_PATH = ROOT / "DOCUMENTATION.md"
OUT_PATH = ROOT / "DOCUMENTATION.html"

# Interview / learn list (locked stack)
LEARN_TECH = [
    ("Backend", ["Java 21", "Spring Boot 3", "Spring Data JPA", "Spring Kafka", "Spring Security", "SseEmitter"]),
    ("Database", ["PostgreSQL", "Flyway", "JPA", "Transactions", "SKIP LOCKED", "Outbox Pattern"]),
    ("Cache & messaging", ["Redis", "Lettuce", "Pub/Sub", "Sorted Sets", "Kafka", "Consumers"]),
    ("Real-time & UI", ["SSE", "REST", "React", "Next.js", "Tailwind CSS", "PWA"]),
    ("Notifications & security", ["Web Push", "Service Worker", "VAPID", "HMAC", "CORS", "Bean Validation"]),
    ("Infra & tools", ["Docker", "Docker Compose", "QR"]),
]

DEFERRED = ["ShedLock", "Prometheus", "Grafana", "SMS", "WhatsApp", "Telegram"]

# Terms to highlight in body (longest first to avoid partial matches)
HIGHLIGHT_TERMS = sorted(
    set(
        t
        for _, items in LEARN_TECH
        for t in items
    )
    | {
        "PostgreSQL",
        "Postgres",
        "Spring Boot",
        "Spring Kafka",
        "Spring Security",
        "Spring Data JPA",
        "Server-Sent Events",
        "SKIP LOCKED",
        "FOR UPDATE SKIP LOCKED",
        "Outbox",
        "Outbox Pattern",
        "Kafka",
        "Redis",
        "SSE",
        "JPA",
        "Flyway",
        "Docker Compose",
        "Web Push",
        "Service Worker",
        "VAPID",
        "HMAC",
        "CORS",
        "SseEmitter",
        "Lettuce",
        "React",
        "Next.js",
        "Tailwind",
        "JWT",
        "ACID",
        "Idempotency",
        "Idempotency-Key",
        "EventSource",
        "ZSET",
        "pub/sub",
        "Pub/Sub",
    },
    key=len,
    reverse=True,
)

CONCEPT_TERMS = [
    "race condition",
    "transaction",
    "projection",
    "idempotency",
    "at-least-once",
    "source of truth",
    "FIFO",
    "MVP",
]


def _apply_highlights(chunk: str) -> str:
    for term in HIGHLIGHT_TERMS:
        pattern = re.compile(r"\b(" + re.escape(term).replace(r"\ ", r"\s+") + r")\b", re.I)
        chunk = pattern.sub(r'<span class="tech">\1</span>', chunk)
    for term in CONCEPT_TERMS:
        pattern = re.compile(r"\b(" + re.escape(term) + r")\b", re.I)
        chunk = pattern.sub(r'<span class="concept">\1</span>', chunk)
    return chunk


def highlight_technologies(html: str) -> str:
    """Wrap known tech tokens; skip pre/code blocks."""
    parts = re.split(
        r"(<pre[^>]*>.*?</pre>|<div class=\"mermaid\">.*?</div>|<code>.*?</code>)",
        html,
        flags=re.DOTALL | re.I,
    )
    for i in range(0, len(parts), 2):
        parts[i] = _apply_highlights(parts[i])
    return "".join(parts)


def mermaid_preprocess(md: str) -> str:
    # Mermaid 10 recommends div, not pre (avoids browser HTML quirks)
    return re.sub(
        r"```mermaid\n(.*?)```",
        lambda m: f'<div class="mermaid">\n{m.group(1).strip()}\n</div>',
        md,
        flags=re.DOTALL,
    )


def build_learn_panel() -> str:
    rows = []
    for category, items in LEARN_TECH:
        chips = "".join(f'<span class="tech-chip">{t}</span>' for t in items)
        rows.append(f'<div class="learn-row"><strong>{category}</strong><div>{chips}</div></div>')
    deferred = "".join(f'<span class="deferred-chip">{t}</span>' for t in DEFERRED)
    return f"""
    <aside id="learn-panel" class="learn-panel">
      <h2>Technologies to learn (interview focus)</h2>
      <p class="learn-intro">Locked stack for this project. Master what each does <em>in our queue system</em> (see Section 1 &amp; 6).</p>
      {''.join(rows)}
      <div class="learn-deferred"><strong>Deferred / not in learning path now:</strong> {deferred}</div>
    </aside>
    """


HTML_TEMPLATE = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Digital Queue System — Full Documentation</title>
  <script src="https://cdn.jsdelivr.net/npm/mermaid@10/dist/mermaid.min.js"></script>
  <style>
    :root {
      --bg: #f8fafc;
      --text: #0f172a;
      --muted: #475569;
      --border: #e2e8f0;
      --accent: #1d4ed8;
      --tech-bg: #dbeafe;
      --tech-fg: #1e3a8a;
      --concept-bg: #fef3c7;
      --concept-fg: #92400e;
      --panel: #fff;
      --code-bg: #1e293b;
      --code-fg: #e2e8f0;
      --sidebar-w: 280px;
    }
    * { box-sizing: border-box; }
    html { scroll-behavior: smooth; }
    body {
      margin: 0;
      font-family: "Segoe UI", system-ui, -apple-system, sans-serif;
      font-size: 16px;
      line-height: 1.65;
      color: var(--text);
      background: var(--bg);
    }
    .page {
      display: grid;
      grid-template-columns: var(--sidebar-w) 1fr;
      max-width: 1400px;
      margin: 0 auto;
    }
    @media (max-width: 1000px) {
      .page { grid-template-columns: 1fr; }
      nav.doc-nav { position: relative; height: auto; max-height: 40vh; }
    }
    nav.doc-nav {
      position: sticky;
      top: 0;
      height: 100vh;
      overflow-y: auto;
      padding: 1.25rem 1rem;
      background: var(--panel);
      border-right: 1px solid var(--border);
      font-size: 0.8rem;
    }
    nav.doc-nav .brand {
      font-weight: 800;
      color: var(--accent);
      font-size: 0.95rem;
      margin-bottom: 0.25rem;
    }
    nav.doc-nav .tagline { color: var(--muted); margin-bottom: 1rem; font-size: 0.75rem; }
    nav.doc-nav a { color: var(--muted); text-decoration: none; display: block; padding: 0.2rem 0; }
    nav.doc-nav a:hover { color: var(--accent); }
    nav.doc-nav ul { padding-left: 1rem; margin: 0.25rem 0 0.75rem; }
    nav.doc-nav > ul { padding-left: 0; list-style: none; }
    .content-wrap { padding: 1.5rem 2rem 4rem; min-width: 0; }
    .learn-panel {
      background: linear-gradient(135deg, #eff6ff 0%, #fff 50%);
      border: 2px solid #93c5fd;
      border-radius: 12px;
      padding: 1.25rem 1.5rem;
      margin-bottom: 2rem;
    }
    .learn-panel h2 { margin: 0 0 0.5rem; font-size: 1.15rem; color: var(--accent); }
    .learn-intro { margin: 0 0 1rem; color: var(--muted); font-size: 0.9rem; }
    .learn-row { margin: 0.65rem 0; }
    .learn-row strong { display: block; font-size: 0.75rem; text-transform: uppercase; letter-spacing: 0.04em; color: var(--muted); margin-bottom: 0.35rem; }
    .tech-chip {
      display: inline-block;
      background: var(--tech-bg);
      color: var(--tech-fg);
      font-weight: 600;
      font-size: 0.78rem;
      padding: 0.2rem 0.55rem;
      border-radius: 6px;
      margin: 0.15rem 0.2rem 0.15rem 0;
    }
    .deferred-chip {
      display: inline-block;
      background: #f1f5f9;
      color: #64748b;
      font-size: 0.78rem;
      padding: 0.2rem 0.5rem;
      border-radius: 6px;
      margin: 0.15rem 0.2rem 0.15rem 0;
      text-decoration: line-through;
    }
    .learn-deferred { margin-top: 1rem; font-size: 0.85rem; color: var(--muted); }
    article.doc-body h1 { font-size: 1.75rem; border-bottom: 3px solid var(--accent); padding-bottom: 0.35rem; }
    article.doc-body h2 { font-size: 1.35rem; margin-top: 2.5rem; color: #1e40af; scroll-margin-top: 1rem; }
    article.doc-body h3 { font-size: 1.1rem; margin-top: 1.5rem; }
    article.doc-body p { margin: 0.75rem 0; }
    article.doc-body table {
      width: 100%;
      border-collapse: collapse;
      font-size: 0.9rem;
      margin: 1rem 0;
      background: var(--panel);
    }
    article.doc-body th, article.doc-body td {
      border: 1px solid var(--border);
      padding: 0.5rem 0.65rem;
      text-align: left;
    }
    article.doc-body th { background: #f1f5f9; font-weight: 600; }
    article.doc-body tr:nth-child(even) td { background: #fafafa; }
    article.doc-body code {
      background: #e2e8f0;
      padding: 0.1rem 0.35rem;
      border-radius: 4px;
      font-size: 0.88em;
    }
    article.doc-body pre {
      background: var(--code-bg);
      color: var(--code-fg);
      padding: 1rem;
      border-radius: 8px;
      overflow-x: auto;
      font-size: 0.85rem;
    }
    article.doc-body pre code { background: none; padding: 0; color: inherit; }
    div.mermaid {
      background: #0f172a;
      border: 1px solid #334155;
      border-radius: 8px;
      padding: 1rem;
      margin: 1rem 0;
      overflow-x: auto;
    }
    .mermaid svg .edgePath path,
    .mermaid svg .flowchart-link,
    .mermaid svg path.path {
      stroke: #ffffff !important;
    }
    .mermaid svg .arrowheadPath,
    .mermaid svg marker path {
      fill: #ffffff !important;
      stroke: #ffffff !important;
    }
    .mermaid svg .edgeLabel {
      color: #e2e8f0;
    }
    /* ER diagram (Section 8): attribute rows — dark text on light cells */
    .mermaid svg .er text {
      fill: #0f172a !important;
      font-size: 13px !important;
    }
    .mermaid svg .er .entityBox .row span,
    .mermaid svg .er .entityBox .row tspan {
      fill: #0f172a !important;
    }
    .mermaid svg .er .attributeBoxEven rect,
    .mermaid svg .er .attributeBoxOdd rect {
      fill: #e2e8f0 !important;
    }
    .mermaid svg .er .entityBox rect {
      fill: #cbd5e1 !important;
    }
    .mermaid svg .er .entityLabel {
      fill: #0f172a !important;
      font-weight: 700 !important;
    }
    .mermaid svg .er .relationshipLabel text {
      fill: #f8fafc !important;
    }
    span.tech {
      background: var(--tech-bg);
      color: var(--tech-fg);
      font-weight: 600;
      padding: 0.05rem 0.35rem;
      border-radius: 4px;
      white-space: nowrap;
    }
    span.concept {
      background: var(--concept-bg);
      color: var(--concept-fg);
      font-weight: 600;
      padding: 0.05rem 0.35rem;
      border-radius: 4px;
    }
    article.doc-body blockquote {
      border-left: 4px solid var(--accent);
      margin: 1rem 0;
      padding: 0.5rem 1rem;
      background: #eff6ff;
      color: var(--muted);
    }
    article.doc-body hr { border: none; border-top: 1px solid var(--border); margin: 2rem 0; }
    article.doc-body ul, article.doc-body ol { padding-left: 1.35rem; }
    .toc { background: #f1f5f9; padding: 1rem; border-radius: 8px; margin: 1rem 0; }
    .toc ul { list-style: none; padding-left: 0; }
    footer.doc-footer {
      margin-top: 3rem;
      padding-top: 1rem;
      border-top: 1px solid var(--border);
      font-size: 0.85rem;
      color: var(--muted);
    }
    .legend {
      font-size: 0.85rem;
      margin-bottom: 1.5rem;
      color: var(--muted);
    }
    .legend span.tech, .legend span.concept { font-size: 0.8rem; }
  </style>
</head>
<body>
  <div class="page">
    <nav class="doc-nav">
      <div class="brand">Digital Queue Docs</div>
      <div class="tagline">Full MD conversion · SDE-1 prep</div>
      <p class="tagline"><a href="#learn-panel">↑ Tech to learn</a></p>
      {toc}
    </nav>
    <div class="content-wrap">
      {learn_panel}
      <p class="legend">
        Highlights: <span class="tech">blue</span> = technology/tool to learn ·
        <span class="concept">amber</span> = concept term
      </p>
      <article class="doc-body">
        {body}
      </article>
      <footer class="doc-footer">
        Generated from DOCUMENTATION.md · Regenerate: <code>python3 build_documentation_html.py</code>
      </footer>
    </div>
  </div>
  <script>
    mermaid.initialize({
      startOnLoad: false,
      securityLevel: "loose",
      theme: "dark"
    });
    document.addEventListener("DOMContentLoaded", function () {
      mermaid.run({ querySelector: ".mermaid" });
    });
  </script>
</body>
</html>
"""


def main():
    md_raw = MD_PATH.read_text(encoding="utf-8")
    md_processed = mermaid_preprocess(md_raw)

    md_ext = markdown.Markdown(
        extensions=[
            TableExtension(),
            FencedCodeExtension(),
            TocExtension(toc_depth=3, permalink=False),
        ]
    )
    body = md_ext.convert(md_processed)
    body = highlight_technologies(body)

    toc_html = getattr(md_ext, "toc", "") or ""
    if toc_html:
        toc_html = f'<div class="toc"><strong>Contents</strong>{toc_html}</div>'

    # Fix typo in template (motion -> div) - I used motion by mistake
    html = HTML_TEMPLATE.replace("{toc}", toc_html)
    html = html.replace("{learn_panel}", build_learn_panel())
    html = html.replace("{body}", body)

    OUT_PATH.write_text(html, encoding="utf-8")
    print(f"Wrote {OUT_PATH} ({len(html):,} bytes)")


if __name__ == "__main__":
    main()