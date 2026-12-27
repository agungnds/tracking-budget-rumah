# Budget Rumah — Minimal Android APK + Google Sheets

Aplikasi Android native minimalis (tanpa dependency eksternal, ukuran APK ~150–300 KB setelah R8 minify) yang melakukan **CRUD** langsung ke Google Sheets **`TrackingBudgetRumah`** (`1hxpx5NrfUS0BYJp5aJ4bYIybl87ggv3F2F8brHwyDpE`).

## Struktur Folder
- `apps-script/Code.gs` — Backend Google Apps Script (Web App API untuk `list`, `create`, `update`, `toggle_paid`, `delete` sesuai validasi `master data` & format sheet `transaction`).
- `web/` — **Web App / PWA super ringan (< 20 KB)** yang bisa langsung dibuka di browser HP/PC atau di-install ("Add to Home Screen").
- `android/` — Source code Android native (pure Java + Android SDK, 0 library pihak ketiga, ukuran APK ~19 KB).
- `.github/workflows/build-apk.yml` — Workflow GitHub Actions untuk mem-build file `.apk` secara otomatis.
- `data/` — Ekspor snapshot lokal dari Google Sheets (`TrackingBudgetRumah.xlsx`, `transaction.csv`, `master_data.csv`).

## Cara Setup (2 Langkah)

### 1. Pasang Google Apps Script di Spreadsheet
1. Buka Google Sheets **TrackingBudgetRumah**.
2. Klik menu **Extensions → Apps Script**.
3. Hapus isi default, lalu salin seluruh isi `apps-script/Code.gs` ke editor.
4. *(Opsional)* Isi `API_TOKEN` di `Code.gs` dengan kata sandi rahasia Anda.
5. Klik **Deploy → New deployment** → pilih tipe **Web app**:
   - **Execute as:** `Me`
   - **Who has access:** `Anyone`
6. Klik **Deploy**, izinkan akses, lalu salin **Web app URL** (`https://script.google.com/macros/s/.../exec`).

### 2. Build File `.apk`
Karena mesin lokal ini tidak memiliki Android SDK, Anda bisa build `.apk` dengan salah satu cara:
- **Via GitHub Actions (otomatis):** Push folder `tracking-budget-rumah` ke repo GitHub Anda, lalu buka tab **Actions → Build Minimal APK** dan unduh artifact `BudgetRumah-release-apk`.
- **Via Android Studio:** Buka folder `android/` di Android Studio → **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

### 3. Hubungkan Aplikasi di HP
1. Install `app-release.apk` di HP Android Anda.
2. Saat pertama kali dibuka, tempel **Web app URL** dari langkah 1 (dan `API_TOKEN` jika diisi) → **Simpan & Sync**.
3. Semua tambah, edit, centang lunas/belum, dan hapus transaksi akan langsung tersimpan ke Google Sheets `TrackingBudgetRumah`.
