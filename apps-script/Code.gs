/**
 * Google Apps Script Web App for TrackingBudgetRumah
 * Spreadsheet ID: 1hxpx5NrfUS0BYJp5aJ4bYIybl87ggv3F2F8brHwyDpE
 *
 * Deploy as Web App:
 * - Execute as: Me (agungnds@gmail.com)
 * - Who has access: Anyone (protected by API_TOKEN)
 */

const SHEET_TRANSACTION = 'transaction';
const SHEET_MASTER = 'master data';

// Optional: set a secret token here and in the Android app Settings.
// Leave empty "" to disable token check (not recommended for public URLs).
const API_TOKEN = '';

function doGet(e) {
  return handleRequest_(e, null);
}

function doPost(e) {
  let body = {};
  try {
    if (e && e.postData && e.postData.contents) {
      body = JSON.parse(e.postData.contents);
    }
  } catch (err) {
    return jsonResponse_({ ok: false, error: 'Invalid JSON body: ' + err.message });
  }
  return handleRequest_(e, body);
}

function handleRequest_(e, body) {
  try {
    const params = (e && e.parameter) ? e.parameter : {};
    const token = (body && body.token) || params.token || '';
    if (API_TOKEN && token !== API_TOKEN) {
      return jsonResponse_({ ok: false, error: 'Unauthorized: invalid token' });
    }

    const action = ((body && body.action) || params.action || 'list').toLowerCase();

    if (action === 'list' || action === 'read') {
      return jsonResponse_(listData_());
    }
    if (action === 'create') {
      return jsonResponse_(createTransaction_(body));
    }
    if (action === 'update') {
      return jsonResponse_(updateTransaction_(body));
    }
    if (action === 'delete') {
      return jsonResponse_(deleteTransaction_(body));
    }
    if (action === 'toggle_paid') {
      return jsonResponse_(togglePaid_(body));
    }

    return jsonResponse_({ ok: false, error: 'Unknown action: ' + action });
  } catch (err) {
    return jsonResponse_({ ok: false, error: err.message });
  }
}

function getMasterData_(ss) {
  const sheet = ss.getSheetByName(SHEET_MASTER);
  if (!sheet) throw new Error('Sheet "' + SHEET_MASTER + '" not found');
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return { categories: [], responsibles: [] };

  const values = sheet.getRange(2, 1, lastRow - 1, 2).getValues();
  const categories = [];
  const responsibles = [];
  values.forEach(function (row) {
    const cat = String(row[0] || '').trim();
    const resp = String(row[1] || '').trim();
    if (cat && categories.indexOf(cat) === -1) categories.push(cat);
    if (resp && responsibles.indexOf(resp) === -1) responsibles.push(resp);
  });
  return { categories: categories, responsibles: responsibles };
}

function formatDateCell_(val) {
  if (val instanceof Date) {
    return Utilities.formatDate(val, Session.getScriptTimeZone(), 'yyyy-MM-dd');
  }
  return String(val || '').trim();
}

function formatHourCell_(val) {
  if (val instanceof Date) {
    return Utilities.formatDate(val, Session.getScriptTimeZone(), 'HH:mm:ss');
  }
  return String(val || '').trim();
}

function listData_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const master = getMasterData_(ss);
  const sheet = ss.getSheetByName(SHEET_TRANSACTION);
  if (!sheet) throw new Error('Sheet "' + SHEET_TRANSACTION + '" not found');

  const lastRow = sheet.getLastRow();
  const transactions = [];
  let totalAmount = 0;
  let unpaidCount = 0;
  const byCategory = {};

  if (lastRow >= 2) {
    const values = sheet.getRange(2, 1, lastRow - 1, 8).getValues();
    for (let i = 0; i < values.length; i++) {
      const row = values[i];
      const no = row[0];
      const desc = String(row[7] || '').trim();
      if (!no && !row[1] && !row[2] && !desc) continue;

      const amount = Number(row[2]) || 0;
      const isPayed = row[3] === true || String(row[3]).toUpperCase() === 'TRUE';
      const category = String(row[4] || '').trim();
      const responsible = String(row[5] || '').trim();

      totalAmount += amount;
      if (!isPayed) unpaidCount++;
      if (category) {
        byCategory[category] = (byCategory[category] || 0) + amount;
      }

      transactions.push({
        row: i + 2,
        no: Number(no) || (i + 2),
        date: formatDateCell_(row[1]),
        amount: amount,
        isPayed: isPayed,
        category: category,
        responsible: responsible,
        hour: formatHourCell_(row[6]),
        description: desc
      });
    }
  }

  // Return newest first for mobile display
  transactions.reverse();

  return {
    ok: true,
    master: master,
    summary: {
      count: transactions.length,
      totalAmount: totalAmount,
      unpaidCount: unpaidCount,
      byCategory: byCategory
    },
    transactions: transactions
  };
}

function validateInput_(data, master) {
  const dateStr = String(data.date || '').trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(dateStr)) {
    throw new Error('Format tanggal harus YYYY-MM-DD');
  }
  const amount = Number(data.amount);
  if (!isFinite(amount) || amount <= 0) {
    throw new Error('Nominal (amount) harus lebih dari 0');
  }
  const category = String(data.category || '').trim();
  if (master.categories.indexOf(category) === -1) {
    throw new Error('Kategori tidak valid: ' + category);
  }
  const responsible = String(data.responsible || '').trim();
  if (master.responsibles.indexOf(responsible) === -1) {
    throw new Error('Responsible tidak valid: ' + responsible);
  }
  const description = String(data.description || '').trim();
  if (!description) {
    throw new Error('Deskripsi wajib diisi');
  }
  const hourStr = String(data.hour || '').trim() ||
    Utilities.formatDate(new Date(), Session.getScriptTimeZone(), 'HH:mm:ss');
  const isPayed = data.isPayed === true || String(data.isPayed).toUpperCase() === 'TRUE';

  return {
    dateStr: dateStr,
    amount: Math.round(amount),
    isPayed: isPayed,
    category: category,
    responsible: responsible,
    hourStr: hourStr,
    description: description
  };
}

function parseDateTime_(dateStr, hourStr) {
  const dParts = dateStr.split('-');
  const dateObj = new Date(Number(dParts[0]), Number(dParts[1]) - 1, Number(dParts[2]));
  const hParts = hourStr.split(':');
  const timeObj = new Date(1899, 11, 30, Number(hParts[0] || 0), Number(hParts[1] || 0), Number(hParts[2] || 0));
  return { dateObj: dateObj, timeObj: timeObj };
}

function createTransaction_(data) {
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    const master = getMasterData_(ss);
    const v = validateInput_(data, master);
    const sheet = ss.getSheetByName(SHEET_TRANSACTION);

    // Find next 'no' based on max existing 'no'
    const lastRow = sheet.getLastRow();
    let maxNo = 1;
    if (lastRow >= 2) {
      const nos = sheet.getRange(2, 1, lastRow - 1, 1).getValues();
      nos.forEach(function (r) {
        const n = Number(r[0]);
        if (n > maxNo) maxNo = n;
      });
    }
    const nextNo = maxNo + 1;
    const targetRow = lastRow + 1;
    const dt = parseDateTime_(v.dateStr, v.hourStr);

    sheet.getRange(targetRow, 1, 1, 8).setValues([[
      nextNo,
      dt.dateObj,
      v.amount,
      v.isPayed,
      v.category,
      v.responsible,
      dt.timeObj,
      v.description
    ]]);

    // Match existing sheet formatting
    sheet.getRange(targetRow, 2).setNumberFormat('yyyy-mm-dd');
    sheet.getRange(targetRow, 3).setNumberFormat('#,##0');
    sheet.getRange(targetRow, 4).insertCheckboxes();
    sheet.getRange(targetRow, 7).setNumberFormat('h:mm:ss');

    return { ok: true, no: nextNo, row: targetRow };
  } finally {
    lock.releaseLock();
  }
}

function findRowByNo_(sheet, no) {
  const lastRow = sheet.getLastRow();
  if (lastRow < 2) return -1;
  const nos = sheet.getRange(2, 1, lastRow - 1, 1).getValues();
  for (let i = 0; i < nos.length; i++) {
    if (Number(nos[i][0]) === Number(no)) {
      return i + 2;
    }
  }
  return -1;
}

function updateTransaction_(data) {
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    const no = Number(data.no);
    if (!no) throw new Error('Field "no" wajib untuk update');

    const ss = SpreadsheetApp.getActiveSpreadsheet();
    const master = getMasterData_(ss);
    const v = validateInput_(data, master);
    const sheet = ss.getSheetByName(SHEET_TRANSACTION);
    const targetRow = findRowByNo_(sheet, no);
    if (targetRow === -1) throw new Error('Transaksi no ' + no + ' tidak ditemukan');

    const dt = parseDateTime_(v.dateStr, v.hourStr);
    sheet.getRange(targetRow, 2, 1, 7).setValues([[
      dt.dateObj,
      v.amount,
      v.isPayed,
      v.category,
      v.responsible,
      dt.timeObj,
      v.description
    ]]);

    return { ok: true, no: no, row: targetRow };
  } finally {
    lock.releaseLock();
  }
}

function togglePaid_(data) {
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    const no = Number(data.no);
    if (!no) throw new Error('Field "no" wajib');
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    const sheet = ss.getSheetByName(SHEET_TRANSACTION);
    const targetRow = findRowByNo_(sheet, no);
    if (targetRow === -1) throw new Error('Transaksi no ' + no + ' tidak ditemukan');

    const current = sheet.getRange(targetRow, 4).getValue() === true;
    const next = (typeof data.isPayed === 'boolean') ? data.isPayed : !current;
    sheet.getRange(targetRow, 4).setValue(next);
    return { ok: true, no: no, isPayed: next };
  } finally {
    lock.releaseLock();
  }
}

function deleteTransaction_(data) {
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    const no = Number(data.no);
    if (!no) throw new Error('Field "no" wajib untuk delete');
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    const sheet = ss.getSheetByName(SHEET_TRANSACTION);
    const targetRow = findRowByNo_(sheet, no);
    if (targetRow === -1) throw new Error('Transaksi no ' + no + ' tidak ditemukan');

    sheet.deleteRow(targetRow);
    return { ok: true, deletedNo: no };
  } finally {
    lock.releaseLock();
  }
}

function jsonResponse_(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
