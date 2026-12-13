(() => {
  "use strict";

  const root = document.documentElement;
  root.classList.add("js");

  /* ---------------------------------------------------------------- theme */

  const button = document.querySelector("[data-theme-toggle]");
  const modes = ["system", "light", "dark"];
  let mode = "system";
  try {
    const saved = localStorage.getItem("beancount-site-theme");
    if (modes.includes(saved)) mode = saved;
  } catch (_) {
    /* System theme remains available when storage is blocked. */
  }

  const described = {
    system: "Theme: follows your device",
    light: "Theme: always light",
    dark: "Theme: always dark",
  };

  const applyTheme = (nextMode) => {
    mode = nextMode;
    if (mode === "system") root.removeAttribute("data-theme");
    else root.dataset.theme = mode;
    if (!button) return;
    button.dataset.themeMode = mode;
    button.title = described[mode];
    button.setAttribute("aria-label", `${described[mode]}. Activate to change.`);
    const text = button.querySelector("[data-theme-text]");
    if (text) text.textContent = described[mode];
    document.dispatchEvent(new CustomEvent("sitetheme"));
  };
  applyTheme(mode);

  if (button) {
    button.addEventListener("click", () => {
      const next = modes[(modes.indexOf(mode) + 1) % modes.length];
      applyTheme(next);
      try { localStorage.setItem("beancount-site-theme", next); } catch (_) {}
    });
  }

  /* ----------------------------------------------------------- screenshots */

  // The screenshot gallery on the home page: real captures of the app, each in a light and a
  // dark version of the same state. It opens in the page's own theme (the inline script after
  // the gallery already set that before first paint), turns over once to show the other theme,
  // and opens each screen in a dialog with notes. Everything here enhances plain links to
  // full-size images, which is what a visitor without JavaScript gets.
  (() => {
    const list = document.querySelector("[data-shots]");
    const dialog = document.querySelector("[data-shot-dialog]");
    if (!list) return;

    const items = [...list.querySelectorAll(".shot")];
    const imgs = items.map((li) => li.querySelector("img"));
    const links = items.map((li) => li.querySelector(".shot-open"));
    const control = document.querySelector(".shots-theme");
    const buttons = control ? [...control.querySelectorAll("[data-shots-theme]")] : [];
    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)");
    const darkScheme = window.matchMedia("(prefers-color-scheme: dark)");
    const src = (key, t, size) => `assets/screenshots/${key}-${t}-${size}.webp`;
    const siteTheme = () => root.dataset.theme || (darkScheme.matches ? "dark" : "light");

    const WAIT = 4700;     // how long the first set is shown before it turns over
    const STAGGER = 140;   // between one screenshot turning and the next
    const SESSION = "beanbook-shots-turned";

    let theme = list.dataset.theme || siteTheme();
    let flipping = false;
    let done = false;
    try { done = sessionStorage.getItem(SESSION) === "1"; } catch (_) { /* no storage: may run */ }

    const reflect = () => {
      list.dataset.theme = theme;
      buttons.forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.shotsTheme === theme)));
    };
    const show = (t) => {
      theme = t;
      items.forEach((li, i) => { imgs[i].src = src(li.dataset.shot, t, 540); });
      reflect();
    };
    if (control) control.hidden = false;
    reflect();

    /* -- the one turn-over ------------------------------------------------ */

    let timer = 0;
    let armed = false;
    let observer = null;
    const remember = () => { try { sessionStorage.setItem(SESSION, "1"); } catch (_) { /* fine */ } };
    const cancel = () => {
      if (done) return;
      done = true;
      armed = false;
      clearTimeout(timer);
      if (observer) observer.disconnect();
      remember();
    };

    // Turns every card over to [next], one after another: out to edge-on, the face changes,
    // back in. The same motion answers the automatic first reveal, the gallery's own switch and
    // the site's theme button. A newer turn takes over from one still under way.
    let generation = 0;
    const turnTo = (next, { quietControl = false } = {}) => {
      if (next === theme && !flipping) { reflect(); return; }
      const mine = ++generation;
      theme = next;
      if (!quietControl) reflect();
      if (reduce.matches) { show(next); return; }
      // The other set is decoded first, so no card turns to a blank face.
      Promise.all(items.map((li) => {
        const image = new Image();
        image.src = src(li.dataset.shot, next, 540);
        return image.decode();
      })).then(() => {
        if (mine !== generation) return;
        flipping = true;
        items.forEach((li, i) => {
          const card = li.querySelector(".shot-card");
          window.setTimeout(() => {
            if (mine !== generation) return;
            card.classList.remove("is-turning-out", "is-turning-in");
            card.addEventListener("animationend", () => {
              // The face changes at the edge-on midpoint, never while it is visible, and to the
              // latest set asked for.
              imgs[i].src = src(li.dataset.shot, theme, 540);
              card.classList.remove("is-turning-out");
              card.classList.add("is-turning-in");
              card.addEventListener("animationend", () => {
                card.classList.remove("is-turning-in");
                if (i === items.length - 1 && mine === generation) { flipping = false; reflect(); }
              }, { once: true });
            }, { once: true });
            card.classList.add("is-turning-out");
          }, i * STAGGER);
        });
      }, () => show(next));
    };

    // The one automatic turn-over, the first time the gallery is seen.
    const turnOver = () => {
      if (done || document.hidden || reduce.matches) return;
      done = true;
      armed = false;
      remember();
      // The control changes with the last card, so it never names a set not yet shown.
      turnTo(theme === "light" ? "dark" : "light", { quietControl: true });
    };

    const arm = () => {
      armed = true;
      clearTimeout(timer);
      timer = window.setTimeout(turnOver, WAIT);
    };

    if (!done && !reduce.matches && "IntersectionObserver" in window) {
      observer = new IntersectionObserver((entries) => {
        if (!entries.some((entry) => entry.isIntersecting)) return;
        observer.disconnect();
        observer = null;
        // Lazy images outside the viewport (the swipeable row on a phone) never load on their
        // own, and waiting for them held the turn-over back forever. Load them all now.
        imgs.forEach((image) => { image.loading = "eager"; });
        Promise.all(imgs.map((image) => image.decode())).then(arm, () => {});
      }, { threshold: 0.35 });
      observer.observe(list);
      document.addEventListener("visibilitychange", () => {
        if (!armed || done) return;
        if (document.hidden) clearTimeout(timer);
        else arm();
      });
    }

    // Any attention paid to the gallery ends the surprise for the rest of the visit.
    // A real hover, not a screenshot scrolling under a cursor that has not moved: scrolling
    // past the gallery with the mouse resting on the page used to cancel it every time.
    items.forEach((li) => {
      li.addEventListener("pointermove", (event) => {
        if (event.pointerType === "mouse" && (event.movementX || event.movementY)) cancel();
      });
    });
    list.addEventListener("focusin", cancel);
    list.addEventListener("keydown", cancel);
    reduce.addEventListener("change", () => { if (reduce.matches) cancel(); });

    buttons.forEach((b) => {
      b.addEventListener("click", () => {
        cancel();
        turnTo(b.dataset.shotsTheme);
      });
    });

    // The site's theme button sets the screenshots too: a light page shows light screens and a
    // dark one dark. The gallery's own switch can still show the other set afterwards.
    const follow = () => { cancel(); turnTo(siteTheme()); };
    document.addEventListener("sitetheme", follow);
    darkScheme.addEventListener("change", () => { if (!root.dataset.theme) follow(); });

    /* -- the annotated dialog -------------------------------------------- */

    if (!dialog || typeof dialog.showModal !== "function") return;

    // x and y are where each note points, as percentages of the screenshot.
    // notes:begin (written by tools/build-gallery.py from site/assets/screenshots/manifest.json; edit the manifest)
    const NOTES = {
      "home": {
        "title": "Home",
        "overview": "The first screen: where the open ledger stands this month, and anything that needs attention.",
        "notes": [
          {
            "x": 24.0,
            "y": 8.6,
            "label": "Switch projects",
            "text": "The ledger you are in, its number of transactions and whether Beancount found errors. Tap to open another."
          },
          {
            "x": 53.5,
            "y": 20.7,
            "label": "Filters",
            "text": "Narrow what Home, the Journal and Balances add up by period, text, tags, amount or account."
          },
          {
            "x": 35.5,
            "y": 31.6,
            "label": "Totals from your entries",
            "text": "Net worth, income and expenses, worked out by Beancount and double-ruled like a closed column."
          },
          {
            "x": 84.3,
            "y": 43.2,
            "label": "Units, At cost or Market value",
            "text": "The same switch Fava has: the figures on Home, Balances and the widgets follow it."
          },
          {
            "x": 43.7,
            "y": 62.3,
            "label": "Where the money went",
            "text": "This month's spending by category, compared with the month before."
          },
          {
            "x": 79.1,
            "y": 81.1,
            "label": "Add an entry",
            "text": "Opens the entry form from any main screen."
          }
        ]
      },
      "journal": {
        "title": "Journal",
        "overview": "Every transaction in the ledger, newest first, with the accounts and amounts it moves.",
        "notes": [
          {
            "x": 53.5,
            "y": 19.0,
            "label": "Filters",
            "text": "Find transactions by period, text, tags, amount or account."
          },
          {
            "x": 83.7,
            "y": 27.8,
            "label": "Units, At cost or Market value",
            "text": "Show the amounts as held, at what they cost, or at market value."
          },
          {
            "x": 35.0,
            "y": 36.6,
            "label": "Errors, Pending, Other flags",
            "text": "Choose one to narrow the list to entries with errors, pending entries, or entries with another flag."
          },
          {
            "x": 36.2,
            "y": 77.3,
            "label": "Open an entry",
            "text": "Tap to see a transaction and clone, edit or delete it. Hold to select several."
          },
          {
            "x": 44.6,
            "y": 80.2,
            "label": "Linked receipts",
            "text": "A transaction with a document says so, and its page opens the file."
          }
        ]
      },
      "detail": {
        "title": "One entry",
        "overview": "A transaction opened from the Journal: everything about it, and what you can do with it.",
        "notes": [
          {
            "x": 37.3,
            "y": 20.8,
            "label": "The entry itself",
            "text": "Its flag, payee and description, and the date it happened."
          },
          {
            "x": 85.6,
            "y": 33.9,
            "label": "Postings",
            "text": "Each account the entry touches and the amount, as written in the file."
          },
          {
            "x": 64.2,
            "y": 51.1,
            "label": "Its receipt",
            "text": "A document filed against this entry. View it or share it from here."
          },
          {
            "x": 31.9,
            "y": 62.0,
            "label": "Where it lives",
            "text": "The file and line the entry is on, so you can find it in your own text."
          },
          {
            "x": 36.7,
            "y": 69.7,
            "label": "Clone, edit or delete",
            "text": "Clone starts a new entry from this one. Edit and delete change the file, and delete can be undone."
          }
        ]
      },
      "entry": {
        "title": "New entry",
        "overview": "Recording a transaction with a form. This one was copied from an earlier grocery shop.",
        "notes": [
          {
            "x": 73.2,
            "y": 17.9,
            "label": "Transactions and more",
            "text": "Switch to other Beancount entries: balance checks, prices, notes, documents."
          },
          {
            "x": 20.6,
            "y": 36.2,
            "label": "Flag",
            "text": "Cleared, pending or another flag, as Beancount writes it."
          },
          {
            "x": 24.1,
            "y": 53.9,
            "label": "Reuse the last entry",
            "text": "Fills in the accounts used the last time for this payee."
          },
          {
            "x": 42.5,
            "y": 71.6,
            "label": "Tags, links and details",
            "text": "Everything that belongs to the whole transaction."
          },
          {
            "x": 50.0,
            "y": 62.8,
            "label": "Payee and description",
            "text": "Suggestions come from what your ledger already uses, so names stay the same from one entry to the next."
          }
        ]
      },
      "preview": {
        "title": "Exactly what will be written",
        "overview": "Before you save, the entry is shown as the text that will be added to your file.",
        "notes": [
          {
            "x": 73.2,
            "y": 17.9,
            "label": "Transactions and more",
            "text": "Switch to other Beancount entries: balance checks, prices, notes, documents."
          },
          {
            "x": 24.9,
            "y": 27.5,
            "label": "Postings",
            "text": "Each posting is an account and an amount. The form says what does not balance before you save."
          },
          {
            "x": 51.9,
            "y": 46.4,
            "label": "Will be written as",
            "text": "The exact lines, in the source face. What you see is what lands in the file."
          },
          {
            "x": 24.7,
            "y": 58.2,
            "label": "Save as a template",
            "text": "Keep this entry's shape, without its date, to start from next time."
          },
          {
            "x": 50.0,
            "y": 81.8,
            "label": "Save entry",
            "text": "Adds the entry to the end of the file. Nothing is written until you press it."
          }
        ]
      },
      "balances": {
        "title": "Balances",
        "overview": "Every account's balance, with the subtotals Beancount works out.",
        "notes": [
          {
            "x": 53.5,
            "y": 19.0,
            "label": "Filters",
            "text": "Narrow the accounts by period, text, tags, amount or account."
          },
          {
            "x": 83.7,
            "y": 27.8,
            "label": "Units, At cost or Market value",
            "text": "The same switch as on Home: how holdings in other commodities are shown."
          },
          {
            "x": 79.5,
            "y": 36.0,
            "label": "Totals per branch",
            "text": "Each branch of the account tree adds up its children, double-ruled."
          },
          {
            "x": 22.4,
            "y": 43.8,
            "label": "Open or close a branch",
            "text": "Tap a branch to see the accounts beneath it, or fold them away."
          }
        ]
      },
      "reports": {
        "title": "Reports",
        "overview": "Fava, the web interface for Beancount, running on the phone and reading the same files.",
        "notes": [
          {
            "x": 65.7,
            "y": 15.6,
            "label": "Fava on your device",
            "text": "The balance sheet, income statement, journal and queries people use with Beancount on a computer."
          },
          {
            "x": 38,
            "y": 28.4,
            "label": "Filters",
            "text": "Narrow any report by time, account, tag or payee."
          },
          {
            "x": 87,
            "y": 37.4,
            "label": "Chart options",
            "text": "Stacked or single bars, at cost or at market value, by month or by year."
          },
          {
            "x": 61,
            "y": 62.5,
            "label": "Charts from your entries",
            "text": "Income and expenses by month, drawn from the ledger itself."
          }
        ]
      },
      "documents": {
        "title": "Documents",
        "overview": "Receipts and statements in the project, each filed under an account or linked from an entry.",
        "notes": [
          {
            "x": 72.5,
            "y": 19.0,
            "label": "Add and organize",
            "text": "Scan or attach on Add; Organize lists every document in the project."
          },
          {
            "x": 41.5,
            "y": 34.9,
            "label": "Filed where it belongs",
            "text": "Each document with the account it is filed under, or the entry it is attached to."
          },
          {
            "x": 36.9,
            "y": 39.9,
            "label": "Actions on the file",
            "text": "View it, share it, move it to another account, unlink it, or delete the file."
          }
        ]
      },
      "more": {
        "title": "More",
        "overview": "Everything that is not one of the five main screens, in one list. This is the first part.",
        "notes": [
          {
            "x": 29.5,
            "y": 24.2,
            "label": "Ledgers",
            "text": "Open, create, import or delete a ledger."
          },
          {
            "x": 30.6,
            "y": 36.1,
            "label": "Accounts",
            "text": "Open an account, or close one you no longer use."
          },
          {
            "x": 31.2,
            "y": 47.9,
            "label": "Entry files",
            "text": "Choose which file each kind of entry is saved to."
          },
          {
            "x": 26.6,
            "y": 59.8,
            "label": "Files",
            "text": "Read and edit the ledger's text files, and search them."
          },
          {
            "x": 32.4,
            "y": 71.7,
            "label": "Documents",
            "text": "Receipts and statements, filed against entries."
          }
        ]
      },
      "more_end": {
        "title": "More, continued",
        "overview": "The second part of More: keeping the ledger safe, reaching it from elsewhere, and adding to it.",
        "notes": [
          {
            "x": 28.9,
            "y": 18.3,
            "label": "Backup",
            "text": "Write a backup, restore one, or schedule them."
          },
          {
            "x": 27.8,
            "y": 30.2,
            "label": "Mirror",
            "text": "Keep a copy in a folder you choose, updated as you work."
          },
          {
            "x": 29.2,
            "y": 49.1,
            "label": "Remote",
            "text": "Show the reports from a Fava server you run yourself."
          },
          {
            "x": 35.0,
            "y": 58.0,
            "label": "Share on Wi-Fi",
            "text": "Open your Reports from a laptop on the same Wi-Fi."
          },
          {
            "x": 28.9,
            "y": 76.8,
            "label": "Plugins",
            "text": "Add checks, entries and report pages; the Expert edition can also look for updates."
          }
        ]
      },
      "more_app": {
        "title": "More, the app",
        "overview": "The third part of More: scripts, and the app itself.",
        "notes": [
          {
            "x": 28.6,
            "y": 19.2,
            "label": "Scripts",
            "text": "Run a Python script once against the open ledger."
          },
          {
            "x": 26.5,
            "y": 38.0,
            "label": "Help",
            "text": "The guide on GitHub, in your browser."
          },
          {
            "x": 33.8,
            "y": 49.9,
            "label": "Take the tour",
            "text": "A few short pages on what each part of the app does."
          },
          {
            "x": 32.9,
            "y": 61.9,
            "label": "Appearance",
            "text": "Theme, dark mode and colours."
          },
          {
            "x": 32.7,
            "y": 70.9,
            "label": "Diagnostics",
            "text": "What the app recorded, to copy or share when you report a problem."
          }
        ]
      },
      "more_last": {
        "title": "More, the end",
        "overview": "The last part of More.",
        "notes": [
          {
            "x": 30.2,
            "y": 50.6,
            "label": "Licences",
            "text": "This app's licence, and everything it is built on."
          },
          {
            "x": 27.6,
            "y": 62.6,
            "label": "About",
            "text": "Version, licence and contact."
          },
          {
            "x": 35.8,
            "y": 75.1,
            "label": "Restart the app",
            "text": "Close Beanbook and open it again, reading your files afresh."
          }
        ]
      }
    };
    // notes:end

    const title = dialog.querySelector("[data-shot-title]");
    const overview = dialog.querySelector("[data-shot-overview]");
    const count = dialog.querySelector("[data-shot-count]");
    const figure = dialog.querySelector("[data-shot-figure]");
    const bigImage = dialog.querySelector("[data-shot-image]");
    const notesList = dialog.querySelector("[data-shot-notes]");
    const prev = dialog.querySelector("[data-shot-prev]");
    const next = dialog.querySelector("[data-shot-next]");
    const wide = window.matchMedia("(min-width: 56rem)");
    let current = 0;
    let opener = null;

    const svgNS = "http://www.w3.org/2000/svg";
    let leaders = null;

    // On a wide screen each note sits beside the screenshot at the height it points to, joined
    // by a thin rule; notes that would collide are nudged apart. On a narrow one the notes are
    // an ordered list under the image and only the numbered markers remain on it.
    const layout = () => {
      // A closed dialog has no size to measure; open() lays out again once it is shown.
      if (!dialog.open) return;
      const notes = [...notesList.children];
      if (leaders) { leaders.remove(); leaders = null; }
      notes.forEach((li) => { li.style.top = ""; });
      // The image box has its shape from the start (9:16 in the stylesheet), so the notes do not
      // wait for the picture itself. Until they are placed they stay hidden, so they never show
      // piled up in one spot.
      if (!wide.matches) { notesList.classList.remove("is-placing"); return; }
      const body = figure.parentElement;
      const box = body.getBoundingClientRect();
      const img = bigImage.getBoundingClientRect();
      const listBox = notesList.getBoundingClientRect();
      let floor = 0;
      const placed = notes.map((li) => {
        const y = img.top - listBox.top + (Number(li.dataset.via) / 100) * img.height;
        const top = Math.max(y - 14, floor);
        li.style.top = `${top}px`;
        floor = top + li.offsetHeight + 12;
        return { li, y };
      });
      leaders = document.createElementNS(svgNS, "svg");
      leaders.setAttribute("class", "shot-leaders");
      leaders.setAttribute("aria-hidden", "true");
      leaders.setAttribute("width", box.width);
      leaders.setAttribute("height", box.height);
      placed.forEach(({ li, y }) => {
        const mx = img.left - box.left + (Number(li.dataset.x) / 100) * img.width;
        const my = img.top - box.top + (Number(li.dataset.y) / 100) * img.height;
        const ex = img.right - box.left + 8;
        const lx = listBox.left - box.left - 6;
        const ly = listBox.top - box.top + li.offsetTop + 14;
        const line = document.createElementNS(svgNS, "polyline");
        // From the component itself, out past the screenshot's edge, to its note. A thin line
        // hides nothing on the screen; it is drawn twice so it reads on light and dark screens.
        const vy = listBox.top - box.top + y;
        const points = `${mx},${my} ${mx},${vy} ${ex},${vy} ${ex + 14},${vy} ${lx},${ly}`;
        const halo = document.createElementNS(svgNS, "polyline");
        halo.setAttribute("class", "halo");
        halo.setAttribute("points", points);
        line.setAttribute("points", points);
        leaders.append(halo, line);
      });
      body.appendChild(leaders);
      notesList.classList.remove("is-placing");
    };

    const fill = (i) => {
      current = i;
      const key = items[i].dataset.shot;
      const data = NOTES[key];
      title.textContent = data.title;
      overview.textContent = data.overview;
      count.textContent = `Screen ${i + 1} of ${items.length}, ${theme} theme`;
      bigImage.alt = imgs[i].alt;
      bigImage.src = src(key, theme, 1080);
      figure.querySelectorAll(".shot-marker").forEach((m) => m.remove());
      notesList.replaceChildren();
      notesList.classList.add("is-placing");
      data.notes.forEach((note, n) => {
        const marker = document.createElement("span");
        marker.className = "shot-marker";
        marker.setAttribute("aria-hidden", "true");
        const badge = document.createElement("span");
        badge.textContent = String(n + 1);
        marker.appendChild(badge);
        marker.style.left = `${note.x}%`;
        marker.style.top = `${note.y}%`;
        figure.appendChild(marker);
        const li = document.createElement("li");
        li.dataset.x = note.x;
        li.dataset.y = note.y;
        // Where the line leaves the component, when going straight across would strike through
        // text: first to the blank gap at this height, then out to the edge.
        li.dataset.via = note.via ?? note.y;
        const label = document.createElement("strong");
        label.textContent = note.label;
        const text = document.createElement("span");
        text.textContent = note.text;
        li.append(label, text);
        notesList.appendChild(li);
      });
      const before = items[i - 1] && NOTES[items[i - 1].dataset.shot];
      const after = items[i + 1] && NOTES[items[i + 1].dataset.shot];
      prev.disabled = !before;
      next.disabled = !after;
      prev.textContent = before ? `Previous: ${before.title}` : "Previous";
      next.textContent = after ? `Next: ${after.title}` : "Next";
      // Placed now, and again when the picture arrives in case its box moved a pixel.
      layout();
      if (!bigImage.complete) bigImage.addEventListener("load", layout, { once: true });
    };

    const open = (i) => {
      cancel();
      opener = links[i];
      fill(i);
      root.classList.add("dialog-open");
      dialog.showModal();
      layout();
      dialog.querySelector("[data-shot-close]").focus();
    };

    links.forEach((link, i) => {
      link.addEventListener("click", (event) => { event.preventDefault(); open(i); });
      // A link opens with Enter; Space should too, as for any control that opens something.
      link.addEventListener("keydown", (event) => {
        if (event.key === " ") { event.preventDefault(); open(i); }
      });
    });
    prev.addEventListener("click", () => { if (current > 0) { fill(current - 1); opener = links[current]; } });
    next.addEventListener("click", () => { if (current < items.length - 1) { fill(current + 1); opener = links[current]; } });
    dialog.querySelector("[data-shot-close]").addEventListener("click", () => dialog.close());
    // A click on the dim surround, outside the panel, closes it too.
    dialog.addEventListener("click", (event) => { if (event.target === dialog) dialog.close(); });
    dialog.addEventListener("keydown", (event) => {
      if (event.key === "ArrowRight" && !next.disabled) next.click();
      if (event.key === "ArrowLeft" && !prev.disabled) prev.click();
    });
    dialog.addEventListener("close", () => {
      root.classList.remove("dialog-open");
      if (leaders) { leaders.remove(); leaders = null; }
      if (opener) opener.focus();
    });
    window.addEventListener("resize", () => { if (dialog.open) layout(); });
    wide.addEventListener("change", () => { if (dialog.open) layout(); });
    // The notes' heights depend on the page's fonts; place them again if those arrive late.
    if (document.fonts && document.fonts.ready) document.fonts.ready.then(() => { if (dialog.open) layout(); });
  })();

  /* ---------------------------------------------------------------- motion */

  // Everything below only decorates content that is already complete in the HTML. With
  // reduced motion requested, nothing is touched, so every element keeps its final state.
  if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;

  // Headline words rise out of their own line. The text nodes stay in the heading.
  document.querySelectorAll("[data-split]").forEach((heading) => {
    let i = 0;
    const words = heading.textContent.trim().split(/\s+/);
    heading.textContent = "";
    words.forEach((word, n) => {
      const outer = document.createElement("span");
      outer.className = "w";
      const inner = document.createElement("span");
      inner.style.setProperty("--i", i++);
      inner.textContent = word;
      outer.appendChild(inner);
      heading.appendChild(outer);
      if (n < words.length - 1) heading.appendChild(document.createTextNode(" "));
    });
  });

  // Odometer figures. The real text is kept for assistive technology; the reel is decoration.
  document.querySelectorAll("[data-roll]").forEach((el, index) => {
    const text = el.textContent;
    const label = document.createElement("span");
    label.className = "visually-hidden";
    label.textContent = text;
    const reel = document.createElement("span");
    reel.setAttribute("aria-hidden", "true");
    reel.style.display = "inline-flex";
    const cols = [];
    [...text].forEach((ch) => {
      if (!/\d/.test(ch)) {
        const plain = document.createElement("span");
        plain.textContent = ch;
        reel.appendChild(plain);
        return;
      }
      const digit = Number(ch);
      const box = document.createElement("span");
      box.className = "reel";
      const col = document.createElement("span");
      col.className = "reel-col";
      col.style.setProperty("--i", index);
      for (let k = 0; k <= 10 + digit; k++) {
        const s = document.createElement("span");
        s.textContent = String(k % 10);
        col.appendChild(s);
      }
      box.appendChild(col);
      reel.appendChild(box);
      cols.push([col, 10 + digit]);
    });
    el.textContent = "";
    el.append(label, reel);
    el.dataset.in = "";
    el.rollTo = () => cols.forEach(([col, stop]) => { col.style.transform = `translateY(${-stop * 0.9}em)`; });
  });

  // One observer marks things as they arrive on screen; each styles its own arrival in CSS.
  const arrive = (el) => {
    el.classList.add("is-in");
    if (el.rollTo) el.rollTo();
  };
  const watched = document.querySelectorAll("[data-in]");
  if ("IntersectionObserver" in window) {
    const observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (!entry.isIntersecting) return;
        arrive(entry.target);
        observer.unobserve(entry.target);
      });
    }, { rootMargin: "0px 0px -10%", threshold: 0.25 });
    watched.forEach((el) => observer.observe(el));
  } else {
    watched.forEach(arrive);
  }

  // The slip on the home page: type the transaction, keep a running sum, stamp it balanced.
  const slip = document.querySelector("[data-slip]");
  if (slip) {
    const lines = [...slip.querySelectorAll(".ln")];
    const tally = slip.querySelector(".tally-value");
    const finalText = tally ? tally.textContent : "";
    let delay = 1100;
    lines.forEach((line) => {
      const n = Math.max(1, line.textContent.length);
      line.style.setProperty("--n", n);
      line.style.setProperty("--d", `${delay}ms`);
      delay += n * 32 + 180;
    });
    const running = { first: slip.dataset.first, final: finalText };
    if (tally) { tally.textContent = "—"; tally.classList.add("is-pending"); }
    slip.classList.add("is-typing");

    let settled = false;
    const settle = () => {
      if (settled) return;
      settled = true;
      if (tally) { tally.textContent = running.final; tally.classList.remove("is-pending"); }
      slip.classList.remove("is-typing");
      slip.classList.add("is-balanced");
    };
    slip.settle = settle;
    lines.forEach((line) => {
      line.addEventListener("animationend", () => {
        if (line.dataset.posting === "1" && tally && !settled) tally.textContent = running.first;
        if (line.dataset.posting === "2") settle();
      });
    });
    // If an animation event never arrives (a throttled tab, a browser quirk), the entry
    // still settles on the balanced figure the HTML states.
    setTimeout(settle, delay + 600);
  }
})();
