package com.example.nfctoolkit;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.IntentFilter;
import android.nfc.NdefMessage;
import android.nfc.NdefRecord;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.Ndef;
import android.nfc.tech.NdefFormatable;
import android.nfc.tech.NfcA;
import android.nfc.tech.NfcB;
import android.nfc.tech.NfcF;
import android.nfc.tech.NfcV;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MainActivity extends Activity {
    private NfcAdapter adapter;
    private PendingIntent pendingIntent;
    private TextView output;
    private EditText input;
    private NdefMessage pendingCopy;
    private final List<String> history = new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        adapter = NfcAdapter.getDefaultAdapter(this);
        pendingIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, getClass()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        buildUi();
        if (adapter == null) show("此设备不支持 NFC。");
        else if (!adapter.isEnabled()) show("请先在系统设置中开启 NFC。");
        handleIntent(getIntent());
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 28, 32, 28);
        scroll.addView(root);
        TextView title = new TextView(this);
        title.setText("NFC Toolkit");
        title.setTextSize(26);
        root.addView(title);
        TextView hint = new TextView(this);
        hint.setText("将 NFC 标签贴近手机背部即可读取。写入仅支持可写 NDEF 标签。");
        root.addView(hint);
        input = new EditText(this);
        input.setHint("输入要写入的文本或 https:// 链接");
        root.addView(input);
        addButton(root, "写入文本", v -> writeText(input.getText().toString()));
        addButton(root, "写入 URI", v -> writeUri(input.getText().toString()));
        addButton(root, "将上次读取内容写入另一张标签", v -> writeMessage(pendingCopy));
        addButton(root, "查看本次历史", v -> showHistory());
        output = new TextView(this);
        output.setTextSize(14);
        output.setTextIsSelectable(true);
        root.addView(output);
        setContentView(scroll);
    }

    private void addButton(LinearLayout root, String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(listener);
        root.addView(b);
    }

    @Override protected void onResume() {
        super.onResume();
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
        info.append("UID: ").append(toHex(tag.getId())).append("\n");
        info.append("技术类型: ").append(Arrays.toString(tag.getTechList())).append("\n");
        Ndef ndef = Ndef.get(tag);
        if (ndef != null) {
            try {
                ndef.connect();
                info.append("NDEF 可写: ").append(ndef.isWritable()).append("\n");
                info.append("最大容量: ").append(ndef.getMaxSize()).append(" bytes\n");
                NdefMessage msg = ndef.getNdefMessage();
                if (msg != null) {
                    pendingCopy = msg;
                    info.append("NDEF 内容:\n").append(decode(msg));
                } else info.append("此标签没有 NDEF 内容。");
                ndef.close();
            } catch (Exception e) { info.append("读取 NDEF 失败: ").append(e.getMessage()); }
        } else info.append("未检测到 NDEF 数据区；可能需要格式化或标签不支持 NDEF。");
        String result = info.toString();
        show(result);
        history.add(0, result);
        if (history.size() > 30) history.remove(history.size() - 1);
    }

    private String decode(NdefMessage msg) {
        StringBuilder s = new StringBuilder();
        for (NdefRecord r : msg.getRecords()) {
            if (r.getTnf() == NdefRecord.TNF_WELL_KNOWN &&
                    Arrays.equals(r.getType(), NdefRecord.RTD_TEXT)) {
                byte[] p = r.getPayload();
                if (p.length > 1) {
                    int langLen = p[0] & 0x3F;
                    s.append(new String(p, 1 + langLen, p.length - 1 - langLen, Charset.forName("UTF-8")));
                }
            } else if (r.getTnf() == NdefRecord.TNF_WELL_KNOWN &&
                    Arrays.equals(r.getType(), NdefRecord.RTD_URI)) {
                byte[] p = r.getPayload();
                if (p.length > 0) s.append("URI: ").append(new String(p, 1, p.length - 1, Charset.forName("UTF-8")));
            } else s.append("记录 TNF=").append(r.getTnf()).append(", type=").append(toHex(r.getType()));
            s.append("\n");
        }
        return s.toString();
    }

    private NdefRecord textRecord(String text) {
        byte[] lang = "zh".getBytes(Charset.forName("US-ASCII"));
        byte[] data = text.getBytes(Charset.forName("UTF-8"));
        byte[] payload = new byte[1 + lang.length + data.length];
        payload[0] = (byte) lang.length;
        System.arraycopy(lang, 0, payload, 1, lang.length);
        System.arraycopy(data, 0, payload, 1 + lang.length, data.length);
        return new NdefRecord(NdefRecord.TNF_WELL_KNOWN, NdefRecord.RTD_TEXT, new byte[0], payload);
    }

    private void writeText(String text) {
        if (text.trim().isEmpty()) { toast("请先输入文本"); return; }
        writeMessage(new NdefMessage(new NdefRecord[]{textRecord(text)}));
    }

    private void writeUri(String uri) {
        if (uri.trim().isEmpty()) { toast("请先输入 URI"); return; }
        try { writeMessage(new NdefMessage(new NdefRecord[]{NdefRecord.createUri(uri.trim())})); }
        catch (Exception e) { toast("URI 格式无效"); }
    }

    private void writeMessage(NdefMessage message) {
        if (message == null) { toast("没有可复制的 NDEF 内容"); return; }
        lastWrite = message;
        toast("请将目标标签贴近手机，检测到标签后会自动写入。");
    }
    private NdefMessage lastWrite;

    private void writeToDiscoveredTag(Tag tag, NdefMessage message) {
        Ndef ndef = Ndef.get(tag);
        try {
            if (ndef != null) {
                ndef.connect();
                if (!ndef.isWritable()) { toast("此标签不可写"); return; }
                if (ndef.getMaxSize() < message.toByteArray().length) {
                    toast("标签容量不足"); return;
                }
                ndef.writeNdefMessage(message);
                toast("NDEF 写入成功");
                ndef.close();
                return;
            }
            NdefFormatable formatable = NdefFormatable.get(tag);
            if (formatable != null) {
                formatable.connect();
                formatable.format(message);
                formatable.close();
                toast("标签格式化并写入成功");
            } else {
                toast("此标签不支持 NDEF 写入");
            }
        } catch (Exception e) {
            toast("写入失败: " + e.getMessage());
            try { if (ndef != null) ndef.close(); } catch (Exception ignored) { }
        }
    }

    private void showHistory() {
        if (history.isEmpty()) { show("暂无读取历史。"); return; }
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < history.size(); i++) s.append("[").append(i + 1).append("]\n").append(history.get(i)).append("\n---\n");
        show(s.toString());
    }

    private String toHex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte v : b) s.append(String.format("%02X", v));
        return s.toString();
    }
    private void show(String s) { if (output != null) output.setText(s); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
