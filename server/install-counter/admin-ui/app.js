(() => {
  "use strict";

  const PREFS_KEY = "lr_admin_prefs_v1";
  const DEFAULT_PREFS = { lang: "fa", cal: "jalali", theme: "dark", setupDone: false };

  let prefs = { ...DEFAULT_PREFS };
  try {
    const saved = JSON.parse(localStorage.getItem(PREFS_KEY) || "null");
    if (saved && typeof saved === "object") prefs = { ...DEFAULT_PREFS, ...saved };
  } catch { /* ignore */ }

  const state = {
    authenticated: false,
    csrf: "",
    settings: {},
    telegramConfigured: false,
    recoveryConfigured: false,
    sessionInfo: null,
    challengeId: "",
    challengeMethod: "telegram",
    route: "overview",
    lyricsTab: "queue",
    overview: null
  };

  function savePrefs() {
    try { localStorage.setItem(PREFS_KEY, JSON.stringify(prefs)); } catch { /* ignore */ }
    applyDocAttrs();
  }

  function applyDocAttrs() {
    document.documentElement.lang = prefs.lang === "en" ? "en" : "fa";
    document.documentElement.dir = prefs.lang === "en" ? "ltr" : "rtl";
    document.documentElement.dataset.theme = prefs.theme === "light" ? "light" : "dark";
  }

  const I18N = {
    fa: {
      brandSub: "پنل مدیریت استودیو",
      setupLangTitle: "زبان پنل را انتخاب کنید",
      setupCalTitle: "تقویم پیش‌فرض",
      setupContinue: "ادامه",
      setupStart: "ورود به پنل",
      faName: "فارسی", faSub: "راست‌به‌چپ (RTL)",
      enName: "English", enSub: "Left-to-Right (LTR)",
      jalaliName: "شمسی (خورشیدی)", jalaliSub: "پیشنهادی برای نوروز رپد",
      gregName: "میلادی", gregSub: "Gregorian calendar",
      loginTitle: "ورود ادمین",
      loginDesc: "توکن مدیریت (ADMIN_TOKEN) را وارد کنید تا کد تایید ۲مرحله‌ای ارسال شود.",
      tokenPh: "ADMIN_TOKEN",
      sendCode: "ارسال کد تایید",
      codeTitle: "کد تایید ۶ رقمی",
      codeDescTg: "کد ارسال‌شده به اکانت تلگرام شما را وارد کنید.",
      codeDescRec: "کد بازیابی اضطراری (ADMIN_RECOVERY_CODE) را وارد کنید.",
      codePh: "123456",
      rememberMe: "این دستگاه به مدت ۷ روز به خاطر سپرده شود",
      verify: "تایید و ورود",
      back: "بازگشت",
      searchPh: "جست‌وجو یا پرش سریع...",
      logout: "خروج",
      secMain: "پایش",
      secContent: "محتوا",
      secInsights: "آمار و رشد",
      secSystem: "سیستم",
      navOverview: "نمای کلی",
      navCrashes: "کرش‌ها",
      navReports: "باگ‌ریپورت‌ها",
      navSuggestions: "پیشنهادها",
      navWorkerErrors: "خطاهای ورکر",
      navBroadcasts: "پیام همگانی و اعلان",
      navUsers: "کاربران ناشناس",
      navLyrics: "استودیوی لیریک",
      navListening: "آمار شنیدن",
      navInstalls: "نصب‌ها",
      navAccounts: "اکانت‌ها",
      navReco: "پیشنهادگر",
      navSettings: "تلگرام و تنظیمات",
      navSecurity: "امنیت و سشن‌ها",
      navBackup: "بکاپ و نگهداری",
      installs: "کل نصب‌ها",
      active24h: "فعال ۲۴ ساعت",
      active7d: "فعال ۷ روز",
      active30d: "فعال ۳۰ روز",
      openCrashes: "گروه کرش باز",
      regressed: "بازگشت خطا",
      newReports: "گزارش جدید",
      newFeedback: "پیشنهاد جدید",
      pendingLyrics: "لیریک در انتظار",
      openRequests: "درخواست لیریک",
      workerErr24h: "خطای ورکر ۲۴س",
      newInstalls30d: "نصب‌های جدید ۳۰ روز گذشته",
      dbHealth: "سلامت دیتابیس D1",
      lastCron: "آخرین کرون",
      lastBackup: "آخرین بکاپ",
      totalRows: "مجموع ردیف‌ها",
      never: "هرگز",
      all: "همه",
      stNew: "جدید",
      stInvestigating: "در حال بررسی",
      stFixed: "رفع شده",
      stIgnored: "نادیده",
      stRegressed: "بازگشته",
      stWontfix: "بی‌نیاز از رفع",
      stPending: "در انتظار",
      stApproved: "تایید شده",
      stRejected: "رد شده",
      stOpen: "باز",
      stFulfilled: "انجام شده",
      stLive: "منتشرشده",
      stHidden: "مخفی",
      delete: "حذف",
      deleteFixed: "حذف رفع‌شده‌ها",
      deleteIgnored: "حذف نادیده‌ها",
      deleteAll: "حذف همه",
      save: "ذخیره",
      cancel: "انصراف",
      confirm: "تایید",
      copy: "کپی",
      copied: "کپی شد",
      saved: "ذخیره شد",
      deleted: "حذف شد",
      empty: "موردی یافت نشد.",
      refresh: "به‌روزرسانی",
      lyrQueue: "صف تایید",
      lyrLibrary: "کتابخانه",
      lyrRequests: "درخواست‌ها",
      lyrRadar: "رادار کمبود",
      lyrAi: "تولید هوشمند (AI)",
      generateWithAi: "تولید با AI",
      aiSettingsTitle: "تنظیمات مدل‌های هوش مصنوعی (گوگل Gemini به ترتیب اولویت + Groq Whisper)",
      aiSettingsHint: "مدل‌های Google Gemini را به ترتیب اولویت وارد کن (هر خط یک مدل). اگر سهمیه مدل اول تمام شود (۴۲۹/۴۰۳)، سیستم خودکار سراغ مدل بعدی و کلید بعدی می‌رود.",
      aiSaveConfig: "ذخیره کلیدها و مدل‌ها",
      aiSearchTitle: "جست‌وجوی آهنگ و دریافت فایل صوتی (پیش‌نمایش iTunes / Deezer)",
      aiSearchPh: "نام آهنگ یا خواننده...",
      aiSearchBtn: "جست‌وجو",
      aiSelectTrack: "انتخاب این آهنگ",
      aiAudioUrlPh: "لینک مستقیم MP3/M4A یا پیش‌نمایش انتخاب‌شده...",
      aiUploadLabel: "یا آپلود مستقیم فایل صوتی (حداکثر ۱۸ مگابایت، برای رونویسی کامل با Whisper):",
      aiModeLabel: "حالت پردازش",
      aiModeBoth: "رونویسی Groq Whisper + اصلاح و نگارش با Gemini",
      aiModeWhisper: "فقط رونویسی تایم‌استمپ‌دار با Groq Whisper",
      aiModeClean: "اصلاح املا و نیم‌فاصله متن موجود با Gemini",
      aiModeAlign: "تطبیق متن موجود با تایم‌استمپ Whisper (توسط Gemini)",
      aiRunBtn: "تولید لیریک هوشمند",
      aiPublishBtn: "انتشار مستقیم در کتابخانه",
      kvInfoTitle: "این بخش چیست؟",
      kvInfoBody: "در نسخه‌های قدیمی‌تر، نصب‌ها و گزارش‌ها داخل Cloudflare KV ذخیره می‌شدند و در نسخه جدید همه چیز به دیتابیس D1 منتقل شده است. اگر دیتای قدیمی‌ای هنوز در KV باقی مانده باشد، با دکمه‌های زیر می‌توانید آن را بدون حذف‌شدن وارد D1 کنید تا آمارها کاملاً یکی شوند.",
      listeningDiffNote: "تفاوت آهنگ‌های «آمار شنیدن» و «اکانت‌ها»: بخش «آمار شنیدن» از گزارش‌های هفتگی ناشناس همه کاربرانی می‌آید که اجازه آمار هفتگی داده‌اند (حتی بدون اکانت)، ولی بخش «اکانت‌ها» فقط شامل کاربرانی است که حساب ابری ساخته‌اند و تاریخچه پخششان را سینک می‌کنند.",
      quickActions: "دسترسی سریع",
      addLyric: "افزودن لیریک",
      approveLock: "تایید و قفل",
      approve: "تایید بدون قفل",
      reject: "رد",
      synced: "سینک‌شده",
      plain: "متن ساده",
      locked: "قفل",
      unlocked: "آزاد",
      shiftMinus500: "-۵۰۰ms",
      shiftMinus100: "-۱۰۰ms",
      shiftPlus100: "+۱۰۰ms",
      shiftPlus500: "+۵۰۰ms",
      sortByTime: "مرتب‌سازی زمانی",
      diffVsLive: "تفاوت با نسخه زنده",
      invalidLrc: "خط‌های با فرمت نامعتبر",
      fulfill: "افزودن لیریک",
      notePh: "یادداشت داخلی...",
      testTelegram: "ارسال پیام تست",
      revokeAll: "خروج از همه دستگاه‌ها",
      revoke: "لغو سشن",
      current: "جاری",
      downloadNdjson: "دانلود NDJSON",
      downloadCsv: "دانلود CSV",
      downloadAll: "دانلود همه جدول‌ها",
      importLegacyTitle: "انتقال دیتای قدیمی از KV به D1",
      auditLog: "لاگ عملیات ادمین",
      confirmTypeCount: "برای تایید، عدد زیر را تایپ کنید:",
      confirmTypeDelete: "برای حذف کامل، عبارت DELETE را تایپ کنید:",
      topTracks: "آهنگ‌های برتر",
      topArtists: "هنرمندان برتر",
      monthlyMinutes: "دقایق شنیدن ماهانه",
      listeners: "شنونده‌ها",
      totalMinutes: "مجموع دقایق",
      totalPlays: "مجموع پخش‌ها",
      versions: "نسخه‌ها",
      channels: "کانال‌ها",
      pendingResets: "درخواست ریست رمز",
      resetQueueTitle: "درخواست‌های بازنشانی رمز عبور",
      approveReset: "تایید و ساخت کد ریست",
      approveResetSendInbox: "تایید و ارسال به صندوق اپ",
      rejectReset: "رد",
      generateResetCode: "ساخت کد ریست",
      resetCodeReady: "کد ریست ۲۴ ساعته ساخته شد (یک‌بارمصرف):",
      accountsDirectory: "لیست اکانت‌ها",
      unreadReplies: "پاسخ خوانده‌نشده",
      activeBroadcasts: "پیام فعال",
      newBroadcast: "پیام همگانی جدید",
      broadcastTitlePh: "عنوان پیام...",
      broadcastBodyPh: "متن پیام برای کاربران داخل اپ...",
      targetPlatform: "پلتفرم هدف",
      targetAll: "همه کاربران",
      targetAndroid: "فقط اندروید",
      targetDesktop: "فقط دسکتاپ",
      targetHashPh: "کد کاربر خاص (اختیاری)",
      maxVersionPh: "حداکثر versionCode (۰=همه)",
      ctaLabelPh: "متن دکمه (اختیاری)",
      ctaUrlPh: "لینک https:// (اختیاری)",
      pollTitle: "نظرسنجی سریع (اختیاری، ۲ تا ۴ گزینه)",
      pollOptPh: "گزینه",
      allowReply: "کاربر بتواند پاسخ بدهد",
      pinBroadcast: "سنجاق در بالای اپ",
      activeLabel: "فعال",
      inactiveLabel: "غیرفعال",
      publish: "انتشار پیام",
      viewReplies: "پاسخ‌ها",
      replyToUser: "پاسخ به کاربر (داخل اپ)",
      replyPh: "پاسخ شما مستقیم داخل اپ کاربر نمایش داده می‌شود...",
      sendReply: "ارسال پاسخ",
      sentReply: "پاسخ ارسال شد",
      directMsg: "پیام مستقیم به این کاربر",
      weeklyReports: "گزارش‌های هفتگی",
      reportsHistory: "گزارش‌ها و پیشنهادها",
      crashesHistory: "کرش‌های این کاربر",
      votesHistory: "رأی‌های نظرسنجی",
      weeks: "هفته",
      minutes: "دقیقه",
      plays: "پخش",
      anonUser: "کاربر ناشناس",
      anonPrivacyNote: "هویت هیچ کاربری ذخیره نمی‌شود؛ فقط کد ناشناس (#XXXXXX) برای پیگیری مشترک گزارش‌های هفتگی، باگ‌ها و پاسخ‌ها نمایش داده می‌شود.",
      sortRecent: "جدیدترین",
      sortMinutes: "بیشترین شنیدن",
      sortReports: "بیشترین گزارش",
      sortUnread: "پاسخ خوانده‌نشده",
      perUserWeekly: "گزارش هفتگی هر کاربر (ناشناس)",
      markFixedWithReply: "ارسال و علامت‌زدن «رفع شده»",
      kindAnnouncement: "اعلان",
      kindUpdate: "آپدیت",
      kindPoll: "نظرسنجی",
      kindTip: "نکته"
    },
    en: {
      brandSub: "Studio Admin Console",
      setupLangTitle: "Choose console language",
      setupCalTitle: "Default calendar",
      setupContinue: "Continue",
      setupStart: "Open console",
      faName: "فارسی", faSub: "Right-to-Left (RTL)",
      enName: "English", enSub: "Left-to-Right (LTR)",
      jalaliName: "Jalali (Solar Hijri)", jalaliSub: "Recommended for Nowruz Wrapped",
      gregName: "Gregorian", gregSub: "Standard calendar",
      loginTitle: "Admin Sign In",
      loginDesc: "Enter your ADMIN_TOKEN to receive a 2-step verification code.",
      tokenPh: "ADMIN_TOKEN",
      sendCode: "Send verification code",
      codeTitle: "6-digit Verification Code",
      codeDescTg: "Enter the code sent to your Telegram account.",
      codeDescRec: "Enter your emergency ADMIN_RECOVERY_CODE.",
      codePh: "123456",
      rememberMe: "Remember this device for 7 days",
      verify: "Verify & sign in",
      back: "Back",
      searchPh: "Search or jump...",
      logout: "Sign out",
      secMain: "Monitor",
      secContent: "Content",
      secInsights: "Insights",
      secSystem: "System",
      navOverview: "Overview",
      navCrashes: "Crashes",
      navReports: "Bug Reports",
      navSuggestions: "Suggestions",
      navWorkerErrors: "Worker Errors",
      navBroadcasts: "Broadcasts & Inbox",
      navUsers: "Anonymous Users",
      navLyrics: "Lyrics Studio",
      navListening: "Listening",
      navInstalls: "Installs",
      navAccounts: "Accounts",
      navReco: "Recommender",
      navSettings: "Telegram & Settings",
      navSecurity: "Security & Sessions",
      navBackup: "Backup & Maintenance",
      installs: "Total Installs",
      active24h: "Active 24h",
      active7d: "Active 7d",
      active30d: "Active 30d",
      openCrashes: "Open Crash Groups",
      regressed: "Regressed",
      newReports: "New Reports",
      newFeedback: "New Suggestions",
      pendingLyrics: "Pending Lyrics",
      openRequests: "Lyric Requests",
      workerErr24h: "Worker Errors 24h",
      newInstalls30d: "New installs (last 30 days)",
      dbHealth: "D1 Database Health",
      lastCron: "Last cron run",
      lastBackup: "Last backup",
      totalRows: "Total rows",
      never: "Never",
      all: "All",
      stNew: "New",
      stInvestigating: "Investigating",
      stFixed: "Fixed",
      stIgnored: "Ignored",
      stRegressed: "Regressed",
      stWontfix: "Won't fix",
      stPending: "Pending",
      stApproved: "Approved",
      stRejected: "Rejected",
      stOpen: "Open",
      stFulfilled: "Fulfilled",
      stLive: "Live",
      stHidden: "Hidden",
      delete: "Delete",
      deleteFixed: "Delete fixed",
      deleteIgnored: "Delete ignored",
      deleteAll: "Delete all",
      save: "Save",
      cancel: "Cancel",
      confirm: "Confirm",
      copy: "Copy",
      copied: "Copied",
      saved: "Saved",
      deleted: "Deleted",
      empty: "Nothing here yet.",
      refresh: "Refresh",
      lyrQueue: "Approval Queue",
      lyrLibrary: "Library",
      lyrRequests: "Requests",
      lyrRadar: "Gap Radar",
      lyrAi: "AI Studio",
      generateWithAi: "AI Generate",
      aiSettingsTitle: "AI Models (Ordered Google Gemini Fallback + Groq Whisper)",
      aiSettingsHint: "List Gemini models in priority order (one per line). If a model hits quota (429/403), it automatically falls through to the next model and key.",
      aiSaveConfig: "Save Keys & Models",
      aiSearchTitle: "Search Song & Preview Audio (iTunes / Deezer)",
      aiSearchPh: "Song or artist name...",
      aiSearchBtn: "Search",
      aiSelectTrack: "Select Track",
      aiAudioUrlPh: "Direct MP3/M4A URL or selected preview...",
      aiUploadLabel: "Or upload a full local audio file (max 18 MB for full Whisper transcription):",
      aiModeLabel: "Processing mode",
      aiModeBoth: "Groq Whisper transcribe + Gemini cleanup",
      aiModeWhisper: "Groq Whisper timestamped draft only",
      aiModeClean: "Gemini cleanup & formatting (existing lyrics)",
      aiModeAlign: "Align existing lyrics to Whisper timestamps (Gemini)",
      aiRunBtn: "Generate Lyrics",
      aiPublishBtn: "Publish to Library",
      kvInfoTitle: "What is this?",
      kvInfoBody: "Earlier versions stored installs & reports in Cloudflare KV. Current versions use D1. Use the buttons below to migrate any remaining legacy KV entries into D1 so counts stay unified.",
      listeningDiffNote: "Why Listening differs from Accounts: Listening aggregates anonymous weekly pulses from all opted-in users (with or without an account), while Accounts only reflects users who created a cloud account and synced play events.",
      quickActions: "Quick Actions",
      addLyric: "Add Lyric",
      approveLock: "Approve & Lock",
      approve: "Approve",
      reject: "Reject",
      synced: "Synced",
      plain: "Plain",
      locked: "Locked",
      unlocked: "Unlocked",
      shiftMinus500: "-500ms",
      shiftMinus100: "-100ms",
      shiftPlus100: "+100ms",
      shiftPlus500: "+500ms",
      sortByTime: "Sort by time",
      diffVsLive: "Diff vs live",
      invalidLrc: "Invalid timestamp lines",
      fulfill: "Add lyric",
      notePh: "Internal note...",
      testTelegram: "Send test alert",
      revokeAll: "Revoke all sessions",
      revoke: "Revoke",
      current: "Current",
      downloadNdjson: "Download NDJSON",
      downloadCsv: "Download CSV",
      downloadAll: "Download all tables",
      importLegacyTitle: "Import legacy KV data into D1",
      auditLog: "Admin Audit Log",
      confirmTypeCount: "To confirm, type the count:",
      confirmTypeDelete: "To confirm deleting everything, type DELETE:",
      topTracks: "Top Tracks",
      topArtists: "Top Artists",
      monthlyMinutes: "Monthly Listening Minutes",
      listeners: "Listeners",
      totalMinutes: "Total Minutes",
      totalPlays: "Total Plays",
      versions: "Versions",
      channels: "Channels",
      pendingResets: "Password Resets",
      resetQueueTitle: "Password Reset Requests",
      approveReset: "Approve & Mint Code",
      approveResetSendInbox: "Approve & DM in App",
      rejectReset: "Reject",
      generateResetCode: "Reset Code",
      resetCodeReady: "24h one-time reset code ready:",
      accountsDirectory: "Accounts",
      unreadReplies: "Unread Replies",
      activeBroadcasts: "Active Broadcasts",
      newBroadcast: "New Broadcast",
      broadcastTitlePh: "Message title...",
      broadcastBodyPh: "Message body shown inside the app...",
      targetPlatform: "Target platform",
      targetAll: "All users",
      targetAndroid: "Android only",
      targetDesktop: "Desktop only",
      targetHashPh: "Target user hash (optional)",
      maxVersionPh: "Max versionCode (0=all)",
      ctaLabelPh: "Button label (optional)",
      ctaUrlPh: "https:// link (optional)",
      pollTitle: "Quick Poll (optional, 2–4 options)",
      pollOptPh: "Option",
      allowReply: "Allow user replies",
      pinBroadcast: "Pin to top of app",
      activeLabel: "Active",
      inactiveLabel: "Paused",
      publish: "Publish Broadcast",
      viewReplies: "Replies",
      replyToUser: "Reply to User (in-app)",
      replyPh: "Your reply appears directly inside the user's app...",
      sendReply: "Send Reply",
      sentReply: "Reply sent",
      directMsg: "Direct Message to User",
      weeklyReports: "Weekly Listening Reports",
      reportsHistory: "Reports & Suggestions",
      crashesHistory: "Crashes",
      votesHistory: "Poll Votes",
      weeks: "weeks",
      minutes: "min",
      plays: "plays",
      anonUser: "Anonymous User",
      anonPrivacyNote: "Zero PII is stored. A short anonymous hash (#XXXXXX) links weekly reports, bug reports, suggestions, and replies from the same install.",
      sortRecent: "Most recent",
      sortMinutes: "Most minutes",
      sortReports: "Most reports",
      sortUnread: "Unread replies",
      perUserWeekly: "Per-user Anonymous Weekly Reports",
      markFixedWithReply: "Send & Mark Fixed",
      kindAnnouncement: "Announcement",
      kindUpdate: "Update",
      kindPoll: "Poll",
      kindTip: "Tip"
    }
  };

  const MONTHS = {
    jalali: {
      fa: ["فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"],
      en: ["Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar", "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand"]
    },
    gregorian: {
      fa: ["ژانویه", "فوریه", "مارس", "آوریل", "مه", "ژوئن", "ژوئیه", "اوت", "سپتامبر", "اکتبر", "نوامبر", "دسامبر"],
      en: ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]
    }
  };

  function t(key) {
    return (I18N[prefs.lang] && I18N[prefs.lang][key]) || I18N.en[key] || key;
  }

  function esc(v) {
    return String(v ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  }

  function fmtNum(n) {
    const num = Number(n) || 0;
    try {
      return new Intl.NumberFormat(prefs.lang === "fa" ? "fa-IR" : "en-US").format(num);
    } catch {
      return String(num);
    }
  }

  function fmtDate(ms) {
    const n = Number(ms);
    if (!n || n <= 0) return t("never");
    try {
      const locale = prefs.cal === "jalali"
        ? (prefs.lang === "fa" ? "fa-IR-u-ca-persian" : "en-GB-u-ca-persian")
        : (prefs.lang === "fa" ? "fa-IR" : "en-GB");
      return new Intl.DateTimeFormat(locale, {
        year: "numeric", month: "short", day: "numeric", hour: "2-digit", minute: "2-digit"
      }).format(new Date(n));
    } catch {
      return new Date(n).toISOString().slice(0, 16).replace("T", " ");
    }
  }

  function statusLabel(st) {
    const map = {
      new: "stNew", investigating: "stInvestigating", fixed: "stFixed", ignored: "stIgnored",
      regressed: "stRegressed", wontfix: "stWontfix", pending: "stPending", approved: "stApproved",
      rejected: "stRejected", open: "stOpen", fulfilled: "stFulfilled", live: "stLive", hidden: "stHidden"
    };
    return map[st] ? t(map[st]) : st;
  }

  const ICONS = {
    logo: `<svg viewBox="0 0 108 108" fill="none"><rect width="108" height="108" rx="25" fill="#17120C"/><path class="wave-draw" d="M22,54 C27,54 27,43 32,43 C37,43 37,66 42,66 C47,66 47,32 53,32 C59,32 59,76 65,76 C71,76 71,44 76,44 C81,44 81,55 86,55" stroke="#F4B266" stroke-width="6" stroke-linecap="round" stroke-linejoin="round"/><path d="M47,44 C49,35 51,32 53,32 C56,32 57,40 58,49" stroke="#A8CFB5" stroke-width="6" stroke-linecap="round" stroke-linejoin="round"/></svg>`,
    home: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M3 10.5L12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z"/></svg>`,
    crash: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M12 9v4m0 4h.01M10.3 3.9L2.5 17.4A2 2 0 0 0 4.2 20h15.6a2 2 0 0 0 1.7-2.6L13.7 3.9a2 2 0 0 0-3.4 0z"/></svg>`,
    bug: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><rect x="8" y="6" width="8" height="12" rx="4"/><path d="M12 6V3m-4 5l-4-2m12 2l4-2M8 12H3m18 0h-5M8 16l-4 2m12-2l4 2"/></svg>`,
    idea: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18h6m-5 3h4M12 3a6 6 0 0 0-3.5 10.9c.7.6 1.5 1.5 1.5 2.6h4c0-1.1.8-2 1.5-2.6A6 6 0 0 0 12 3z"/></svg>`,
    server: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="6" rx="2"/><rect x="3" y="14" width="18" height="6" rx="2"/><path d="M7 7h.01M7 17h.01"/></svg>`,
    lyrics: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M4 6h10M4 11h10M4 16h6m7-9v9a2.5 2.5 0 1 1-2-2.45V7l5-2v4l-3 1"/></svg>`,
    wave: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12h3l2.5-7 3 14 2.5-10 2 5 2-2h3"/></svg>`,
    users: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0M16.5 11.5a3 3 0 1 0 0-6m2 14.5a5 5 0 0 0-3-4.6"/></svg>`,
    download: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v12m0 0l-4-4m4 4l4-4M4 18v1a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-1"/></svg>`,
    spark: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><circle cx="6" cy="6" r="2.5"/><circle cx="18" cy="6" r="2.5"/><circle cx="12" cy="18" r="2.5"/><path d="M8 7.5l3 8m5-8l-3 8M8.5 6h7"/></svg>`,
    bell: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9m-4.3 13a2 2 0 0 1-3.4 0"/></svg>`,
    shield: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3l8 3.5V12c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6.5L12 3z"/></svg>`,
    db: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><ellipse cx="12" cy="6" rx="8" ry="3"/><path d="M4 6v6c0 1.7 3.6 3 8 3s8-1.3 8-3V6M4 12v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6"/></svg>`,
    sun: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.9 4.9l1.4 1.4m11.4 11.4l1.4 1.4M2 12h2m16 0h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>`,
    moon: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z"/></svg>`,
    close: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>`,
    menu: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M4 7h16M4 12h16M4 17h16"/></svg>`,
    search: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><path d="M20 20l-4-4"/></svg>`,
    out: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M10 17l5-5-5-5m5 5H3m9-9h7a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-7"/></svg>`,
    megaphone: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M3 11l14-5v12L3 13v-2z"/><path d="M11 15l1 5H9l-1-5"/></svg>`,
    userHash: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="8" r="4"/><path d="M4 20c0-4 3.6-7 8-7s8 3 8 7"/></svg>`
  };

  function toast(msg, kind = "ok") {
    const root = document.getElementById("toast-root");
    const el = document.createElement("div");
    el.className = `toast ${kind}`;
    el.textContent = msg;
    root.appendChild(el);
    setTimeout(() => el.remove(), 3200);
  }

  async function api(path, opts = {}) {
    const headers = { ...(opts.headers || {}) };
    if (opts.body && !headers["content-type"]) headers["content-type"] = "application/json";
    if (opts.method && opts.method !== "GET" && state.csrf) {
      headers["x-lr-csrf"] = state.csrf;
    }
    const res = await fetch(path, {
      credentials: "same-origin",
      ...opts,
      headers,
      body: opts.body && typeof opts.body !== "string" ? JSON.stringify(opts.body) : opts.body
    });
    if (res.status === 401 && !path.includes("/login/")) {
      state.authenticated = false;
      render();
      throw new Error("unauthorized");
    }
    const ct = res.headers.get("content-type") || "";
    const data = ct.includes("application/json") ? await res.json() : await res.text();
    if (!res.ok) {
      throw new Error((data && data.error) || `HTTP ${res.status}`);
    }
    return data;
  }

  function openDrawer(title, html, onMount) {
    document.getElementById("drawer-title").textContent = title;
    const body = document.getElementById("drawer-body");
    body.innerHTML = html;
    document.getElementById("drawer-backdrop").classList.remove("hidden");
    const drawer = document.getElementById("drawer");
    drawer.classList.remove("hidden");
    drawer.setAttribute("aria-hidden", "false");
    if (onMount) onMount(body);
  }

  function closeDrawer() {
    document.getElementById("drawer-backdrop").classList.add("hidden");
    const drawer = document.getElementById("drawer");
    drawer.classList.add("hidden");
    drawer.setAttribute("aria-hidden", "true");
  }

  function confirmDialog({ title, message, requiredText = "", danger = false }) {
    return new Promise((resolve) => {
      const backdrop = document.getElementById("modal-backdrop");
      const modal = document.getElementById("modal");
      modal.innerHTML = `
        <h4>${esc(title)}</h4>
        <p class="muted mb-12">${esc(message)}</p>
        ${requiredText ? `<div class="mb-12"><div class="fs-12 mb-6">${esc(requiredText === "DELETE" ? t("confirmTypeDelete") : t("confirmTypeCount"))} <strong class="mono">${esc(requiredText)}</strong></div><input id="modal-confirm-input" class="input mono" autocomplete="off" /></div>` : ""}
        <div class="row justify-end mt-16">
          <button id="modal-cancel" class="btn">${esc(t("cancel"))}</button>
          <button id="modal-ok" class="btn ${danger ? "btn-danger" : "btn-primary"}" ${requiredText ? "disabled" : ""}>${esc(t("confirm"))}</button>
        </div>
      `;
      backdrop.classList.remove("hidden");
      const okBtn = modal.querySelector("#modal-ok");
      const cancelBtn = modal.querySelector("#modal-cancel");
      const inp = modal.querySelector("#modal-confirm-input");
      if (inp) {
        inp.focus();
        inp.addEventListener("input", () => {
          okBtn.disabled = inp.value.trim() !== String(requiredText);
        });
      }
      const done = (v) => { backdrop.classList.add("hidden"); resolve(v); };
      cancelBtn.onclick = () => done(false);
      okBtn.onclick = () => done(true);
    });
  }

  // ---- Pure SVG Charts ----
  function svgSparkline(points, height = 72) {
    if (!points || !points.length) return "";
    const w = 600;
    const max = Math.max(1, ...points.map((p) => p.count || 0));
    const step = w / Math.max(1, points.length - 1);
    const coords = points.map((p, i) => [i * step, height - 8 - ((p.count || 0) / max) * (height - 16)]);
    const line = coords.map((c, i) => `${i === 0 ? "M" : "L"}${c[0].toFixed(1)},${c[1].toFixed(1)}`).join(" ");
    const area = `${line} L${w},${height} L0,${height} Z`;
    return `<svg class="chart-svg" viewBox="0 0 ${w} ${height}" preserveAspectRatio="none">
      <defs><linearGradient id="spGrad" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" stop-color="var(--ember)" stop-opacity="0.32"/>
        <stop offset="100%" stop-color="var(--ember)" stop-opacity="0"/>
      </linearGradient></defs>
      <path d="${area}" fill="url(#spGrad)"/>
      <path d="${line}" fill="none" stroke="var(--ember)" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
    </svg>`;
  }

  function svgBarChart(labels, values, height = 190) {
    const w = 640;
    const max = Math.max(1, ...values);
    const padB = 28;
    const barGap = 8;
    const bw = (w - barGap * (values.length + 1)) / Math.max(1, values.length);
    const bars = values.map((v, i) => {
      const h = Math.max(2, (v / max) * (height - padB - 16));
      const x = barGap + i * (bw + barGap);
      const y = height - padB - h;
      const fill = v === max && v > 0 ? "var(--ember)" : "var(--sage)";
      return `<g>
        <rect x="${x.toFixed(1)}" y="${y.toFixed(1)}" width="${bw.toFixed(1)}" height="${h.toFixed(1)}" rx="5" fill="${fill}" opacity="${v === max && v > 0 ? 0.95 : 0.68}"/>
        <text x="${(x + bw / 2).toFixed(1)}" y="${height - 8}" text-anchor="middle" fill="var(--muted)" font-size="10">${esc(labels[i] || "")}</text>
      </g>`;
    }).join("");
    return `<svg class="chart-svg" viewBox="0 0 ${w} ${height}">${bars}</svg>`;
  }

  // ---- Simple LCS Diff ----
  function computeLineDiff(oldText, newText) {
    const a = String(oldText || "").split("\n");
    const b = String(newText || "").split("\n");
    const m = a.length, n = b.length;
    if (m * n > 90000) {
      return [...a.map((l) => ({ t: "-", s: l })), ...b.map((l) => ({ t: "+", s: l }))];
    }
    const dp = Array.from({ length: m + 1 }, () => new Uint16Array(n + 1));
    for (let i = m - 1; i >= 0; i--) {
      for (let j = n - 1; j >= 0; j--) {
        dp[i][j] = a[i] === b[j] ? dp[i + 1][j + 1] + 1 : Math.max(dp[i + 1][j], dp[i][j + 1]);
      }
    }
    const out = [];
    let i = 0, j = 0;
    while (i < m && j < n) {
      if (a[i] === b[j]) { out.push({ t: " ", s: a[i] }); i++; j++; }
      else if (dp[i + 1][j] >= dp[i][j + 1]) { out.push({ t: "-", s: a[i] }); i++; }
      else { out.push({ t: "+", s: b[j] }); j++; }
    }
    while (i < m) out.push({ t: "-", s: a[i++] });
    while (j < n) out.push({ t: "+", s: b[j++] });
    return out;
  }

  // ---- LRC Helpers ----
  const LRC_LINE_TS_RE = /\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]/g;
  function shiftLrc(text, deltaMs) {
    return String(text || "").replace(LRC_LINE_TS_RE, (_, min, sec, frac) => {
      const fStr = frac || "00";
      const msFrac = fStr.length === 1 ? Number(fStr) * 100 : fStr.length === 2 ? Number(fStr) * 10 : Number(fStr);
      const total = Math.max(0, Number(min) * 60000 + Number(sec) * 1000 + msFrac + deltaMs);
      const nm = Math.floor(total / 60000);
      const ns = Math.floor((total % 60000) / 1000);
      const nf = Math.floor((total % 1000) / 10);
      return `[${String(nm).padStart(2, "0")}:${String(ns).padStart(2, "0")}.${String(nf).padStart(2, "0")}]`;
    });
  }
  function sortLrc(text) {
    const lines = String(text || "").split("\n");
    const keyed = lines.map((line, idx) => {
      const m = /\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]/.exec(line);
      if (!m) return { line, key: Number.MAX_SAFE_INTEGER, idx };
      const f = m[3] || "00";
      const ms = Number(m[1]) * 60000 + Number(m[2]) * 1000 + (f.length === 2 ? Number(f) * 10 : Number(f));
      return { line, key: ms, idx };
    });
    keyed.sort((a, b) => (a.key - b.key) || (a.idx - b.idx));
    return keyed.map((k) => k.line).join("\n");
  }
  function validateLrc(text) {
    const bad = [];
    String(text || "").split("\n").forEach((line, i) => {
      if (!line.trim()) return;
      if (line.includes("[") && !/^\[\d{1,3}:[0-5]\d(?:[.:]\d{1,3})?\]/.test(line.trim()) && !/^\[(ar|ti|al|by|offset|length):/i.test(line.trim())) {
        bad.push(i + 1);
      }
    });
    return bad;
  }

  // ---- Navigation Items ----
  const NAV_GROUPS = [
    {
      label: "secMain",
      items: [
        { id: "overview", icon: "home", label: "navOverview" },
        { id: "crashes", icon: "crash", label: "navCrashes", badgeKey: "openCrashes" },
        { id: "reports", icon: "bug", label: "navReports", badgeKey: "newReports" },
        { id: "suggestions", icon: "idea", label: "navSuggestions", badgeKey: "newFeedback" },
        { id: "worker-errors", icon: "server", label: "navWorkerErrors", badgeKey: "workerErrors24h" }
      ]
    },
    {
      label: "secContent",
      items: [
        { id: "broadcasts", icon: "megaphone", label: "navBroadcasts", badgeKey: "unreadReplies", alertBadge: true },
        { id: "lyrics", icon: "lyrics", label: "navLyrics", badgeKey: "pendingLyrics" }
      ]
    },
    {
      label: "secInsights",
      items: [
        { id: "users", icon: "userHash", label: "navUsers" },
        { id: "listening", icon: "wave", label: "navListening" },
        { id: "installs", icon: "download", label: "navInstalls" },
        { id: "accounts", icon: "users", label: "navAccounts", badgeKey: "pendingResets", alertBadge: true },
        { id: "reco", icon: "spark", label: "navReco" }
      ]
    },
    {
      label: "secSystem",
      items: [
        { id: "settings", icon: "bell", label: "navSettings" },
        { id: "security", icon: "shield", label: "navSecurity" },
        { id: "backup", icon: "db", label: "navBackup" }
      ]
    }
  ];

  function renderSetup() {
    let step = 1;
    const root = document.getElementById("root");
    const draw = () => {
      if (step === 1) {
        root.innerHTML = `<div class="center-stage"><div class="auth-card">
          <div class="brand-wave">${ICONS.logo}<div><div class="brand-title">LogaRhythm</div><div class="brand-sub">${esc(t("brandSub"))}</div></div></div>
          <h2 class="auth-h2">${esc(t("setupLangTitle"))}</h2>
          <div class="choice-grid">
            <div class="choice-card ${prefs.lang === "fa" ? "selected" : ""}" data-lang="fa"><strong>${esc(t("faName"))}</strong><span>${esc(t("faSub"))}</span></div>
            <div class="choice-card ${prefs.lang === "en" ? "selected" : ""}" data-lang="en"><strong>${esc(t("enName"))}</strong><span>${esc(t("enSub"))}</span></div>
          </div>
          <button id="setup-next" class="btn btn-primary w-full">${esc(t("setupContinue"))}</button>
        </div></div>`;
        root.querySelectorAll("[data-lang]").forEach((el) => {
          el.onclick = () => { prefs.lang = el.dataset.lang; applyDocAttrs(); draw(); };
        });
        root.querySelector("#setup-next").onclick = () => { step = 2; draw(); };
      } else {
        root.innerHTML = `<div class="center-stage"><div class="auth-card">
          <div class="brand-wave">${ICONS.logo}<div><div class="brand-title">LogaRhythm</div><div class="brand-sub">${esc(t("brandSub"))}</div></div></div>
          <h2 class="auth-h2">${esc(t("setupCalTitle"))}</h2>
          <div class="choice-grid">
            <div class="choice-card ${prefs.cal === "jalali" ? "selected" : ""}" data-cal="jalali"><strong>${esc(t("jalaliName"))}</strong><span>${esc(t("jalaliSub"))}</span></div>
            <div class="choice-card ${prefs.cal === "gregorian" ? "selected" : ""}" data-cal="gregorian"><strong>${esc(t("gregName"))}</strong><span>${esc(t("gregSub"))}</span></div>
          </div>
          <div class="row">
            <button id="setup-back" class="btn">${esc(t("back"))}</button>
            <button id="setup-done" class="btn btn-primary flex-1">${esc(t("setupStart"))}</button>
          </div>
        </div></div>`;
        root.querySelectorAll("[data-cal]").forEach((el) => {
          el.onclick = () => { prefs.cal = el.dataset.cal; draw(); };
        });
        root.querySelector("#setup-back").onclick = () => { step = 1; draw(); };
        root.querySelector("#setup-done").onclick = () => { prefs.setupDone = true; savePrefs(); render(); };
      }
    };
    draw();
  }

  function renderLogin() {
    const root = document.getElementById("root");
    const isStep2 = Boolean(state.challengeId);
    root.innerHTML = `<div class="center-stage"><div class="auth-card">
      <div class="brand-wave">${ICONS.logo}<div><div class="brand-title">LogaRhythm</div><div class="brand-sub">${esc(t("brandSub"))}</div></div></div>
      ${!isStep2 ? `
        <h2 class="auth-h2">${esc(t("loginTitle"))}</h2>
        <p class="muted auth-p">${esc(t("loginDesc"))}</p>
        <form id="login-start-form">
          <input id="token-input" class="input mono mb-12" type="password" placeholder="${esc(t("tokenPh"))}" autocomplete="current-password" required>
          <button id="login-start-btn" class="btn btn-primary w-full" type="submit">${esc(t("sendCode"))}</button>
          <div id="login-err" class="err-text"></div>
        </form>
      ` : `
        <h2 class="auth-h2">${esc(t("codeTitle"))}</h2>
        <p class="muted auth-p">${esc(state.challengeMethod === "recovery" ? t("codeDescRec") : t("codeDescTg"))}</p>
        <form id="login-verify-form">
          <input id="code-input" class="input mono otp-input" type="text" placeholder="${esc(t("codePh"))}" autocomplete="one-time-code" required>
          <label class="row remember-row">
            <input id="remember-chk" type="checkbox"> ${esc(t("rememberMe"))}
          </label>
          <div class="row">
            <button id="login-back" class="btn" type="button">${esc(t("back"))}</button>
            <button id="login-verify-btn" class="btn btn-primary flex-1" type="submit">${esc(t("verify"))}</button>
          </div>
          <div id="login-err" class="err-text"></div>
        </form>
      `}
      <div class="row justify-center mt-18 pt-14 border-top">
        <button id="lang-toggle-login" class="btn btn-sm">${prefs.lang === "fa" ? "English" : "فارسی"}</button>
        <button id="theme-toggle-login" class="btn btn-sm">${prefs.theme === "dark" ? (prefs.lang === "fa" ? "روشن" : "Light") : (prefs.lang === "fa" ? "تیره" : "Dark")}</button>
      </div>
    </div></div>`;

    root.querySelector("#lang-toggle-login").onclick = () => {
      prefs.lang = prefs.lang === "fa" ? "en" : "fa"; savePrefs(); renderLogin();
    };
    root.querySelector("#theme-toggle-login").onclick = () => {
      prefs.theme = prefs.theme === "dark" ? "light" : "dark"; savePrefs(); renderLogin();
    };

    if (!isStep2) {
      root.querySelector("#login-start-form").onsubmit = async (e) => {
        e.preventDefault();
        const err = root.querySelector("#login-err");
        const btn = root.querySelector("#login-start-btn");
        err.textContent = "";
        btn.disabled = true;
        try {
          const res = await api("/admin/api/login/start", {
            method: "POST",
            body: { token: root.querySelector("#token-input").value.trim() }
          });
          state.challengeId = res.challengeId;
          state.challengeMethod = res.method || "telegram";
          renderLogin();
        } catch (ex) {
          err.textContent = ex.message;
          btn.disabled = false;
        }
      };
    } else {
      root.querySelector("#login-back").onclick = () => { state.challengeId = ""; renderLogin(); };
      root.querySelector("#login-verify-form").onsubmit = async (e) => {
        e.preventDefault();
        const err = root.querySelector("#login-err");
        const btn = root.querySelector("#login-verify-btn");
        err.textContent = "";
        btn.disabled = true;
        try {
          const res = await api("/admin/api/login/verify", {
            method: "POST",
            body: {
              challengeId: state.challengeId,
              code: root.querySelector("#code-input").value.trim(),
              remember: root.querySelector("#remember-chk").checked
            }
          });
          state.challengeId = "";
          state.authenticated = true;
          state.csrf = res.csrf || "";
          state.settings = res.settings || {};
          state.sessionInfo = res.sessionInfo || null;
          render();
        } catch (ex) {
          err.textContent = ex.message;
          btn.disabled = false;
        }
      };
    }
  }

  function renderShell() {
    const counts = state.overview?.counts || {};
    const navHtml = NAV_GROUPS.map((g) => `
      <div class="nav-section">${esc(t(g.label))}</div>
      ${g.items.map((it) => {
        const b = it.badgeKey ? Number(counts[it.badgeKey] || 0) : 0;
        return `<a class="nav-item ${state.route === it.id ? "active" : ""}" data-nav="${it.id}">
          ${ICONS[it.icon]}<span>${esc(t(it.label))}</span>
          ${b > 0 ? `<span class="nav-badge ${it.alertBadge ? "nav-badge-alert" : ""}">${fmtNum(b)}</span>` : ""}
        </a>`;
      }).join("")}
    `).join("");

    document.getElementById("root").innerHTML = `<div class="shell">
      <aside class="sidebar" id="sidebar">
        <div class="nav-brand">${ICONS.logo}<div class="t">LogaRhythm</div></div>
        ${navHtml}
      </aside>
      <div class="main">
        <header class="topbar">
          <div class="topbar-left">
            <button class="icon-btn menu-toggle" id="menu-btn">${ICONS.menu}</button>
            <button class="search-trigger" id="cmd-btn">${ICONS.search}<span>${esc(t("searchPh"))}</span><kbd>Ctrl+K</kbd></button>
          </div>
          <div class="topbar-right">
            <button class="btn btn-sm" id="cal-btn">${prefs.cal === "jalali" ? "شمسی" : "Gregorian"}</button>
            <button class="btn btn-sm" id="lang-btn">${prefs.lang === "fa" ? "EN" : "فا"}</button>
            <button class="icon-btn" id="theme-btn">${prefs.theme === "dark" ? ICONS.sun : ICONS.moon}</button>
            <button class="icon-btn" id="logout-btn" title="${esc(t("logout"))}">${ICONS.out}</button>
          </div>
        </header>
        <main class="content" id="page-content"></main>
      </div>
    </div>`;

    document.querySelectorAll("[data-nav]").forEach((el) => {
      el.onclick = () => navigate(el.dataset.nav);
    });
    document.getElementById("menu-btn").onclick = () => document.getElementById("sidebar").classList.toggle("open");
    document.getElementById("cmd-btn").onclick = openCmdPalette;
    document.getElementById("cal-btn").onclick = () => {
      prefs.cal = prefs.cal === "jalali" ? "gregorian" : "jalali"; savePrefs(); renderPage();
      document.getElementById("cal-btn").textContent = prefs.cal === "jalali" ? "شمسی" : "Gregorian";
    };
    document.getElementById("lang-btn").onclick = () => {
      prefs.lang = prefs.lang === "fa" ? "en" : "fa"; savePrefs(); renderShell();
    };
    document.getElementById("theme-btn").onclick = () => {
      prefs.theme = prefs.theme === "dark" ? "light" : "dark"; savePrefs();
      document.getElementById("theme-btn").innerHTML = prefs.theme === "dark" ? ICONS.sun : ICONS.moon;
    };
    document.getElementById("logout-btn").onclick = async () => {
      try { await api("/admin/api/logout", { method: "POST" }); } catch { /* ignore */ }
      state.authenticated = false;
      state.csrf = "";
      render();
    };

    renderPage();
  }

  function navigate(route) {
    state.route = route;
    location.hash = `#/${route}`;
    const sb = document.getElementById("sidebar");
    if (sb) sb.classList.remove("open");
    document.querySelectorAll("[data-nav]").forEach((el) => {
      el.classList.toggle("active", el.dataset.nav === route);
    });
    renderPage();
  }

  function openCmdPalette() {
    const backdrop = document.getElementById("cmd-backdrop");
    const input = document.getElementById("cmd-input");
    const list = document.getElementById("cmd-list");
    const allItems = NAV_GROUPS.flatMap((g) => g.items);
    const drawList = (q) => {
      const f = allItems.filter((it) => t(it.label).toLowerCase().includes(q.toLowerCase()) || it.id.includes(q.toLowerCase()));
      list.innerHTML = f.map((it) => `<div class="cmd-item" data-jump="${it.id}">${ICONS[it.icon]}<span>${esc(t(it.label))}</span></div>`).join("");
      list.querySelectorAll("[data-jump]").forEach((el) => {
        el.onclick = () => { backdrop.classList.add("hidden"); navigate(el.dataset.jump); };
      });
    };
    input.placeholder = t("searchPh");
    input.value = "";
    drawList("");
    backdrop.classList.remove("hidden");
    input.focus();
    input.oninput = () => drawList(input.value);
    backdrop.onclick = (e) => { if (e.target === backdrop) backdrop.classList.add("hidden"); };
  }

  async function renderPage() {
    const box = document.getElementById("page-content");
    if (!box) return;
    box.innerHTML = `<div class="empty">...</div>`;
    try {
      switch (state.route) {
        case "overview": return await pageOverview(box);
        case "crashes": return await pageCrashes(box);
        case "reports": return await pageReports(box, "report");
        case "suggestions": return await pageReports(box, "feedback");
        case "worker-errors": return await pageWorkerErrors(box);
        case "broadcasts": return await pageBroadcasts(box);
        case "users": return await pageUsers(box);
        case "lyrics": return await pageLyrics(box);
        case "listening": return await pageListening(box);
        case "installs": return await pageInstalls(box);
        case "accounts": return await pageAccounts(box);
        case "reco": return await pageReco(box);
        case "settings": return await pageSettings(box);
        case "security": return await pageSecurity(box);
        case "backup": return await pageBackup(box);
        default: return await pageOverview(box);
      }
    } catch (ex) {
      if (ex.message !== "unauthorized") {
        box.innerHTML = `<div class="card"><div class="err-text">${esc(ex.message)}</div></div>`;
      }
    }
  }

  // ---- Pages ----
  async function pageOverview(box) {
    const data = await api("/admin/api/overview");
    state.overview = data;
    const s = data.installs || {};
    const c = data.counts || {};
    const h = data.health || {};
    box.innerHTML = `
      <div class="page-head">
        <div><h1 class="page-title">${esc(t("navOverview"))}</h1></div>
        <div class="row">
          <button class="btn btn-primary" id="ov-broadcast">${esc(t("newBroadcast"))}</button>
          <button class="btn" id="ov-refresh">${esc(t("refresh"))}</button>
        </div>
      </div>
      <div class="quick-actions">
        <button class="btn btn-sm" id="ov-go-ai">${esc(t("lyrAi"))}</button>
        <button class="btn btn-sm" id="ov-go-accounts">${esc(t("navAccounts"))}${c.pendingResets > 0 ? ` (${fmtNum(c.pendingResets)})` : ""}</button>
        <button class="btn btn-sm" id="ov-go-users">${esc(t("navUsers"))}</button>
        <button class="btn btn-sm" id="ov-go-backup">${esc(t("navBackup"))}</button>
      </div>
      <div class="stats-grid">
        <div class="stat-card"><div class="stat-label">${esc(t("installs"))}</div><div class="stat-value ember">${fmtNum(s.installs)}</div>${s.kvUnmigrated > 0 ? `<div class="stat-meta">KV: +${fmtNum(s.kvUnmigrated)}</div>` : ""}</div>
        <div class="stat-card"><div class="stat-label">${esc(t("active24h"))}</div><div class="stat-value">${fmtNum(s.active24h)}</div></div>
        <div class="stat-card"><div class="stat-label">${esc(t("active7d"))}</div><div class="stat-value">${fmtNum(s.active7d)}</div></div>
        <div class="stat-card"><div class="stat-label">${esc(t("active30d"))}</div><div class="stat-value sage">${fmtNum(s.active30d)}</div></div>
      </div>
      <div class="stats-grid">
        <div class="stat-card pointer" data-go="broadcasts"><div class="stat-label">${esc(t("unreadReplies"))}</div><div class="stat-value ${c.unreadReplies > 0 ? "danger" : "sage"}">${fmtNum(c.unreadReplies)}</div><div class="stat-meta">${esc(t("activeBroadcasts"))}: ${fmtNum(c.activeBroadcasts)}</div></div>
        <div class="stat-card pointer" data-go="crashes"><div class="stat-label">${esc(t("openCrashes"))}</div><div class="stat-value ${c.regressedCrashes > 0 ? "danger" : ""}">${fmtNum(c.openCrashes)}</div><div class="stat-meta">${esc(t("regressed"))}: ${fmtNum(c.regressedCrashes)}</div></div>
        <div class="stat-card pointer" data-go="reports"><div class="stat-label">${esc(t("newReports"))}</div><div class="stat-value">${fmtNum(c.newReports)}</div><div class="stat-meta">${esc(t("newFeedback"))}: ${fmtNum(c.newFeedback)}</div></div>
        <div class="stat-card pointer" data-go="lyrics"><div class="stat-label">${esc(t("pendingLyrics"))}</div><div class="stat-value ember">${fmtNum(c.pendingLyrics)}</div><div class="stat-meta">${esc(t("openRequests"))}: ${fmtNum(c.openRequests)}</div></div>
      </div>
      <div class="two-col">
        <div class="card">
          <div class="row-between mb-10"><strong>${esc(t("newInstalls30d"))}</strong></div>
          ${svgSparkline(data.sparkline, 110)}
        </div>
        <div class="card">
          <strong class="block mb-10">${esc(t("dbHealth"))}</strong>
          <div class="switch-row"><span class="muted">${esc(t("totalRows"))}</span><strong class="num">${fmtNum(h.totalRows)}</strong></div>
          <div class="switch-row"><span class="muted">${esc(t("lastCron"))}</span><span class="num">${esc(fmtDate(h.lastCronMs))}</span></div>
          <div class="switch-row"><span class="muted">${esc(t("lastBackup"))}</span><span class="num">${esc(fmtDate(h.lastBackupMs))}</span></div>
          <div class="switch-row"><span class="muted">Telegram</span><span class="pill ${h.telegramConfigured ? "sage" : "danger"}">${h.telegramConfigured ? "ON" : "OFF"}</span></div>
        </div>
      </div>
    `;
    box.querySelector("#ov-refresh").onclick = () => renderPage();
    const ovB = box.querySelector("#ov-broadcast");
    if (ovB) ovB.onclick = () => navigate("broadcasts");
    const ovAi = box.querySelector("#ov-go-ai");
    if (ovAi) ovAi.onclick = () => { state.lyricsTab = "ai"; navigate("lyrics"); };
    const ovAc = box.querySelector("#ov-go-accounts");
    if (ovAc) ovAc.onclick = () => navigate("accounts");
    const ovUs = box.querySelector("#ov-go-users");
    if (ovUs) ovUs.onclick = () => navigate("users");
    const ovBk = box.querySelector("#ov-go-backup");
    if (ovBk) ovBk.onclick = () => navigate("backup");
    box.querySelectorAll("[data-go]").forEach((el) => { el.onclick = () => navigate(el.dataset.go); });
  }

  async function pageCrashes(box) {
    let status = "all", q = "";
    const draw = async () => {
      const res = await api(`/admin/api/crashes?status=${encodeURIComponent(status)}&q=${encodeURIComponent(q)}&limit=60`);
      const items = res.items || [];
      box.innerHTML = `
        <div class="page-head">
          <div><h1 class="page-title">${esc(t("navCrashes"))}</h1><p class="page-sub">${fmtNum(res.total)}</p></div>
          <div class="row">
            <button class="btn btn-sm" id="cr-del-fixed">${esc(t("deleteFixed"))}</button>
            <button class="btn btn-sm" id="cr-del-ign">${esc(t("deleteIgnored"))}</button>
            <button class="btn btn-sm btn-danger" id="cr-del-all">${esc(t("deleteAll"))}</button>
          </div>
        </div>
        <div class="toolbar">
          <input id="cr-q" class="input" placeholder="${esc(t("searchPh"))}" value="${esc(q)}">
          <select id="cr-st" class="select">
            <option value="all" ${status === "all" ? "selected" : ""}>${esc(t("all"))}</option>
            ${["new", "regressed", "investigating", "fixed", "ignored"].map((s) => `<option value="${s}" ${status === s ? "selected" : ""}>${esc(statusLabel(s))}</option>`).join("")}
          </select>
        </div>
        ${items.length ? items.map((c) => `
          <div class="crash-card" data-fp="${esc(c.fingerprint)}">
            <div class="row-between">
              <div class="row">
                <span class="pill ${esc(c.status)}">${esc(statusLabel(c.status))}</span>
                <span class="crash-ex">${esc(c.exception_type || "Exception")}</span>
              </div>
              <div class="row">
                <span class="pill">×${fmtNum(c.count)}</span>
                <span class="pill">${fmtNum(c.install_count)} dev</span>
                <span class="muted fs-12">v${esc(c.first_version)} → v${esc(c.last_version)}</span>
              </div>
            </div>
            <div class="crash-frame">${esc(c.top_frame)}</div>
            ${c.message ? `<div class="crash-msg">${esc(c.message)}</div>` : ""}
          </div>
        `).join("") : `<div class="card empty">${esc(t("empty"))}</div>`}
      `;
      box.querySelector("#cr-q").onchange = (e) => { q = e.target.value.trim(); draw(); };
      box.querySelector("#cr-st").onchange = (e) => { status = e.target.value; draw(); };
      box.querySelector("#cr-del-fixed").onclick = async () => {
        if (!(await confirmDialog({ title: t("deleteFixed"), message: t("deleteFixed") + "?", danger: true }))) return;
        const r = await api("/admin/api/crashes/bulk-delete", { method: "POST", body: { scope: "fixed" } });
        toast(`${t("deleted")}: ${r.deleted}`); draw();
      };
      box.querySelector("#cr-del-ign").onclick = async () => {
        if (!(await confirmDialog({ title: t("deleteIgnored"), message: t("deleteIgnored") + "?", danger: true }))) return;
        const r = await api("/admin/api/crashes/bulk-delete", { method: "POST", body: { scope: "ignored" } });
        toast(`${t("deleted")}: ${r.deleted}`); draw();
      };
      box.querySelector("#cr-del-all").onclick = async () => {
        if (!(await confirmDialog({ title: t("deleteAll"), message: t("confirmTypeDelete"), requiredText: "DELETE", danger: true }))) return;
        const r = await api("/admin/api/crashes/bulk-delete", { method: "POST", body: { scope: "all" } });
        toast(`${t("deleted")}: ${r.deleted}`); draw();
      };
      box.querySelectorAll("[data-fp]").forEach((el) => {
        el.onclick = async () => {
          const d = await api(`/admin/api/crashes/${encodeURIComponent(el.dataset.fp)}`);
          const samp = d.sample || {};
          openDrawer(d.exception_type || d.fingerprint, `
            <div class="row mb-12">
              <span class="pill ${esc(d.status)}">${esc(statusLabel(d.status))}</span>
              <span class="pill">×${fmtNum(d.count)}</span>
              <span class="pill">${fmtNum(d.install_count)} devices</span>
              <span class="muted">${esc(fmtDate(d.last_seen_ms))}</span>
            </div>
            <div class="row mb-12">
              <select id="dr-st" class="select select-sm">
                ${["new", "investigating", "fixed", "ignored", "regressed"].map((s) => `<option value="${s}" ${d.status === s ? "selected" : ""}>${esc(statusLabel(s))}</option>`).join("")}
              </select>
              <button class="btn btn-primary" id="dr-save">${esc(t("save"))}</button>
              <button class="btn btn-danger" id="dr-del">${esc(t("delete"))}</button>
            </div>
            <textarea id="dr-note" class="textarea note-sm mb-12" placeholder="${esc(t("notePh"))}">${esc(d.note || "")}</textarea>
            <div class="row-between"><strong>Stack trace</strong><button class="btn btn-sm" id="dr-copy">${esc(t("copy"))}</button></div>
            <pre class="log" id="dr-stack">${esc(samp.stackTrace || "")}</pre>
            ${samp.recentLogs ? `<strong class="block mt-12">Recent logs</strong><pre class="log">${esc(samp.recentLogs)}</pre>` : ""}
          `, (body) => {
            body.querySelector("#dr-copy").onclick = () => {
              navigator.clipboard.writeText(samp.stackTrace || ""); toast(t("copied"));
            };
            body.querySelector("#dr-save").onclick = async () => {
              await api(`/admin/api/crashes/${encodeURIComponent(d.fingerprint)}`, {
                method: "PATCH",
                body: { status: body.querySelector("#dr-st").value, note: body.querySelector("#dr-note").value }
              });
              toast(t("saved")); closeDrawer(); draw();
            };
            body.querySelector("#dr-del").onclick = async () => {
              await api(`/admin/api/crashes/${encodeURIComponent(d.fingerprint)}`, { method: "DELETE" });
              toast(t("deleted")); closeDrawer(); draw();
            };
          });
        };
      });
    };
    await draw();
  }

  async function pageReports(box, kind) {
    let status = "all", q = "";
    const draw = async () => {
      const res = await api(`/admin/api/reports?kind=${kind}&status=${encodeURIComponent(status)}&q=${encodeURIComponent(q)}&limit=60`);
      const items = res.items || [];
      box.innerHTML = `
        <div class="page-head">
          <div><h1 class="page-title">${esc(t(kind === "report" ? "navReports" : "navSuggestions"))}</h1><p class="page-sub">${fmtNum(res.total)}</p></div>
          <div class="row">
            <button class="btn btn-sm" id="rp-del-fixed">${esc(t("deleteFixed"))}</button>
            <button class="btn btn-sm btn-danger" id="rp-del-all">${esc(t("deleteAll"))}</button>
          </div>
        </div>
        <div class="toolbar">
          <input id="rp-q" class="input" placeholder="${esc(t("searchPh"))}" value="${esc(q)}">
          <select id="rp-st" class="select">
            <option value="all" ${status === "all" ? "selected" : ""}>${esc(t("all"))}</option>
            ${["new", "investigating", "fixed", "wontfix"].map((s) => `<option value="${s}" ${status === s ? "selected" : ""}>${esc(statusLabel(s))}</option>`).join("")}
          </select>
        </div>
        <div class="card"><div class="table-wrap">${items.length ? `<table>
          <thead><tr><th>Status</th><th>User</th><th>Category</th><th>Version</th><th>Message</th><th>Replies</th><th>Date</th></tr></thead>
          <tbody>${items.map((r) => `<tr class="clickable" data-id="${r.id}">
            <td><span class="pill ${esc(r.status)}">${esc(statusLabel(r.status))}</span></td>
            <td>${r.anonHandle ? `<span class="handle-chip" data-user="${esc(r.install_hash)}">${esc(r.anonHandle)}</span>` : `<span class="muted">-</span>`}</td>
            <td>${esc(r.category)}</td>
            <td class="mono">v${esc(r.version)}</td>
            <td>${esc(String(r.body || "").slice(0, 75))}</td>
            <td class="num">${r.unread_reply_count > 0 ? `<span class="pill danger">${fmtNum(r.unread_reply_count)}</span>` : (r.reply_count > 0 ? `<span class="pill">${fmtNum(r.reply_count)}</span>` : `<span class="muted">-</span>`)}</td>
            <td class="num muted">${esc(fmtDate(r.created_ms))}</td>
          </tr>`).join("")}</tbody>
        </table>` : `<div class="empty">${esc(t("empty"))}</div>`}</div></div>
      `;
      box.querySelector("#rp-q").onchange = (e) => { q = e.target.value.trim(); draw(); };
      box.querySelector("#rp-st").onchange = (e) => { status = e.target.value; draw(); };
      box.querySelector("#rp-del-fixed").onclick = async () => {
        if (!(await confirmDialog({ title: t("deleteFixed"), message: t("deleteFixed") + "?", danger: true }))) return;
        const r = await api("/admin/api/reports/bulk-delete", { method: "POST", body: { scope: "fixed", kind } });
        toast(`${t("deleted")}: ${r.deleted}`); draw();
      };
      box.querySelector("#rp-del-all").onclick = async () => {
        if (!(await confirmDialog({ title: t("deleteAll"), message: t("confirmTypeDelete"), requiredText: "DELETE", danger: true }))) return;
        const r = await api("/admin/api/reports/bulk-delete", { method: "POST", body: { scope: "all", kind } });
        toast(`${t("deleted")}: ${r.deleted}`); draw();
      };
      box.querySelectorAll("[data-user]").forEach((chip) => {
        chip.onclick = (e) => { e.stopPropagation(); openUserTimelineDrawer(chip.dataset.user); };
      });
      box.querySelectorAll("[data-id]").forEach((tr) => {
        tr.onclick = async () => {
          const r = await api(`/admin/api/reports/${tr.dataset.id}`);
          const msgsHtml = (r.messages || []).length
            ? `<div class="thread-box" id="rp-thread">${r.messages.map((m) => `
                <div class="msg-bubble ${esc(m.sender)}">
                  <div>${esc(m.body)}</div>
                  <div class="msg-meta"><span>${m.sender === "admin" ? "Admin" : esc(r.anonHandle || "User")}</span><span>${esc(fmtDate(m.createdMs))}</span></div>
                </div>`).join("")}</div>`
            : `<div class="muted fs-12 mb-8">${esc(t("empty"))}</div>`;
          openDrawer(`${r.category} · #${r.id}`, `
            <div class="row mb-10">
              <span class="pill ${esc(r.status)}">${esc(statusLabel(r.status))}</span>
              ${r.anonHandle ? `<span class="handle-chip" id="rp-open-user">${esc(r.anonHandle)}</span>` : ""}
              <span class="pill">${esc(r.channel)} v${esc(r.version)}</span>
              ${r.device ? `<span class="pill">${esc(r.device)}</span>` : ""}
              ${r.contact ? `<span class="pill">${esc(r.contact)}</span>` : ""}
            </div>
            <div class="card pre-wrap">${esc(r.body)}</div>
            <div class="row mb-10">
              <select id="rp-dr-st" class="select select-sm">
                ${["new", "investigating", "fixed", "wontfix"].map((s) => `<option value="${s}" ${r.status === s ? "selected" : ""}>${esc(statusLabel(s))}</option>`).join("")}
              </select>
              <button class="btn btn-primary" id="rp-dr-save">${esc(t("save"))}</button>
              <button class="btn btn-danger" id="rp-dr-del">${esc(t("delete"))}</button>
            </div>
            <textarea id="rp-dr-note" class="textarea note-sm mb-12" placeholder="${esc(t("notePh"))}">${esc(r.note || "")}</textarea>
            ${r.install_hash ? `
              <div class="card">
                <strong class="block mb-8">${esc(t("replyToUser"))}</strong>
                ${msgsHtml}
                <textarea id="rp-reply-body" class="textarea note-sm mb-8" placeholder="${esc(t("replyPh"))}"></textarea>
                <div class="row justify-end">
                  <button class="btn btn-sm btn-sage" id="rp-reply-fix">${esc(t("markFixedWithReply"))}</button>
                  <button class="btn btn-sm btn-primary" id="rp-reply-send">${esc(t("sendReply"))}</button>
                </div>
              </div>
            ` : ""}
            ${r.device_snapshot ? `<strong class="block mt-12">Device snapshot</strong><pre class="log">${esc(r.device_snapshot)}</pre>` : ""}
            ${r.recent_logs ? `<strong class="block mt-12">Logs</strong><pre class="log">${esc(r.recent_logs)}</pre>` : ""}
          `, (body) => {
            const openU = body.querySelector("#rp-open-user");
            if (openU) openU.onclick = () => openUserTimelineDrawer(r.install_hash);
            body.querySelector("#rp-dr-save").onclick = async () => {
              await api(`/admin/api/reports/${r.id}`, {
                method: "PATCH",
                body: { status: body.querySelector("#rp-dr-st").value, note: body.querySelector("#rp-dr-note").value }
              });
              toast(t("saved")); closeDrawer(); draw();
            };
            body.querySelector("#rp-dr-del").onclick = async () => {
              await api(`/admin/api/reports/${r.id}`, { method: "DELETE" });
              toast(t("deleted")); closeDrawer(); draw();
            };
            const sendAdminReply = async (markStatus) => {
              const ta = body.querySelector("#rp-reply-body");
              const text = (ta?.value || "").trim();
              if (!text) return;
              await api("/admin/api/messages/reply", {
                method: "POST",
                body: { threadType: r.kind, threadId: String(r.id), installHash: r.install_hash, body: text, markStatus }
              });
              toast(t("sentReply"));
              closeDrawer();
              draw();
            };
            const rSend = body.querySelector("#rp-reply-send");
            if (rSend) rSend.onclick = () => sendAdminReply(undefined);
            const rFix = body.querySelector("#rp-reply-fix");
            if (rFix) rFix.onclick = () => sendAdminReply("fixed");
          });
        };
      });
    };
    await draw();
  }

  async function pageWorkerErrors(box) {
    const res = await api("/admin/api/worker-errors?limit=100");
    const items = res.items || [];
    box.innerHTML = `
      <div class="page-head">
        <div><h1 class="page-title">${esc(t("navWorkerErrors"))}</h1><p class="page-sub">${fmtNum(res.total)}</p></div>
        <button class="btn btn-danger btn-sm" id="we-clear">${esc(t("deleteAll"))}</button>
      </div>
      <div class="card"><div class="table-wrap">${items.length ? `<table>
        <thead><tr><th>Status</th><th>Route</th><th>Message</th><th>Date</th></tr></thead>
        <tbody>${items.map((e) => `<tr class="clickable" data-idx="${e.id}">
          <td><span class="pill danger">${e.status}</span></td>
          <td class="mono">${esc(e.method)} ${esc(e.route)}</td>
          <td>${esc(String(e.message || "").slice(0, 80))}</td>
          <td class="num muted">${esc(fmtDate(e.created_ms))}</td>
        </tr>`).join("")}</tbody>
      </table>` : `<div class="empty">${esc(t("empty"))}</div>`}</div></div>
    `;
    box.querySelector("#we-clear").onclick = async () => {
      if (!(await confirmDialog({ title: t("deleteAll"), message: t("confirmTypeDelete"), requiredText: "DELETE", danger: true }))) return;
      await api("/admin/api/worker-errors", { method: "DELETE" });
      toast(t("deleted")); renderPage();
    };
    box.querySelectorAll("[data-idx]").forEach((tr) => {
      const e = items.find((x) => String(x.id) === tr.dataset.idx);
      tr.onclick = () => openDrawer(`${e.method} ${e.route}`, `<pre class="log">${esc(e.message)}\n\n${esc(e.stack || "")}</pre>`);
    });
  }

  // ---- Lyrics Studio ----
  function parseLrcPreviewLines(text) {
    const out = [];
    const lines = String(text || "").split("\n");
    const tsRe = /\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\]/;
    for (let i = 0; i < lines.length; i++) {
      const m = tsRe.exec(lines[i]);
      if (!m) continue;
      const mins = Number(m[1]) || 0;
      const secs = Number(m[2]) || 0;
      const fracRaw = m[3] || "0";
      const frac = Number(fracRaw) / Math.pow(10, fracRaw.length);
      const timeSec = mins * 60 + secs + frac;
      const lyric = lines[i].replace(/\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]/g, "").trim();
      out.push({ timeSec, text: lyric || "♪", lineIndex: i });
    }
    return out;
  }

  function formatStamp(sec) {
    const s = Math.max(0, Number(sec) || 0);
    const mins = Math.floor(s / 60);
    const secs = Math.floor(s % 60);
    const cs = Math.floor((s - Math.floor(s)) * 100);
    return `[${String(mins).padStart(2, "0")}:${String(secs).padStart(2, "0")}.${String(cs).padStart(2, "0")}]`;
  }

  function mountLrcEditor(container, initialText) {
    const gutter = container.querySelector(".lrc-gutter");
    const ta = container.querySelector(".lrc-textarea");
    const warn = container.querySelector(".lrc-warn");
    const audio = container.querySelector(".lrc-player-audio");
    const fileInput = container.querySelector(".lrc-local-file");
    const labelEl = container.querySelector(".lrc-player-label");
    const stampBtn = container.querySelector("[data-stamp]");
    const preview = container.querySelector(".lrc-sync-preview");
    let objectUrl = "";
    let parsedLines = [];
    let activeIdx = -1;

    const renderSyncPreview = () => {
      if (!preview) return;
      parsedLines = parseLrcPreviewLines(ta.value);
      activeIdx = -1;
      if (!parsedLines.length) {
        preview.innerHTML = `<div class="muted fs-12">خط زمان‌بندی‌شده ([mm:ss.xx]) برای پیش‌نمایش همگام وجود ندارد.</div>`;
        return;
      }
      preview.innerHTML = parsedLines.map((ln, idx) =>
        `<div class="lrc-sync-line" data-idx="${idx}" data-sec="${ln.timeSec.toFixed(2)}"><span class="lrc-ts">${formatStamp(ln.timeSec)}</span> <span dir="auto">${esc(ln.text)}</span></div>`
      ).join("");
      preview.querySelectorAll(".lrc-sync-line").forEach((el) => {
        el.onclick = () => {
          if (!audio || !audio.src) return;
          audio.currentTime = Number(el.dataset.sec) || 0;
          audio.play().catch(() => {});
        };
      });
    };

    const syncGutter = () => {
      const lines = ta.value.split("\n").length;
      gutter.textContent = Array.from({ length: Math.max(1, lines) }, (_, i) => i + 1).join("\n");
      const bad = validateLrc(ta.value);
      warn.textContent = bad.length ? `${t("invalidLrc")}: ${bad.join(", ")}` : "";
      renderSyncPreview();
    };

    ta.setAudioSource = (url, label) => {
      if (!audio) return;
      if (objectUrl && url !== objectUrl) {
        URL.revokeObjectURL(objectUrl);
        objectUrl = "";
      }
      audio.src = url || "";
      if (labelEl) labelEl.textContent = label || (url ? "آماده پخش" : "پلیر لوکال آماده است");
    };

    if (fileInput) {
      fileInput.addEventListener("change", () => {
        const f = fileInput.files?.[0];
        if (!f || !audio) return;
        if (objectUrl) URL.revokeObjectURL(objectUrl);
        objectUrl = URL.createObjectURL(f);
        audio.src = objectUrl;
        if (labelEl) labelEl.textContent = f.name;
      });
    }

    if (audio && preview) {
      audio.addEventListener("timeupdate", () => {
        if (!parsedLines.length) return;
        const tNow = (audio.currentTime || 0) + 0.05;
        let match = -1;
        for (let i = 0; i < parsedLines.length; i++) {
          if (parsedLines[i].timeSec <= tNow) match = i;
          else break;
        }
        if (match === activeIdx) return;
        const prevEl = preview.querySelector(".lrc-sync-line.active");
        if (prevEl) prevEl.classList.remove("active");
        activeIdx = match;
        if (match >= 0) {
          const curEl = preview.querySelector(`.lrc-sync-line[data-idx="${match}"]`);
          if (curEl) {
            curEl.classList.add("active");
            curEl.scrollIntoView({ block: "nearest", behavior: "smooth" });
          }
        }
      });
    }

    if (stampBtn && audio) {
      stampBtn.onclick = () => {
        const stamp = formatStamp(audio.currentTime || 0);
        const val = ta.value;
        const pos = ta.selectionStart || 0;
        const lineStart = val.lastIndexOf("\n", Math.max(0, pos - 1)) + 1;
        const lineEndRaw = val.indexOf("\n", pos);
        const lineEnd = lineEndRaw === -1 ? val.length : lineEndRaw;
        const line = val.slice(lineStart, lineEnd);
        const replaced = /^\s*\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]\s*/.test(line)
          ? line.replace(/^\s*\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]\s*/, `${stamp} `)
          : `${stamp} ${line}`;
        ta.value = val.slice(0, lineStart) + replaced + val.slice(lineEnd);
        const nextLinePos = lineStart + replaced.length + 1;
        ta.focus();
        ta.setSelectionRange(Math.min(nextLinePos, ta.value.length), Math.min(nextLinePos, ta.value.length));
        syncGutter();
      };
    }

    ta.value = initialText || "";
    syncGutter();
    ta.addEventListener("input", syncGutter);
    ta.addEventListener("scroll", () => { gutter.scrollTop = ta.scrollTop; });
    container.querySelectorAll("[data-shift]").forEach((b) => {
      b.onclick = () => { ta.value = shiftLrc(ta.value, Number(b.dataset.shift)); syncGutter(); };
    });
    container.querySelector("[data-sort]").onclick = () => { ta.value = sortLrc(ta.value); syncGutter(); };
    return ta;
  }

  function lrcEditorMarkup(prefix = "") {
    return `
      <div class="lrc-player-bar mb-8">
        <div class="row-between gap-6 mb-6">
          <div class="row gap-6">
            <label class="btn btn-sm lrc-file-btn">انتخاب فایل صوتی لوکال<input type="file" accept="audio/*" class="lrc-local-file"></label>
            <button type="button" class="btn btn-sm" data-stamp="1">ثبت زمان روی خط فعلی</button>
          </div>
          <span class="lrc-player-label muted fs-12 truncate">پلیر لوکال آماده است</span>
        </div>
        <audio class="lrc-player-audio ai-audio" controls preload="metadata"></audio>
      </div>
      <div class="row mb-8">
        <button type="button" class="btn btn-sm mono" data-shift="-500">${esc(t("shiftMinus500"))}</button>
        <button type="button" class="btn btn-sm mono" data-shift="-100">${esc(t("shiftMinus100"))}</button>
        <button type="button" class="btn btn-sm mono" data-shift="100">${esc(t("shiftPlus100"))}</button>
        <button type="button" class="btn btn-sm mono" data-shift="500">${esc(t("shiftPlus500"))}</button>
        <button type="button" class="btn btn-sm" data-sort="1">${esc(t("sortByTime"))}</button>
      </div>
      <div class="lrc-editor-wrap" id="${prefix}ed">
        <div class="lrc-gutter">1</div>
        <textarea class="lrc-textarea" spellcheck="false" dir="auto"></textarea>
      </div>
      <div class="lrc-warn err-text"></div>
      <div class="lrc-sync-preview mt-8"></div>
    `;
  }

  function openLyricComposer(initial = {}, onSaved) {
    openDrawer(initial.track_key ? `${initial.artist ? initial.artist + " — " : ""}${initial.title}` : t("addLyric"), `
      <div class="grid-2 mb-10">
        <input id="lc-title" class="input" placeholder="Title" value="${esc(initial.title || "")}">
        <input id="lc-artist" class="input" placeholder="Artist" value="${esc(initial.artist || "")}">
      </div>
      <div class="grid-2 mb-10">
        <input id="lc-album" class="input" placeholder="Album" value="${esc(initial.album || "")}">
        <label class="row fs-12"><input id="lc-locked" type="checkbox" ${initial.locked !== 0 ? "checked" : ""}> ${esc(t("locked"))}</label>
      </div>
      <div id="lc-editor-box">${lrcEditorMarkup("lc-")}</div>
      <div class="row mt-12 justify-end">
        ${initial.track_key ? `<button class="btn" id="lc-ai-refine">${esc(t("generateWithAi"))}</button><button class="btn" id="lc-toggle-vis">${esc(initial.status === "hidden" ? t("stLive") : t("stHidden"))}</button><button class="btn btn-danger" id="lc-del">${esc(t("delete"))}</button>` : ""}
        <button class="btn btn-primary" id="lc-save">${esc(t("save"))}</button>
      </div>
    `, (body) => {
      const ta = mountLrcEditor(body.querySelector("#lc-editor-box"), initial.lrc_content || "");
      body.querySelector("#lc-save").onclick = async () => {
        const payload = {
          title: body.querySelector("#lc-title").value.trim(),
          artist: body.querySelector("#lc-artist").value.trim(),
          album: body.querySelector("#lc-album").value.trim(),
          locked: body.querySelector("#lc-locked").checked,
          lrcContent: ta.value
        };
        if (initial.track_key) {
          await api(`/admin/api/lyrics/library/${encodeURIComponent(initial.track_key)}`, { method: "PUT", body: payload });
        } else {
          await api("/admin/api/lyrics/library", { method: "POST", body: payload });
        }
        toast(t("saved")); closeDrawer(); if (onSaved) onSaved();
      };
      const del = body.querySelector("#lc-del");
      if (del) del.onclick = async () => {
        await api(`/admin/api/lyrics/library/${encodeURIComponent(initial.track_key)}`, { method: "DELETE" });
        toast(t("deleted")); closeDrawer(); if (onSaved) onSaved();
      };
      const vis = body.querySelector("#lc-toggle-vis");
      if (vis) vis.onclick = async () => {
        await api(`/admin/api/lyrics/library/${encodeURIComponent(initial.track_key)}`, {
          method: "PUT",
          body: { status: initial.status === "hidden" ? "live" : "hidden" }
        });
        toast(t("saved")); closeDrawer(); if (onSaved) onSaved();
      };
      const aiBtn = body.querySelector("#lc-ai-refine");
      if (aiBtn) aiBtn.onclick = () => {
        state.aiDraft = {
          title: body.querySelector("#lc-title").value.trim(),
          artist: body.querySelector("#lc-artist").value.trim(),
          album: body.querySelector("#lc-album").value.trim(),
          existingLyrics: ta.value
        };
        state.lyricsTab = "ai";
        closeDrawer();
        renderPage();
      };
    });
  }

  async function pageLyrics(box) {
    let tab = state.lyricsTab || "queue";
    let q = "";
    const draw = async () => {
      state.lyricsTab = tab;
      let inner = "";
      if (tab === "queue") {
        const res = await api(`/admin/api/lyrics/submissions?status=pending&q=${encodeURIComponent(q)}`);
        const items = res.items || [];
        inner = items.length ? `<div class="card"><div class="table-wrap"><table>
          <thead><tr><th>Track</th><th>Type</th><th>Source</th><th>Count</th><th>Live?</th><th>Date</th></tr></thead>
          <tbody>${items.map((s) => `<tr class="clickable" data-sub="${s.id}">
            <td><strong>${esc(s.title)}</strong><div class="muted fs-12">${esc(s.artist)}</div></td>
            <td><span class="pill ${s.synced ? "sage" : ""}">${esc(s.synced ? t("synced") : t("plain"))}</span></td>
            <td>${esc(s.source)}</td>
            <td class="num">×${fmtNum(s.submit_count)}</td>
            <td>${s.has_live ? `<span class="pill new">Replace</span>` : `<span class="pill sage">New</span>`}</td>
            <td class="num muted">${esc(fmtDate(s.updated_at_ms))}</td>
          </tr>`).join("")}</tbody>
        </table></div></div>` : `<div class="card empty">${esc(t("empty"))}</div>`;
      } else if (tab === "library") {
        const res = await api(`/admin/api/lyrics/library?q=${encodeURIComponent(q)}&limit=60`);
        const items = res.items || [];
        inner = items.length ? `<div class="card"><div class="table-wrap"><table>
          <thead><tr><th>Track</th><th>Type</th><th>Status</th><th>Lock</th><th>Updated</th></tr></thead>
          <tbody>${items.map((l) => `<tr class="clickable" data-key="${esc(l.track_key)}">
            <td><strong>${esc(l.title)}</strong><div class="muted fs-12">${esc(l.artist)}</div></td>
            <td><span class="pill ${l.synced ? "sage" : ""}">${esc(l.synced ? t("synced") : t("plain"))}</span></td>
            <td><span class="pill ${l.status === "hidden" ? "hidden-st" : "live"}">${esc(statusLabel(l.status))}</span></td>
            <td>${l.locked ? `<span class="pill new">${esc(t("locked"))}</span>` : `<span class="muted">${esc(t("unlocked"))}</span>`}</td>
            <td class="num muted">${esc(fmtDate(l.updated_at_ms))}</td>
          </tr>`).join("")}</tbody>
        </table></div></div>` : `<div class="card empty">${esc(t("empty"))}</div>`;
      } else if (tab === "requests") {
        const res = await api(`/admin/api/lyrics/requests?status=open&q=${encodeURIComponent(q)}`);
        const items = res.items || [];
        inner = `<div class="row justify-end mb-8"><button class="btn btn-sm btn-primary" data-batch-open="requests">پردازش خودکار دسته‌ای درخواست‌ها</button></div>` + (items.length ? `<div class="card"><div class="table-wrap"><table>
          <thead><tr><th>Track</th><th>Requests</th><th>Last</th><th></th></tr></thead>
          <tbody>${items.map((r) => `<tr>
            <td><strong>${esc(r.title)}</strong><div class="muted fs-12">${esc(r.artist)}</div></td>
            <td class="num"><span class="pill new">${fmtNum(r.request_count)}</span></td>
            <td class="num muted">${esc(fmtDate(r.last_requested_ms))}</td>
            <td class="text-end">
              <div class="row justify-end gap-6">
                <button class="btn btn-sm" data-ai-open="1" data-t="${esc(r.title)}" data-a="${esc(r.artist)}" data-al="${esc(r.album || "")}">${esc(t("generateWithAi"))}</button>
                <button class="btn btn-sm btn-primary" data-fulfill="${esc(r.track_key)}" data-t="${esc(r.title)}" data-a="${esc(r.artist)}" data-al="${esc(r.album)}">${esc(t("fulfill"))}</button>
              </div>
            </td>
          </tr>`).join("")}</tbody>
        </table></div></div>` : `<div class="card empty">${esc(t("empty"))}</div>`);
      } else if (tab === "ai") {
        const cfg = await api("/admin/api/lyrics/ai/config");
        const pre = state.aiDraft || {};
        const batchSrc = state.aiBatchSource || "radar";
        const needsKeys = !cfg.hasGroqKey || cfg.geminiKeysCount === 0;
        inner = `
          <details class="card ai-details" ${needsKeys ? "open" : ""}>
            <summary class="ai-summary">
              <strong>تنظیمات کلیدها (Groq / Gemini)</strong>
              <span class="row gap-6">
                <span class="pill ${cfg.hasGroqKey ? "sage" : "danger"}">Groq: ${cfg.hasGroqKey ? "ON" : "OFF"}</span>
                <span class="pill ${cfg.geminiKeysCount > 0 ? "sage" : "danger"}">Gemini: ${fmtNum(cfg.geminiKeysCount)} keys</span>
              </span>
            </summary>
            <p class="muted fs-12 mb-10 mt-10">${esc(t("aiSettingsHint"))}</p>
            <div class="grid-2 mb-8">
              <div>
                <div class="fs-12 muted mb-6">Groq API Key ${cfg.hasGroqKey ? `<span class="pill sage">${esc(cfg.groqKeyPreview)}</span>` : `<span class="pill danger">OFF</span>`}</div>
                <input id="ai-groq-key" class="input mono" type="password" placeholder="gsk_... (leave blank to keep)">
              </div>
              <div>
                <div class="fs-12 muted mb-6">Groq Whisper Model</div>
                <select id="ai-groq-model" class="select">
                  <option value="whisper-large-v3-turbo" ${cfg.groqModel === "whisper-large-v3-turbo" ? "selected" : ""}>whisper-large-v3-turbo</option>
                  <option value="whisper-large-v3" ${cfg.groqModel === "whisper-large-v3" ? "selected" : ""}>whisper-large-v3</option>
                </select>
              </div>
            </div>
            <div class="grid-2 mb-8">
              <div>
                <div class="fs-12 muted mb-6">Google Gemini API Keys (one per line)</div>
                <textarea id="ai-gemini-keys" class="textarea note-sm mono" placeholder="AIza... (leave blank to keep saved keys)"></textarea>
              </div>
              <div>
                <div class="fs-12 muted mb-6">Google Gemini Models (priority order, one per line)</div>
                <textarea id="ai-gemini-models" class="textarea note-sm mono">${esc((cfg.geminiModels || []).join("\n"))}</textarea>
              </div>
            </div>
            <div class="row justify-end">
              <button class="btn btn-sm btn-primary" id="ai-save-cfg">${esc(t("aiSaveConfig"))}</button>
            </div>
          </details>

          <div class="card">
            <div class="row-between mb-8">
              <strong>ساخت خودکار لیریک (یک‌کلیکه)</strong>
              <span class="pill sage">LRCLIB · سایت‌های ایرانی · وب · یوتیوب · RJ · Saavn</span>
            </div>
            <div class="ai-quick-row mb-10">
              <input id="ai-title" class="input flex-1" placeholder="نام آهنگ (مثال: Be Yade Ghabl)" value="${esc(pre.title || "")}">
              <input id="ai-artist" class="input flex-1" placeholder="خواننده (مثال: lenna)" value="${esc(pre.artist || "")}">
              <select id="ai-lang" class="select select-sm">
                <option value="">Auto</option>
                <option value="fa">فارسی</option>
                <option value="en">English</option>
              </select>
            </div>
            <div class="row gap-6 mb-10">
              <button class="btn btn-primary" id="ai-auto-btn">پیدا کن و لیریک بساز (خودکار)</button>
              <button class="btn" id="ai-search-btn">فقط پیدا کردن لینک دانلود / لیریک</button>
            </div>
            <div id="ai-status" class="muted fs-12 mb-8"></div>
            <div id="ai-attempts" class="ai-attempts mb-8"></div>
            <div id="ai-found-audio" class="mb-8"></div>
            <div id="ai-lrclib-results" class="mb-8"></div>
            <div id="ai-search-results" class="mb-8"></div>
            <details class="ai-advanced mt-8 mb-10">
              <summary>تنظیمات پیشرفته / آپلود دستی فایل</summary>
              <div class="grid-2 mb-8 mt-10">
                <input id="ai-audio-url" class="input mono" placeholder="${esc(t("aiAudioUrlPh"))}" value="${esc(pre.audioUrl || "")}">
                <select id="ai-mode" class="select">
                  <option value="transcribe_and_clean">${esc(t("aiModeBoth"))}</option>
                  <option value="whisper_only">${esc(t("aiModeWhisper"))}</option>
                  <option value="gemini_clean">${esc(t("aiModeClean"))}</option>
                  <option value="gemini_align">${esc(t("aiModeAlign"))}</option>
                </select>
              </div>
              <div class="row gap-6 mb-8">
                <span class="fs-12 muted">${esc(t("aiUploadLabel"))}</span>
                <input id="ai-file" type="file" accept="audio/*" class="file-input">
              </div>
              <div class="mb-8">
                <div class="fs-12 muted mb-6">Existing Lyrics (optional — used for Clean / Align modes)</div>
                <textarea id="ai-existing" class="textarea note-sm" dir="auto">${esc(pre.existingLyrics || "")}</textarea>
              </div>
              <div class="row justify-end">
                <button class="btn btn-sm" id="ai-run-btn">${esc(t("aiRunBtn"))}</button>
              </div>
            </details>
            <div id="ai-editor-box">${lrcEditorMarkup("ai-")}</div>
            <div class="row justify-end mt-12">
              <button class="btn btn-sage" id="ai-publish-btn">${esc(t("aiPublishBtn"))}</button>
            </div>
          </div>

          <div class="card">
            <div class="row-between mb-8">
              <strong>پردازش خودکار دسته‌ای (Batch)</strong>
              <span class="pill">صف رادار / درخواست‌ها / تایید</span>
            </div>
            <div class="batch-controls mb-10">
              <select id="ai-batch-source" class="select">
                <option value="radar" ${batchSrc === "radar" ? "selected" : ""}>رادار کمبود (آهنگ‌های بدون لیریک)</option>
                <option value="requests" ${batchSrc === "requests" ? "selected" : ""}>درخواست‌های کاربران</option>
                <option value="queue" ${batchSrc === "queue" ? "selected" : ""}>صف تایید (اصلاح خودکار)</option>
              </select>
              <select id="ai-batch-limit" class="select">
                <option value="5">۵ آهنگ</option>
                <option value="10" selected>۱۰ آهنگ</option>
                <option value="25">۲۵ آهنگ</option>
                <option value="50">۵۰ آهنگ</option>
                <option value="100">۱۰۰ آهنگ</option>
              </select>
              <select id="ai-batch-save" class="select">
                <option value="queue" selected>ذخیره در صف تایید</option>
                <option value="publish">انتشار مستقیم</option>
              </select>
              <select id="ai-batch-lang" class="select">
                <option value="">Auto</option>
                <option value="fa">فارسی</option>
                <option value="en">English</option>
              </select>
              <div class="row gap-6">
                <button class="btn btn-primary" id="ai-batch-start">شروع پردازش دسته‌ای</button>
                <button class="btn" id="ai-batch-stop" disabled>توقف</button>
              </div>
            </div>
            <progress id="ai-batch-progress" class="batch-progress mb-8" max="100" value="0"></progress>
            <div id="ai-batch-summary" class="muted fs-12 mb-8">آماده شروع.</div>
            <div id="ai-batch-log" class="batch-log"></div>
          </div>
        `;
      } else {
        const res = await api("/admin/api/lyrics/radar?limit=80");
        const items = res.items || [];
        inner = `<div class="row justify-end mb-8"><button class="btn btn-sm btn-primary" data-batch-open="radar">پردازش خودکار دسته‌ای رادار</button></div>` + (items.length ? `<div class="card"><div class="table-wrap"><table>
          <thead><tr><th>Track</th><th>Weekly</th><th>Reco</th><th>Req</th><th>Score</th><th></th></tr></thead>
          <tbody>${items.map((r) => `<tr>
            <td><strong>${esc(r.title)}</strong><div class="muted fs-12">${esc(r.artist)}</div></td>
            <td class="num">${fmtNum(r.weeklyPlays)}</td>
            <td class="num">${fmtNum(r.recoInteractions)}</td>
            <td class="num">${fmtNum(r.requestCount)}</td>
            <td class="num"><strong>${fmtNum(r.score)}</strong></td>
            <td>
              <div class="row gap-6">
                <button class="btn btn-sm" data-ai-open="1" data-t="${esc(r.title)}" data-a="${esc(r.artist)}" data-al="${esc(r.album || "")}">${esc(t("generateWithAi"))}</button>
                <button class="btn btn-sm" data-fulfill="1" data-t="${esc(r.title)}" data-a="${esc(r.artist)}" data-al="${esc(r.album || "")}">${esc(t("fulfill"))}</button>
              </div>
            </td>
          </tr>`).join("")}</tbody>
        </table></div></div>` : `<div class="card empty">${esc(t("empty"))}</div>`);
      }

      box.innerHTML = `
        <div class="page-head">
          <div><h1 class="page-title">${esc(t("navLyrics"))}</h1></div>
          <button class="btn btn-primary" id="lyr-add">${esc(t("addLyric"))}</button>
        </div>
        <div class="tabs">
          <button class="tab ${tab === "queue" ? "active" : ""}" data-tab="queue">${esc(t("lyrQueue"))}</button>
          <button class="tab ${tab === "library" ? "active" : ""}" data-tab="library">${esc(t("lyrLibrary"))}</button>
          <button class="tab ${tab === "requests" ? "active" : ""}" data-tab="requests">${esc(t("lyrRequests"))}</button>
          <button class="tab ${tab === "radar" ? "active" : ""}" data-tab="radar">${esc(t("lyrRadar"))}</button>
          <button class="tab ${tab === "ai" ? "active" : ""}" data-tab="ai">${esc(t("lyrAi"))}</button>
        </div>
        ${tab !== "radar" && tab !== "ai" ? `<div class="toolbar"><input id="lyr-q" class="input" placeholder="${esc(t("searchPh"))}" value="${esc(q)}"></div>` : ""}
        ${inner}
      `;
      box.querySelector("#lyr-add").onclick = () => openLyricComposer({}, draw);
      box.querySelectorAll("[data-tab]").forEach((b) => { b.onclick = () => { tab = b.dataset.tab; draw(); }; });
      const qi = box.querySelector("#lyr-q");
      if (qi) qi.onchange = (e) => { q = e.target.value.trim(); draw(); };

      box.querySelectorAll("[data-ai-open]").forEach((b) => {
        b.onclick = () => {
          state.aiDraft = { title: b.dataset.t || "", artist: b.dataset.a || "", album: b.dataset.al || "", existingLyrics: "" };
          tab = "ai";
          draw();
        };
      });
      box.querySelectorAll("[data-batch-open]").forEach((b) => {
        b.onclick = () => {
          state.aiBatchSource = b.dataset.batchOpen || "radar";
          tab = "ai";
          draw();
        };
      });

      if (tab === "ai") {
        const fmtDur = (ms) => {
          const total = Math.max(0, Math.round((Number(ms) || 0) / 1000));
          if (!total) return "Full";
          return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, "0")}`;
        };
        const aiTa = mountLrcEditor(box.querySelector("#ai-editor-box"), state.aiDraft?.lrcContent || "");
        box.querySelector("#ai-save-cfg").onclick = async () => {
          const payload = {
            groqModel: box.querySelector("#ai-groq-model").value,
            geminiModels: box.querySelector("#ai-gemini-models").value
          };
          const gk = box.querySelector("#ai-groq-key").value.trim();
          if (gk) payload.groqApiKey = gk;
          const gkeys = box.querySelector("#ai-gemini-keys").value.trim();
          if (gkeys) { payload.geminiApiKeys = gkeys; payload.replaceGeminiKeys = true; }
          await api("/admin/api/lyrics/ai/config", { method: "PUT", body: payload });
          toast(t("saved"));
          draw();
        };

        // Auto-Batch Pipeline runner
        let batchAbort = false;
        const batchStartBtn = box.querySelector("#ai-batch-start");
        const batchStopBtn = box.querySelector("#ai-batch-stop");
        const batchProgress = box.querySelector("#ai-batch-progress");
        const batchSummary = box.querySelector("#ai-batch-summary");
        const batchLog = box.querySelector("#ai-batch-log");
        const appendBatchRow = (label, pillText, pillClass) => {
          const row = document.createElement("div");
          row.className = "batch-log-row";
          const left = document.createElement("span");
          left.className = "truncate min-w-0";
          left.textContent = label;
          const badge = document.createElement("span");
          badge.className = `pill ${pillClass || ""}`;
          badge.textContent = pillText;
          row.appendChild(left);
          row.appendChild(badge);
          batchLog.prepend(row);
        };
        batchStopBtn.onclick = () => {
          batchAbort = true;
          batchStopBtn.disabled = true;
          batchSummary.textContent = "در حال توقف پس از آهنگ فعلی...";
        };
        batchStartBtn.onclick = async () => {
          const source = box.querySelector("#ai-batch-source").value;
          const limit = Number(box.querySelector("#ai-batch-limit").value) || 10;
          const saveMode = box.querySelector("#ai-batch-save").value;
          const language = box.querySelector("#ai-batch-lang").value;
          state.aiBatchSource = source;
          batchAbort = false;
          batchStartBtn.disabled = true;
          batchStopBtn.disabled = false;
          batchProgress.value = 0;
          batchLog.innerHTML = "";
          batchSummary.textContent = "در حال دریافت لیست آهنگ‌ها...";
          try {
            let tracks = [];
            if (source === "radar") {
              const r = await api(`/admin/api/lyrics/radar?limit=${limit}`);
              tracks = (r.items || []).map((x) => ({ title: x.title, artist: x.artist, album: x.album || "", durationMs: Number(x.durationMs) || 0 }));
            } else if (source === "requests") {
              const r = await api(`/admin/api/lyrics/requests?status=open&limit=${limit}`);
              tracks = (r.items || []).map((x) => ({ title: x.title, artist: x.artist, album: x.album || "", durationMs: Number(x.duration_ms) || 0 }));
            } else {
              const r = await api(`/admin/api/lyrics/submissions?status=pending&limit=${limit}`);
              tracks = (r.items || []).map((x) => ({
                title: x.title,
                artist: x.artist,
                album: x.album || "",
                durationMs: Number(x.duration_ms) || 0,
                existingLyrics: x.lrc_content || "",
                submissionId: x.id
              }));
            }
            if (!tracks.length) {
              batchSummary.textContent = "آهنگی در این صف وجود ندارد.";
              batchStartBtn.disabled = false;
              batchStopBtn.disabled = true;
              return;
            }
            batchProgress.max = tracks.length;
            let done = 0;
            let okCount = 0;
            let skipCount = 0;
            let errCount = 0;
            for (const tr of tracks) {
              if (batchAbort) break;
              const label = [tr.artist, tr.title].filter(Boolean).join(" — ");
              batchSummary.textContent = `در حال پردازش ${done + 1} از ${tracks.length}: ${label}`;
              try {
                const res = await api("/admin/api/lyrics/ai/auto-track", {
                  method: "POST",
                  body: {
                    title: tr.title,
                    artist: tr.artist,
                    album: tr.album,
                    durationMs: tr.durationMs,
                    existingLyrics: tr.existingLyrics || "",
                    submissionId: tr.submissionId || 0,
                    language,
                    saveMode
                  }
                });
                if (res.ok) {
                  okCount++;
                  const badge = `${res.audioSource || "AI"}${res.modelUsed ? ` · ${res.modelUsed}` : ""} ✓`;
                  appendBatchRow(label, badge, "sage");
                } else if (res.quotaExhausted) {
                  errCount++;
                  appendBatchRow(label, "سهمیه تمام شد", "danger");
                  batchSummary.textContent = `توقف خودکار به دلیل اتمام سهمیه (موفق: ${okCount} · ردشده: ${skipCount} · خطا: ${errCount})`;
                  batchAbort = true;
                  break;
                } else if (res.notFound) {
                  skipCount++;
                  appendBatchRow(label, "پیدا نشد", "");
                } else {
                  errCount++;
                  appendBatchRow(label, res.error || "خطا", "danger");
                }
              } catch (ex) {
                errCount++;
                appendBatchRow(label, ex.message || "خطا", "danger");
              }
              done++;
              batchProgress.value = done;
            }
            if (!batchAbort) {
              batchSummary.textContent = `تمام شد! موفق: ${okCount} · پیدا نشد: ${skipCount} · خطا: ${errCount}`;
            } else if (!batchSummary.textContent.startsWith("توقف خودکار")) {
              batchSummary.textContent = `متوقف شد (${done}/${tracks.length}) — موفق: ${okCount} · پیدا نشد: ${skipCount} · خطا: ${errCount}`;
            }
          } catch (ex) {
            batchSummary.textContent = `خطا: ${ex.message}`;
            toast(ex.message, "err");
          }
          batchStartBtn.disabled = false;
          batchStopBtn.disabled = true;
        };

        const renderFoundAudio = (audioUrl, sourceLabel) => {
          const holder = box.querySelector("#ai-found-audio");
          if (!holder) return;
          if (!audioUrl) { holder.innerHTML = ""; return; }
          holder.innerHTML = `
            <div class="ai-found-audio">
              <div class="row-between gap-6 mb-6">
                <span class="pill sage">${esc(sourceLabel || "Full Audio")}</span>
                <a class="btn btn-sm" href="${esc(audioUrl)}" target="_blank" rel="noopener">دانلود مستقیم فایل صوتی</a>
              </div>
              <audio class="ai-audio" controls preload="none" src="${esc(audioUrl)}"></audio>
            </div>
          `;
        };
        const getQueryFromInputs = () => {
          const tVal = box.querySelector("#ai-title").value.trim();
          const aVal = box.querySelector("#ai-artist").value.trim();
          return [aVal, tVal].filter(Boolean).join(" ").trim();
        };
        const runGenerateFromTrack = async (it, triggerBtn) => {
          const st = box.querySelector("#ai-status");
          const att = box.querySelector("#ai-attempts");
          if (triggerBtn) triggerBtn.disabled = true;
          st.textContent = `در حال دانلود و ساخت لیریک از ${it.source}...`;
          att.innerHTML = "";
          renderFoundAudio(it.audioUrl || "", it.source);
          if (it.audioUrl && aiTa.setAudioSource) aiTa.setAudioSource(it.audioUrl, `${it.source} · ${it.title || ""}`);
          try {
            const res = await api("/admin/api/lyrics/ai/generate", {
              method: "POST",
              body: {
                title: box.querySelector("#ai-title").value.trim() || it.title || "",
                artist: box.querySelector("#ai-artist").value.trim() || it.artist || "",
                audioUrl: it.audioUrl || "",
                songId: it.id || "",
                source: it.source || "",
                webpageLink: it.webpageLink || "",
                pipedHost: it.pipedHost || "",
                existingLyrics: box.querySelector("#ai-existing").value,
                mode: box.querySelector("#ai-mode").value,
                language: box.querySelector("#ai-lang").value
              }
            });
            aiTa.value = res.lrcContent || "";
            aiTa.dispatchEvent(new Event("input"));
            st.textContent = `انجام شد · منبع: ${it.source} · مدل: ${res.modelUsed || "-"}`;
            att.innerHTML = (res.attempts || []).map((a) =>
              `<span class="pill ${a.ok ? "sage" : "danger"}">${esc(a.model)} #${a.keyIdx}: ${a.ok ? "OK" : a.status}</span>`
            ).join("");
            toast("لیریک ساخته شد");
          } catch (ex) {
            st.textContent = `Error: ${ex.message}`;
            toast(ex.message, "err");
          }
          if (triggerBtn) triggerBtn.disabled = false;
        };
        const runLrclib = async (sq) => {
          const out = box.querySelector("#ai-lrclib-results");
          if (!sq) { out.innerHTML = ""; return; }
          out.innerHTML = `<div class="muted fs-12">در حال جست‌وجو در LRCLIB...</div>`;
          const r = await api(`/admin/api/lyrics/ai/lrclib?q=${encodeURIComponent(sq)}`);
          const list = r.items || [];
          out.innerHTML = list.length ? `<div class="ai-search-grid">${list.map((it, idx) => `
            <div class="ai-track-card">
              <div class="row-between">
                <div class="min-w-0 flex-1">
                  <div class="truncate"><strong>${esc(it.title)}</strong></div>
                  <div class="muted fs-12 truncate">${esc(it.artist)}</div>
                </div>
                <span class="pill ${it.synced ? "sage" : ""}">${it.synced ? "Synced LRC" : "Plain"}</span>
              </div>
              <button class="btn btn-sm btn-primary" data-lrc-pick="${idx}">بارگذاری متن کامل</button>
            </div>
          `).join("")}</div>` : "";
          out.querySelectorAll("[data-lrc-pick]").forEach((btn) => {
            btn.onclick = () => {
              const it = list[Number(btn.dataset.lrcPick)];
              const text = it.syncedLyrics || it.plainLyrics || "";
              box.querySelector("#ai-title").value = it.title || "";
              box.querySelector("#ai-artist").value = it.artist || "";
              box.querySelector("#ai-existing").value = text;
              aiTa.value = text;
              aiTa.dispatchEvent(new Event("input"));
              box.querySelector("#ai-mode").value = "gemini_clean";
              state.aiDraft = { ...(state.aiDraft || {}), title: it.title, artist: it.artist, album: it.album || "", durationMs: it.durationMs || 0 };
              toast("لیریک کامل بارگذاری شد");
            };
          });
        };
        const runSearch = async () => {
          const sq = getQueryFromInputs();
          if (!sq) { toast("نام آهنگ را وارد کن", "err"); return; }
          const out = box.querySelector("#ai-search-results");
          out.innerHTML = `<div class="muted fs-12">در حال جست‌وجو در همه منابع (سایت‌های ایرانی، وب، یوتیوب، RadioJavan، JioSaavn، LRCLIB)...</div>`;
          runLrclib(sq);
          const r = await api(`/admin/api/lyrics/ai/search?q=${encodeURIComponent(sq)}`);
          const list = r.items || [];
          out.innerHTML = list.length ? `<div class="ai-search-grid">${list.map((it, idx) => {
            const directHref = it.audioUrl || it.webpageLink || "";
            const linkLabel = it.source === "YouTube" ? "لینک یوتیوب" : "لینک مستقیم";
            return `
            <div class="ai-track-card" data-pick="${idx}">
              <div class="ai-track-head">
                ${it.artworkUrl ? `<img class="ai-cover" src="${esc(it.artworkUrl)}" alt="">` : `<div class="ai-cover"></div>`}
                <div class="min-w-0 flex-1">
                  <div class="truncate"><strong>${esc(it.title)}</strong></div>
                  <div class="muted fs-12 truncate">${esc([it.artist, fmtDur(it.durationMs), it.source].filter(Boolean).join(" · "))}</div>
                </div>
              </div>
              ${it.audioUrl ? `<audio class="ai-audio" controls preload="none" src="${esc(it.audioUrl)}"></audio>` : ""}
              <div class="row gap-6">
                <button class="btn btn-sm btn-primary flex-1" data-gen-pick="${idx}">ساخت لیریک از این فایل</button>
                ${directHref ? `<a class="btn btn-sm" href="${esc(directHref)}" target="_blank" rel="noopener">${linkLabel}</a>` : ""}
              </div>
            </div>`;
          }).join("")}</div>` : `<div class="muted fs-12">لینک مستقیمی پیدا نشد.</div>`;
          out.querySelectorAll("[data-gen-pick]").forEach((btn) => {
            btn.onclick = () => {
              const it = list[Number(btn.dataset.genPick)];
              state.aiDraft = {
                ...(state.aiDraft || {}),
                title: box.querySelector("#ai-title").value.trim() || it.title,
                artist: box.querySelector("#ai-artist").value.trim() || it.artist,
                album: it.album || "",
                durationMs: it.durationMs || 0,
                audioUrl: it.audioUrl || "",
                songId: it.id || "",
                source: it.source || "",
                webpageLink: it.webpageLink || "",
                pipedHost: it.pipedHost || ""
              };
              runGenerateFromTrack(it, btn);
            };
          });
        };
        box.querySelector("#ai-search-btn").onclick = runSearch;
        if (state.aiDraft?.title) { runSearch(); }

        box.querySelector("#ai-auto-btn").onclick = async () => {
          const btn = box.querySelector("#ai-auto-btn");
          const st = box.querySelector("#ai-status");
          const att = box.querySelector("#ai-attempts");
          const title = box.querySelector("#ai-title").value.trim();
          const artist = box.querySelector("#ai-artist").value.trim();
          if (!title) { toast("نام آهنگ را وارد کن", "err"); return; }
          btn.disabled = true;
          st.textContent = "در حال جست‌وجو و دانلود خودکار آهنگ کامل از همه منابع + ساخت لیریک...";
          att.innerHTML = "";
          renderFoundAudio("", "");
          try {
            const res = await api("/admin/api/lyrics/ai/auto-track", {
              method: "POST",
              body: {
                title,
                artist,
                album: state.aiDraft?.album || "",
                durationMs: state.aiDraft?.durationMs || 0,
                existingLyrics: box.querySelector("#ai-existing").value,
                language: box.querySelector("#ai-lang").value,
                saveMode: "none"
              }
            });
            if (!res.ok) {
              st.textContent = `خطا: ${res.error || "پیدا نشد"}`;
              toast(res.error || "آهنگ کامل پیدا نشد", "err");
            } else {
              aiTa.value = res.lrcContent || "";
              aiTa.dispatchEvent(new Event("input"));
              renderFoundAudio(res.audioUrl || "", res.audioSource || "");
              if (res.audioUrl && aiTa.setAudioSource) aiTa.setAudioSource(res.audioUrl, `${res.audioSource || "Full"} · ${title}`);
              st.textContent = `انجام شد · منبع: ${res.audioSource || "-"} · مدل: ${res.modelUsed || "-"}`;
              att.innerHTML = (res.attempts || []).map((a) =>
                `<span class="pill ${a.ok ? "sage" : "danger"}">${esc(a.model)} #${a.keyIdx}: ${a.ok ? "OK" : a.status}</span>`
              ).join("");
              toast("لیریک با موفقیت ساخته شد");
            }
          } catch (ex) {
            st.textContent = `Error: ${ex.message}`;
            toast(ex.message, "err");
          }
          btn.disabled = false;
        };

        box.querySelector("#ai-run-btn").onclick = async () => {
          const btn = box.querySelector("#ai-run-btn");
          const st = box.querySelector("#ai-status");
          const att = box.querySelector("#ai-attempts");
          btn.disabled = true;
          st.textContent = "Processing...";
          att.innerHTML = "";
          try {
            let audioBase64 = "";
            let audioMime = "";
            const audioUrlInput = box.querySelector("#ai-audio-url").value.trim();
            const file = box.querySelector("#ai-file").files?.[0];
            if (file) {
              if (file.size > 18 * 1024 * 1024) throw new Error("File > 18 MB");
              audioMime = file.type || "audio/mpeg";
              audioBase64 = await new Promise((resolve, reject) => {
                const fr = new FileReader();
                fr.onload = () => resolve(String(fr.result || ""));
                fr.onerror = () => reject(new Error("Read failed"));
                fr.readAsDataURL(file);
              });
            } else if (audioUrlInput && /^https?:\/\//i.test(audioUrlInput)) {
              try {
                const br = await fetch(audioUrlInput);
                if (br.ok) {
                  const blob = await br.blob();
                  if (blob.size > 150000 && blob.size <= 18 * 1024 * 1024) {
                    audioMime = blob.type || "audio/mpeg";
                    audioBase64 = await new Promise((resolve, reject) => {
                      const fr = new FileReader();
                      fr.onload = () => resolve(String(fr.result || ""));
                      fr.onerror = () => reject(new Error("Read failed"));
                      fr.readAsDataURL(blob);
                    });
                  }
                }
              } catch {
                // CORS blocked — fall back to server-side fetch
              }
            }
            const res = await api("/admin/api/lyrics/ai/generate", {
              method: "POST",
              body: {
                title: box.querySelector("#ai-title").value.trim(),
                artist: box.querySelector("#ai-artist").value.trim(),
                audioUrl: audioBase64 ? "" : audioUrlInput,
                songId: audioBase64 ? "" : (state.aiDraft?.songId || ""),
                source: audioBase64 ? "" : (state.aiDraft?.source || ""),
                webpageLink: audioBase64 ? "" : (state.aiDraft?.webpageLink || ""),
                pipedHost: audioBase64 ? "" : (state.aiDraft?.pipedHost || ""),
                audioBase64,
                audioMime,
                existingLyrics: box.querySelector("#ai-existing").value,
                mode: box.querySelector("#ai-mode").value,
                language: box.querySelector("#ai-lang").value
              }
            });
            aiTa.value = res.lrcContent || "";
            aiTa.dispatchEvent(new Event("input"));
            st.textContent = `Done · Model: ${res.modelUsed || "-"}`;
            att.innerHTML = (res.attempts || []).map((a) =>
              `<span class="pill ${a.ok ? "sage" : "danger"}">${esc(a.model)} #${a.keyIdx}: ${a.ok ? "OK" : a.status}</span>`
            ).join("");
            toast(t("saved"));
          } catch (ex) {
            st.textContent = `Error: ${ex.message}`;
            toast(ex.message, "err");
          }
          btn.disabled = false;
        };

        box.querySelector("#ai-publish-btn").onclick = async () => {
          const title = box.querySelector("#ai-title").value.trim();
          const artist = box.querySelector("#ai-artist").value.trim();
          const lrcContent = aiTa.value.trim();
          if (!title || lrcContent.length < 4) { toast("Title & lyrics required", "err"); return; }
          await api("/admin/api/lyrics/library", {
            method: "POST",
            body: { title, artist, album: state.aiDraft?.album || "", durationMs: state.aiDraft?.durationMs || 0, lrcContent, locked: true }
          });
          toast(t("saved"));
          state.aiDraft = null;
          tab = "library";
          draw();
        };
      }

      box.querySelectorAll("[data-sub]").forEach((tr) => {
        tr.onclick = async () => {
          const d = await api(`/admin/api/lyrics/submissions/${tr.dataset.sub}`);
          const s = d.submission;
          const live = d.live;
          const diffHtml = live ? computeLineDiff(live.lrc_content, s.lrc_content).map((ln) =>
            `<div class="diff-line ${ln.t === "+" ? "diff-add" : ln.t === "-" ? "diff-del" : ""}">${esc(ln.t + " " + ln.s)}</div>`
          ).join("") : "";
          openDrawer(`${s.artist ? s.artist + " — " : ""}${s.title}`, `
            <div class="grid-2 mb-10">
              <input id="sb-title" class="input" value="${esc(s.title)}">
              <input id="sb-artist" class="input" value="${esc(s.artist)}">
            </div>
            <div id="sb-editor-box">${lrcEditorMarkup("sb-")}</div>
            ${live ? `<strong class="block mt-12 mb-6">${esc(t("diffVsLive"))}</strong><div class="diff-box">${diffHtml}</div>` : ""}
            <textarea id="sb-note" class="textarea note-sm mt-12" placeholder="${esc(t("notePh"))}"></textarea>
            <div class="row mt-12 justify-end">
              <button class="btn" id="sb-ai-refine">${esc(t("generateWithAi"))}</button>
              <button class="btn btn-danger" id="sb-reject">${esc(t("reject"))}</button>
              <button class="btn" id="sb-approve">${esc(t("approve"))}</button>
              <button class="btn btn-primary" id="sb-approve-lock">${esc(t("approveLock"))}</button>
            </div>
          `, (body) => {
            const ta = mountLrcEditor(body.querySelector("#sb-editor-box"), s.lrc_content);
            const sendApprove = async (locked) => {
              await api(`/admin/api/lyrics/submissions/${s.id}/approve`, {
                method: "POST",
                body: {
                  title: body.querySelector("#sb-title").value.trim(),
                  artist: body.querySelector("#sb-artist").value.trim(),
                  lrcContent: ta.value,
                  locked,
                  supersedeOthers: true,
                  note: body.querySelector("#sb-note").value
                }
              });
              toast(t("saved")); closeDrawer(); draw();
            };
            body.querySelector("#sb-approve-lock").onclick = () => sendApprove(true);
            body.querySelector("#sb-approve").onclick = () => sendApprove(false);
            body.querySelector("#sb-ai-refine").onclick = () => {
              state.aiDraft = {
                title: body.querySelector("#sb-title").value.trim(),
                artist: body.querySelector("#sb-artist").value.trim(),
                album: s.album || "",
                existingLyrics: ta.value
              };
              state.lyricsTab = "ai";
              closeDrawer();
              renderPage();
            };
            body.querySelector("#sb-reject").onclick = async () => {
              await api(`/admin/api/lyrics/submissions/${s.id}/reject`, {
                method: "POST",
                body: { note: body.querySelector("#sb-note").value }
              });
              toast(t("saved")); closeDrawer(); draw();
            };
          });
        };
      });

      box.querySelectorAll("[data-key]").forEach((tr) => {
        tr.onclick = async () => {
          const item = await api(`/admin/api/lyrics/library/${encodeURIComponent(tr.dataset.key)}`);
          openLyricComposer(item, draw);
        };
      });
      box.querySelectorAll("[data-fulfill]").forEach((b) => {
        b.onclick = () => openLyricComposer({ title: b.dataset.t, artist: b.dataset.a, album: b.dataset.al }, draw);
      });
    };
    await draw();
  }

  function svgPollBar(pct, highlight = false) {
    const p = Math.max(0, Math.min(100, Number(pct) || 0));
    const fill = highlight ? "var(--ember)" : "var(--sage)";
    return `<svg class="poll-svg" viewBox="0 0 100 6" preserveAspectRatio="none"><rect width="100" height="6" rx="3" fill="var(--hover)"/><rect width="${p.toFixed(1)}" height="6" rx="3" fill="${fill}"/></svg>`;
  }

  function broadcastKindLabel(k) {
    const map = { announcement: "kindAnnouncement", update: "kindUpdate", poll: "kindPoll", tip: "kindTip" };
    return map[k] ? t(map[k]) : k;
  }

  async function pageBroadcasts(box) {
    const draw = async () => {
      const [res, unreadRes] = await Promise.all([
        api("/admin/api/broadcasts"),
        api("/admin/api/inbox/unread")
      ]);
      const items = res.items || [];
      const unread = unreadRes.items || [];
      box.innerHTML = `
        <div class="page-head">
          <div><h1 class="page-title">${esc(t("navBroadcasts"))}</h1></div>
          <button class="btn" id="bc-refresh">${esc(t("refresh"))}</button>
        </div>

        ${unread.length ? `
          <div class="card">
            <strong class="block mb-8">${esc(t("unreadReplies"))} (${fmtNum(unread.length)})</strong>
            <div class="row flex-wrap gap-6">
              ${unread.map((u) => `
                <button class="btn btn-sm" data-open-unread="${esc(u.threadType)}" data-tid="${esc(u.threadId)}" data-hash="${esc(u.installHash)}">
                  <span class="mono">${esc(u.anonHandle)}</span>
                  <span class="muted">${esc(u.threadType)} #${esc(u.threadId)}</span>
                  <span class="pill danger">${fmtNum(u.unreadCount)}</span>
                </button>
              `).join("")}
            </div>
          </div>
        ` : ""}

        <div class="card">
          <strong class="block mb-10">${esc(t("newBroadcast"))}</strong>
          <div class="grid-2 mb-8">
            <input id="bc-title" class="input" placeholder="${esc(t("broadcastTitlePh"))}">
            <div class="row">
              <select id="bc-kind" class="select flex-1">
                <option value="announcement">${esc(t("kindAnnouncement"))}</option>
                <option value="update">${esc(t("kindUpdate"))}</option>
                <option value="poll">${esc(t("kindPoll"))}</option>
                <option value="tip">${esc(t("kindTip"))}</option>
              </select>
              <select id="bc-platform" class="select flex-1">
                <option value="all">${esc(t("targetAll"))}</option>
                <option value="android">${esc(t("targetAndroid"))}</option>
                <option value="desktop">${esc(t("targetDesktop"))}</option>
              </select>
            </div>
          </div>
          <textarea id="bc-body" class="textarea note-sm mb-8" placeholder="${esc(t("broadcastBodyPh"))}"></textarea>
          <div class="compose-grid mb-8">
            <input id="bc-max-ver" class="input mono" type="number" min="0" placeholder="${esc(t("maxVersionPh"))}">
            <input id="bc-cta-label" class="input" placeholder="${esc(t("ctaLabelPh"))}">
            <input id="bc-cta-url" class="input mono" placeholder="${esc(t("ctaUrlPh"))}">
          </div>
          <div class="mb-8">
            <div class="fs-12 muted mb-6">${esc(t("pollTitle"))}</div>
            <div class="grid-2 gap-6">
              <input id="bc-poll-0" class="input" placeholder="${esc(t("pollOptPh"))} 1">
              <input id="bc-poll-1" class="input" placeholder="${esc(t("pollOptPh"))} 2">
              <input id="bc-poll-2" class="input" placeholder="${esc(t("pollOptPh"))} 3">
              <input id="bc-poll-3" class="input" placeholder="${esc(t("pollOptPh"))} 4">
            </div>
          </div>
          <div class="row-between">
            <div class="row gap-10 fs-12">
              <label class="row"><input id="bc-reply" type="checkbox" checked> ${esc(t("allowReply"))}</label>
              <label class="row"><input id="bc-pin" type="checkbox"> ${esc(t("pinBroadcast"))}</label>
            </div>
            <button class="btn btn-primary" id="bc-publish">${esc(t("publish"))}</button>
          </div>
        </div>

        ${items.length ? items.map((b) => {
          const maxV = Math.max(1, ...(b.voteCounts || [0]));
          return `<div class="broadcast-card ${b.pinned ? "pinned" : ""} ${b.active ? "" : "inactive"}">
            <div class="row-between mb-6">
              <div class="row gap-6">
                <span class="pill ${b.active ? "sage" : ""}">${esc(b.active ? t("activeLabel") : t("inactiveLabel"))}</span>
                <span class="pill new">${esc(broadcastKindLabel(b.kind))}</span>
                ${b.pinned ? `<span class="pill">PIN</span>` : ""}
                <span class="pill">${esc(b.target_platform)}</span>
                ${b.max_version_code > 0 ? `<span class="pill mono">≤${fmtNum(b.max_version_code)}</span>` : ""}
                ${b.targetAnonHandle ? `<span class="handle-chip" data-user="${esc(b.target_install_hash)}">${esc(b.targetAnonHandle)}</span>` : ""}
              </div>
              <span class="num muted fs-12">${esc(fmtDate(b.created_ms))}</span>
            </div>
            <div class="broadcast-title">${esc(b.title)}</div>
            <div class="broadcast-body">${esc(b.body)}</div>
            ${b.cta_label && b.cta_url ? `<div class="fs-12 mb-8"><span class="pill">CTA: ${esc(b.cta_label)}</span> <span class="mono muted">${esc(b.cta_url)}</span></div>` : ""}
            ${(b.pollOptions || []).length >= 2 ? `
              <div class="poll-list">
                ${b.pollOptions.map((opt, idx) => {
                  const cnt = (b.voteCounts || [])[idx] || 0;
                  const pct = b.totalVotes > 0 ? Math.round((cnt / b.totalVotes) * 100) : 0;
                  return `<div class="poll-row">
                    <div class="poll-row-head"><span>${esc(opt)}</span><span class="num muted">${fmtNum(cnt)} (${fmtNum(pct)}%)</span></div>
                    ${svgPollBar(pct, cnt === maxV && cnt > 0)}
                  </div>`;
                }).join("")}
              </div>
            ` : ""}
            <div class="row-between mt-8">
              <div class="row gap-6">
                <button class="btn btn-sm" data-bc-replies="${b.id}">
                  ${esc(t("viewReplies"))}: ${fmtNum(b.replyCount || 0)}
                  ${b.unreadReplyCount > 0 ? `<span class="pill danger">${fmtNum(b.unreadReplyCount)}</span>` : ""}
                </button>
                <button class="btn btn-sm" data-bc-toggle="${b.id}" data-active="${b.active ? "1" : "0"}">${esc(b.active ? t("inactiveLabel") : t("activeLabel"))}</button>
                <button class="btn btn-sm" data-bc-pin="${b.id}" data-pin="${b.pinned ? "1" : "0"}">${b.pinned ? "Unpin" : "Pin"}</button>
              </div>
              <button class="btn btn-sm btn-danger" data-bc-del="${b.id}">${esc(t("delete"))}</button>
            </div>
          </div>`;
        }).join("") : `<div class="card empty">${esc(t("empty"))}</div>`}
      `;

      box.querySelector("#bc-refresh").onclick = () => draw();
      box.querySelector("#bc-publish").onclick = async () => {
        const title = box.querySelector("#bc-title").value.trim();
        const body = box.querySelector("#bc-body").value.trim();
        if (!title || !body) { toast("Title & body required", "err"); return; }
        const pollOptions = [0, 1, 2, 3]
          .map((i) => box.querySelector(`#bc-poll-${i}`).value.trim())
          .filter(Boolean);
        await api("/admin/api/broadcasts", {
          method: "POST",
          body: {
            title,
            body,
            kind: box.querySelector("#bc-kind").value,
            targetPlatform: box.querySelector("#bc-platform").value,
            maxVersionCode: Number(box.querySelector("#bc-max-ver").value || 0),
            ctaLabel: box.querySelector("#bc-cta-label").value.trim(),
            ctaUrl: box.querySelector("#bc-cta-url").value.trim(),
            pollOptions,
            allowReply: box.querySelector("#bc-reply").checked,
            pinned: box.querySelector("#bc-pin").checked,
            active: true
          }
        });
        toast(t("saved"));
        draw();
      };

      box.querySelectorAll("[data-user]").forEach((el) => {
        el.onclick = () => openUserTimelineDrawer(el.dataset.user);
      });
      box.querySelectorAll("[data-bc-toggle]").forEach((btn) => {
        btn.onclick = async () => {
          await api(`/admin/api/broadcasts/${btn.dataset.bcToggle}`, {
            method: "PATCH",
            body: { active: btn.dataset.active !== "1" }
          });
          draw();
        };
      });
      box.querySelectorAll("[data-bc-pin]").forEach((btn) => {
        btn.onclick = async () => {
          await api(`/admin/api/broadcasts/${btn.dataset.bcPin}`, {
            method: "PATCH",
            body: { pinned: btn.dataset.pin !== "1" }
          });
          draw();
        };
      });
      box.querySelectorAll("[data-bc-del]").forEach((btn) => {
        btn.onclick = async () => {
          if (!(await confirmDialog({ title: t("delete"), message: t("delete") + "?", danger: true }))) return;
          await api(`/admin/api/broadcasts/${btn.dataset.bcDel}`, { method: "DELETE" });
          toast(t("deleted"));
          draw();
        };
      });
      box.querySelectorAll("[data-bc-replies]").forEach((btn) => {
        btn.onclick = () => openBroadcastRepliesDrawer(btn.dataset.bcReplies, draw);
      });
      box.querySelectorAll("[data-open-unread]").forEach((btn) => {
        btn.onclick = () => {
          const tt = btn.dataset.openUnread;
          if (tt === "broadcast") openBroadcastRepliesDrawer(btn.dataset.tid, draw);
          else openUserTimelineDrawer(btn.dataset.hash);
        };
      });
    };
    await draw();
  }

  async function openBroadcastRepliesDrawer(broadcastId, onDone) {
    const d = await api(`/admin/api/broadcasts/${broadcastId}/replies?markRead=1`);
    const threads = d.threads || [];
    openDrawer(`${t("viewReplies")} · ${d.broadcast?.title || ""}`, `
      <div class="card pre-wrap fs-13 mb-12">${esc(d.broadcast?.body || "")}</div>
      ${threads.length ? threads.map((th) => `
        <div class="reply-card">
          <div class="row-between mb-8">
            <span class="handle-chip" data-user="${esc(th.installHash)}">${esc(th.anonHandle)}</span>
            <span class="num muted fs-12">${esc(fmtDate(th.lastMs))}</span>
          </div>
          <div class="thread-box">
            ${th.messages.map((m) => `
              <div class="msg-bubble ${esc(m.sender)}">
                <div>${esc(m.body)}</div>
                <div class="msg-meta"><span>${m.sender === "admin" ? "Admin" : esc(th.anonHandle)}</span><span>${esc(fmtDate(m.createdMs))}</span></div>
              </div>
            `).join("")}
          </div>
          <div class="row">
            <input class="input flex-1" data-reply-inp="${esc(th.installHash)}" placeholder="${esc(t("replyPh"))}">
            <button class="btn btn-sm btn-primary" data-reply-btn="${esc(th.installHash)}">${esc(t("sendReply"))}</button>
          </div>
        </div>
      `).join("") : `<div class="empty">${esc(t("empty"))}</div>`}
    `, (body) => {
      body.querySelectorAll("[data-user]").forEach((el) => {
        el.onclick = () => openUserTimelineDrawer(el.dataset.user);
      });
      body.querySelectorAll("[data-reply-btn]").forEach((btn) => {
        btn.onclick = async () => {
          const hash = btn.dataset.replyBtn;
          const inp = body.querySelector(`[data-reply-inp="${hash}"]`);
          const text = (inp?.value || "").trim();
          if (!text) return;
          await api("/admin/api/messages/reply", {
            method: "POST",
            body: { threadType: "broadcast", threadId: String(broadcastId), installHash: hash, body: text }
          });
          toast(t("sentReply"));
          openBroadcastRepliesDrawer(broadcastId, onDone);
        };
      });
    });
    if (onDone) onDone();
  }

  async function pageUsers(box) {
    let q = "", sort = "recent";
    const draw = async () => {
      const res = await api(`/admin/api/users?q=${encodeURIComponent(q)}&sort=${encodeURIComponent(sort)}`);
      const items = res.items || [];
      box.innerHTML = `
        <div class="page-head">
          <div>
            <h1 class="page-title">${esc(t("navUsers"))}</h1>
            <p class="page-sub">${esc(t("anonPrivacyNote"))}</p>
          </div>
          <span class="pill">${fmtNum(res.total)}</span>
        </div>
        <div class="toolbar">
          <input id="us-q" class="input" placeholder="${esc(t("searchPh"))}" value="${esc(q)}">
          <select id="us-sort" class="select">
            <option value="recent" ${sort === "recent" ? "selected" : ""}>${esc(t("sortRecent"))}</option>
            <option value="minutes" ${sort === "minutes" ? "selected" : ""}>${esc(t("sortMinutes"))}</option>
            <option value="reports" ${sort === "reports" ? "selected" : ""}>${esc(t("sortReports"))}</option>
            <option value="unread" ${sort === "unread" ? "selected" : ""}>${esc(t("sortUnread"))}</option>
          </select>
        </div>
        <div class="card"><div class="table-wrap">${items.length ? `<table>
          <thead><tr><th>User</th><th>${esc(t("weeks"))}</th><th>${esc(t("minutes"))}</th><th>${esc(t("plays"))}</th><th>Reports</th><th>Crashes</th><th>Unread</th><th>Last Seen</th></tr></thead>
          <tbody>${items.map((u) => `<tr class="clickable" data-u="${esc(u.installHash)}">
            <td><span class="handle-chip">${esc(u.anonHandle)}</span> ${u.lastVersion ? `<span class="muted mono fs-12">v${esc(u.lastVersion)}</span>` : ""}</td>
            <td class="num">${fmtNum(u.weeksCount)}</td>
            <td class="num"><strong>${fmtNum(u.totalMinutes)}</strong></td>
            <td class="num">${fmtNum(u.totalPlays)}</td>
            <td class="num">${fmtNum(u.reportsCount + u.feedbackCount)}</td>
            <td class="num">${fmtNum(u.crashesCount)}</td>
            <td class="num">${u.unreadReplies > 0 ? `<span class="pill danger">${fmtNum(u.unreadReplies)}</span>` : `<span class="muted">-</span>`}</td>
            <td class="num muted">${esc(u.lastSeenMs ? fmtDate(u.lastSeenMs) : (u.lastWeek || "-"))}</td>
          </tr>`).join("")}</tbody>
        </table>` : `<div class="empty">${esc(t("empty"))}</div>`}</div></div>
      `;
      box.querySelector("#us-q").onchange = (e) => { q = e.target.value.trim(); draw(); };
      box.querySelector("#us-sort").onchange = (e) => { sort = e.target.value; draw(); };
      box.querySelectorAll("[data-u]").forEach((tr) => {
        tr.onclick = () => openUserTimelineDrawer(tr.dataset.u);
      });
    };
    await draw();
  }

  async function openUserTimelineDrawer(hash) {
    const u = await api(`/admin/api/users/${encodeURIComponent(hash)}`);
    const tot = u.totals || {};
    const dmHtml = (u.directMessages || []).length
      ? `<div class="thread-box">${u.directMessages.map((m) => `
          <div class="msg-bubble ${esc(m.sender)}">
            <div>${esc(m.body)}</div>
            <div class="msg-meta"><span>${m.sender === "admin" ? "Admin" : esc(u.anonHandle)}</span><span>${esc(fmtDate(m.createdMs))}</span></div>
          </div>`).join("")}</div>`
      : "";
    openDrawer(`${t("anonUser")} ${u.anonHandle}`, `
      <div class="stat-mini">
        <div><strong>${fmtNum(tot.weeks)}</strong><span>${esc(t("weeks"))}</span></div>
        <div><strong>${fmtNum(tot.totalMinutes)}</strong><span>${esc(t("minutes"))}</span></div>
        <div><strong>${fmtNum(tot.totalPlays)}</strong><span>${esc(t("plays"))}</span></div>
        <div><strong>${fmtNum(tot.reports + tot.feedback)}</strong><span>Reports</span></div>
        <div><strong>${fmtNum(tot.crashes)}</strong><span>Crashes</span></div>
        <div><strong>${fmtNum(tot.votes)}</strong><span>Votes</span></div>
      </div>

      <div class="card">
        <strong class="block mb-8">${esc(t("directMsg"))}</strong>
        ${dmHtml}
        <textarea id="ut-dm-body" class="textarea note-sm mb-8" placeholder="${esc(t("replyPh"))}"></textarea>
        <div class="row justify-end">
          <button class="btn btn-sm btn-primary" id="ut-dm-send">${esc(t("sendReply"))}</button>
        </div>
      </div>

      <div class="card">
        <strong class="block mb-10">${esc(t("weeklyReports"))}</strong>
        ${(u.weeklySubmissions || []).length ? u.weeklySubmissions.map((w) => `
          <div class="timeline-item sage">
            <div class="row-between">
              <strong class="mono">${esc(w.week)}</strong>
              <span class="num fs-12 muted">${fmtNum(w.totalMinutes)} ${esc(t("minutes"))} · ${fmtNum(w.totalPlays)} ${esc(t("plays"))}</span>
            </div>
            ${(w.topTracks || []).length ? `<div class="mt-8">${w.topTracks.map((tr) => `<span class="track-chip">${esc(tr.artist ? tr.artist + " — " : "")}${esc(tr.title)} <strong class="mono">×${fmtNum(tr.plays)}</strong></span>`).join("")}</div>` : ""}
          </div>
        `).join("") : `<div class="muted fs-12">${esc(t("empty"))}</div>`}
      </div>

      <div class="card">
        <strong class="block mb-10">${esc(t("reportsHistory"))}</strong>
        ${(u.reports || []).length ? u.reports.map((r) => `
          <div class="timeline-item">
            <div class="row-between">
              <div class="row gap-6"><span class="pill ${esc(r.status)}">${esc(statusLabel(r.status))}</span><strong>${esc(r.category)}</strong></div>
              <span class="num fs-12 muted">${esc(fmtDate(r.created_ms))}</span>
            </div>
            <div class="fs-13 pre-wrap mt-8">${esc(r.body)}</div>
          </div>
        `).join("") : `<div class="muted fs-12">${esc(t("empty"))}</div>`}
      </div>

      ${(u.crashes || []).length ? `
        <div class="card">
          <strong class="block mb-10">${esc(t("crashesHistory"))}</strong>
          ${u.crashes.map((c) => `
            <div class="timeline-item danger">
              <div class="row-between"><strong>${esc(c.exception_type || c.fingerprint)}</strong><span class="pill ${esc(c.status)}">${esc(statusLabel(c.status))}</span></div>
              <div class="crash-frame">${esc(c.top_frame)}</div>
            </div>
          `).join("")}
        </div>
      ` : ""}

      ${(u.votes || []).length ? `
        <div class="card">
          <strong class="block mb-8">${esc(t("votesHistory"))}</strong>
          ${u.votes.map((v) => `<div class="switch-row"><span>${esc(v.title)}</span><span class="pill new">${esc(v.optionLabel)}</span></div>`).join("")}
        </div>
      ` : ""}
    `, (body) => {
      body.querySelector("#ut-dm-send").onclick = async () => {
        const text = body.querySelector("#ut-dm-body").value.trim();
        if (!text) return;
        await api("/admin/api/messages/reply", {
          method: "POST",
          body: { threadType: "direct", threadId: hash, installHash: hash, body: text }
        });
        toast(t("sentReply"));
        openUserTimelineDrawer(hash);
      };
    });
  }

  async function pageListening(box) {
    const res = await api(`/admin/api/listening?calendar=${prefs.cal}`);
    const w = res.wrapped || {};
    const userWeeks = res.userWeeks || [];
    const mNames = MONTHS[prefs.cal][prefs.lang] || MONTHS.jalali.fa;
    box.innerHTML = `
      <div class="page-head">
        <div><h1 class="page-title">${esc(t("navListening"))} · ${fmtNum(res.year)}</h1></div>
      </div>
      <div class="info-banner">${esc(t("listeningDiffNote"))}</div>
      <div class="stats-grid">
        <div class="stat-card"><div class="stat-label">${esc(t("listeners"))}</div><div class="stat-value ember">${fmtNum(w.listeners)}</div></div>
        <div class="stat-card"><div class="stat-label">${esc(t("totalMinutes"))}</div><div class="stat-value">${fmtNum(w.totalMinutes)}</div></div>
        <div class="stat-card"><div class="stat-label">${esc(t("totalPlays"))}</div><div class="stat-value sage">${fmtNum(w.totalPlays)}</div></div>
      </div>
      <div class="card">
        <strong class="block mb-10">${esc(t("monthlyMinutes"))}</strong>
        ${svgBarChart(mNames, w.monthlyMinutes || Array(12).fill(0), 200)}
      </div>
      <div class="two-col">
        <div class="card"><strong class="block mb-8">${esc(t("topTracks"))}</strong>
          ${(w.topTracks || []).length ? `<table><tbody>${w.topTracks.map((tr) => `<tr><td class="num muted">${fmtNum(tr.rank)}</td><td><strong>${esc(tr.title)}</strong> <span class="muted">${esc(tr.artist)}</span></td><td class="num">${fmtNum(tr.plays)}</td></tr>`).join("")}</tbody></table>` : `<div class="empty">${esc(t("empty"))}</div>`}
        </div>
        <div class="card"><strong class="block mb-8">${esc(t("topArtists"))}</strong>
          ${(w.topArtists || []).length ? `<table><tbody>${w.topArtists.map((ar, i) => `<tr><td class="num muted">${fmtNum(i + 1)}</td><td><strong>${esc(ar.artist)}</strong></td><td class="num">${fmtNum(ar.plays)}</td></tr>`).join("")}</tbody></table>` : `<div class="empty">${esc(t("empty"))}</div>`}
        </div>
      </div>
      <div class="card">
        <strong class="block mb-8">${esc(t("perUserWeekly"))}</strong>
        <div class="table-wrap">${userWeeks.length ? `<table>
          <thead><tr><th>User</th><th>Week</th><th>${esc(t("minutes"))}</th><th>${esc(t("plays"))}</th><th>${esc(t("topTracks"))}</th></tr></thead>
          <tbody>${userWeeks.map((uw) => `<tr class="clickable" data-u="${esc(uw.install_hash)}">
            <td><span class="handle-chip">${esc(uw.anonHandle)}</span></td>
            <td class="mono">${esc(uw.week)}</td>
            <td class="num"><strong>${fmtNum(uw.total_minutes)}</strong></td>
            <td class="num">${fmtNum(uw.total_plays)}</td>
            <td>${(uw.topTracks || []).slice(0, 3).map((tr) => `<span class="track-chip">${esc(tr.title)} ×${fmtNum(tr.plays)}</span>`).join("") || `<span class="muted">-</span>`}</td>
          </tr>`).join("")}</tbody>
        </table>` : `<div class="empty">${esc(t("empty"))}</div>`}</div>
      </div>
    `;
    box.querySelectorAll("[data-u]").forEach((tr) => {
      tr.onclick = () => openUserTimelineDrawer(tr.dataset.u);
    });
  }

  async function pageInstalls(box) {
    const d = await api("/admin/api/installs");
    box.innerHTML = `
      <div class="page-head"><h1 class="page-title">${esc(t("navInstalls"))}</h1></div>
      <div class="stats-grid">
        <div class="stat-card"><div class="stat-label">${esc(t("installs"))}</div><div class="stat-value ember">${fmtNum(d.installs)}</div></div>
        <div class="stat-card"><div class="stat-label">${esc(t("active24h"))}</div><div class="stat-value">${fmtNum(d.active24h)}</div></div>
        <div class="stat-card"><div class="stat-label">${esc(t("active7d"))}</div><div class="stat-value">${fmtNum(d.active7d)}</div></div>
        <div class="stat-card"><div class="stat-label">${esc(t("active30d"))}</div><div class="stat-value sage">${fmtNum(d.active30d)}</div></div>
      </div>
      <div class="card">${svgSparkline(d.dailyNew || [], 120)}</div>
      <div class="two-col">
        <div class="card"><strong class="block mb-8">${esc(t("versions"))}</strong>
          <table><tbody>${(d.versions || []).map((v) => `<tr><td class="mono">v${esc(v.version)}</td><td class="num">${fmtNum(v.count)}</td></tr>`).join("")}</tbody></table>
        </div>
        <div class="card"><strong class="block mb-8">${esc(t("channels"))}</strong>
          <table><tbody>${(d.channels || []).map((c) => `<tr><td>${esc(c.channel)}</td><td class="num">${fmtNum(c.count)}</td></tr>`).join("")}</tbody></table>
        </div>
      </div>
    `;
  }

  async function pageAccounts(box) {
    let generatedBanner = null;
    const draw = async () => {
      const d = await api("/admin/api/accounts");
      const resets = d.pendingResets || [];
      const accs = d.accounts || [];
      box.innerHTML = `
        <div class="page-head">
          <h1 class="page-title">${esc(t("navAccounts"))}</h1>
          <button class="btn" id="acc-refresh">${esc(t("refresh"))}</button>
        </div>
        <div class="stats-grid">
          <div class="stat-card"><div class="stat-label">Accounts</div><div class="stat-value ember">${fmtNum(d.totalAccounts)}</div></div>
          <div class="stat-card"><div class="stat-label">${esc(t("active30d"))}</div><div class="stat-value sage">${fmtNum(d.active30d)}</div></div>
          <div class="stat-card"><div class="stat-label">Playlists</div><div class="stat-value">${fmtNum(d.totalPlaylists)}</div></div>
          <div class="stat-card"><div class="stat-label">Favorites</div><div class="stat-value">${fmtNum(d.totalFavorites)}</div></div>
        </div>

        ${generatedBanner ? `
          <div class="reset-code-box">
            <div>
              <div class="fs-12 muted">${esc(t("resetCodeReady"))} ${generatedBanner.username ? `(@${esc(generatedBanner.username)})` : ""}</div>
              <div class="reset-code-val">${esc(generatedBanner.code)}</div>
            </div>
            <button class="btn btn-sm btn-primary" id="acc-copy-rst">${esc(t("copy"))}</button>
          </div>
        ` : ""}

        <div class="card">
          <strong class="block mb-10">${esc(t("resetQueueTitle"))}</strong>
          ${resets.length ? resets.map((r) => `
            <div class="reset-req-card ${r.status === "pending" ? "pending" : ""}">
              <div class="row-between mb-6">
                <div class="row gap-6">
                  <span class="pill ${r.status === "pending" ? "new" : (r.status === "approved" || r.status === "completed" ? "sage" : "danger")}">${esc(r.status)}</span>
                  <strong class="mono">${esc(r.identifier_input)}</strong>
                  ${r.username ? `<span class="pill">@${esc(r.username)}</span>` : `<span class="pill danger">no match</span>`}
                  ${r.anonHandle ? `<span class="handle-chip" data-user="${esc(r.install_hash)}">${esc(r.anonHandle)}</span>` : ""}
                </div>
                <span class="num muted fs-12">${esc(fmtDate(r.created_ms))}</span>
              </div>
              ${r.contact ? `<div class="fs-12 muted">Contact: ${esc(r.contact)}</div>` : ""}
              ${r.note ? `<div class="fs-13 pre-wrap mt-8">${esc(r.note)}</div>` : ""}
              ${r.status === "pending" ? `
                <div class="row gap-6 mt-8">
                  ${r.account_id ? `<button class="btn btn-sm btn-primary" data-rst-approve="${r.id}">${esc(t("approveReset"))}</button>` : ""}
                  ${r.account_id && r.install_hash ? `<button class="btn btn-sm btn-sage" data-rst-approve-dm="${r.id}">${esc(t("approveResetSendInbox"))}</button>` : ""}
                  <button class="btn btn-sm btn-danger" data-rst-reject="${r.id}">${esc(t("rejectReset"))}</button>
                </div>
              ` : ""}
            </div>
          `).join("") : `<div class="muted fs-12">${esc(t("empty"))}</div>`}
        </div>

        <div class="card">
          <strong class="block mb-8">${esc(t("accountsDirectory"))}</strong>
          <div class="table-wrap">${accs.length ? `<table>
            <thead><tr><th>User</th><th>Email</th><th>Auth</th><th>Devices</th><th>Playlists / Favs</th><th>Last Seen</th><th></th></tr></thead>
            <tbody>${accs.map((a) => `<tr>
              <td>
                <div class="row gap-6">
                  <span class="account-avatar-dot">${esc((a.display_name || a.username || "?").slice(0, 1).toUpperCase())}</span>
                  <div>
                    <strong>${esc(a.display_name || a.username || a.account_id.slice(0, 8))}</strong>
                    <div class="fs-12 muted mono">${a.username ? `@${esc(a.username)}` : esc(a.account_id.slice(0, 10))}</div>
                  </div>
                </div>
              </td>
              <td class="fs-12">${esc(a.email || "-")}</td>
              <td><span class="pill ${a.has_password ? "sage" : ""}">${a.has_password ? "Password" : "Legacy Key"}</span></td>
              <td class="num">${fmtNum(a.devices_count)}</td>
              <td class="num">${fmtNum(a.playlists_count)} / ${fmtNum(a.favorites_count)}</td>
              <td class="num muted fs-12">${esc(fmtDate(a.last_seen_ms))}</td>
              <td class="text-end"><button class="btn btn-sm" data-acc-rst="${esc(a.account_id)}">${esc(t("generateResetCode"))}</button></td>
            </tr>`).join("")}</tbody>
          </table>` : `<div class="empty">${esc(t("empty"))}</div>`}</div>
        </div>

        <div class="two-col">
          <div class="card"><strong class="block mb-8">${esc(t("topTracks"))}</strong>
            <table><tbody>${(d.topTracks || []).map((tr) => `<tr><td><strong>${esc(tr.title)}</strong> <span class="muted">${esc(tr.artist)}</span></td><td class="num">${fmtNum(tr.plays)}</td></tr>`).join("") || `<tr><td class="muted">${esc(t("empty"))}</td></tr>`}</tbody></table>
          </div>
          <div class="card"><strong class="block mb-8">Platforms</strong>
            <table><tbody>${(d.platforms || []).map((p) => `<tr><td>${esc(p.platform)}</td><td class="num">${fmtNum(p.count)}</td></tr>`).join("") || `<tr><td class="muted">${esc(t("empty"))}</td></tr>`}</tbody></table>
          </div>
        </div>
      `;

      box.querySelector("#acc-refresh").onclick = () => draw();
      const copyBtn = box.querySelector("#acc-copy-rst");
      if (copyBtn && generatedBanner) {
        copyBtn.onclick = () => {
          navigator.clipboard.writeText(generatedBanner.code);
          toast(t("copied"));
        };
      }
      box.querySelectorAll("[data-user]").forEach((el) => {
        el.onclick = () => openUserTimelineDrawer(el.dataset.user);
      });
      box.querySelectorAll("[data-rst-approve]").forEach((btn) => {
        btn.onclick = async () => {
          const r = await api(`/admin/api/accounts/reset-requests/${btn.dataset.rstApprove}/approve`, {
            method: "POST",
            body: { sendToInbox: false }
          });
          generatedBanner = { code: r.resetCode, username: r.username };
          toast(t("saved"));
          draw();
        };
      });
      box.querySelectorAll("[data-rst-approve-dm]").forEach((btn) => {
        btn.onclick = async () => {
          const r = await api(`/admin/api/accounts/reset-requests/${btn.dataset.rstApproveDm}/approve`, {
            method: "POST",
            body: { sendToInbox: true }
          });
          generatedBanner = { code: r.resetCode, username: r.username };
          toast(t("sentReply"));
          draw();
        };
      });
      box.querySelectorAll("[data-rst-reject]").forEach((btn) => {
        btn.onclick = async () => {
          await api(`/admin/api/accounts/reset-requests/${btn.dataset.rstReject}/reject`, { method: "POST" });
          toast(t("saved"));
          draw();
        };
      });
      box.querySelectorAll("[data-acc-rst]").forEach((btn) => {
        btn.onclick = async () => {
          const r = await api(`/admin/api/accounts/${encodeURIComponent(btn.dataset.accRst)}/reset-code`, { method: "POST" });
          generatedBanner = { code: r.resetCode, username: r.username };
          toast(t("saved"));
          draw();
        };
      });
    };
    await draw();
  }

  async function pageReco(box) {
    const d = await api("/admin/api/reco");
    box.innerHTML = `
      <div class="page-head"><h1 class="page-title">${esc(t("navReco"))}</h1></div>
      <div class="stats-grid">
        <div class="stat-card"><div class="stat-label">Active Contributors</div><div class="stat-value sage">${fmtNum(d.activeContributors)}</div></div>
        <div class="stat-card"><div class="stat-label">Revoked</div><div class="stat-value">${fmtNum(d.revokedContributors)}</div></div>
        <div class="stat-card"><div class="stat-label">Interactions</div><div class="stat-value ember">${fmtNum(d.interactions)}</div></div>
        <div class="stat-card"><div class="stat-label">Tracks</div><div class="stat-value">${fmtNum(d.tracks)}</div></div>
      </div>
      <div class="card"><strong class="block mb-8">Published Models</strong>
        <table><tbody>${(d.models || []).map((m) => `<tr><td class="mono">${esc(m.version)}</td><td class="num muted">${esc(fmtDate(m.created_at_ms))}</td></tr>`).join("") || `<tr><td class="muted">${esc(t("empty"))}</td></tr>`}</tbody></table>
      </div>
    `;
  }

  async function pageSettings(box) {
    const d = await api("/admin/api/settings");
    const st = d.settings || {};
    const fields = [
      ["report", "Shake Bug Reports", "Instant Telegram alert on /report"],
      ["feedback", "User Suggestions", "Instant Telegram alert on /feedback"],
      ["crash_regression", "Crash Regressions", "Alert when a fixed crash reappears in a newer build"],
      ["crash_new", "New Crash Groups", "Alert once per brand-new crash group (off to reduce spam)"],
      ["weekly", "Weekly Listening Pulse", "Per-submission weekly alert (off by default)"],
      ["lyrics_submission", "Lyrics Submissions", "Alert on each new submission"],
      ["lyrics_request", "Lyrics Requests", "Alert on new missing-lyrics request"],
      ["worker_error", "Worker 5xx Errors", "Alert on server exceptions"],
      ["user_reply", "User Inbox Replies", "Instant Telegram alert when a user replies to a broadcast, bug report, or DM"],
      ["account_reset", "Password Reset Requests", "Instant Telegram alert when a user requests a manual password reset"],
      ["daily_digest", "Daily Digest", "One summary message per day when there is activity"],
      ["lyrics_auto_approve", "Lyrics Auto-Approve", "Auto-approve synced lyrics when no live copy exists and submit_count >= 2 (never for auto_pipeline)"]
    ];
    box.innerHTML = `
      <div class="page-head">
        <h1 class="page-title">${esc(t("navSettings"))}</h1>
        <button class="btn" id="tg-test">${esc(t("testTelegram"))}</button>
      </div>
      <div class="card">
        ${fields.map(([k, title, desc]) => `
          <div class="switch-row">
            <div class="switch-label"><strong>${esc(title)}</strong><span>${esc(desc)}</span></div>
            <label class="switch"><input type="checkbox" data-set="${k}" ${st[k] ? "checked" : ""}><span class="slider"></span></label>
          </div>
        `).join("")}
        <div class="row justify-end mt-16">
          <button class="btn btn-primary" id="st-save">${esc(t("save"))}</button>
        </div>
      </div>
    `;
    box.querySelector("#st-save").onclick = async () => {
      const next = {};
      box.querySelectorAll("[data-set]").forEach((i) => { next[i.dataset.set] = i.checked; });
      await api("/admin/api/settings", { method: "PUT", body: next });
      toast(t("saved"));
    };
    box.querySelector("#tg-test").onclick = async () => {
      try { await api("/admin/api/settings/test-telegram", { method: "POST" }); toast("Sent"); }
      catch (ex) { toast(ex.message, "err"); }
    };
  }

  async function pageSecurity(box) {
    const d = await api("/admin/api/sessions");
    const items = d.items || [];
    box.innerHTML = `
      <div class="page-head">
        <h1 class="page-title">${esc(t("navSecurity"))}</h1>
        <button class="btn btn-danger btn-sm" id="sec-rev-all">${esc(t("revokeAll"))}</button>
      </div>
      <div class="card"><div class="table-wrap"><table>
        <thead><tr><th>ID</th><th>Browser</th><th>Last Seen</th><th>Expires</th><th></th></tr></thead>
        <tbody>${items.map((s) => `<tr>
          <td class="mono">${esc(s.id)} ${s.current ? `<span class="pill sage">${esc(t("current"))}</span>` : ""}</td>
          <td>${esc(s.userAgent)}</td>
          <td class="num muted">${esc(fmtDate(s.lastSeenMs))}</td>
          <td class="num muted">${esc(fmtDate(s.expiresMs))}</td>
          <td><button class="btn btn-sm btn-danger" data-rev="${esc(s.id)}">${esc(t("revoke"))}</button></td>
        </tr>`).join("")}</tbody>
      </table></div></div>
    `;
    box.querySelector("#sec-rev-all").onclick = async () => {
      if (!(await confirmDialog({ title: t("revokeAll"), message: t("revokeAll") + "?", danger: true }))) return;
      await api("/admin/api/sessions/all", { method: "DELETE" });
      state.authenticated = false; render();
    };
    box.querySelectorAll("[data-rev]").forEach((b) => {
      b.onclick = async () => {
        await api(`/admin/api/sessions/${b.dataset.rev}`, { method: "DELETE" });
        toast(t("deleted")); renderPage();
      };
    });
  }

  async function pageBackup(box) {
    const [tablesRes, auditRes] = await Promise.all([
      api("/admin/api/export/tables"),
      api("/admin/api/audit?limit=30")
    ]);
    const tables = tablesRes.tables || [];
    const audit = auditRes.items || [];
    box.innerHTML = `
      <div class="page-head">
        <h1 class="page-title">${esc(t("navBackup"))}</h1>
      </div>
      <div class="card">
        <strong class="block mb-6">${esc(t("importLegacyTitle"))}</strong>
        <div class="info-banner"><strong>${esc(t("kvInfoTitle"))}</strong> — ${esc(t("kvInfoBody"))}</div>
        <div class="row">
          ${["installs", "crash", "report", "feedback", "weekly"].map((k) => `<button class="btn btn-sm" data-imp="${k}">Import ${k}</button>`).join("")}
        </div>
        <div id="imp-status" class="muted mt-8 fs-12"></div>
      </div>
      <div class="card">
        <div class="row-between mb-10">
          <strong>Export Tables</strong>
          <button class="btn btn-sm btn-primary" id="dl-all">${esc(t("downloadAll"))}</button>
        </div>
        <div class="table-wrap"><table>
          <thead><tr><th>Table</th><th>Rows</th><th></th></tr></thead>
          <tbody>${tables.map((tb) => `<tr>
            <td class="mono">${esc(tb.name)}</td>
            <td class="num">${fmtNum(tb.count)}</td>
            <td class="text-end">
              <a class="btn btn-sm" href="/admin/api/export?table=${encodeURIComponent(tb.name)}&format=ndjson" target="_blank">NDJSON</a>
              <a class="btn btn-sm" href="/admin/api/export?table=${encodeURIComponent(tb.name)}&format=csv" target="_blank">CSV</a>
            </td>
          </tr>`).join("")}</tbody>
        </table></div>
      </div>
      <div class="card">
        <strong class="block mb-8">${esc(t("auditLog"))}</strong>
        <div class="table-wrap"><table>
          <thead><tr><th>Action</th><th>Target</th><th>Detail</th><th>Date</th></tr></thead>
          <tbody>${audit.map((a) => `<tr>
            <td class="mono">${esc(a.action)}</td>
            <td class="mono">${esc(a.target)}</td>
            <td class="muted">${esc(a.detail)}</td>
            <td class="num muted">${esc(fmtDate(a.created_ms))}</td>
          </tr>`).join("") || `<tr><td colspan="4" class="muted">${esc(t("empty"))}</td></tr>`}</tbody>
        </table></div>
      </div>
    `;
    box.querySelectorAll("[data-imp]").forEach((btn) => {
      btn.onclick = async () => {
        const kind = btn.dataset.imp;
        const st = box.querySelector("#imp-status");
        let cursor = null, total = 0, done = false;
        btn.disabled = true;
        try {
          while (!done) {
            const r = await api("/admin/api/maintenance/import-legacy", { method: "POST", body: { kind, cursor } });
            total += r.imported || 0;
            cursor = r.nextCursor;
            done = r.done;
            st.textContent = `${kind}: imported ${total}...`;
          }
          st.textContent = `${kind}: done (${total} imported).`;
          toast(`${kind}: ${total}`);
        } catch (ex) {
          st.textContent = `Error: ${ex.message}`;
        }
        btn.disabled = false;
      };
    });
    box.querySelector("#dl-all").onclick = async () => {
      for (const tb of tables) {
        if (!tb.count) continue;
        const a = document.createElement("a");
        a.href = `/admin/api/export?table=${encodeURIComponent(tb.name)}&format=ndjson`;
        a.download = `${tb.name}.ndjson`;
        document.body.appendChild(a); a.click(); a.remove();
        await new Promise((r) => setTimeout(r, 250));
      }
      await api("/admin/api/export?final=1");
      toast("Backup complete");
    };
  }

  function render() {
    applyDocAttrs();
    if (!prefs.setupDone) return renderSetup();
    if (!state.authenticated) return renderLogin();
    renderShell();
  }

  document.getElementById("drawer-close").innerHTML = ICONS.close;
  document.getElementById("drawer-close").onclick = closeDrawer;
  document.getElementById("drawer-backdrop").onclick = closeDrawer;
  document.addEventListener("keydown", (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k" && state.authenticated) {
      e.preventDefault();
      openCmdPalette();
    } else if (e.key === "Escape") {
      closeDrawer();
      document.getElementById("cmd-backdrop").classList.add("hidden");
    }
  });

  async function boot() {
    applyDocAttrs();
    const h = location.hash.replace(/^#\/?/, "");
    if (h) state.route = h;
    try {
      const me = await api("/admin/api/me");
      state.authenticated = true;
      state.csrf = me.csrf || "";
      state.settings = me.settings || {};
      state.sessionInfo = me.sessionInfo || null;
      state.telegramConfigured = Boolean(me.telegramConfigured);
      state.recoveryConfigured = Boolean(me.recoveryConfigured);
    } catch {
      state.authenticated = false;
    }
    render();
  }

  boot();
})();
