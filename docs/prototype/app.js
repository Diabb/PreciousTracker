(function () {
  const I18N = window.I18N;

  const BAR_DATA = {
    7: {
      total: "100h35",
      metaFr: "Moy. 15h14/j · Obj. {goal}h",
      metaEn: "Avg 15h14/d · Goal {goal}h",
      rate: "83%",
      rateSubFr: "5 / 6 jours",
      rateSubEn: "5 / 6 days",
      delta: "+14 min",
      bars: [
        { dFr: "M", dEn: "T", dateFr: "Mar. 22 déc.", dateEn: "Tue, Dec 22", hrs: 15.2, val: "15h12", status: "done" },
        { dFr: "M", dEn: "W", dateFr: "Mer. 23 déc.", dateEn: "Wed, Dec 23", hrs: 16.2, val: "16h12", status: "done" },
        { dFr: "J", dEn: "T", dateFr: "Jeu. 24 déc.", dateEn: "Thu, Dec 24", hrs: 15.0, val: "15h00", status: "done" },
        { dFr: "V", dEn: "F", dateFr: "Ven. 25 déc.", dateEn: "Fri, Dec 25", hrs: 13.8, val: "13h48", status: "missed" },
        { dFr: "S", dEn: "S", dateFr: "Sam. 26 déc.", dateEn: "Sat, Dec 26", hrs: 15.5, val: "15h30", status: "done" },
        { dFr: "D", dEn: "S", dateFr: "Dim. 27 déc.", dateEn: "Sun, Dec 27", hrs: 15.3, val: "15h18", status: "done" },
        { dFr: "L", dEn: "M", dateFr: "Auj. 28 déc.", dateEn: "Today, Dec 28", hrs: 9.23, val: "9h14", status: "active" }
      ]
    },
    30: {
      total: "452h10",
      metaFr: "Moy. 15h04/j · Obj. {goal}h",
      metaEn: "Avg 15h04/d · Goal {goal}h",
      rate: "90%",
      rateSubFr: "27 / 30 jours",
      rateSubEn: "27 / 30 days",
      delta: "+4 min",
      bars: [
        { dFr: "S1", dEn: "W1", dateFr: "Sem. 1", dateEn: "Week 1", hrs: 15.1, val: "15h06/j", status: "done" },
        { dFr: "S2", dEn: "W2", dateFr: "Sem. 2", dateEn: "Week 2", hrs: 14.4, val: "14h24/j", status: "missed" },
        { dFr: "S3", dEn: "W3", dateFr: "Sem. 3", dateEn: "Week 3", hrs: 15.6, val: "15h36/j", status: "done" },
        { dFr: "S4", dEn: "W4", dateFr: "Sem. 4", dateEn: "Week 4", hrs: 15.2, val: "15h12/j", status: "done" },
        { dFr: "Act", dEn: "Now", dateFr: "En cours", dateEn: "Current", hrs: 14.9, val: "14h54/j", status: "active" }
      ]
    },
    90: {
      total: "1 368h",
      metaFr: "Moy. 15h12/j · Obj. {goal}h",
      metaEn: "Avg 15h12/d · Goal {goal}h",
      rate: "94%",
      rateSubFr: "85 / 90 jours",
      rateSubEn: "85 / 90 days",
      delta: "+12 min",
      bars: [
        { dFr: "Oct", dEn: "Oct", dateFr: "Octobre", dateEn: "October", hrs: 15.0, val: "15h00/j", status: "done" },
        { dFr: "Nov", dEn: "Nov", dateFr: "Novembre", dateEn: "November", hrs: 15.4, val: "15h24/j", status: "done" },
        { dFr: "Déc", dEn: "Dec", dateFr: "Décembre", dateEn: "December", hrs: 15.1, val: "15h06/j", status: "active" }
      ]
    }
  };

  let lang = "fr";
  let appState = "wearing"; // wearing | paused | goal
  let goalHours = 15;
  let histRange = 7;
  let elapsedBaseMin = 9 * 60 + 14;

  const PHONE_CIRC = 2 * Math.PI * 96; // 603.19
  const WEAR_CIRC = 2 * Math.PI * 144; // 904.78

  function t(key) {
    return I18N[lang][key] || key;
  }

  function applyLanguage() {
    document.documentElement.lang = lang;
    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const key = el.getAttribute("data-i18n");
      if (I18N[lang][key] !== undefined) {
        el.innerHTML = I18N[lang][key];
      }
    });
    document.querySelectorAll(".js-goal-hrs").forEach((el) => {
      el.textContent = goalHours + "h";
    });
    renderTrackerState();
    renderBars();
    renderCalendar();
    renderGeekDeepCharts();
  }

  function renderTrackerState() {
    const phoneArc = document.getElementById("phone-ring-arc");
    const wearArc = document.getElementById("wear-ring-arc");
    const stateLbl = document.getElementById("phone-state-label");
    const phoneTime = document.getElementById("phone-ring-time");
    const wearTime = document.getElementById("wear-ring-time");
    const phoneSub = document.getElementById("phone-ring-sub");
    const wearSub = document.getElementById("wear-ring-sub");
    const eta = document.getElementById("phone-eta");
    const remaining = document.getElementById("phone-remaining");
    const pBtn = document.getElementById("phone-primary-btn");
    const pBtnLbl = document.getElementById("phone-primary-label");
    const wBtn = document.getElementById("wear-primary-btn");

    let elapsedMin = elapsedBaseMin;
    if (appState === "goal") elapsedMin = goalHours * 60 + 12;
    const pct = Math.min(100, Math.round((elapsedMin / (goalHours * 60)) * 100));
    const frac = Math.min(1, elapsedMin / (goalHours * 60));

    const h = String(Math.floor(elapsedMin / 60)).padStart(2, "0");
    const m = String(elapsedMin % 60).padStart(2, "0");
    phoneTime.textContent = `${h}:${m}`;
    wearTime.textContent = `${h}:${m}`;
    phoneSub.innerHTML = `<strong>${pct}%</strong> · ${t("goalPrefix")} ${goalHours}h`;

    const remMin = Math.max(0, goalHours * 60 - elapsedMin);
    const rh = Math.floor(remMin / 60);
    const rm = String(remMin % 60).padStart(2, "0");
    remaining.textContent = remMin === 0 ? "0h00" : `${rh}h${rm}`;

    // Dynamic 24h pause allowance color (sage >=2h, amber 45m-2h, danger <45m)
    const totalPauseBudgetMin = Math.max(0, (24 - goalHours) * 60);
    const usedPauseMin = 2 * 60 + 30; // 2h30 used today
    const leftPauseMin = Math.max(0, totalPauseBudgetMin - usedPauseMin);
    const pauseValEl = document.getElementById("pause-allowance-val");
    const pauseFillEl = document.getElementById("pause-allowance-fill");
    if (pauseValEl && pauseFillEl) {
      const lph = Math.floor(leftPauseMin / 60);
      const lpm = String(leftPauseMin % 60).padStart(2, "0");
      const tph = Math.floor(totalPauseBudgetMin / 60);
      const tpm = String(totalPauseBudgetMin % 60).padStart(2, "0");
      pauseValEl.textContent = `${lph}h${lpm} / ${tph}h${tpm}`;
      const pPct = totalPauseBudgetMin > 0 ? Math.round((leftPauseMin / totalPauseBudgetMin) * 100) : 0;
      pauseFillEl.style.width = `${pPct}%`;
      pauseFillEl.className = "bar-fill" + (leftPauseMin < 45 ? " danger" : leftPauseMin < 120 ? " amber" : "");
    }

    const retroDock = document.getElementById("retro-dock");
    if (retroDock) {
      retroDock.classList.toggle("open", appState === "paused" && remMin > 0);
    }

    phoneArc.style.strokeDashoffset = (PHONE_CIRC * (1 - frac)).toFixed(2);
    wearArc.style.strokeDashoffset = (WEAR_CIRC * (1 - frac)).toFixed(2);

    stateLbl.className = "ring-state-label";
    pBtn.className = "btn-primary";
    wBtn.className = "wear-edge-btn";

    const mockNowMin = 16 * 60 + 14; // 16:14 reference clock shown in status bar
    const endTotalMin = mockNowMin + remMin;
    const wrapsNextDay = endTotalMin >= 24 * 60;
    const endModMin = endTotalMin % (24 * 60);
    const endH24 = Math.floor(endModMin / 60);
    const endM = String(endModMin % 60).padStart(2, "0");
    const daySuffix = wrapsNextDay ? (lang === "fr" ? " (+1 j)" : " (+1d)") : "";
    const etaFormatted = lang === "fr"
      ? `${String(endH24).padStart(2, "0")}:${endM}${daySuffix}`
      : `${((endH24 + 11) % 12) + 1}:${endM} ${endH24 >= 12 ? "PM" : "AM"}${daySuffix}`;
    const wearEtaFormatted = `${String(endH24).padStart(2, "0")}:${endM}${wrapsNextDay ? "+1" : ""}`;

    if (appState === "wearing") {
      stateLbl.textContent = t("statusWearing");
      phoneArc.setAttribute("stroke", "url(#ringGradPhone)");
      wearArc.setAttribute("stroke", "url(#ringGradWear)");
      eta.innerHTML = `${t("etaLabel")} <strong>${etaFormatted}</strong>`;
      wearSub.textContent = `${lang === "fr" ? "Fin" : "Ends"} ${wearEtaFormatted} · ${pct}%`;
      pBtnLbl.textContent = t("btnPause");
      wBtn.textContent = t("btnPause");
    } else if (appState === "paused") {
      stateLbl.textContent = t("statusPaused");
      stateLbl.classList.add("paused");
      phoneArc.setAttribute("stroke", "url(#ringGradPhone)");
      wearArc.setAttribute("stroke", "url(#ringGradWear)");
      eta.innerHTML = remMin === 0
        ? `<strong style="color:var(--sage);">${t("etaDone")}</strong>`
        : `<span>${t("etaTheoretical")} <strong style="color:var(--accent);">${etaFormatted}</strong></span>`;
      wearSub.textContent = remMin === 0
        ? `${t("statusGoal")} · 100%`
        : `${t("etaTheoreticalWear")} ${wearEtaFormatted} · ${pct}%`;
      pBtnLbl.textContent = t("btnResume");
      wBtn.textContent = t("btnResume");
    } else {
      stateLbl.textContent = t("statusGoal");
      stateLbl.classList.add("goal");
      phoneArc.setAttribute("stroke", "url(#ringGradSage)");
      wearArc.setAttribute("stroke", "url(#ringGradWearSage)");
      eta.innerHTML = `<strong style="color:var(--sage);">${t("etaDone")}</strong>`;
      wearSub.textContent = `${t("statusGoal")} · 100%`;
      pBtn.classList.add("sage");
      wBtn.classList.add("sage");
      pBtnLbl.textContent = t("btnPause");
      wBtn.textContent = t("btnPause");
    }
  }

  function renderBars() {
    const ds = BAR_DATA[histRange];
    document.getElementById("hist-total").textContent = ds.total;
    document.getElementById("hist-meta").textContent = (lang === "fr" ? ds.metaFr : ds.metaEn).replace("{goal}", goalHours);
    document.getElementById("kpi-rate").textContent = ds.rate;
    document.getElementById("kpi-rate-sub").textContent = lang === "fr" ? ds.rateSubFr : ds.rateSubEn;
    document.getElementById("kpi-delta").textContent = ds.delta;
    document.getElementById("kpi-delta-sub").textContent = `${t("goalPrefix")} ${goalHours}h/${lang === "fr" ? "j" : "d"}`;

    const container = document.getElementById("phone-bar-chart");
    container.querySelectorAll(".bar-col").forEach((el) => el.remove());

    const inspect = document.getElementById("hist-inspect");
    const maxHrs = Math.max(goalHours + 2, 17.5);

    ds.bars.forEach((b, idx) => {
      const col = document.createElement("div");
      col.className = "bar-col" + (idx === ds.bars.length - 1 ? " selected" : "");
      const hPct = Math.min(100, Math.round((b.hrs / maxHrs) * 100));
      const stickClass = b.status === "missed" ? "missed" : b.status === "active" ? "active-day" : "";
      col.innerHTML = `
        <div class="bar-well">
          <div class="bar-stick ${stickClass}" style="height:${hPct}%;"></div>
        </div>
        <div class="bar-day">${lang === "fr" ? b.dFr : b.dEn}</div>
      `;
      col.addEventListener("click", () => {
        container.querySelectorAll(".bar-col").forEach((c) => c.classList.remove("selected"));
        col.classList.add("selected");
        inspect.innerHTML = `<span>${lang === "fr" ? b.dateFr : b.dateEn}</span><strong>${b.val}</strong>`;
      });
      container.appendChild(col);
    });

    const last = ds.bars[ds.bars.length - 1];
    inspect.innerHTML = `<span>${lang === "fr" ? last.dateFr : last.dateEn}</span><strong>${last.val}</strong>`;

    // Wear 7-day bars
    const wearBars = document.getElementById("wear-bar-chart");
    wearBars.innerHTML = "";
    BAR_DATA[7].bars.forEach((b) => {
      const col = document.createElement("div");
      col.className = "wear-bar-col";
      const hPct = Math.min(100, Math.round((b.hrs / maxHrs) * 100));
      const cls = b.status === "missed" ? "miss" : b.status === "active" ? "today" : "";
      col.innerHTML = `
        <div class="wear-bar-well"><div class="wear-bar-fill ${cls}" style="height:${hPct}%;"></div></div>
        <div class="wear-bar-lbl">${lang === "fr" ? b.dFr : b.dEn}</div>
      `;
      wearBars.appendChild(col);
    });
  }

  function renderCalendar() {
    const grid = document.getElementById("phone-cal-grid");
    grid.innerHTML = "";
    const dows = lang === "fr" ? ["L", "M", "M", "J", "V", "S", "D"] : ["M", "T", "W", "T", "F", "S", "S"];
    dows.forEach((d) => {
      const el = document.createElement("div");
      el.className = "cal-dow";
      el.textContent = d;
      grid.appendChild(el);
    });
    // Dec 2026 starts on Tuesday (1 empty cell)
    const empty = document.createElement("div");
    empty.className = "cal-cell empty";
    grid.appendChild(empty);

    const misses = new Set([6, 14, 25]);
    for (let day = 1; day <= 31; day++) {
      const cell = document.createElement("div");
      cell.className = "cal-cell";
      cell.textContent = day;
      if (day === 28) cell.classList.add("today");
      else if (day < 28) cell.classList.add(misses.has(day) ? "miss" : "done");
      grid.appendChild(cell);
    }
  }

  // Bind Studio View Toggle
  document.querySelectorAll("[data-view]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll("[data-view]").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const v = btn.getAttribute("data-view");
      document.getElementById("col-phone").classList.toggle("hidden", v === "wear");
      document.getElementById("col-wear").classList.toggle("hidden", v === "phone");
    });
  });

  // Bind Theme Mode (system | dark | light) across header and Settings
  const systemThemeMq = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;
  let themeMode = "dark";
  let oledBlackEnabled = false;
  const oledToggle = document.getElementById("settings-oled-toggle");
  const oledRow = document.getElementById("settings-oled-row");

  function applyResolvedTheme() {
    const resolved = themeMode === "system"
      ? (systemThemeMq && !systemThemeMq.matches ? "light" : "dark")
      : themeMode;
    document.documentElement.setAttribute("data-theme", resolved);
    const oledActive = resolved === "dark" && oledBlackEnabled;
    document.documentElement.setAttribute("data-oled", oledActive ? "true" : "false");
    if (oledToggle) {
      oledToggle.classList.toggle("on", oledBlackEnabled);
      oledToggle.disabled = resolved === "light";
    }
    if (oledRow) {
      oledRow.style.opacity = resolved === "light" ? "0.45" : "1";
    }
  }

  if (oledToggle) {
    oledToggle.addEventListener("click", () => {
      oledBlackEnabled = !oledBlackEnabled;
      applyResolvedTheme();
    });
  }

  function setThemeMode(mode) {
    themeMode = mode;
    document.querySelectorAll("[data-theme-btn]").forEach((b) => {
      b.classList.toggle("active", b.getAttribute("data-theme-btn") === mode);
    });
    applyResolvedTheme();
  }

  document.querySelectorAll("[data-theme-btn]").forEach((btn) => {
    btn.addEventListener("click", () => {
      setThemeMode(btn.getAttribute("data-theme-btn"));
    });
  });

  if (systemThemeMq && systemThemeMq.addEventListener) {
    systemThemeMq.addEventListener("change", () => {
      if (themeMode === "system") applyResolvedTheme();
    });
  }

  // Bind Language Toggle
  document.querySelectorAll("[data-lang]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll("[data-lang]").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      lang = btn.getAttribute("data-lang");
      applyLanguage();
    });
  });

  // Bind Tracker State Toggle
  function setState(next) {
    appState = next;
    document.querySelectorAll("[data-state]").forEach((b) => {
      b.classList.toggle("active", b.getAttribute("data-state") === next);
    });
    renderTrackerState();
  }

  document.querySelectorAll("[data-state]").forEach((btn) => {
    btn.addEventListener("click", () => setState(btn.getAttribute("data-state")));
  });

  document.getElementById("phone-primary-btn").addEventListener("click", () => {
    setState(appState === "paused" ? "wearing" : "paused");
  });
  document.getElementById("wear-primary-btn").addEventListener("click", () => {
    setState(appState === "paused" ? "wearing" : "paused");
  });

  // Phone Bottom Nav
  document.querySelectorAll(".nav-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".nav-btn").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.getAttribute("data-tab");
      document.querySelectorAll(".phone-screen-pane").forEach((p) => p.classList.toggle("active", p.id === target));
    });
  });

  // Jump to Medical from Tracker
  document.getElementById("jump-medical-btn").addEventListener("click", () => {
    document.querySelector('.nav-btn[data-tab="p-medical"]').click();
  });

  // Wear OS Screen Switcher
  document.querySelectorAll("[data-wtab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll("[data-wtab]").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.getAttribute("data-wtab");
      document.querySelectorAll(".wear-pane").forEach((p) => p.classList.toggle("active", p.id === target));
    });
  });

  // History Range Toggle
  document.querySelectorAll("[data-range]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll("[data-range]").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      histRange = Number(btn.getAttribute("data-range"));
      renderBars();
    });
  });

  // History Underline Tabs (Apercu / Tendances / Profil)
  document.querySelectorAll(".underline-tabs button").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".underline-tabs button").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.getAttribute("data-htab");
      document.querySelectorAll(".hist-subpane").forEach((pane) => {
        pane.classList.toggle("active", pane.id === target);
      });
    });
  });

  // Trend Monthly Points
  document.querySelectorAll(".trend-pt").forEach((pt) => {
    pt.addEventListener("click", () => {
      document.getElementById("trend-inspect-month").textContent =
        lang === "fr" ? pt.getAttribute("data-mfr") : pt.getAttribute("data-men");
      document.getElementById("trend-inspect-val").textContent = pt.getAttribute("data-val");
      document.querySelectorAll(".trend-pt").forEach((c) => {
        c.setAttribute("r", "4.5");
        c.removeAttribute("stroke");
      });
      pt.setAttribute("r", "6");
      pt.setAttribute("stroke", "var(--surface-1)");
      pt.setAttribute("stroke-width", "2");
    });
  });

  // Medical Chart Points
  document.querySelectorAll(".med-pt").forEach((pt) => {
    pt.addEventListener("click", () => {
      document.getElementById("med-point-date").textContent = pt.getAttribute("data-date");
      const valEl = document.getElementById("med-point-val");
      valEl.textContent = pt.getAttribute("data-val");
      valEl.style.color = pt.getAttribute("data-color");
    });
  });

  // Settings Toggles (excluding the Geek Mode toggle handled separately)
  document.querySelectorAll(".toggle:not(#settings-geek-toggle)").forEach((tg) => {
    tg.addEventListener("click", () => tg.classList.toggle("on"));
  });

  // Geek / Clean Telemetry Mode
  let geekMode = true;
  function setGeekMode(enabled) {
    geekMode = enabled;
    document.documentElement.setAttribute("data-geek", enabled ? "on" : "off");
    document.querySelectorAll("[data-geek-btn]").forEach((b) => {
      b.classList.toggle("active", (b.getAttribute("data-geek-btn") === "on") === enabled);
    });
    const settingsToggle = document.getElementById("settings-geek-toggle");
    if (settingsToggle) settingsToggle.classList.toggle("on", enabled);
    if (!enabled) {
      const statsPane = document.getElementById("htab-stats");
      if (statsPane && statsPane.classList.contains("active")) {
        const overviewBtn = document.querySelector('.underline-tabs button[data-htab="htab-overview"]');
        if (overviewBtn) overviewBtn.click();
      }
    }
  }

  document.querySelectorAll("[data-geek-btn]").forEach((btn) => {
    btn.addEventListener("click", () => {
      setGeekMode(btn.getAttribute("data-geek-btn") === "on");
    });
  });

  const settingsGeekToggle = document.getElementById("settings-geek-toggle");
  if (settingsGeekToggle) {
    settingsGeekToggle.addEventListener("click", () => setGeekMode(!geekMode));
  }

  function renderHeatmap() {
    const grid = document.getElementById("geek-heatmap-grid");
    if (!grid) return;
    grid.innerHTML = "";
    // Deterministic 90-day thermal adherence pattern (18 cols x 5 rows)
    const pattern = [
      3,3,2,3,3,3,2,3,1,3,3,3,2,3,3,3,2,3,
      3,2,3,3,3,1,3,3,3,3,2,3,3,3,3,1,3,3,
      3,3,3,2,3,3,3,2,3,3,3,3,2,3,3,3,3,2,
      2,3,3,3,3,3,2,3,3,1,3,3,3,3,2,3,3,3,
      3,3,2,3,3,3,3,3,2,3,3,3,3,2,3,3,3,4
    ];
    pattern.forEach((lvl, i) => {
      const cell = document.createElement("span");
      cell.className = `hm-cell hm-l${lvl}`;
      cell.title = `J-${89 - i}`;
      grid.appendChild(cell);
    });
  }

  function renderGeekDeepCharts() {
    // 1. 24h Chronobiology wear probability (00h -> 23h)
    const probs = [12,8,5,4,4,6,18,64,92,97,98,95,91,96,98,97,95,93,91,88,84,72,48,22];
    ["geek-24h-profile", "prof-24h-clean"].forEach((id) => {
      const el = document.getElementById(id);
      if (!el) return;
      el.innerHTML = "";
      probs.forEach((p, hr) => {
        const bar = document.createElement("div");
        bar.className = "g24-col";
        const cls = p >= 85 ? "hi" : p >= 50 ? "mid" : "lo";
        bar.innerHTML = `<div class="g24-bar ${cls}" style="height:${Math.max(6, p)}%;" title="${String(hr).padStart(2,'0')}h · ${p}%"></div>`;
        el.appendChild(bar);
      });
    });

    // 2. Duration distribution histogram (90d)
    const buckets = [
      { lbl: "<12h", n: 2, cls: "danger" },
      { lbl: "12-13", n: 1, cls: "danger" },
      { lbl: "13-14", n: 3, cls: "accent" },
      { lbl: "14-15", n: 18, cls: "accent" },
      { lbl: "15-16", n: 54, cls: "sage" },
      { lbl: ">16h", n: 12, cls: "sage" }
    ];
    const maxN = 54;
    const unit = lang === "fr" ? "j" : "d";
    ["geek-dur-hist", "prof-dur-hist"].forEach((id) => {
      const el = document.getElementById(id);
      if (!el) return;
      el.innerHTML = "";
      buckets.forEach((b) => {
        const row = document.createElement("div");
        row.className = "ghist-row";
        const w = Math.round((b.n / maxN) * 100);
        row.innerHTML = `
          <span class="ghist-lbl">${b.lbl}</span>
          <div class="ghist-track"><div class="ghist-fill ${b.cls}" style="width:${w}%;"></div></div>
          <span class="ghist-n">${b.n}${unit}</span>
        `;
        el.appendChild(row);
      });
    });

    // 3. Day-of-week average breakdown
    const days = lang === "fr"
      ? [["L","15h18",0],["M","15h28",0],["M","15h21",0],["J","15h12",0],["V","15h02",0],["S","14h48",1],["D","14h42",1]]
      : [["M","15h18",0],["T","15h28",0],["W","15h21",0],["T","15h12",0],["F","15h02",0],["S","14h48",1],["S","14h42",1]];
    ["geek-dow-grid", "prof-dow-clean"].forEach((id) => {
      const el = document.getElementById(id);
      if (!el) return;
      el.innerHTML = "";
      days.forEach(([d, val, dip]) => {
        const cell = document.createElement("div");
        cell.className = "gdow-cell" + (dip ? " dip" : "");
        cell.innerHTML = `<span>${d}</span><b>${val.replace('h',':')}</b>`;
        el.appendChild(cell);
      });
    });
  }

  // Daily Goal Slider
  document.getElementById("goal-slider").addEventListener("input", (e) => {
    goalHours = Number(e.target.value);
    document.getElementById("settings-goal-val").textContent = goalHours + "h";
    document.querySelectorAll(".js-goal-hrs").forEach((el) => (el.textContent = goalHours + "h"));
    renderTrackerState();
    renderBars();
  });

  // Retroactive resume buttons (-15m / -30m / -1h)
  document.querySelectorAll("[data-retro]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const addMin = Number(btn.getAttribute("data-retro"));
      elapsedBaseMin = Math.min(goalHours * 60, elapsedBaseMin + addMin);
      setState(elapsedBaseMin >= goalHours * 60 ? "goal" : "wearing");
    });
  });

  // Medical offline summary export toggle & copy
  const medExportBtn = document.getElementById("med-export-btn");
  const medExportPreview = document.getElementById("med-export-preview");
  const medCopyBtn = document.getElementById("med-copy-btn");
  if (medExportBtn && medExportPreview) {
    medExportBtn.addEventListener("click", () => {
      medExportPreview.classList.toggle("open");
    });
  }
  if (medCopyBtn) {
    medCopyBtn.addEventListener("click", () => {
      const txt = document.getElementById("med-export-text");
      if (txt && navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(txt.textContent).catch(() => {});
      }
      medCopyBtn.textContent = t("medExportCopied");
      setTimeout(() => { medCopyBtn.textContent = t("medExportCopy"); }, 1600);
    });
  }

  // Init
  setGeekMode(true);
  renderHeatmap();
  renderGeekDeepCharts();
  applyLanguage();
})();
