package com.agung.budgetrumah;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String PREFS = "budget_rumah_prefs";
    private static final String KEY_URL = "script_url";
    private static final String KEY_TOKEN = "api_token";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final NumberFormat rupiahFormat = NumberFormat.getNumberInstance(new Locale("in", "ID"));

    private final List<Transaction> allTransactions = new ArrayList<>();
    private final List<Transaction> filteredTransactions = new ArrayList<>();
    private final List<String> categories = new ArrayList<>();
    private final List<String> responsibles = new ArrayList<>();

    private TextView tvSummaryTotal;
    private TextView tvSummaryMeta;
    private Spinner spFilterCategory;
    private EditText etSearch;
    private ProgressBar progressBar;
    private ListView listView;
    private TxAdapter adapter;

    private String selectedFilterCategory = "Semua";
    private String searchQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        categories.add("Material");
        categories.add("Tukang");
        categories.add("Kontrakan");
        categories.add("Furniture");
        categories.add("Lain-Lain");
        responsibles.add("Agung");
        responsibles.add("Dani");

        buildUi();

        String url = getPrefs().getString(KEY_URL, "");
        if (url.isEmpty()) {
            showSettingsDialog(true);
        } else {
            fetchTransactions();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private SharedPreferences getPrefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F1F5F9"));

        // Header bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(Color.parseColor("#0F766E"));
        header.setPadding(dp(14), dp(12), dp(10), dp(12));

        TextView title = new TextView(this);
        title.setText("Budget Rumah");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, titleLp);

        Button btnAdd = makeHeaderButton("+ Tambah");
        btnAdd.setOnClickListener(v -> showTransactionForm(null));
        header.addView(btnAdd);

        Button btnSync = makeHeaderButton("Sync");
        btnSync.setOnClickListener(v -> fetchTransactions());
        header.addView(btnSync);

        Button btnSet = makeHeaderButton("URL");
        btnSet.setOnClickListener(v -> showSettingsDialog(false));
        header.addView(btnSet);

        root.addView(header);

        // Progress bar
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4)));

        // Summary card
        LinearLayout summaryCard = new LinearLayout(this);
        summaryCard.setOrientation(LinearLayout.VERTICAL);
        summaryCard.setBackgroundColor(Color.WHITE);
        summaryCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sumLp.setMargins(dp(10), dp(10), dp(10), dp(6));

        tvSummaryTotal = new TextView(this);
        tvSummaryTotal.setText("Rp 0");
        tvSummaryTotal.setTextSize(22);
        tvSummaryTotal.setTypeface(null, Typeface.BOLD);
        tvSummaryTotal.setTextColor(Color.parseColor("#0F172A"));
        summaryCard.addView(tvSummaryTotal);

        tvSummaryMeta = new TextView(this);
        tvSummaryMeta.setText("Belum ada data");
        tvSummaryMeta.setTextSize(12);
        tvSummaryMeta.setTextColor(Color.parseColor("#475569"));
        summaryCard.addView(tvSummaryMeta);

        root.addView(summaryCard, sumLp);

        // Filter row
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL);
        filterRow.setPadding(dp(10), dp(2), dp(10), dp(6));

        spFilterCategory = new Spinner(this);
        refreshFilterSpinner();
        spFilterCategory.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                selectedFilterCategory = (String) parent.getItemAtPosition(pos);
                applyFilter();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        filterRow.addView(spFilterCategory, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.42f));

        etSearch = new EditText(this);
        etSearch.setHint("Cari deskripsi...");
        etSearch.setSingleLine(true);
        etSearch.setTextSize(14);
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString().trim().toLowerCase(Locale.ROOT);
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
        filterRow.addView(etSearch, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.58f));

        root.addView(filterRow);

        // ListView
        listView = new ListView(this);
        listView.setDividerHeight(dp(6));
        listView.setPadding(dp(10), 0, dp(10), dp(10));
        listView.setClipToPadding(false);
        adapter = new TxAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            Transaction tx = filteredTransactions.get(position);
            showItemActions(tx);
        });
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private Button makeHeaderButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor("#115E59"));
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        lp.leftMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private void refreshFilterSpinner() {
        List<String> opts = new ArrayList<>();
        opts.add("Semua");
        opts.addAll(categories);
        ArrayAdapter<String> spAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, opts);
        spAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFilterCategory.setAdapter(spAdapter);
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void fetchTransactions() {
        String url = getPrefs().getString(KEY_URL, "").trim();
        if (url.isEmpty()) {
            showSettingsDialog(true);
            return;
        }
        String token = getPrefs().getString(KEY_TOKEN, "").trim();
        setLoading(true);

        executor.execute(() -> {
            try {
                JSONObject res = ApiClient.getList(url, token);
                JSONObject master = res.optJSONObject("master");
                List<String> newCats = new ArrayList<>();
                List<String> newResps = new ArrayList<>();
                if (master != null) {
                    JSONArray cArr = master.optJSONArray("categories");
                    if (cArr != null) {
                        for (int i = 0; i < cArr.length(); i++) newCats.add(cArr.optString(i));
                    }
                    JSONArray rArr = master.optJSONArray("responsibles");
                    if (rArr != null) {
                        for (int i = 0; i < rArr.length(); i++) newResps.add(rArr.optString(i));
                    }
                }

                JSONArray txArr = res.optJSONArray("transactions");
                List<Transaction> parsed = new ArrayList<>();
                if (txArr != null) {
                    for (int i = 0; i < txArr.length(); i++) {
                        parsed.add(Transaction.fromJson(txArr.getJSONObject(i)));
                    }
                }

                mainHandler.post(() -> {
                    setLoading(false);
                    if (!newCats.isEmpty()) {
                        categories.clear();
                        categories.addAll(newCats);
                        refreshFilterSpinner();
                    }
                    if (!newResps.isEmpty()) {
                        responsibles.clear();
                        responsibles.addAll(newResps);
                    }
                    allTransactions.clear();
                    allTransactions.addAll(parsed);
                    applyFilter();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false);
                    toast("Gagal sync: " + e.getMessage());
                });
            }
        });
    }

    private void applyFilter() {
        filteredTransactions.clear();
        long shownTotal = 0;
        int unpaid = 0;
        for (Transaction t : allTransactions) {
            boolean catOk = "Semua".equals(selectedFilterCategory)
                    || selectedFilterCategory.equalsIgnoreCase(t.category);
            boolean qOk = searchQuery.isEmpty()
                    || t.description.toLowerCase(Locale.ROOT).contains(searchQuery)
                    || t.responsible.toLowerCase(Locale.ROOT).contains(searchQuery)
                    || t.date.contains(searchQuery);
            if (catOk && qOk) {
                filteredTransactions.add(t);
                shownTotal += t.amount;
                if (!t.isPayed) unpaid++;
            }
        }
        tvSummaryTotal.setText("Rp " + rupiahFormat.format(shownTotal));
        tvSummaryMeta.setText(filteredTransactions.size() + " transaksi • Belum lunas: " + unpaid);
        adapter.notifyDataSetChanged();
    }

    private void showItemActions(Transaction tx) {
        String paidAction = tx.isPayed ? "Tandai Belum Lunas" : "Tandai Lunas";
        String[] options = new String[]{"Edit Transaksi", paidAction, "Hapus Transaksi"};
        new AlertDialog.Builder(this)
                .setTitle("#" + tx.no + " • Rp " + rupiahFormat.format(tx.amount))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showTransactionForm(tx);
                    } else if (which == 1) {
                        togglePaid(tx);
                    } else if (which == 2) {
                        confirmDelete(tx);
                    }
                })
                .show();
    }

    private void togglePaid(Transaction tx) {
        try {
            JSONObject payload = new JSONObject();
            payload.put("action", "toggle_paid");
            payload.put("no", tx.no);
            payload.put("isPayed", !tx.isPayed);
            sendMutation(payload, "Status pembayaran diperbarui");
        } catch (Exception e) {
            toast("Error: " + e.getMessage());
        }
    }

    private void confirmDelete(Transaction tx) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus Transaksi #" + tx.no + "?")
                .setMessage(tx.description + "\nRp " + rupiahFormat.format(tx.amount))
                .setPositiveButton("Hapus", (d, w) -> {
                    try {
                        JSONObject payload = new JSONObject();
                        payload.put("action", "delete");
                        payload.put("no", tx.no);
                        sendMutation(payload, "Transaksi dihapus");
                    } catch (Exception e) {
                        toast("Error: " + e.getMessage());
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showTransactionForm(Transaction existing) {
        boolean isEdit = existing != null;

        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(12), dp(18), dp(8));

        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String nowHour = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());

        // Date
        form.addView(makeLabel("Tanggal (YYYY-MM-DD)"));
        EditText etDate = new EditText(this);
        etDate.setText(isEdit ? existing.date : today);
        etDate.setFocusable(false);
        etDate.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            try {
                String[] p = etDate.getText().toString().split("-");
                cal.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]));
            } catch (Exception ignored) {}
            new DatePickerDialog(this, (picker, y, m, day) -> {
                String formatted = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, day);
                etDate.setText(formatted);
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
        });
        form.addView(etDate);

        // Amount
        form.addView(makeLabel("Nominal (Rp)"));
        EditText etAmount = new EditText(this);
        etAmount.setInputType(InputType.TYPE_CLASS_NUMBER);
        etAmount.setHint("Contoh: 150000");
        if (isEdit) etAmount.setText(String.valueOf(existing.amount));
        form.addView(etAmount);

        // Category
        form.addView(makeLabel("Kategori"));
        Spinner spCat = new Spinner(this);
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, categories);
        catAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCat.setAdapter(catAdapter);
        if (isEdit) {
            int idx = categories.indexOf(existing.category);
            if (idx >= 0) spCat.setSelection(idx);
        }
        form.addView(spCat);

        // Responsible
        form.addView(makeLabel("Responsible"));
        Spinner spResp = new Spinner(this);
        ArrayAdapter<String> respAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, responsibles);
        respAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spResp.setAdapter(respAdapter);
        if (isEdit) {
            int idx = responsibles.indexOf(existing.responsible);
            if (idx >= 0) spResp.setSelection(idx);
        }
        form.addView(spResp);

        // Hour
        form.addView(makeLabel("Jam (HH:mm:ss)"));
        EditText etHour = new EditText(this);
        etHour.setText(isEdit && !existing.hour.isEmpty() ? existing.hour : nowHour);
        form.addView(etHour);

        // Description
        form.addView(makeLabel("Deskripsi"));
        EditText etDesc = new EditText(this);
        etDesc.setHint("Contoh: semen gresik x10");
        if (isEdit) etDesc.setText(existing.description);
        form.addView(etDesc);

        // Is payed
        CheckBox cbPaid = new CheckBox(this);
        cbPaid.setText("Sudah dibayar (is payed)");
        cbPaid.setChecked(isEdit ? existing.isPayed : true);
        form.addView(cbPaid);

        scroll.addView(form);

        new AlertDialog.Builder(this)
                .setTitle(isEdit ? "Edit Transaksi #" + existing.no : "Tambah Transaksi")
                .setView(scroll)
                .setPositiveButton("Simpan", (d, w) -> {
                    String date = etDate.getText().toString().trim();
                    String amtStr = etAmount.getText().toString().trim();
                    String desc = etDesc.getText().toString().trim();
                    String hour = etHour.getText().toString().trim();
                    if (amtStr.isEmpty() || desc.isEmpty()) {
                        toast("Nominal dan deskripsi wajib diisi");
                        return;
                    }
                    try {
                        long amt = Long.parseLong(amtStr);
                        if (amt <= 0) {
                            toast("Nominal harus > 0");
                            return;
                        }
                        JSONObject payload = new JSONObject();
                        payload.put("action", isEdit ? "update" : "create");
                        if (isEdit) payload.put("no", existing.no);
                        payload.put("date", date);
                        payload.put("amount", amt);
                        payload.put("category", spCat.getSelectedItem().toString());
                        payload.put("responsible", spResp.getSelectedItem().toString());
                        payload.put("hour", hour);
                        payload.put("description", desc);
                        payload.put("isPayed", cbPaid.isChecked());
                        sendMutation(payload, isEdit ? "Transaksi diperbarui" : "Transaksi disimpan");
                    } catch (Exception e) {
                        toast("Input tidak valid: " + e.getMessage());
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private TextView makeLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextColor(Color.parseColor("#475569"));
        tv.setPadding(0, dp(8), 0, dp(2));
        return tv;
    }

    private void sendMutation(JSONObject payload, String successMsg) {
        String url = getPrefs().getString(KEY_URL, "").trim();
        if (url.isEmpty()) {
            showSettingsDialog(true);
            return;
        }
        String token = getPrefs().getString(KEY_TOKEN, "").trim();
        setLoading(true);

        executor.execute(() -> {
            try {
                ApiClient.postAction(url, token, payload);
                mainHandler.post(() -> {
                    toast(successMsg);
                    fetchTransactions();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    setLoading(false);
                    toast("Gagal simpan: " + e.getMessage());
                });
            }
        });
    }

    private void showSettingsDialog(boolean firstRun) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(18), dp(12), dp(18), dp(8));

        layout.addView(makeLabel("URL Google Apps Script Web App"));
        EditText etUrl = new EditText(this);
        etUrl.setHint("https://script.google.com/macros/s/.../exec");
        etUrl.setText(getPrefs().getString(KEY_URL, ""));
        layout.addView(etUrl);

        layout.addView(makeLabel("API Token (opsional, sesuai Code.gs)"));
        EditText etToken = new EditText(this);
        etToken.setHint("Kosongkan jika tidak memakai token");
        etToken.setText(getPrefs().getString(KEY_TOKEN, ""));
        layout.addView(etToken);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Pengaturan Koneksi Sheets")
                .setView(layout)
                .setPositiveButton("Simpan & Sync", (d, w) -> {
                    String u = etUrl.getText().toString().trim();
                    String t = etToken.getText().toString().trim();
                    getPrefs().edit().putString(KEY_URL, u).putString(KEY_TOKEN, t).apply();
                    if (!u.isEmpty()) fetchTransactions();
                });
        if (!firstRun) {
            builder.setNegativeButton("Batal", null);
        }
        builder.show();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private class TxAdapter extends ArrayAdapter<Transaction> {
        TxAdapter() {
            super(MainActivity.this, 0, filteredTransactions);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout card;
            TextView tvTitle, tvAmount, tvSub, tvStatus;

            if (convertView == null) {
                card = new LinearLayout(MainActivity.this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundColor(Color.WHITE);
                card.setPadding(dp(12), dp(10), dp(12), dp(10));

                LinearLayout top = new LinearLayout(MainActivity.this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);

                tvTitle = new TextView(MainActivity.this);
                tvTitle.setTextSize(15);
                tvTitle.setTypeface(null, Typeface.BOLD);
                tvTitle.setTextColor(Color.parseColor("#0F172A"));
                top.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                tvAmount = new TextView(MainActivity.this);
                tvAmount.setTextSize(14);
                tvAmount.setTypeface(null, Typeface.BOLD);
                tvAmount.setTextColor(Color.parseColor("#0F766E"));
                top.addView(tvAmount);

                card.addView(top);

                LinearLayout bottom = new LinearLayout(MainActivity.this);
                bottom.setOrientation(LinearLayout.HORIZONTAL);
                bottom.setPadding(0, dp(4), 0, 0);

                tvSub = new TextView(MainActivity.this);
                tvSub.setTextSize(12);
                tvSub.setTextColor(Color.parseColor("#64748B"));
                bottom.addView(tvSub, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                tvStatus = new TextView(MainActivity.this);
                tvStatus.setTextSize(11);
                tvStatus.setTypeface(null, Typeface.BOLD);
                bottom.addView(tvStatus);

                card.addView(bottom);
                card.setTag(new TextView[]{tvTitle, tvAmount, tvSub, tvStatus});
            } else {
                card = (LinearLayout) convertView;
                TextView[] views = (TextView[]) card.getTag();
                tvTitle = views[0];
                tvAmount = views[1];
                tvSub = views[2];
                tvStatus = views[3];
            }

            Transaction tx = filteredTransactions.get(position);
            tvTitle.setText(tx.description);
            tvAmount.setText("Rp " + rupiahFormat.format(tx.amount));
            tvSub.setText("#" + tx.no + " • " + tx.date + " • " + tx.category + " • " + tx.responsible);
            if (tx.isPayed) {
                tvStatus.setText("LUNAS");
                tvStatus.setTextColor(Color.parseColor("#15803D"));
            } else {
                tvStatus.setText("BELUM");
                tvStatus.setTextColor(Color.parseColor("#DC2626"));
            }
            return card;
        }
    }
}
