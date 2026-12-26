package com.agung.budgetrumah;

import org.json.JSONObject;

public class Transaction {
    public int row;
    public int no;
    public String date;
    public long amount;
    public boolean isPayed;
    public String category;
    public String responsible;
    public String hour;
    public String description;

    public static Transaction fromJson(JSONObject obj) {
        Transaction t = new Transaction();
        t.row = obj.optInt("row", 0);
        t.no = obj.optInt("no", 0);
        t.date = obj.optString("date", "");
        t.amount = obj.optLong("amount", 0);
        t.isPayed = obj.optBoolean("isPayed", true);
        t.category = obj.optString("category", "");
        t.responsible = obj.optString("responsible", "");
        t.hour = obj.optString("hour", "");
        t.description = obj.optString("description", "");
        return t;
    }
}
