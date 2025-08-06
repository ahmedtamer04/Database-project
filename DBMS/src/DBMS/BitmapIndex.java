package DBMS;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

public class BitmapIndex implements Serializable {
    private static final long serialVersionUID = 1L;
    private Map<String, String> valueToBitmap;
    private int totalRecords;

    public BitmapIndex() {
        this.valueToBitmap = new HashMap<>();
        this.totalRecords = 0;
    }

    public void insert(String value, int recordIndex) {
        if (value == null) {
            value = ""; // Handle null values
        }
        String bitmap = valueToBitmap.getOrDefault(value, "");
        while (bitmap.length() <= recordIndex) {
            bitmap += "0";
        }
        char[] bitmapArray = bitmap.toCharArray();
        bitmapArray[recordIndex] = '1';
        valueToBitmap.put(value, new String(bitmapArray));
        totalRecords = Math.max(totalRecords, recordIndex + 1);
    }

    public String getBitmap(String value) {
        if (value == null) {
            value = ""; // Handle null values
        }
        String bitmap = valueToBitmap.getOrDefault(value, "");
        while (bitmap.length() < totalRecords) {
            bitmap += "0";
        }
        return bitmap;
    }

    public void updateTotalRecords(int newTotal) {
        if (newTotal < 0) {
            newTotal = 0;
        }
        this.totalRecords = newTotal;
        // Pad all bitmaps to match new total
        for (String value : valueToBitmap.keySet()) {
            String bitmap = valueToBitmap.get(value);
            while (bitmap.length() < totalRecords) {
                bitmap += "0";
            }
            valueToBitmap.put(value, bitmap);
        }
    }

    public int getTotalRecords() {
        return totalRecords;
    }
} 