package DBMS;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class DBApp {
	static int dataPageSize = 2;
	private static Map<String, Map<String, BitmapIndex>> tableIndices = new HashMap<>();

	public static void createTable(String tableName, String[] columnsNames) {
		Table t = new Table(tableName, columnsNames);
		FileManager.storeTable(tableName, t);
	}

	public static void insert(String tableName, String[] record) {
		Table t = FileManager.loadTable(tableName);
		t.insert(record);

		// Update any existing indices
		Map<String, BitmapIndex> tableIndex = tableIndices.get(tableName);
		if (tableIndex != null) {
			ArrayList<String[]> allRecords = t.select();
			int recordIndex = allRecords.size() - 1; // New record is at the end

			for (Map.Entry<String, BitmapIndex> entry : tableIndex.entrySet()) {
				String colName = entry.getKey();
				BitmapIndex index = entry.getValue();
				int colIndex = t.getColumnIndex(colName);
				String value = record[colIndex];
				index.insert(value, recordIndex);
				FileManager.storeTableIndex(tableName, colName, index);
			}
		}

		FileManager.storeTable(tableName, t);
	}

	public static ArrayList<String[]> select(String tableName) {
		Table t = FileManager.loadTable(tableName);
		ArrayList<String[]> res = t.select();
		FileManager.storeTable(tableName, t);
		return res;
	}

	public static ArrayList<String[]> select(String tableName, int pageNumber, int recordNumber) {
		Table t = FileManager.loadTable(tableName);
		ArrayList<String[]> res = t.select(pageNumber, recordNumber);
		FileManager.storeTable(tableName, t);
		return res;
	}

	public static ArrayList<String[]> select(String tableName, String[] cols, String[] vals) {
		Table t = FileManager.loadTable(tableName);
		ArrayList<String[]> res = t.select(cols, vals);
		FileManager.storeTable(tableName, t);
		return res;
	}

	public static String getFullTrace(String tableName) {
		Table t = FileManager.loadTable(tableName);
		String res = t.getFullTrace();
		return res;
	}

	public static String getLastTrace(String tableName) {
		Table t = FileManager.loadTable(tableName);
		String res = t.getLastTrace();
		return res;
	}

	public static ArrayList<String[]> validateRecords(String tableName) {
		Table t = FileManager.loadTable(tableName);
		if (t == null) {
			return new ArrayList<>();
		}

		ArrayList<String[]> allRecords = t.select();
		int totalRecords = allRecords.size();
		int totalPages = (int) Math.ceil((double) totalRecords / dataPageSize);

		ArrayList<String[]> missingRecords = new ArrayList<>();
		int missingPagesCount = 0;

		for (int pageNum = 0; pageNum < totalPages - 1; pageNum++) {
			Page p = FileManager.loadTablePage(tableName, pageNum);
			if (p == null) {
				missingPagesCount++;
				int startIdx = pageNum * dataPageSize;
				int endIdx = Math.min((pageNum + 1) * dataPageSize, totalRecords);
				for (int i = startIdx; i < endIdx; i++) {
					missingRecords.add(allRecords.get(i));
				}
			}
		}

		int totalMissingRecords = missingPagesCount * dataPageSize;
		t.addToTrace("Validating records: " + totalMissingRecords + " records missing.");
		FileManager.storeTable(tableName, t);

		return missingRecords;
	}

	public static void recoverRecords(String tableName, ArrayList<String[]> missing) {
		Table t = FileManager.loadTable(tableName);
		if (t == null) {
			return;
		}

		Map<Integer, ArrayList<String[]>> recordsByPage = new HashMap<>();
		for (String[] record : missing) {
			int pageNum = t.getRecordPageNumber(record);
			if (pageNum >= 0) {
				recordsByPage.computeIfAbsent(pageNum, k -> new ArrayList<>()).add(record);
			}
		}

		ArrayList<Integer> recoveredPages = new ArrayList<>();
		for (Map.Entry<Integer, ArrayList<String[]>> entry : recordsByPage.entrySet()) {
			int pageNum = entry.getKey();
			ArrayList<String[]> pageRecords = entry.getValue();

			Page p = new Page();
			for (String[] record : pageRecords) {
				p.insert(record);
			}

			if (FileManager.storeTablePage(tableName, pageNum, p)) {
				recoveredPages.add(pageNum);
			}
		}

		java.util.Collections.sort(recoveredPages);

		StringBuilder pagesList = new StringBuilder();
		for (int i = 0; i < recoveredPages.size(); i++) {
			pagesList.append(recoveredPages.get(i));
			if (i < recoveredPages.size() - 1) {
				pagesList.append(", ");
			}
		}

		t.addToTrace("Recovering " + missing.size() + " records in pages: [" + pagesList + "].");
		FileManager.storeTable(tableName, t);
	}

	public static void createBitMapIndex(String tableName, String colName) {
		Table t = FileManager.loadTable(tableName);
		if (t == null) {
			return;
		}

		t.addIndexedColumn(colName);
		BitmapIndex index = new BitmapIndex();

		ArrayList<String[]> records = t.select();
		for (int i = 0; i < records.size(); i++) {
			String[] record = records.get(i);
			int colIndex = t.getColumnIndex(colName);
			if (colIndex >= 0 && colIndex < record.length) {
				String value = record[colIndex];
				index.insert(value, i);
			}
		}

		tableIndices.computeIfAbsent(tableName, k -> new HashMap<>()).put(colName, index);
		FileManager.storeTableIndex(tableName, colName, index);

		t.addToTrace("Index created for column: " + colName);
		FileManager.storeTable(tableName, t);
	}

	public static String getValueBits(String tableName, String colName, String value) {
		if (tableName == null || colName == null) {
			return "";
		}
		BitmapIndex index = FileManager.loadTableIndex(tableName, colName);
		if (index == null) {
			return "";
		}
		return index.getBitmap(value);
	}

	public static ArrayList<String[]> selectIndex(String tableName, String[] cols, String[] vals) {
		if (tableName == null || cols == null || vals == null || cols.length != vals.length) {
			return new ArrayList<>();
		}

		Table t = FileManager.loadTable(tableName);
		if (t == null) {
			return new ArrayList<>();
		}

		ArrayList<String[]> result = new ArrayList<>();

		ArrayList<String> indexedCols = new ArrayList<>();
		ArrayList<String> nonIndexedCols = new ArrayList<>();
		ArrayList<String> nonIndexedVals = new ArrayList<>();

		for (int i = 0; i < cols.length; i++) {
			if (FileManager.loadTableIndex(tableName, cols[i]) != null) {
				indexedCols.add(cols[i]);
			} else {
				nonIndexedCols.add(cols[i]);
				nonIndexedVals.add(vals[i]);
			}
		}

		if (indexedCols.isEmpty()) {
			result = t.select(cols, vals);
		} else {
			ArrayList<String> bitmaps = new ArrayList<>();
			for (int i = 0; i < indexedCols.size(); i++) {
				String bitmap = getValueBits(tableName, indexedCols.get(i), vals[i]);
				bitmaps.add(bitmap);
			}

			String finalBitmap = bitmaps.get(0);
			for (int i = 1; i < bitmaps.size(); i++) {
				finalBitmap = andBitmaps(finalBitmap, bitmaps.get(i));
			}

			ArrayList<String[]> allRecords = t.select();
			for (int i = 0; i < finalBitmap.length(); i++) {
				if (finalBitmap.charAt(i) == '1' && i < allRecords.size()) {
					result.add(allRecords.get(i));
				}
			}

			if (!nonIndexedCols.isEmpty()) {
				ArrayList<String[]> filteredResult = new ArrayList<>();
				for (String[] record : result) {
					boolean matches = true;
					for (int i = 0; i < nonIndexedCols.size(); i++) {
						int colIndex = t.getColumnIndex(nonIndexedCols.get(i));
						if (colIndex >= 0 && colIndex < record.length &&
								!record[colIndex].equals(nonIndexedVals.get(i))) {
							matches = false;
							break;
						}
					}
					if (matches) {
						filteredResult.add(record);
					}
				}
				result = filteredResult;
			}
		}

		java.util.Collections.sort(indexedCols);
		StringBuilder indexedColsStr = new StringBuilder();
		for (int i = 0; i < indexedCols.size(); i++) {
			indexedColsStr.append(indexedCols.get(i));
			if (i < indexedCols.size() - 1) {
				indexedColsStr.append(", ");
			}
		}

		StringBuilder nonIndexedColsStr = new StringBuilder();
		for (int i = 0; i < nonIndexedCols.size(); i++) {
			nonIndexedColsStr.append(nonIndexedCols.get(i));
			if (i < nonIndexedCols.size() - 1) {
				nonIndexedColsStr.append(", ");
			}
		}

		StringBuilder trace = new StringBuilder();
		trace.append("Select index condition:").append(arrayToString(cols)).append("->").append(arrayToString(vals));
		trace.append(", Indexed columns: [").append(indexedColsStr).append("]");
		if (!nonIndexedCols.isEmpty()) {
			trace.append(", Non Indexed: [").append(nonIndexedColsStr).append("]");
		}
		trace.append(", Final count: ").append(result.size());

		t.addToTrace(trace.toString());
		FileManager.storeTable(tableName, t);

		return result;
	}

	private static String andBitmaps(String b1, String b2) {
		StringBuilder result = new StringBuilder();
		int minLength = Math.min(b1.length(), b2.length());
		for (int i = 0; i < minLength; i++) {
			result.append(b1.charAt(i) == '1' && b2.charAt(i) == '1' ? '1' : '0');
		}
		return result.toString();
	}

	private static String arrayToString(String[] arr) {
		StringBuilder sb = new StringBuilder("[");
		for (int i = 0; i < arr.length; i++) {
			sb.append(arr[i]);
			if (i < arr.length - 1) {
				sb.append(", ");
			}
		}
		sb.append("]");
		return sb.toString();
	}
}
