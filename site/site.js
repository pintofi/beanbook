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
            "x": 42.5,
            "y": 8.6,
            "label": "Switch ledgers",
            "text": "The ledger you are in, its number of transactions and whether Beancount found errors. Tap to open another."
          },
          {
            "x": 94.0,
            "y": 20.6,
            "label": "Filters",
            "text": "Narrow what Home, the Journal and Balances add up by period, text, tags, amount or account."
          },
          {
            "x": 73.8,
            "y": 35.2,
            "label": "Totals from your entries",
            "text": "Net worth, income and expenses, worked out by Beancount and double-ruled like a closed column."
          },
          {
            "x": 92.2,
            "y": 47.7,
            "label": "Units, At cost or Market value",
            "text": "The same switch Fava has: the figures on Home, Balances and the widgets follow it."
          },
          {
            "x": 81.3,
            "y": 69.0,
            "label": "Where the money went",
            "text": "This month's spending by category, compared with the month before."
          },
          {
            "x": 97.6,
            "y": 81.8,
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
            "x": 94.0,
            "y": 19.0,
            "label": "Filters",
            "text": "Find transactions by period, text, tags, amount or account."
          },
          {
            "x": 93.5,
            "y": 27.2,
            "label": "Units, At cost or Market value",
            "text": "Show the amounts as held, at what they cost, or at market value."
          },
          {
            "x": 44.4,
            "y": 35.4,
            "label": "Errors, Pending, Other flags",
            "text": "Choose one to narrow the list to entries with errors, pending entries, or entries with another flag."
          },
          {
            "x": 63.1,
            "y": 81.0,
            "label": "Open an entry",
            "text": "Tap to see a transaction and clone, edit or delete it. Hold to select several."
          },
          {
            "x": 58.2,
            "y": 83.9,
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
            "x": 96.9,
            "y": 21.5,
            "label": "The entry itself",
            "text": "Its flag, payee and description, and the date it happened."
          },
          {
            "x": 97.6,
            "y": 35.4,
            "label": "Postings",
            "text": "Each account the entry touches and the amount, as written in the file."
          },
          {
            "x": 69.0,
            "y": 52.6,
            "label": "Its receipt",
            "text": "A document filed against this entry. View it or share it from here."
          },
          {
            "x": 57.9,
            "y": 63.5,
            "label": "Where it lives",
            "text": "The file and line the entry is on, so you can find it in your own text."
          },
          {
            "x": 46.7,
            "y": 81.8,
            "label": "Clone, edit or delete",
            "text": "Clone starts a new entry from this one. Edit changes the file. Delete removes it, and can be undone."
          }
        ]
      },
      "entry": {
        "title": "New entry",
        "overview": "Recording a transaction with a form. This one was copied from an earlier grocery shop.",
        "notes": [
          {
            "x": 88.8,
            "y": 17.9,
            "label": "Transactions and more",
            "text": "Switch to other Beancount entries: balance checks, prices, notes, documents."
          },
          {
            "x": 29.9,
            "y": 35.3,
            "label": "Flag",
            "text": "Cleared, pending or another flag, as Beancount writes it."
          },
          {
            "x": 42.1,
            "y": 52.1,
            "label": "Reuse the last entry",
            "text": "Fills in the accounts used the last time for this payee."
          },
          {
            "x": 97.6,
            "y": 60.5,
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
            "x": 88.8,
            "y": 17.6,
            "label": "Transactions and more",
            "text": "Switch to other Beancount entries: balance checks, prices, notes, documents."
          },
          {
            "x": 37.4,
            "y": 41.3,
            "label": "Postings",
            "text": "Each posting is an account and an amount. The form says what does not balance before you save."
          },
          {
            "x": 97.6,
            "y": 60.2,
            "label": "Will be written as",
            "text": "The exact lines, in the source face. What you see is what lands in the file."
          },
          {
            "x": 41.4,
            "y": 71.8,
            "label": "Save as a template",
            "text": "Keep this entry's shape, without its date, to start from next time."
          },
          {
            "x": 55.5,
            "y": 82.6,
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
            "x": 94.0,
            "y": 19.0,
            "label": "Filters",
            "text": "Narrow the accounts by period, text, tags, amount or account."
          },
          {
            "x": 93.5,
            "y": 27.2,
            "label": "Units, At cost or Market value",
            "text": "The same switch as on Home: how holdings in other commodities are shown."
          },
          {
            "x": 97.6,
            "y": 35.1,
            "label": "Totals per branch",
            "text": "Each branch of the account tree adds up its children, double-ruled."
          },
          {
            "x": 29.4,
            "y": 43.2,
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
        "overview": "Receipts and statements in the ledger, each filed under an account or linked from an entry.",
        "notes": [
          {
            "x": 82.7,
            "y": 19.0,
            "label": "Add and organize",
            "text": "Scan or attach on Add; Organize lists every document in the ledger."
          },
          {
            "x": 80.8,
            "y": 34.9,
            "label": "Filed where it belongs",
            "text": "Each document with the account it is filed under, or the entry it is attached to."
          },
          {
            "x": 37.0,
            "y": 39.9,
            "label": "Actions on the file",
            "text": "Share it, move it to another account, unlink it, or delete the file."
          }
        ]
      },
      "more": {
        "title": "More",
        "overview": "Everything that is not one of the five main screens, in one list. This is the first part.",
        "notes": []
      },
      "more_end": {
        "title": "More, continued",
        "overview": "The second part of More: keeping the ledger safe, reaching it from elsewhere, and adding to it.",
        "notes": []
      },
      "more_app": {
        "title": "More, the app",
        "overview": "The third part of More: scripts, and the app itself.",
        "notes": []
      },
      "more_last": {
        "title": "More, the end",
        "overview": "The last part of More.",
        "notes": []
      }
    };
    // notes:end

    const title = dialog.querySelector("[data-shot-title]");
    const overview = dialog.querySelector("[data-shot-overview]");
    const count = dialog.querySelector("[data-shot-count]");
    const figure = dialog.querySelector("[data-shot-figure]");
    const bigImage = dialog.querySelector("[data-shot-image]");
    const body = dialog.querySelector("[data-shot-body]");
    const notesList = dialog.querySelector("[data-shot-notes]");
    const prev = dialog.querySelector("[data-shot-prev]");
    const next = dialog.querySelector("[data-shot-next]");
    let current = 0;
    let opener = null;

    // Dots go by percent of the picture as drawn. The picture is fitted inside its box, so on a short
    // window it can be narrower than the box and sit in the middle of it.
    const place = () => {
      const box = bigImage.getBoundingClientRect();
      const ratio = bigImage.naturalWidth ? bigImage.naturalWidth / bigImage.naturalHeight : 9 / 16;
      const w = Math.min(box.width, box.height * ratio);
      const h = w / ratio;
      const edge = figure.getBoundingClientRect();
      const left = box.left - edge.left - figure.clientLeft + (box.width - w) / 2;
      const top = box.top - edge.top - figure.clientTop + (box.height - h) / 2;
      figure.querySelectorAll(".shot-marker").forEach((m) => {
        m.style.left = `${left + (w * m.dataset.x) / 100}px`;
        m.style.top = `${top + (h * m.dataset.y) / 100}px`;
      });
    };
    bigImage.addEventListener("load", place);
    window.addEventListener("resize", () => { if (dialog.open) place(); });

    // The screen's name after "Previous" or "Next" is left out on a small screen (style.css).
    const label = (el, word, data) => {
      const name = document.createElement("span");
      if (data) name.textContent = `: ${data.title}`;
      el.replaceChildren(word, name);
    };

    const fill = (i) => {
      const focused = document.activeElement;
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
      // A picture with no notes stands alone, in the middle.
      body.classList.toggle("no-notes", data.notes.length === 0);
      data.notes.forEach((note, n) => {
        const marker = document.createElement("span");
        marker.className = "shot-marker";
        marker.setAttribute("aria-hidden", "true");
        const badge = document.createElement("span");
        badge.textContent = String(n + 1);
        marker.appendChild(badge);
        marker.dataset.x = note.x;
        marker.dataset.y = note.y;
        figure.appendChild(marker);
        const li = document.createElement("li");
        const label = document.createElement("strong");
        label.textContent = note.label;
        const text = document.createElement("span");
        text.textContent = note.text;
        li.append(label, text);
        notesList.appendChild(li);
      });
      const before = items[i - 1] && NOTES[items[i - 1].dataset.shot];
      const after = items[i + 1] && NOTES[items[i + 1].dataset.shot];
      place();
      prev.disabled = !before;
      next.disabled = !after;
      label(prev, "Previous", before);
      label(next, "Next", after);
      body.scrollTop = 0;
      // At either end the button just pressed is disabled; keep the focus in the dialog.
      if (focused === next && !after) prev.focus();
      if (focused === prev && !before) next.focus();
    };

    const open = (i) => {
      cancel();
      opener = links[i];
      fill(i);
      root.classList.add("dialog-open");
      dialog.showModal();
      place();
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
      if (opener) opener.focus();
    });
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
