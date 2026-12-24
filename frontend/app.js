// Base address of the Java backend; change this if the backend runs elsewhere.
const API = "http://localhost:8080/api";

// Shortcut for finding an element by its id.
const $ = (id) => document.getElementById(id);

// All the page elements this script updates, looked up once.
const els = {
  store: $("store"),
  flaggedOnly: $("flagged-only"),
  message: $("message"),
  total: $("stat-total"),
  flagged: $("stat-flagged"),
  qty: $("stat-qty"),
  reorderBody: $("reorder-body"),
  inventoryBody: $("inventory-body"),
};

// Data loaded from the API; filtering happens in the browser so the controls feel instant.
let inventory = [];
let suggestions = [];
let suggestionsOk = false;

// Fetches JSON from the Java API and turns failures into readable messages.
async function getJson(path) {
  let res;
  try {
    res = await fetch(API + path);
  } catch {
    throw new Error("Backend not reachable on port 8080. Start the Java service.");
  }
  // The Java backend returns 502 when it cannot reach the Python AI service.
  if (res.status === 502) {
    throw new Error("AI service not reachable on port 5001. Start the Flask service.");
  }
  if (!res.ok) throw new Error("Request failed with status " + res.status + ".");
  return res.json();
}

// Formats a number with thousands separators and a fixed number of decimals.
const fmt = (n, digits = 0) =>
  Number(n).toLocaleString(undefined, { minimumFractionDigits: digits, maximumFractionDigits: digits });

// Builds one table cell from text or from an existing element.
function cell(content, className = "") {
  const td = document.createElement("td");
  if (content instanceof Node) td.appendChild(content);
  else td.textContent = content;
  if (className) td.className = className;
  return td;
}

// Builds the days-of-cover cell: a small bar (red when flagged, teal otherwise) next to the number.
function coverCell(days, flagged) {
  const track = document.createElement("span");
  track.className = "track";
  const bar = document.createElement("i");
  bar.className = flagged ? "low" : "ok";
  bar.style.width = Math.min(100, (days / 4) * 100) + "%";
  track.appendChild(bar);

  const label = document.createElement("span");
  label.textContent = fmt(days, 2);

  const wrap = document.createElement("span");
  wrap.className = "cover";
  wrap.append(track, label);
  return cell(wrap, "num");
}

// Builds one table row from a list of cells.
function tr(cells, className = "") {
  const row = document.createElement("tr");
  if (className) row.className = className;
  row.append(...cells);
  return row;
}

// Replaces a table body with the given rows, or with a single message row if there are none.
function fill(body, rows, columns, emptyText) {
  if (rows.length) {
    body.replaceChildren(...rows);
    return;
  }
  const td = cell(emptyText, "empty");
  td.colSpan = columns;
  body.replaceChildren(tr([td]));
}

// Redraws the summary figures and both tables using the current filters.
function render() {
  const store = els.store.value;
  const inStore = (item) => !store || item.storeId === store;

  const stock = inventory.filter(inStore);
  // Most urgent first: the fewest days of cover at the top.
  const ranked = suggestions.filter(inStore).sort((a, b) => a.daysOfCover - b.daysOfCover);
  const flagged = ranked.filter((s) => s.reorderSuggested);
  const shown = els.flaggedOnly.checked ? flagged : ranked;

  // Summary figures; show a dash if the AI service was unavailable.
  els.total.textContent = stock.length;
  els.flagged.textContent = suggestionsOk ? flagged.length : "–";
  els.qty.textContent = suggestionsOk
    ? fmt(flagged.reduce((sum, s) => sum + s.suggestedReorderQty, 0))
    : "–";

  // Reorder suggestions table.
  fill(
    els.reorderBody,
    shown.map((s) =>
      tr(
        [
          cell(s.storeId),
          cell(s.productId),
          cell(s.category),
          cell(fmt(s.inventoryLevel), "num"),
          cell(fmt(s.predictedDemand, 1), "num"),
          coverCell(s.daysOfCover, s.reorderSuggested),
          cell(s.reorderSuggested ? fmt(s.suggestedReorderQty) : "–", "num"),
        ],
        s.reorderSuggested ? "flag" : ""
      )
    ),
    7,
    suggestionsOk ? "Nothing needs reordering." : "Suggestions are unavailable."
  );

  // Current stock table.
  fill(
    els.inventoryBody,
    stock.map((i) =>
      tr([
        cell(i.storeId),
        cell(i.productId),
        cell(i.category),
        cell(fmt(i.inventoryLevel), "num"),
        cell(fmt(i.unitsSold), "num"),
        cell("$" + fmt(i.price, 2), "num"),
        cell(fmt(i.discount) + "%", "num"),
      ])
    ),
    7,
    "No inventory found."
  );
}

// Loads both datasets, fills the store dropdown, and draws the page for the first time.
async function init() {
  els.message.textContent = "Loading data…";

  // allSettled lets one request fail without blocking the other.
  const [inv, sugg] = await Promise.allSettled([
    getJson("/inventory"),
    getJson("/reorder-suggestions"),
  ]);

  const problems = [];
  if (inv.status === "fulfilled") inventory = inv.value;
  else problems.push(inv.reason.message);
  if (sugg.status === "fulfilled") {
    suggestions = sugg.value;
    suggestionsOk = true;
  } else {
    problems.push(sugg.reason.message);
  }

  // Build the store dropdown from the stores found in the data.
  const stores = [...new Set(inventory.map((i) => i.storeId))].sort();
  els.store.append(...stores.map((id) => new Option(id, id)));

  // Show any problems (duplicates removed) in red under the header.
  els.message.textContent = [...new Set(problems)].join(" ");
  els.message.className = problems.length ? "error" : "";
  render();
}

// Redraw whenever the store or the flagged-only checkbox changes, then load the data.
els.store.addEventListener("change", render);
els.flaggedOnly.addEventListener("change", render);
init();