package com.jx.bearerm;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BeaRerM - reads per-SIM EPS/5GS bearer QoS straight from the modem.
 *
 * Android's public telephony APIs never expose QCI, and on MediaTek platforms
 * dumpsys carries no QoS fields at all. The values here come from 3GPP TS 27.007
 * AT commands issued over the MediaTek AT channel at /dev/ttyC0, which requires root.
 */
public class MainActivity extends Activity {

    // ================================================================
    // i18n
    // To add a language: append one entry to LANGS and one string to
    // every array in STR, keeping the same column order.
    // ================================================================
    static final int EN = 0, ZH_CN = 1, ZH_TW = 2;
    static final String[] LANGS = {"EN", "简", "繁"};
    static int lang = EN;

    static final Map<String, String[]> STR = new HashMap<String, String[]>();

    static void def(String k, String en, String cn, String tw) {
        STR.put(k, new String[]{en, cn, tw});
    }

    static {
        def("subtitle", "Baseband bearer QoS probe", "基带承载 QoS 探针", "基頻承載 QoS 探針");
        def("refresh", "Probe", "重新探测", "重新探測");
        def("probing", "Probing", "探测中", "探測中");
        def("preparing", "Preparing", "准备中", "準備中");
        def("tip", "Tip", "小知识", "小知識");
        def("open_ch", "open channel", "打开通道", "開啟通道");
        def("reset_ch", "reset channel to SIM1", "复位通道到 SIM1", "復位通道到 SIM1");
        def("scan_ch", "scan", "扫描", "掃描");
        def("single_stack", "single stack", "单协议栈", "單協定堆疊");
        def("no_node_title", "No AT channel found", "未找到 AT 通道", "未找到 AT 通道");
        def("no_node_body",
            "None of the candidate device nodes answered an AT command. Many modern "
                + "Qualcomm devices expose no AT interface to the application processor "
                + "at all, in which case this tool cannot work on them. Nodes tried:",
            "所有候选设备节点都不应答 AT 命令。不少现代高通机型根本不向应用处理器暴露 AT 接口，"
                + "这种情况下本工具无法工作。已尝试的节点：",
            "所有候選裝置節點都不回應 AT 命令。不少現代高通機型根本不向應用處理器暴露 AT 介面，"
                + "這種情況下本工具無法運作。已嘗試的節點：");
        def("probed_at", "Probed at", "探测于", "探測於");
        def("sims_found", "SIM(s) found", "张卡", "張卡");
        def("probe_failed", "Probe failed", "探测失败", "探測失敗");

        def("root_title", "Root required", "需要 root", "需要 root");
        def("root_body",
            "This app declares no Android permissions. Everything is read from the "
                + "baseband AT channel through su. Allow the superuser request for BeaRerM.",
            "本应用不申请任何 Android 权限，全部数据经 su 从基带 AT 通道读取。"
                + "请在超级用户管理中允许 BeaRerM 的请求。",
            "本應用不申請任何 Android 權限，全部資料經 su 從基頻 AT 通道讀取。"
                + "請在超級使用者管理中允許 BeaRerM 的請求。");
        def("open_fail_title", "Cannot open /dev/ttyC0", "无法打开 /dev/ttyC0", "無法開啟 /dev/ttyC0");
        def("open_fail_body",
            "su was granted but the AT channel could not be opened. It may be held by "
                + "rild, or this device exposes its AT node elsewhere. List the candidates with:",
            "su 已获得，但 AT 通道打不开。可能被 rild 独占，或本机 AT 节点不在这个位置。"
                + "列出候选节点：",
            "su 已取得，但 AT 通道開不了。可能被 rild 獨佔，或本機 AT 節點不在這個位置。"
                + "列出候選節點：");
        def("no_sim", "No registered SIM", "未检测到已注册的 SIM", "未偵測到已註冊的 SIM");
        def("no_sim_body",
            "The AT channel works but neither protocol stack returned +COPS. "
                + "Usually means no SIM, not registered, or airplane mode.",
            "AT 通道可用，但两个协议栈都没有返回 +COPS。通常表示卡未插好、未注册，或处于飞行模式。",
            "AT 通道可用，但兩個協定堆疊都沒有回傳 +COPS。通常表示卡未插好、未註冊，或處於飛航模式。");

        def("role_data", "Has data bearer", "有上网承载", "有上網承載");
        def("role_ims", "IMS only", "仅 IMS", "僅 IMS");
        def("stack", "Stack", "协议栈", "協定堆疊");
        def("act", "Access technology", "接入技术", "接入技術");
        def("bearers", "Bearers", "承载", "承載");
        def("net_assigned", "is the network-assigned value",
            "为网络实际下发值", "為網路實際下發值");
        def("no_bearer", "No active bearer", "无已激活的承载", "無已啟用的承載");
        def("unnamed", "(unnamed)", "(未命名)", "(未命名)");
        def("eps_bearer", "EPS bearer", "EPS bearer", "EPS bearer");
        def("pdu_session", "PDU session", "PDU 会话", "PDU 工作階段");
        def("inactive", "inactive", "未激活", "未啟用");

        def("reg0", "not registered, not searching", "未注册 · 未搜索", "未註冊 · 未搜尋");
        def("reg1", "registered, home", "已注册 · 归属网络", "已註冊 · 歸屬網路");
        def("reg2", "not registered, searching", "未注册 · 搜索中", "未註冊 · 搜尋中");
        def("reg3", "registration denied", "注册被拒绝", "註冊被拒絕");
        def("reg5", "registered, roaming", "已注册 · 漫游", "已註冊 · 漫遊");

        def("op_cmcc", "China Mobile", "中国移动", "中國移動");
        def("op_cucc", "China Unicom", "中国联通", "中國聯通");
        def("op_ctcc", "China Telecom", "中国电信", "中國電信");
        def("op_cbn", "China Broadnet", "中国广电", "中國廣電");

        def("q1", "conversational voice, GBR", "会话语音 · GBR", "會話語音 · GBR");
        def("q2", "conversational video, GBR", "会话视频 · GBR", "會話視訊 · GBR");
        def("q3", "real-time gaming, GBR", "实时游戏 · GBR", "即時遊戲 · GBR");
        def("q4", "non-conversational video, GBR", "非会话视频 · GBR", "非會話視訊 · GBR");
        def("q5", "IMS signalling", "IMS 信令", "IMS 信令");
        def("q6", "default bearer, priority 6 (high)",
            "默认承载 · 优先级 6（高档）", "預設承載 · 優先級 6（高檔）");
        def("q7", "voice / video streaming", "语音 / 视频流", "語音 / 視訊串流");
        def("q8", "default bearer, priority 8 (mid)",
            "默认承载 · 优先级 8（中档）", "預設承載 · 優先級 8（中檔）");
        def("q9", "default bearer, priority 9 (baseline)",
            "默认承载 · 优先级 9（基准档）", "預設承載 · 優先級 9（基準檔）");
        def("qx", "non-standard value", "非标准值", "非標準值");

        def("legend_title", "How to read this", "怎么读", "怎麼讀");
        def("lg9", "baseline internet bearer, first to be throttled under load",
            "上网默认承载的基准档，拥塞时最先被降速",
            "上網預設承載的基準檔，壅塞時最先被降速");
        def("lg8", "mid internet bearer, scheduled ahead of 9",
            "上网默认承载中档，调度优先于 9",
            "上網預設承載中檔，排程優先於 9");
        def("lg6", "high internet bearer", "上网默认承载高档", "上網預設承載高檔");
        def("lg5", "IMS signalling only, unrelated to throughput",
            "IMS 信令专用，与网速无关", "IMS 信令專用，與網速無關");
        def("lg1", "VoLTE voice only, appears during a call",
            "VoLTE 语音专用，通话时才出现", "VoLTE 語音專用，通話時才出現");
        def("legend_note",
            "QCI 8 and 9 share the same packet delay budget (300 ms) and error loss rate "
                + "(1e-6). Only scheduling priority differs, and only under congestion.\n\n"
                + "APN-AMBR is a hard aggregate cap; on an idle network it bounds peak "
                + "throughput more than QCI does.\n\n"
                + "Both are subscription data held in the core network. A handset can read "
                + "them but never change them.",
            "QCI 8 与 9 的时延预算（300 ms）和误包率（1e-6）完全相同，"
                + "唯一差别是调度优先级，且只在拥塞时体现。\n\n"
                + "APN-AMBR 是聚合速率硬上限，网络空闲时它比 QCI 更决定峰值。\n\n"
                + "两者都是签约数据，存放在核心网侧，终端只能读不能改。",
            "QCI 8 與 9 的時延預算（300 ms）和誤包率（1e-6）完全相同，"
                + "唯一差別是排程優先級，且只在壅塞時體現。\n\n"
                + "APN-AMBR 是聚合速率硬上限，網路閒置時它比 QCI 更決定峰值。\n\n"
                + "兩者都是簽約資料，存放在核心網側，終端只能讀不能改。");
        def("source", "Source  +CGEQOSRDP / +CGCONTRDP  ·  3GPP TS 27.007",
            "数据源  +CGEQOSRDP / +CGCONTRDP  ·  3GPP TS 27.007",
            "資料來源  +CGEQOSRDP / +CGCONTRDP  ·  3GPP TS 27.007");

        def("t1",
            "+CGEQOSRDP returns the QoS the network actually assigned, not what the "
                + "terminal requested. It is authoritative, not an estimate.",
            "+CGEQOSRDP 读的是网络实际下发的 QoS，不是终端请求值 —— 权威数据，不是估算。",
            "+CGEQOSRDP 讀的是網路實際下發的 QoS，不是終端請求值 —— 權威資料，不是估算。");
        def("t2",
            "QCI 8 and 9 have identical delay budget and error rate. Only scheduling "
                + "priority differs, and it matters solely when the cell is congested.",
            "QCI 8 与 9 的时延预算和误包率完全相同，唯一差别是调度优先级，只在小区拥塞时才有意义。",
            "QCI 8 與 9 的時延預算和誤包率完全相同，唯一差別是排程優先級，只在細胞壅塞時才有意義。");
        def("t3",
            "APN-AMBR is a hard aggregate cap. On an uncongested network it bounds your "
                + "peak throughput more than QCI does.",
            "APN-AMBR 是聚合速率硬上限。网络不拥塞时，它比 QCI 更决定你的峰值。",
            "APN-AMBR 是聚合速率硬上限。網路不壅塞時，它比 QCI 更決定你的峰值。");
        def("t4",
            "On 5G SA the parameter is called 5QI; on NSA and LTE it is QCI. Same AT "
                + "command, meaning follows the core network.",
            "5G SA 下这个参数叫 5QI，NSA / LTE 下叫 QCI —— 同一条 AT 命令，含义随核心网而变。",
            "5G SA 下這個參數叫 5QI，NSA / LTE 下叫 QCI —— 同一條 AT 命令，含義隨核心網而變。");
        def("t5",
            "An empty EPS bearer id in +CGCONTRDP indicates 5GS: PDU sessions use QFI, "
                + "not EPS bearer identities.",
            "+CGCONTRDP 的 EPS bearer id 为空是 5GS 的特征：PDU 会话用 QFI，没有 EPS 承载编号。",
            "+CGCONTRDP 的 EPS bearer id 為空是 5GS 的特徵：PDU 工作階段用 QFI，沒有 EPS 承載編號。");
        def("t6",
            "IMS always sits on QCI 5. A VoLTE call adds a temporary QCI 1 GBR bearer "
                + "for the duration of the call.",
            "IMS 承载固定 QCI 5。打 VoLTE 时网络会临时新建一条 QCI 1 的 GBR 专用承载。",
            "IMS 承載固定 QCI 5。撥 VoLTE 時網路會臨時新建一條 QCI 1 的 GBR 專用承載。");
        def("t7",
            "QCI 6, 8 and 9 are all default internet bearers. Operators use them as "
                + "subscriber tiers, with 9 as the baseline.",
            "QCI 6 / 8 / 9 都属于默认上网承载，运营商用它给用户分档，9 是基准档。",
            "QCI 6 / 8 / 9 都屬於預設上網承載，電信商用它給使用者分檔，9 是基準檔。");
        def("t8",
            "MediaTek's dumpsys telephony carries no QoS fields at all. That is why this "
                + "tool has to talk to the baseband directly.",
            "MediaTek 平台的 dumpsys telephony 完全不含 QoS 字段 —— 这就是本工具必须直连基带的原因。",
            "MediaTek 平台的 dumpsys telephony 完全不含 QoS 欄位 —— 這就是本工具必須直連基頻的原因。");
    }

    static String t(String key) {
        String[] v = STR.get(key);
        if (v == null) return key;
        return v[lang < v.length ? lang : EN];
    }

    static final String[] TIP_KEYS = {"t1", "t2", "t3", "t4", "t5", "t6", "t7", "t8"};

    static void detectLang() {
        Locale loc = Locale.getDefault();
        if (!"zh".equals(loc.getLanguage())) { lang = EN; return; }
        String sc = loc.getScript(), co = loc.getCountry();
        lang = ("Hant".equals(sc) || "TW".equals(co) || "HK".equals(co) || "MO".equals(co))
                ? ZH_TW : ZH_CN;
    }

    // ================================================================
    // Palette
    // ================================================================
    static final int BG     = 0xFF0D1017;
    static final int CARD   = 0xFF151A22;
    static final int SUB    = 0xFF1B222C;
    static final int BORDER = 0xFF232B37;
    static final int TXT    = 0xFFE9EFF6;
    static final int DIM    = 0xFF8794A6;
    static final int FAINT  = 0xFF5C6879;
    static final int ACCENT = 0xFF3FB6F5;
    static final int OK     = 0xFF3FB950;
    static final int ERR    = 0xFFF85149;

    static final String MONO = "monospace";

    float dens;
    LinearLayout content;
    TextView statusTv, refreshBtn, langBtn, titleTv, subTv;
    final Handler ui = new Handler(Looper.getMainLooper());
    volatile boolean busy = false;

    View probeCard;
    ProgressBar bar;
    TextView stepTv, pctTv, logTv, tipTv;
    final ArrayList<String> logLines = new ArrayList<String>();
    int tipIdx = 0;
    Runnable tipTick;

    List<Sim> lastSims = null;
    String lastStamp = null;

    // ================================================================
    // Lifecycle
    // ================================================================
    SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("bearerm", MODE_PRIVATE);
        // Follow the system locale unless the user picked a language by hand.
        int saved = prefs.getInt("lang", -1);
        if (saved >= 0 && saved < LANGS.length) lang = saved; else detectLang();
        dens = getResources().getDisplayMetrics().density;

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(20), dp(16), dp(28));
        sv.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(sv);
        buildChrome();
        probeAsync();
    }

    void buildChrome() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titleTv = tv("BeaRerM", 25, TXT, true, false);
        titleTv.setLetterSpacing(0.02f);
        subTv = tv(t("subtitle"), 12, FAINT, false, false);
        subTv.setPadding(0, dp(3), 0, 0);
        titles.addView(titleTv);
        titles.addView(subTv);
        head.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        langBtn = tv(LANGS[lang], 12, DIM, false, true);
        langBtn.setPadding(dp(11), dp(9), dp(11), dp(9));
        langBtn.setBackground(pill(SUB, BORDER, 10));
        langBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { cycleLang(); }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.rightMargin = dp(8);
        head.addView(langBtn, glp);

        refreshBtn = tv(t("refresh"), 13, ACCENT, false, true);
        refreshBtn.setPadding(dp(16), dp(9), dp(16), dp(9));
        refreshBtn.setBackground(pill(SUB, BORDER, 10));
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { probeAsync(); }
        });
        head.addView(refreshBtn);

        content.addView(head);

        statusTv = tv("", 12, DIM, false, true);
        statusTv.setPadding(0, dp(14), 0, 0);
        content.addView(statusTv);
    }

    /** Switch language and re-render the cached result without re-probing. */
    void cycleLang() {
        if (busy) return;
        lang = (lang + 1) % LANGS.length;
        prefs.edit().putInt("lang", lang).apply();
        langBtn.setText(LANGS[lang]);
        subTv.setText(t("subtitle"));
        refreshBtn.setText(t("refresh"));
        clearCards();
        if (lastSims != null) {
            setStatus(t("probed_at") + " " + lastStamp + "  ·  "
                    + lastSims.size() + " " + t("sims_found"), OK);
            for (Sim s : lastSims) content.addView(simCard(s));
            content.addView(legendCard());
        }
    }

    // ================================================================
    // Probe
    // ================================================================
    static final int TOTAL_STEPS = 21;

    /**
     * Candidate AT nodes, ordered by how likely they are to answer.
     * The queries themselves are standard 3GPP TS 27.007 and work on any modem that
     * speaks AT; only the node path and the dual-SIM switch are vendor specific.
     *   ttyC*        MediaTek CCCI (ttyC2 is normally held by rild)
     *   smd*, at_*   Qualcomm shared-memory / AT bridges
     *   ttyACM*      Samsung and various USB-CDC modems
     *   stty_lte*    Unisoc
     */
    static final String[] AT_NODES = {
        "/dev/ttyC0", "/dev/ttyC1", "/dev/ttyC3", "/dev/ttyC5", "/dev/ttyC6",
        "/dev/smd7", "/dev/smd8", "/dev/smd11", "/dev/at_usb0", "/dev/at_mdm0",
        "/dev/ttyACM0", "/dev/ttyACM1", "/dev/ttyACM2",
        "/dev/stty_lte0", "/dev/stty_lte1",
        "/dev/ttyUSB0", "/dev/ttyUSB2", "/dev/ttyGS0",
    };

    /**
     * Phase 1 scans for a node that answers AT, then tests whether the modem supports
     * the MediaTek +ESUO stack switch. If it does, both SIM stacks are probed; if not,
     * the modem is queried once as a single stack.
     *
     * Every step prints "@@P|index|total|label" so the UI can follow along live.
     * Labels are language neutral; @SCAN, @OPEN and @RESET are localised on arrival.
     *
     * @param hint a previously discovered node to try first, or null
     */
    static String probeScript(String hint) {
        StringBuilder cand = new StringBuilder();
        if (hint != null && hint.length() > 0) cand.append(hint).append(' ');
        for (String n : AT_NODES) {
            if (!n.equals(hint)) cand.append(n).append(' ');
        }
        return
            "N=0\n" +
            "TOT=12\n" +
            "step(){ N=$((N+1)); echo \"@@P|$N|$TOT|$1\"; }\n" +
            // Opens a node, sends one command, returns its reply on stdout.
            "ask(){\n" +
            "  D=$1; C=$2; W=$3\n" +
            "  O=/data/local/tmp/.brmq\n" +
            "  : > $O\n" +
            "  exec 3<>\"$D\" 2>/dev/null || return 1\n" +
            "  cat <&3 >> $O &\n" +
            "  R=$!\n" +
            "  printf '%s\\r' \"$C\" >&3\n" +
            "  sleep $W\n" +
            "  kill $R 2>/dev/null\n" +
            "  exec 3>&-\n" +
            "  cat $O\n" +
            "  rm -f $O\n" +
            "}\n" +
            "NODE=\"\"\n" +
            "for d in " + cand.toString().trim() + "; do\n" +
            "  [ -e \"$d\" ] || continue\n" +
            "  step \"@SCAN $d\"\n" +
            "  if ask \"$d\" AT 0.7 | grep -q OK; then NODE=\"$d\"; break; fi\n" +
            "done\n" +
            "[ -n \"$NODE\" ] || { echo '@@NONODE'; exit 0; }\n" +
            "echo \"@@NODE $NODE\"\n" +
            // +ESUO is MediaTek only. Its absence just means one stack to read.
            "step \"AT+ESUO=?\"\n" +
            "if ask \"$NODE\" 'AT+ESUO=?' 0.8 | grep -q '+ESUO'; then STACKS=\"4 5\"; else STACKS=\"0\"; fi\n" +
            "SN=$(set -- $STACKS; echo $#)\n" +
            "TOT=$((N + SN * 10 + 1))\n" +
            "probe(){\n" +
            "  S=$1\n" +
            "  if [ \"$S\" = 0 ]; then L=\"SIM\"; SET=\"\"; else L=\"SIM$((S-3))\"; SET=\"AT+ESUO=$S\"; fi\n" +
            "  O=/data/local/tmp/.brm$S\n" +
            "  : > $O\n" +
            "  step \"$L @OPEN\"\n" +
            "  exec 3<>\"$NODE\" 2>/dev/null || { echo '@@OPENFAIL'; return 1; }\n" +
            "  cat <&3 >> $O &\n" +
            "  R=$!\n" +
            "  for c in $SET \"AT+COPS?\" \"AT+CEREG?\" \"AT+CGDCONT?\" \"AT+CGCONTRDP\" \\\n" +
            "           \"AT+CGEQOSRDP=0\" \"AT+CGEQOSRDP=1\" \"AT+CGEQOSRDP=2\" \"AT+CGEQOSRDP=3\"; do\n" +
            "    step \"$L  $c\"\n" +
            "    printf '%s\\r' \"$c\" >&3\n" +
            "    sleep 0.9\n" +
            "  done\n" +
            "  sleep 1.1\n" +
            "  kill $R 2>/dev/null\n" +
            "  exec 3>&-\n" +
            "  echo \"@@STACK $S\"\n" +
            "  cat $O\n" +
            "  rm -f $O\n" +
            "}\n" +
            "for s in $STACKS; do probe $s; done\n" +
            // Leave the channel bound back to SIM1 when we switched it.
            "if [ \"$STACKS\" != \"0\" ]; then\n" +
            "  step \"@RESET\"\n" +
            "  ask \"$NODE\" 'AT+ESUO=4' 0.4 >/dev/null\n" +
            "fi\n" +
            "echo '@@DONE'\n";
    }

    interface OnStep {
        void step(int n, int total, String label);
    }

    /** Runs the script as root, streaming @@P lines to the callback as they arrive. */
    static String runAsRoot(String script, OnStep cb) throws Exception {
        ProcessBuilder pb = new ProcessBuilder("su");
        pb.redirectErrorStream(true);
        Process p = pb.start();
        OutputStream os = p.getOutputStream();
        os.write(script.getBytes("UTF-8"));
        os.write("\nexit\n".getBytes("UTF-8"));
        os.flush();

        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
        String ln;
        while ((ln = br.readLine()) != null) {
            if (ln.startsWith("@@P|")) {
                String[] f = ln.substring(4).split("\\|", 3);
                if (f.length == 3 && cb != null) {
                    try {
                        cb.step(Integer.parseInt(f[0].trim()),
                                Integer.parseInt(f[1].trim()), f[2]);
                    } catch (NumberFormatException ignored) { }
                }
                continue;
            }
            sb.append(ln).append('\n');
        }
        p.waitFor();
        return sb.toString();
    }

    void probeAsync() {
        if (busy) return;
        busy = true;
        refreshBtn.setAlpha(0.4f);
        langBtn.setAlpha(0.4f);
        clearCards();
        setStatus(t("probing"), ACCENT);
        logLines.clear();
        showProbeCard();
        startTips();

        new Thread(new Runnable() {
            public void run() {
                String raw;
                try {
                    raw = runAsRoot(probeScript(prefs.getString("at_node", null)), new OnStep() {
                        public void step(final int n, final int total, final String label) {
                            ui.post(new Runnable() {
                                public void run() { onStep(n, total, label); }
                            });
                        }
                    });
                } catch (Throwable e) {
                    raw = "@@EXC " + e;
                }
                final String out = raw;
                ui.post(new Runnable() {
                    public void run() {
                        stopTips();
                        hideProbeCard();
                        refreshBtn.setAlpha(1f);
                        langBtn.setAlpha(1f);
                        render(out);
                    }
                });
            }
        }).start();
    }

    // ================================================================
    // Live progress
    // ================================================================
    void showProbeCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(pill(CARD, BORDER, 16));
        c.setPadding(dp(16), dp(15), dp(16), dp(15));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        c.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        stepTv = tv(t("preparing"), 13, TXT, false, true);
        top.addView(stepTv, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pctTv = tv("0%", 13, ACCENT, true, true);
        top.addView(pctTv);
        c.addView(top);

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(TOTAL_STEPS);
        bar.setProgress(0);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        blp.topMargin = dp(12);
        bar.setLayoutParams(blp);
        c.addView(bar);

        logTv = tv("", 10, FAINT, false, true);
        logTv.setPadding(dp(11), dp(10), dp(11), dp(10));
        logTv.setBackground(pill(0xFF10141B, BORDER, 8));
        logTv.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(13);
        logTv.setLayoutParams(llp);
        c.addView(logTv);

        LinearLayout tipBox = new LinearLayout(this);
        tipBox.setOrientation(LinearLayout.VERTICAL);
        tipBox.setBackground(pill(shade(ACCENT, 0.08f), shade(ACCENT, 0.26f), 10));
        tipBox.setPadding(dp(12), dp(11), dp(12), dp(11));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(13);
        tipBox.setLayoutParams(tlp);
        tipBox.addView(tv(t("tip"), 10, ACCENT, true, true));
        tipTv = tv(t(TIP_KEYS[0]), 12, DIM, false, false);
        tipTv.setPadding(0, dp(7), 0, 0);
        tipTv.setLineSpacing(dp(4), 1f);
        tipBox.addView(tipTv);
        c.addView(tipBox);

        probeCard = c;
        content.addView(c);
    }

    void onStep(int n, int total, String label) {
        if (bar == null) return;
        String shown = label.replace("@OPEN", t("open_ch"))
                            .replace("@RESET", t("reset_ch"))
                            .replace("@SCAN", t("scan_ch"));
        bar.setMax(total);
        bar.setProgress(n);
        pctTv.setText(Math.round(n * 100f / total) + "%");
        stepTv.setText(shown);

        logLines.add(shown);
        while (logLines.size() > 6) logLines.remove(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < logLines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(i == logLines.size() - 1 ? "> " : "  ").append(logLines.get(i));
        }
        logTv.setText(sb.toString());
    }

    void hideProbeCard() {
        if (probeCard != null) content.removeView(probeCard);
        probeCard = null;
        bar = null;
        stepTv = pctTv = logTv = tipTv = null;
    }

    void startTips() {
        tipIdx = 0;
        tipTick = new Runnable() {
            public void run() {
                if (tipTv == null) return;
                tipIdx = (tipIdx + 1) % TIP_KEYS.length;
                tipTv.setText(t(TIP_KEYS[tipIdx]));
                ui.postDelayed(this, 3800);
            }
        };
        ui.postDelayed(tipTick, 3800);
    }

    void stopTips() {
        if (tipTick != null) ui.removeCallbacks(tipTick);
        tipTick = null;
    }

    // ================================================================
    // Model and parsing
    // ================================================================
    static class Bearer {
        String cid = "";
        String bearerId = "";
        String apn = "";
        String qci = "";
        String dlAmbr = "", ulAmbr = "";
        boolean gbr = false;
        boolean active = false;
    }

    static class Sim {
        int stack;
        boolean present = false;
        String plmn = "";
        int act = -1;
        int cereg = -1;
        boolean isData = false;
        List<Bearer> bearers = new ArrayList<Bearer>();
    }

    static Bearer slot(Map<String, Bearer> m, String cid) {
        Bearer b = m.get(cid);
        if (b == null) { b = new Bearer(); b.cid = cid; m.put(cid, b); }
        return b;
    }

    static Sim parseStack(int stack, String raw) {
        Sim s = new Sim();
        s.stack = stack;

        Matcher m = Pattern.compile("\\+COPS:\\s*\\d+,\\d+,\"(\\d+)\",(\\d+)").matcher(raw);
        if (m.find()) {
            s.plmn = m.group(1);
            s.act = Integer.parseInt(m.group(2));
            s.present = true;
        }
        m = Pattern.compile("\\+CEREG:\\s*\\d+,(\\d+)").matcher(raw);
        if (m.find()) s.cereg = Integer.parseInt(m.group(1));

        Map<String, Bearer> map = new LinkedHashMap<String, Bearer>();

        m = Pattern.compile("\\+CGDCONT:\\s*(\\d+),\"([^\"]*)\",\"([^\"]*)\"").matcher(raw);
        while (m.find()) slot(map, m.group(1)).apn = m.group(3);

        // Second field is the EPS bearer id; it is empty under 5GS.
        m = Pattern.compile("\\+CGCONTRDP:\\s*(\\d+),(\\d*),\"([^\"]*)\"").matcher(raw);
        while (m.find()) {
            Bearer b = slot(map, m.group(1));
            b.bearerId = m.group(2);
            b.active = true;
            String apn = m.group(3);
            int cut = apn.indexOf(".MNC");
            if (cut > 0) apn = apn.substring(0, cut);
            if (apn.length() > 0) b.apn = apn;
        }

        // +CGEQOSRDP: cid,QCI,DL_GBR,UL_GBR,DL_MBR,UL_MBR,DL_AMBR,UL_AMBR
        m = Pattern.compile("\\+CGEQOSRDP:\\s*([^\\r\\n]+)").matcher(raw);
        while (m.find()) {
            String[] f = m.group(1).trim().split(",", -1);
            if (f.length < 2) continue;
            Bearer b = slot(map, f[0].trim());
            b.qci = f[1].trim();
            if (f.length >= 4) b.gbr = !f[2].trim().isEmpty() || !f[3].trim().isEmpty();
            if (f.length >= 8) { b.dlAmbr = f[6].trim(); b.ulAmbr = f[7].trim(); }
        }

        for (Bearer b : map.values()) {
            s.bearers.add(b);
            if (b.active && !b.apn.toLowerCase(Locale.US).startsWith("ims")) s.isData = true;
        }
        return s;
    }

    // ================================================================
    // Lookup tables
    // ================================================================
    static String opName(String plmn) {
        if (plmn == null) return "";
        if (plmn.equals("46000") || plmn.equals("46002") || plmn.equals("46004")
                || plmn.equals("46007") || plmn.equals("46008") || plmn.equals("46013")
                || plmn.equals("46020")) return t("op_cmcc");
        if (plmn.equals("46001") || plmn.equals("46006") || plmn.equals("46009")
                || plmn.equals("46010")) return t("op_cucc");
        if (plmn.equals("46003") || plmn.equals("46005") || plmn.equals("46011")
                || plmn.equals("46012")) return t("op_ctcc");
        if (plmn.equals("46015")) return t("op_cbn");
        return "PLMN " + plmn;
    }

    static int opColor(String plmn) {
        String n = opName(plmn);
        if (n.equals(t("op_cmcc"))) return 0xFF2E9BE0;
        if (n.equals(t("op_cucc"))) return 0xFFE8624A;
        if (n.equals(t("op_ctcc"))) return 0xFF3FB950;
        if (n.equals(t("op_cbn"))) return 0xFFC77DFF;
        return DIM;
    }

    /** 3GPP TS 27.007 +COPS access technology codes. */
    static String actName(int a) {
        switch (a) {
            case 0:  return "GSM";
            case 2:  return "UTRAN";
            case 3:  return "GSM / EGPRS";
            case 4:  return "UTRAN / HSDPA";
            case 5:  return "UTRAN / HSUPA";
            case 6:  return "UTRAN / HSPA";
            case 7:  return "LTE";
            case 9:  return "LTE NB-S1";
            case 10: return "LTE on 5GC";
            case 11: return "NR on 5GC  ·  5G SA";
            case 12: return "NG-RAN";
            case 13: return "EN-DC  ·  5G NSA";
            default: return a < 0 ? "-" : "AcT " + a;
        }
    }

    static boolean isSa(int act) { return act == 11 || act == 12; }

    static String qosLabel(int act) { return isSa(act) ? "5QI" : "QCI"; }

    static String qciMeaning(String q) {
        if (q == null || q.isEmpty()) return "";
        if (q.equals("1")) return t("q1");
        if (q.equals("2")) return t("q2");
        if (q.equals("3")) return t("q3");
        if (q.equals("4")) return t("q4");
        if (q.equals("5")) return t("q5");
        if (q.equals("6")) return t("q6");
        if (q.equals("7")) return t("q7");
        if (q.equals("8")) return t("q8");
        if (q.equals("9")) return t("q9");
        return t("qx");
    }

    static int qciColor(String q) {
        if (q == null || q.isEmpty()) return FAINT;
        if (q.equals("1")) return 0xFFC77DFF;
        if (q.equals("2") || q.equals("3") || q.equals("4")) return 0xFF9C7BFF;
        if (q.equals("5")) return 0xFF3FB6F5;
        if (q.equals("6")) return 0xFF3FB950;
        if (q.equals("7")) return 0xFF2DD4BF;
        if (q.equals("8")) return 0xFFE3B341;
        if (q.equals("9")) return 0xFFF0883E;
        return DIM;
    }

    static String regName(int c) {
        switch (c) {
            case 0: return t("reg0");
            case 1: return t("reg1");
            case 2: return t("reg2");
            case 3: return t("reg3");
            case 5: return t("reg5");
            default: return c < 0 ? "-" : "state " + c;
        }
    }

    static String rate(String kbps) {
        if (kbps == null || kbps.isEmpty()) return "-";
        try {
            long v = Long.parseLong(kbps.trim());
            if (v >= 1000) {
                double mb = v / 1000.0;
                return mb >= 100 ? String.format(Locale.US, "%.0f Mbps", mb)
                                 : String.format(Locale.US, "%.1f Mbps", mb);
            }
            return v + " kbps";
        } catch (NumberFormatException e) {
            return kbps;
        }
    }

    // ================================================================
    // Rendering
    // ================================================================
    void render(String raw) {
        busy = false;
        clearCards();

        if (raw.contains("@@EXC") || raw.contains("Permission denied")
                || raw.contains("not found") || !raw.contains("@@STACK")) {
            setStatus(t("probe_failed"), ERR);
            content.addView(errorCard(t("root_title"), t("root_body"), raw));
            return;
        }
        if (raw.contains("@@NONODE")) {
            setStatus(t("probe_failed"), ERR);
            StringBuilder tried = new StringBuilder();
            for (String n : AT_NODES) {
                if (tried.length() > 0) tried.append('\n');
                tried.append(n);
            }
            content.addView(errorCard(t("no_node_title"), t("no_node_body"), tried.toString()));
            return;
        }
        if (raw.contains("@@OPENFAIL")) {
            setStatus(t("probe_failed"), ERR);
            content.addView(errorCard(t("open_fail_title"), t("open_fail_body"),
                    "adb shell \"su 0 sh -c 'ls /dev/ | grep ^tty'\""));
            return;
        }

        // Remember the node that answered so the next run skips the scan.
        Matcher nm = Pattern.compile("@@NODE\\s+(\\S+)").matcher(raw);
        if (nm.find()) prefs.edit().putString("at_node", nm.group(1)).apply();

        List<Sim> sims = new ArrayList<Sim>();
        String[] parts = raw.split("@@STACK\\s+");
        for (int i = 1; i < parts.length; i++) {
            String body = parts[i];
            int nl = body.indexOf('\n');
            if (nl < 0) continue;
            int stack;
            try { stack = Integer.parseInt(body.substring(0, nl).trim()); }
            catch (NumberFormatException e) { continue; }
            Sim s = parseStack(stack, body.substring(nl));
            if (s.present) sims.add(s);
        }

        if (sims.isEmpty()) {
            setStatus(t("no_sim"), ERR);
            content.addView(errorCard(t("no_sim"), t("no_sim_body"), ""));
            return;
        }

        lastSims = sims;
        lastStamp = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
        setStatus(t("probed_at") + " " + lastStamp + "  ·  "
                + sims.size() + " " + t("sims_found"), OK);

        for (Sim s : sims) content.addView(simCard(s));
        content.addView(legendCard());
    }

    View simCard(Sim s) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(pill(CARD, BORDER, 16));
        card.setPadding(dp(16), dp(15), dp(16), dp(7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        card.setLayoutParams(lp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        dot.setBackground(pill(opColor(s.plmn), 0, 5));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(10), dp(10));
        dlp.rightMargin = dp(10);
        head.addView(dot, dlp);

        head.addView(tv(opName(s.plmn), 18, TXT, true, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Reflects whether this stack has a non-IMS active bearer, which is not the
        // same as Android's default data subscription: both SIMs can qualify.
        TextView role = tv(s.isData ? t("role_data") : t("role_ims"), 11,
                s.isData ? OK : DIM, false, true);
        role.setPadding(dp(10), dp(5), dp(10), dp(5));
        role.setBackground(pill(s.isData ? 0xFF16281B : SUB, s.isData ? 0xFF2A5233 : BORDER, 8));
        head.addView(role);
        card.addView(head);

        // Stack 0 means the modem has no +ESUO switch, so there is only one stack to name.
        String stackLabel = s.stack == 0 ? t("single_stack") : t("stack") + " " + s.stack;
        TextView sub = tv(stackLabel + "   ·   PLMN " + s.plmn
                + "   ·   " + regName(s.cereg), 11, FAINT, false, true);
        sub.setPadding(dp(20), dp(6), 0, 0);
        card.addView(sub);

        card.addView(divider(dp(14)));

        LinearLayout at = new LinearLayout(this);
        at.setOrientation(LinearLayout.HORIZONTAL);
        at.setGravity(Gravity.CENTER_VERTICAL);
        at.addView(tv(t("act"), 12, DIM, false, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        at.addView(tv(actName(s.act), 13, isSa(s.act) ? 0xFFC77DFF : ACCENT, true, true));
        TextView code = tv("AcT " + s.act, 10, FAINT, false, true);
        code.setPadding(dp(8), 0, 0, 0);
        at.addView(code);
        card.addView(at);

        card.addView(divider(dp(14)));

        card.addView(tv(t("bearers") + "  ·  " + qosLabel(s.act) + " "
                + t("net_assigned"), 11, FAINT, false, true));

        if (s.bearers.isEmpty()) {
            TextView none = tv(t("no_bearer"), 12, DIM, false, false);
            none.setPadding(0, dp(12), 0, dp(10));
            card.addView(none);
        } else {
            for (Bearer b : s.bearers) card.addView(bearerRow(b, s.act));
        }
        return card;
    }

    View bearerRow(Bearer b, int act) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(pill(SUB, BORDER, 11));
        box.setPadding(dp(12), dp(11), dp(12), dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        box.setLayoutParams(lp);

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(tv(b.apn.isEmpty() ? t("unnamed") : b.apn, 15, TXT, true, true));

        StringBuilder meta = new StringBuilder("cid ").append(b.cid);
        if (!b.bearerId.isEmpty()) meta.append("  ·  ").append(t("eps_bearer")).append(' ')
                .append(b.bearerId);
        else if (isSa(act)) meta.append("  ·  ").append(t("pdu_session"));
        if (!b.active) meta.append("  ·  ").append(t("inactive"));
        TextView mt = tv(meta.toString(), 10, FAINT, false, true);
        mt.setPadding(0, dp(3), 0, 0);
        left.addView(mt);
        r1.addView(left, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!b.qci.isEmpty()) {
            int c = qciColor(b.qci);
            TextView badge = tv(qosLabel(act) + " " + b.qci, 15, c, true, true);
            badge.setPadding(dp(12), dp(6), dp(12), dp(6));
            badge.setBackground(pill(shade(c, 0.14f), shade(c, 0.42f), 9));
            r1.addView(badge);
        }
        box.addView(r1);

        if (!b.qci.isEmpty()) {
            TextView mean = tv(qciMeaning(b.qci) + (b.gbr ? "" : "  ·  non-GBR"),
                    11, DIM, false, false);
            mean.setPadding(0, dp(9), 0, 0);
            box.addView(mean);
        }

        if (!b.dlAmbr.isEmpty() || !b.ulAmbr.isEmpty()) {
            LinearLayout r3 = new LinearLayout(this);
            r3.setOrientation(LinearLayout.HORIZONTAL);
            r3.setPadding(0, dp(9), 0, 0);
            r3.addView(kv("APN-AMBR  DL", rate(b.dlAmbr)));
            r3.addView(new View(this), new LinearLayout.LayoutParams(dp(20), 1));
            r3.addView(kv("UL", rate(b.ulAmbr)));
            box.addView(r3);
        }
        return box;
    }

    View kv(String k, String v) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.addView(tv(k + "  ", 10, FAINT, false, true));
        l.addView(tv(v, 12, TXT, true, true));
        return l;
    }

    View legendCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(pill(0xFF12161D, BORDER, 14));
        c.setPadding(dp(15), dp(14), dp(15), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        c.setLayoutParams(lp);

        c.addView(tv(t("legend_title"), 12, DIM, true, false));

        String[][] rows = {{"9", "lg9"}, {"8", "lg8"}, {"6", "lg6"},
                           {"5", "lg5"}, {"1", "lg1"}};
        for (String[] r : rows) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setPadding(0, dp(9), 0, 0);
            int col = qciColor(r[0]);
            TextView badge = tv(r[0], 11, col, true, true);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(dp(8), dp(2), dp(8), dp(2));
            badge.setBackground(pill(shade(col, 0.14f), shade(col, 0.4f), 6));
            line.addView(badge);
            TextView d = tv(t(r[1]), 11, DIM, false, false);
            d.setPadding(dp(10), 0, 0, 0);
            line.addView(d);
            c.addView(line);
        }

        TextView note = tv(t("legend_note"), 11, FAINT, false, false);
        note.setPadding(0, dp(14), 0, 0);
        note.setLineSpacing(dp(3), 1f);
        c.addView(note);

        TextView src = tv(t("source"), 10, 0xFF48525F, false, true);
        src.setPadding(0, dp(13), 0, 0);
        c.addView(src);
        return c;
    }

    View errorCard(String title, String body, String detail) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(pill(0xFF1E1416, 0xFF5A2A2E, 14));
        c.setPadding(dp(15), dp(14), dp(15), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        c.setLayoutParams(lp);

        c.addView(tv(title, 14, ERR, true, false));
        TextView t2 = tv(body, 12, DIM, false, false);
        t2.setPadding(0, dp(9), 0, 0);
        t2.setLineSpacing(dp(3), 1f);
        c.addView(t2);

        if (detail != null && detail.length() > 0) {
            String tail = detail.length() > 900
                    ? detail.substring(detail.length() - 900) : detail;
            TextView raw = tv(tail.trim(), 10, FAINT, false, true);
            raw.setPadding(dp(11), dp(10), dp(11), dp(10));
            raw.setBackground(pill(0xFF14181F, BORDER, 8));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(12);
            raw.setLayoutParams(rlp);
            c.addView(raw);
        }
        return c;
    }

    // ================================================================
    // View helpers
    // ================================================================
    void setStatus(String s, int color) {
        statusTv.setText(s);
        statusTv.setTextColor(color);
    }

    /** Removes everything below the header and the status line. */
    void clearCards() {
        while (content.getChildCount() > 2) content.removeViewAt(2);
    }

    View divider(int topMargin) {
        View v = new View(this);
        v.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        lp.topMargin = topMargin;
        lp.bottomMargin = dp(13);
        v.setLayoutParams(lp);
        return v;
    }

    TextView tv(String s, float sp, int color, boolean strong, boolean mono) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(mono ? Typeface.create(MONO, strong ? Typeface.BOLD : Typeface.NORMAL)
                           : Typeface.create((String) null, strong ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    GradientDrawable pill(int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(0.5f)), stroke);
        return g;
    }

    /** Blends an accent colour toward the background for fills and strokes. */
    static int shade(int color, float alpha) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        int br = (BG >> 16) & 0xFF, bg = (BG >> 8) & 0xFF, bb = BG & 0xFF;
        return 0xFF000000
                | (Math.round(r * alpha + br * (1 - alpha)) << 16)
                | (Math.round(g * alpha + bg * (1 - alpha)) << 8)
                | Math.round(b * alpha + bb * (1 - alpha));
    }

    int dp(float v) { return Math.round(v * dens); }
}
