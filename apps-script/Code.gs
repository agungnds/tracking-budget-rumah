/**
 * Google Apps Script Web App untuk Tracking Renovasi Rumah
 * Mendukung HTTP JSON API untuk APK lokal (via ?action=... / POST JSON)
 * sekaligus tetap mempertahankan aturan & struktur asli sheet 'transaction' dan 'master data'/'config'.
 */

function doGet(e) {
  const params = (e && e.parameter) ? e.parameter : {};
  const action = params.action ? String(params.action).toLowerCase() : '';

  if (action === 'config') {
    return jsonOut_(getConfigData());
  }
  if (action === 'all') {
    return jsonOut_(getAllTransactions());
  }

  return HtmlService.createTemplateFromFile('Index')
    .evaluate()
    .setTitle('Tracking Renovasi Rumah')
    .addMetaTag('viewport', 'width=device-width, initial-scale=1')
    .setXFrameOptionsMode(HtmlService.XFrameOptionsMode.ALLOWALL);
}

function doPost(e) {
  try {
    const body = (e && e.postData && e.postData.contents)
      ? JSON.parse(e.postData.contents)
      : {};
    const action = String(body.action || '').toLowerCase();

    if (action === 'save') {
      return jsonOut_(saveTransaction(body));
    }
    if (action === 'toggle_payed') {
      return jsonOut_(updateIsPayed(Number(body.rowIndex), body.isPayed));
    }
    if (action === 'config') {
      return jsonOut_(getConfigData());
    }
    if (action === 'all') {
      return jsonOut_(getAllTransactions());
    }

    return jsonOut_({ success: false, message: 'Action tidak dikenal: ' + action });
  } catch (error) {
    return jsonOut_({ success: false, message: 'Error: ' + error.toString() });
  }
}

function jsonOut_(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

/**
 * Mengambil data konfigurasi (dropdown Kategori & Penanggung Jawab) dari sheet ke-2 / 'config'
 * sekaligus menghitung rekap pengeluaran & status pembayaran dari sheet 'transaction'.
 */
function getConfigData() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const sheets = ss.getSheets();
  const configSheet = sheets.length > 1 ? sheets[1] : ss.getSheetByName('config');

  let categories = [];
  let responsibles = [];

  if (configSheet) {
    const data = configSheet.getDataRange().getValues();
    if (data.length > 1) {
      for (let i = 1; i < data.length; i++) {
        if (data[i][0]) categories.push(data[i][0].toString().trim());
        if (data[i][1]) responsibles.push(data[i][1].toString().trim());
      }
    }
  }

  const summary = getCategorySummary(ss);

  return {
    success: true,
    categories: [...new Set(categories)],
    responsibles: [...new Set(responsibles)],
    categorySummary: summary.categorySummary,
    payedSummary: summary.payedSummary,
    totalExpense: summary.totalExpense
  };
}

/**
 * Menghitung total biaya per kategori, status lunas/belum lunas, dan total pengeluaran
 */
function getCategorySummary(ss) {
  if (!ss) ss = SpreadsheetApp.getActiveSpreadsheet();
  let sheet = ss.getSheetByName('transaction');
  if (!sheet) sheet = ss.getSheets()[0];

  const categorySummary = {};
  const payedSummary = { 'Lunas': 0, 'Belum Lunas': 0 };
  let totalExpense = 0;

  const lastRow = sheet.getLastRow();
  if (lastRow > 1) {
    const data = sheet.getRange(2, 1, lastRow - 1, sheet.getLastColumn()).getValues();
    data.forEach(row => {
      const amount = Number(row[2]) || 0;
      const isPayed = String(row[3]).toUpperCase() === 'TRUE';
      const cat = row[4] ? row[4].toString().trim() : 'Lainnya';

      if (amount > 0) {
        categorySummary[cat] = (categorySummary[cat] || 0) + amount;
        totalExpense += amount;

        if (isPayed) {
          payedSummary['Lunas'] += amount;
        } else {
          payedSummary['Belum Lunas'] += amount;
        }
      }
    });
  }

  return { categorySummary, payedSummary, totalExpense };
}

/**
 * Menyimpan data transaksi baru ke sheet 'transaction'
 */
function saveTransaction(formData) {
  try {
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    let sheet = ss.getSheetByName('transaction');
    if (!sheet) sheet = ss.getSheets()[0];

    const lastRow = sheet.getLastRow();
    let newNo = 1;
    if (lastRow > 1) {
      const lastNoVal = sheet.getRange(lastRow, 1).getValue();
      if (!isNaN(lastNoVal) && lastNoVal !== '') {
        newNo = Number(lastNoVal) + 1;
      } else {
        newNo = lastRow;
      }
    }

    const now = new Date();
    const timeZone = ss.getSpreadsheetTimeZone() || 'Asia/Jakarta';
    const dateStr = Utilities.formatDate(now, timeZone, 'yyyy-MM-dd');
    const hourStr = Utilities.formatDate(now, timeZone, 'HH:mm:ss');

    sheet.appendRow([
      newNo,
      dateStr,
      Number(formData.amount),
      formData.isPayed === 'TRUE' || formData.isPayed === true ? 'TRUE' : 'FALSE',
      formData.category,
      formData.responsible,
      hourStr,
      formData.description || ''
    ]);

    const summary = getCategorySummary(ss);

    return {
      success: true,
      message: 'Data transaksi berhasil disimpan!',
      categorySummary: summary.categorySummary,
      payedSummary: summary.payedSummary,
      totalExpense: summary.totalExpense
    };
  } catch (error) {
    return { success: false, message: 'Gagal menyimpan: ' + error.toString() };
  }
}

/**
 * Mengambil seluruh data transaksi untuk ditampilkan pada halaman 'All Data'
 */
function getAllTransactions() {
  try {
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    let sheet = ss.getSheetByName('transaction');
    if (!sheet) sheet = ss.getSheets()[0];

    const lastRow = sheet.getLastRow();
    if (lastRow <= 1) return { success: true, data: [] };

    const timeZone = ss.getSpreadsheetTimeZone() || 'Asia/Jakarta';
    const data = sheet.getRange(2, 1, lastRow - 1, 8).getValues();
    const transactions = data.map((row, index) => {
      let dateVal = row[1];
      if (dateVal instanceof Date) {
        dateVal = Utilities.formatDate(dateVal, timeZone, 'yyyy-MM-dd');
      }
      let hourVal = row[6];
      if (hourVal instanceof Date) {
        hourVal = Utilities.formatDate(hourVal, timeZone, 'HH:mm:ss');
      }
      return {
        rowIndex: index + 2,
        no: row[0],
        date: dateVal ? dateVal.toString() : '',
        amount: Number(row[2]) || 0,
        isPayed: String(row[3]).toUpperCase() === 'TRUE',
        category: row[4] ? row[4].toString() : '',
        responsible: row[5] ? row[5].toString() : '',
        hour: hourVal ? hourVal.toString() : '',
        description: row[7] ? row[7].toString() : ''
      };
    });

    transactions.reverse();
    return { success: true, data: transactions };
  } catch (error) {
    return { success: false, message: error.toString(), data: [] };
  }
}

/**
 * Mengubah status 'is payed' untuk baris tertentu pada sheet 'transaction'
 */
function updateIsPayed(rowIndex, isPayed) {
  try {
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    let sheet = ss.getSheetByName('transaction');
    if (!sheet) sheet = ss.getSheets()[0];

    const val = (isPayed === true || isPayed === 'TRUE') ? 'TRUE' : 'FALSE';
    sheet.getRange(rowIndex, 4).setValue(val);

    const summary = getCategorySummary(ss);

    return {
      success: true,
      message: 'Status pembayaran berhasil diperbarui!',
      categorySummary: summary.categorySummary,
      payedSummary: summary.payedSummary,
      totalExpense: summary.totalExpense
    };
  } catch (error) {
    return { success: false, message: 'Gagal memperbarui status: ' + error.toString() };
  }
}
