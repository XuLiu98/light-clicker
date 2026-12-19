(function () {
  "use strict";

  var cfg = window.LIGHT_CLICKER_CONFIG || {};
  var ua = navigator.userAgent || "";
  var isWeChat = /MicroMessenger/i.test(ua);
  var isIOS = /iPhone|iPad|iPod/i.test(ua);

  // Toast helper
  var toastEl = document.getElementById("toast");
  var toastTimer = null;
  function showToast(msg) {
    toastEl.textContent = msg;
    toastEl.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () {
      toastEl.classList.remove("show");
    }, 2000);
  }

  function copyText(text, successMsg) {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(
        function () { showToast(successMsg); },
        function () { fallbackCopy(text, successMsg); }
      );
    } else {
      fallbackCopy(text, successMsg);
    }
  }

  function fallbackCopy(text, successMsg) {
    var ta = document.createElement("textarea");
    ta.value = text;
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.focus();
    ta.select();
    try {
      document.execCommand("copy");
      showToast(successMsg);
    } catch (_e) {
      showToast("复制失败，请长按链接手动复制");
    }
    document.body.removeChild(ta);
  }

  // WeChat banner
  if (isWeChat) {
    document.getElementById("wechatBanner").classList.add("show");
  }

  // Populate config
  if (cfg.appName) {
    document.getElementById("appTitle").textContent = cfg.appName;
  }
  document.getElementById("metaVersion").textContent = "v" + (cfg.version || "1.0.0");
  document.getElementById("metaSize").textContent = cfg.apkSizeText || "待构建生成";
  document.getElementById("metaUpdated").textContent = cfg.updatedAt || "尚未发布";

  var downloadBtn = document.getElementById("btnDownloadApk");
  var downloadText = document.getElementById("downloadBtnText");
  if (cfg.apkUrl) {
    downloadBtn.href = cfg.apkUrl;
    downloadBtn.classList.remove("disabled");
    downloadText.textContent = "下载安卓安装包 (v" + (cfg.version || "1.0.0") + ")";
    downloadBtn.addEventListener("click", function (ev) {
      if (isWeChat) {
        ev.preventDefault();
        showToast("请先点右上角 ⋯ 选择「在默认浏览器打开」再下载");
      }
    });
  } else {
    downloadText.textContent = "暂未填入 APK 下载地址（部署后自动生成）";
    downloadBtn.addEventListener("click", function (ev) {
      ev.preventDefault();
      showToast("请先推送到 GitHub 触发自动打包发布");
    });
  }

  if (cfg.apkSha256) {
    document.getElementById("hashRow").style.display = "flex";
    document.getElementById("metaHash").textContent = "SHA-256: " + cfg.apkSha256;
    document.getElementById("btnCopyHash").addEventListener("click", function () {
      copyText(cfg.apkSha256, "已复制 SHA-256 校验值");
    });
  }

  var signingNotice = document.getElementById("signingNotice");
  if (cfg.isDebugSigned) {
    signingNotice.style.display = "block";
    signingNotice.innerHTML =
      "<strong>签名提示：</strong>当前安装包使用自动构建调试签名生成，可直接正常安装使用；若后续切换为正式个人签名版，覆盖升级前需先卸载旧版一次。";
  }

  if (cfg.repoUrl) {
    var repoLink = document.getElementById("repoLink");
    repoLink.href = cfg.repoUrl;
    repoLink.style.display = "inline-block";
  }

  // Archived previous versions
  var previousVersions = Array.isArray(cfg.previousVersions) ? cfg.previousVersions : [];
  if (previousVersions.length > 0) {
    var archiveCard = document.getElementById("archiveCard");
    var archiveList = document.getElementById("archiveList");
    archiveCard.style.display = "block";
    previousVersions.forEach(function (item) {
      var row = document.createElement("div");
      row.className = "archive-item";

      var meta = document.createElement("div");
      meta.className = "archive-meta";
      var title = document.createElement("strong");
      title.textContent = "v" + item.version + (item.apkSizeText ? " · " + item.apkSizeText : "");
      var sub = document.createElement("span");
      sub.textContent = (item.note || "历史版本") + (item.updatedAt ? " · " + item.updatedAt : "");
      meta.appendChild(title);
      meta.appendChild(sub);

      var link = document.createElement("a");
      link.className = "btn-secondary archive-link";
      link.href = item.apkUrl;
      link.rel = "noopener";
      link.textContent = "下载 v" + item.version;
      link.addEventListener("click", function (ev) {
        if (isWeChat) {
          ev.preventDefault();
          showToast("请先点右上角 ⋯ 选择「在默认浏览器打开」再下载");
        }
      });

      row.appendChild(meta);
      row.appendChild(link);
      archiveList.appendChild(row);
    });
  }

  // Share box
  var shareUrl = window.location.href.split("#")[0];
  document.getElementById("shareUrlBox").textContent = shareUrl;
  document.getElementById("btnCopyUrl").addEventListener("click", function () {
    copyText(shareUrl, "已复制分享链接");
  });
  document.getElementById("btnCopyMessage").addEventListener("click", function () {
    var msg =
      "分享一个干净无广告、纯离线、极简权限的「" +
      (cfg.appName || "轻点连点器") +
      "」：安卓可直接下载安装包，iPhone 也有官方切换控制配置教程和节拍器。\n打开链接（安卓请用浏览器打开下载）：" +
      shareUrl;
    copyText(msg, "已复制微信分享文案");
  });

  // Tabs
  var tabAndroidBtn = document.getElementById("tabAndroidBtn");
  var tabIosBtn = document.getElementById("tabIosBtn");
  var panelAndroid = document.getElementById("panelAndroid");
  var panelIos = document.getElementById("panelIos");

  function switchTab(target) {
    var androidActive = target === "android";
    tabAndroidBtn.classList.toggle("active", androidActive);
    tabAndroidBtn.setAttribute("aria-selected", androidActive ? "true" : "false");
    tabIosBtn.classList.toggle("active", !androidActive);
    tabIosBtn.setAttribute("aria-selected", !androidActive ? "true" : "false");
    panelAndroid.classList.toggle("active", androidActive);
    panelIos.classList.toggle("active", !androidActive);
  }

  tabAndroidBtn.addEventListener("click", function () { switchTab("android"); });
  tabIosBtn.addEventListener("click", function () { switchTab("ios"); });
  if (isIOS) {
    switchTab("ios");
  }

  // iOS Checklist persisted in localStorage
  var STORAGE_KEY = "light_clicker_ios_steps_v1";
  var stepItems = Array.prototype.slice.call(document.querySelectorAll("#iosStepList .step-item"));
  var stepProgress = document.getElementById("stepProgress");

  function loadSteps() {
    try {
      var raw = localStorage.getItem(STORAGE_KEY);
      return raw ? JSON.parse(raw) : {};
    } catch (_e) {
      return {};
    }
  }

  function saveSteps(map) {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(map));
    } catch (_e) {
      // Ignore storage errors in private browsing
    }
  }

  var stepState = loadSteps();
  function renderSteps() {
    var doneCount = 0;
    stepItems.forEach(function (li) {
      var id = li.getAttribute("data-step");
      var checked = Boolean(stepState[id]);
      li.classList.toggle("done", checked);
      var cb = li.querySelector("input[type='checkbox']");
      cb.checked = checked;
      if (checked) doneCount += 1;
    });
    stepProgress.textContent = "已完成 " + doneCount + " / " + stepItems.length + " 步";
  }

  stepItems.forEach(function (li) {
    var id = li.getAttribute("data-step");
    var cb = li.querySelector("input[type='checkbox']");
    cb.addEventListener("change", function () {
      stepState[id] = cb.checked;
      saveSteps(stepState);
      renderSteps();
    });
  });

  document.getElementById("btnResetSteps").addEventListener("click", function () {
    stepState = {};
    saveSteps(stepState);
    renderSteps();
    showToast("已重置清单进度");
  });
  renderSteps();

  // iOS Recipe Calculator
  var calcPoints = document.getElementById("calcPoints");
  var calcInterval = document.getElementById("calcInterval");
  var calcCycles = document.getElementById("calcCycles");
  var calcOutput = document.getElementById("calcOutput");

  function updateCalc() {
    var pts = Math.min(20, Math.max(1, parseInt(calcPoints.value, 10) || 1));
    var interval = Math.min(60000, Math.max(50, parseInt(calcInterval.value, 10) || 500));
    var cycles = Math.min(9999, Math.max(1, parseInt(calcCycles.value, 10) || 100));
    var perTapMs = interval + 50; // estimated press hold 50ms
    var cps = 1000 / perTapMs;
    var totalSec = (pts * cycles * perTapMs) / 1000;
    var gestureTaps = Math.min(10, Math.max(1, Math.floor(8000 / Math.max(100, perTapMs))));
    var neededTriggers = Math.ceil((pts * cycles) / gestureTaps);

    calcOutput.innerHTML =
      "速度约 <strong>" + cps.toFixed(1) + " 次/秒</strong> · 预计总耗时约 <strong>" + Math.round(totalSec) + " 秒</strong><br />" +
      "建议在 iOS 自定手势内连续录制 <strong>" + gestureTaps + " 下</strong>，播放 <strong>" + neededTriggers + " 次</strong> 即可完成目标。";
  }

  [calcPoints, calcInterval, calcCycles].forEach(function (input) {
    input.addEventListener("input", updateCalc);
  });
  updateCalc();

  // Tap Tester & Visual Metronome
  var tapTimes = [];
  var totalTaps = 0;
  var statTaps = document.getElementById("statTaps");
  var statAvg = document.getElementById("statAvg");
  var statCps = document.getElementById("statCps");
  var tapPad = document.getElementById("tapPad");
  var tapPadSub = document.getElementById("tapPadSub");
  var metroRange = document.getElementById("metroRange");
  var metroLabel = document.getElementById("metroLabel");
  var btnMetroToggle = document.getElementById("btnMetroToggle");
  var metroTimer = null;

  function updateTapStats(lastGap) {
    statTaps.textContent = String(totalTaps);
    if (tapTimes.length >= 2) {
      var span = tapTimes[tapTimes.length - 1] - tapTimes[0];
      var avg = span / (tapTimes.length - 1);
      var cps = span > 50 ? ((tapTimes.length - 1) * 1000) / span : 0;
      statAvg.textContent = Math.round(avg) + "ms";
      statCps.textContent = cps > 0 ? cps.toFixed(1) : "--";
    } else {
      statAvg.textContent = "--";
      statCps.textContent = "--";
    }
    if (lastGap > 0) {
      tapPadSub.textContent = "上次间隔：" + Math.round(lastGap) + " ms";
    }
  }

  tapPad.addEventListener("click", function () {
    var now = performance.now ? performance.now() : Date.now();
    var lastGap = tapTimes.length > 0 ? now - tapTimes[tapTimes.length - 1] : 0;
    tapTimes.push(now);
    if (tapTimes.length > 20) tapTimes.shift();
    totalTaps += 1;
    updateTapStats(lastGap);
  });

  document.getElementById("btnResetTaps").addEventListener("click", function () {
    tapTimes = [];
    totalTaps = 0;
    tapPadSub.textContent = "连续点击 2 次以上自动计算间隔";
    updateTapStats(0);
  });

  function pulsePad() {
    tapPad.classList.add("pulse");
    setTimeout(function () {
      tapPad.classList.remove("pulse");
    }, 100);
  }

  function stopMetro() {
    if (metroTimer !== null) {
      clearInterval(metroTimer);
      metroTimer = null;
    }
    btnMetroToggle.textContent = "启动视觉节拍";
    tapPad.classList.remove("pulse");
  }

  function startMetro() {
    stopMetro();
    var intervalMs = Math.max(150, parseInt(metroRange.value, 10) || 500);
    pulsePad();
    metroTimer = setInterval(pulsePad, intervalMs);
    btnMetroToggle.textContent = "停止视觉节拍";
  }

  metroRange.addEventListener("input", function () {
    metroLabel.textContent = metroRange.value + " ms";
    if (metroTimer !== null) {
      startMetro();
    }
  });

  btnMetroToggle.addEventListener("click", function () {
    if (metroTimer !== null) {
      stopMetro();
    } else {
      startMetro();
    }
  });
})();
