package com.example.nfctoolkit;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.nfc.NdefMessage;
import android.nfc.NdefRecord;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.cardemulation.CardEmulation;
import android.nfc.tech.Ndef;
import android.nfc.tech.NdefFormatable;
import android.nfc.tech.NfcA;
import android.nfc.tech.NfcB;
import android.nfc.tech.NfcF;
import android.nfc.tech.NfcV;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MainActivity extends Activity {
    private static final String PREFS = "nfc_toolkit";
    private static final String HISTORY_KEY = "scan_history";
    private static final int INK = Color.rgb(25, 38, 55);
    private static final int MUTED = Color.rgb(105, 119, 137);
    private static final int ACCENT = Color.rgb(0, 145, 135);
    private static final int BG = Color.rgb(245, 248, 250);
    private NfcAdapter adapter;
    private PendingIntent pendingIntent;
    private TextView nfcStatus, output, historyCount, hceStatus;
    private EditText input;
    private NdefMessage pendingCopy, lastWrite;
    private final List<String> history = new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        adapter = NfcAdapter.getDefaultAdapter(this);
        pendingIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, getClass()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        loadHistory();
        buildUi();
        refreshStatus();
        if (adapter == null) show("当前设备没有 NFC 硬件。");
        handleIntent(getIntent());
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(16), dp(18), dp(28));
        page.setBackgroundColor(BG);
        scroll.addView(page);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(22), dp(22), dp(22), dp(22));
        hero.setBackground(round(Color.rgb(20, 48, 65), dp(22)));
        page.addView(hero, matchWrap());
        TextView brand = text("NFC TOOLKIT", 12, Color.rgb(129, 225, 213), true);
        hero.addView(brand);
        TextView title = text("NFC 标签工具箱", 25, Color.WHITE, true);
        LinearLayout.LayoutParams tp = matchWrap();
        tp.topMargin = dp(8);
        hero.addView(title, tp);
        TextView subtitle = text("读取 · 写入 · 复制 · 管理", 14, Color.rgb(209, 222, 231), false);
        LinearLayout.LayoutParams sp = matchWrap();
        sp.topMargin = dp(7);
        hero.addView(subtitle, sp);

        LinearLayout statusCard = card(page);
        TextView statusTitle = text("设备状态", 16, INK, true);
        statusCard.addView(statusTitle);
        nfcStatus = text("", 14, MUTED, false);
        LinearLayout.LayoutParams ns = matchWrap(); ns.topMargin = dp(8);
        statusCard.addView(nfcStatus, ns);
        Button settings = button("打开 NFC 设置", false);
        LinearLayout.LayoutParams setp = matchWrap(); setp.topMargin = dp(12);
        statusCard.addView(settings, setp);
        settings.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_NFC_SETTINGS)); }
            catch (Exception e) { toast("无法打开 NFC 设置"); }
        });

        LinearLayout writeCard = card(page);
        writeCard.addView(text("写入与复制", 17, INK, true));
        TextView writeHint = text("先输入内容，再点击写入；手机检测到目标标签后会自动执行。", 13, MUTED, false);
        LinearLayout.LayoutParams wh = matchWrap(); wh.topMargin = dp(6);
        writeCard.addView(writeHint, wh);
        input = new EditText(this);
        input.setTextSize(15);
        input.setTextColor(INK);
        input.setHintTextColor(Color.rgb(151, 162, 174));
        input.setHint("输入文本或 https:// 链接");
        input.setSingleLine(false);
        input.setMinLines(2);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackground(round(Color.rgb(246, 249, 251), dp(12)));
        LinearLayout.LayoutParams ip = matchWrap(); ip.topMargin = dp(14);
        writeCard.addView(input, ip);
        LinearLayout row1 = horizontal(writeCard);
        Button writeText = button("写入文本", true);
        Button writeUri = button("写入 URI", false);
        row1.addView(writeText, weightParams(1));
        row1.addView(writeUri, weightParams(1));
        writeText.setOnClickListener(v -> writeText(input.getText().toString()));
        writeUri.setOnClickListener(v -> writeUri(input.getText().toString()));
        Button copyTag = button("复制上次读取的 NDEF 内容", false);
        LinearLayout.LayoutParams cp = matchWrap(); cp.topMargin = dp(10);
        writeCard.addView(copyTag, cp);
        copyTag.setOnClickListener(v -> writeMessage(pendingCopy));

        LinearLayout resultCard = card(page);
        LinearLayout resultHead = horizontal(resultCard);
        resultHead.addView(text("标签信息", 17, INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button copyResult = button("复制结果", false);
        resultHead.addView(copyResult, new LinearLayout.LayoutParams(dp(104), dp(42)));
        copyResult.setOnClickListener(v -> copyOutput());
        output = text("等待扫描 NFC 标签…\n将标签贴近手机背部。", 14, MUTED, false);
        output.setTextIsSelectable(true);
        output.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams op = matchWrap(); op.topMargin = dp(12);
        resultCard.addView(output, op);

        LinearLayout manager = card(page);
        LinearLayout managerHead = horizontal(manager);
        managerHead.addView(text("标签记录", 17, INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        historyCount = text("0 条", 12, MUTED, true);
        managerHead.addView(historyCount);
        Button viewHistory = button("查看记录", true);
        LinearLayout.LayoutParams vh = matchWrap(); vh.topMargin = dp(10);
        manager.addView(viewHistory, vh);
        viewHistory.setOnClickListener(v -> showHistory());
        Button clearHistory = button("清空记录", false);
        LinearLayout.LayoutParams ch = matchWrap(); ch.topMargin = dp(8);
        manager.addView(clearHistory, ch);
        clearHistory.setOnClickListener(v -> clearHistory());

        LinearLayout emu = card(page);
        emu.addView(text("模拟卡片（HCE 演示）", 17, INK, true));
        hceStatus = text("自定义 AID：F0010203040506", 13, MUTED, false);
        LinearLayout.LayoutParams hs = matchWrap(); hs.topMargin = dp(7);
        emu.addView(hceStatus, hs);
        TextView emuHint = text("仅用于自定义测试读卡器验证 APDU 响应，不会模拟真实门禁卡、银行卡或交通卡。部分手机需要在系统的 NFC 默认付款应用中手动选择本应用。", 13, MUTED, false);
        LinearLayout.LayoutParams eh = matchWrap(); eh.topMargin = dp(8);
        emu.addView(emuHint, eh);
        Button emuSettings = button("查看默认 NFC 应用设置", false);
        LinearLayout.LayoutParams es = matchWrap(); es.topMargin = dp(10);
        emu.addView(emuSettings, es);
        emuSettings.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_NFC_PAYMENT_SETTINGS)); }
            catch (Exception e) { toast("当前系统未提供该设置入口"); }
        });

        TextView foot = text("安全提示：标签 UID 通常只读；写入仅适用于可写 NDEF 标签。请勿将本工具用于未经授权的门禁或支付凭证复制。", 12, MUTED, false);
        LinearLayout.LayoutParams fp = matchWrap(); fp.setMargins(dp(5), dp(6), dp(5), dp(8));
        page.addView(foot, fp);
        setContentView(scroll);
        updateHistoryCount();
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(17), dp(17), dp(17), dp(17));
        c.setBackground(round(Color.WHITE, dp(18)));
        c.setElevation(dp(2));
        LinearLayout.LayoutParams p = matchWrap();
        p.topMargin = dp(14);
        parent.addView(c, p);
        return c;
    }

    private LinearLayout horizontal(LinearLayout parent) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(r, matchWrap());
        return r;
    }

    private Button button(String label, boolean primary) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(primary ? Color.WHITE : ACCENT);
        b.setBackground(round(primary ? ACCENT : Color.rgb(231, 244, 242), dp(12)));
        b.setMinHeight(dp(46));
        b.setPadding(dp(10), dp(7), dp(10), dp(7));
        return b;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private LinearLayout.LayoutParams weightParams(float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), weight);
        p.setMargins(dp(3), dp(10), dp(3), 0);
        return p;
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private void refreshStatus() {
        if (nfcStatus == null) return;
        if (adapter == null) nfcStatus.setText("此设备不支持 NFC 硬件。");
        else if (!adapter.isEnabled()) nfcStatus.setText("NFC 已关闭 · 点击上方按钮开启");
        else nfcStatus.setText("NFC 已开启 · 等待扫描标签");
        if (hceStatus != null) {
            boolean supported = adapter != null && CardEmulation.getInstance(adapter).isDefaultServiceForCategory(
                    new android.content.ComponentName(this, DemoHostApduService.class), CardEmulation.CATEGORY_OTHER);
            hceStatus.setText("自定义 AID：F0010203040506\n默认服务状态：" + (supported ? "已设为默认" : "尚未设为默认（不影响标签读写）"));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        refreshStatus();
        if (adapter != null && adapter.isEnabled()) {
            IntentFilter[] filters = new IntentFilter[]{new IntentFilter(NfcAdapter.ACTION_TAG_DISCOVERED)};
            String[][] tech = new String[][]{
                    {Ndef.class.getName()}, {NdefFormatable.class.getName()},
                    {NfcA.class.getName()}, {NfcB.class.getName()},
                    {NfcF.class.getName()}, {NfcV.class.getName()}
            };
            adapter.enableForegroundDispatch(this, pendingIntent, filters, tech);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (adapter != null) {
            try { adapter.disableForegroundDispatch(this); } catch (Exception ignored) { }
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        Tag tag = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG);
        if (tag == null) return;
        if (lastWrite != null) {
            NdefMessage message = lastWrite;
            lastWrite = null;
            writeToDiscoveredTag(tag, message);
            return;
        }
        StringBuilder info = new StringBuilder();
        info.append("UID：").append(toHex(tag.getId())).append("\n");
        info.append("技术类型：\n");
        for (String tech : tag.getTechList()) info.append("  • ").append(tech.substring(tech.lastIndexOf('.') + 1)).append("\n");
        Ndef ndef = Ndef.get(tag);
        if (ndef != null) {
            try {
                ndef.connect();
                info.append("\nNDEF 支持：是\n可写：").append(ndef.isWritable() ? "是" : "否");
                info.append("\n最大容量：").append(ndef.getMaxSize()).append(" bytes\n");
                NdefMessage msg = ndef.getNdefMessage();
                if (msg != null) {
                    pendingCopy = msg;
                    info.append("\n读取内容：\n").append(decode(msg));
                } else info.append("\n此标签当前没有 NDEF 内容。");
                ndef.close();
            } catch (Exception e) {
                info.append("\n读取 NDEF 失败：").append(e.getMessage());
                try { ndef.close(); } catch (Exception ignored) { }
            }
        } else {
            pendingCopy = null;
            info.append("\nNDEF 支持：未检测到 NDEF 数据区。\n可能是非 NDEF 标签，或需要格式化。");
        }
        String result = info.toString();
        show(result);
        history.add(0, result);
        if (history.size() > 50) history.remove(history.size() - 1);
        saveHistory();
        updateHistoryCount();
        toast("标签读取完成");
    }

    private String decode(NdefMessage msg) {
        StringBuilder s = new StringBuilder();
        for (NdefRecord r : msg.getRecords()) {
            if (r.getTnf() == NdefRecord.TNF_WELL_KNOWN && Arrays.equals(r.getType(), NdefRecord.RTD_TEXT)) {
                byte[] p = r.getPayload();
                if (p.length > 0) {
                    int langLen = p[0] & 0x3F;
                    if (1 + langLen <= p.length) s.append("文本：").append(new String(p, 1 + langLen, p.length - 1 - langLen, Charset.forName("UTF-8")));
                    else s.append("文本记录格式异常");
                }
            } else if (r.getTnf() == NdefRecord.TNF_WELL_KNOWN && Arrays.equals(r.getType(), NdefRecord.RTD_URI)) {
                s.append("URI：").append(r.toUri());
            } else {
                s.append("其他记录 · TNF=").append(r.getTnf()).append(" · 类型=").append(toHex(r.getType()));
            }
            s.append("\n");
        }
        return s.toString();
    }

    private NdefRecord textRecord(String value) {
        byte[] lang = "zh".getBytes(Charset.forName("US-ASCII"));
        byte[] data = value.getBytes(Charset.forName("UTF-8"));
        byte[] payload = new byte[1 + lang.length + data.length];
        payload[0] = (byte) lang.length;
        System.arraycopy(lang, 0, payload, 1, lang.length);
        System.arraycopy(data, 0, payload, 1 + lang.length, data.length);
        return new NdefRecord(NdefRecord.TNF_WELL_KNOWN, NdefRecord.RTD_TEXT, new byte[0], payload);
    }

    private void writeText(String value) {
        if (TextUtils.isEmpty(value.trim())) { toast("请先输入文本"); return; }
        writeMessage(new NdefMessage(new NdefRecord[]{textRecord(value)}));
    }

    private void writeUri(String value) {
        if (TextUtils.isEmpty(value.trim())) { toast("请先输入 URI"); return; }
        try { writeMessage(new NdefMessage(new NdefRecord[]{NdefRecord.createUri(value.trim())})); }
        catch (Exception e) { toast("URI 格式无效，请检查内容"); }
    }

    private void writeMessage(NdefMessage message) {
        if (message == null) { toast("没有可复制的 NDEF 内容，请先扫描一张 NDEF 标签"); return; }
        lastWrite = message;
        toast("请将目标标签贴近手机，检测到后开始写入");
    }

    private void writeToDiscoveredTag(Tag tag, NdefMessage message) {
        Ndef ndef = Ndef.get(tag);
        NdefFormatable formatable = null;
        try {
            if (ndef != null) {
                ndef.connect();
                if (!ndef.isWritable()) { toast("此标签不可写"); return; }
                if (ndef.getMaxSize() < message.toByteArray().length) { toast("标签容量不足"); return; }
                ndef.writeNdefMessage(message);
                toast("NDEF 写入成功");
                return;
            }
            formatable = NdefFormatable.get(tag);
            if (formatable != null) {
                formatable.connect();
                formatable.format(message);
                toast("标签格式化并写入成功");
            } else toast("此标签不支持 NDEF 写入");
        } catch (Exception e) {
            toast("写入失败：" + e.getMessage());
        } finally {
            try { if (ndef != null) ndef.close(); } catch (Exception ignored) { }
            try { if (formatable != null) formatable.close(); } catch (Exception ignored) { }
        }
    }

    private void showHistory() {
        if (history.isEmpty()) { show("暂无读取记录。扫描标签后，记录会保存在本机。"); return; }
        StringBuilder s = new StringBuilder("最近扫描记录（最多 50 条）\n\n");
        for (int i = 0; i < history.size(); i++) s.append("记录 ").append(i + 1).append("\n").append(history.get(i)).append("\n--------------------\n");
        show(s.toString());
    }

    private void clearHistory() {
        history.clear();
        saveHistory();
        updateHistoryCount();
        show("扫描记录已清空。");
        toast("已清空本机记录");
    }

    private void loadHistory() {
        try {
            JSONArray a = new JSONArray(getSharedPreferences(PREFS, MODE_PRIVATE).getString(HISTORY_KEY, "[]"));
            for (int i = 0; i < a.length(); i++) history.add(a.getString(i));
        } catch (Exception ignored) { history.clear(); }
    }

    private void saveHistory() {
        JSONArray a = new JSONArray();
        for (String item : history) a.put(item);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(HISTORY_KEY, a.toString()).apply();
    }

    private void updateHistoryCount() {
        if (historyCount != null) historyCount.setText(history.size() + " 条");
    }

    private void copyOutput() {
        if (output == null || TextUtils.isEmpty(output.getText())) { toast("没有可复制的内容"); return; }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("NFC 标签信息", output.getText()));
        toast("已复制到剪贴板");
    }

    private String toHex(byte[] bytes) {
        StringBuilder s = new StringBuilder();
        for (byte b : bytes) s.append(String.format("%02X", b));
        return s.toString();
    }

    private void show(String value) { if (output != null) output.setText(value); }
    private void toast(String value) { Toast.makeText(this, value, Toast.LENGTH_LONG).show(); }
}
