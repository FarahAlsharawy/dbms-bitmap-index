package DBMS;

import java.io.IOException;
import java.util.Collections;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Collections;

public class DBApp
{
	static int dataPageSize = 2;


	public static void createTable(String tableName, String[] columnsNames)
	{
		Table t = new Table(tableName, columnsNames);
		FileManager.storeTable(tableName, t);
	}

	public static void insert(String tableName, String[] record)
	{
		Table t = FileManager.loadTable(tableName);
		t.insert(record);
		ArrayList<String>indexedCols=t.getIndexedColumns();
		String[]colNames=t.getColumnsNames();
		for(String indexedCol : indexedCols){
			BitmapIndex index = FileManager.loadTableIndex(tableName,indexedCol);
			if(index!=null){
				for(int i =0;i<colNames.length;i++){
					if (colNames[i].equals(indexedCol)){
						index.updateOnInsert(record[i]);
						FileManager.storeTableIndex(tableName,indexedCol,index);
						break;
					}
				}
			}
		}
		
		FileManager.storeTable(tableName, t);
	}

	public static ArrayList<String []> select(String tableName)
	{
		Table t = FileManager.loadTable(tableName);
		ArrayList<String []> res = t.select();
		FileManager.storeTable(tableName, t);
		return res;
	}

	public static ArrayList<String []> select(String tableName, int pageNumber, int recordNumber)
	{
		Table t = FileManager.loadTable(tableName);
		ArrayList<String []> res = t.select(pageNumber, recordNumber);
		FileManager.storeTable(tableName, t);
		return res;
	}

	public static ArrayList<String []> select(String tableName, String[] cols, String[] vals)
	{
		Table t = FileManager.loadTable(tableName);
		ArrayList<String []> res = t.select(cols, vals);
		FileManager.storeTable(tableName, t);
		return res;
	}

	public static String getFullTrace(String tableName)
	{
		Table t = FileManager.loadTable(tableName);
		String res = t.getFullTrace();
		return res;
	}

	public static String getLastTrace(String tableName)
	{
		Table t = FileManager.loadTable(tableName);
		String res = t.getLastTrace();
		return res;
	}
	public static void createBitMapIndex(String tableName, String colName) {
	    long startTime = System.currentTimeMillis();

	    Table t = FileManager.loadTable(tableName);
	    String[] colNames = t.getColumnsNames();
	    int pageCount = t.getPageCount();

	    
	    int colIndex = -1;
	    for (int i = 0; i < colNames.length; i++) {
	        if (colNames[i].equals(colName)) {  //han-check el col name
	            colIndex = i;
	            break;
	        }
	    }

	    //nesshof el values in order 
	    ArrayList<String> allValues = new ArrayList<>();
	    for (int p = 0; p < pageCount; p++) {
	        Page page = FileManager.loadTablePage(tableName, p);
	        if (page != null) {
	            for (String[] record : page.select()) {
	                allValues.add(record[colIndex]);
	            }
	        }
	    }

	   
	    BitmapIndex index = new BitmapIndex(colName);
	    HashSet<String> seen = new HashSet<>();
	    for (String val : allValues) {
	        if (!seen.contains(val)) {
	            seen.add(val);
	            StringBuilder bits = new StringBuilder();
	            for (String v : allValues) {
	                bits.append(v.equals(val) ? "1" : "0");
	            }
	            index.addValueBits(val, bits.toString());
	        }
	    }

	    // Save index and update table metadata
	    FileManager.storeTableIndex(tableName, colName, index);
	    t.addIndexedColumn(colName);

	    long stopTime = System.currentTimeMillis();
	    t.addTrace("Index created for column: " + colName
	            + ", execution time (mil): " + (stopTime - startTime));

	    FileManager.storeTable(tableName, t);
	}
	public static String getValueBits(String tableName, String colName, String value) {
	    BitmapIndex index = FileManager.loadTableIndex(tableName, colName);
	    if (index == null) return null;
	    
	    String bits = index.getBits(value);
	  //law mesh mawgoda yeb2a zeros
	    if (bits == null) {
	        Table t = FileManager.loadTable(tableName);
	        return repeatZeros(t.getRecordsCount());
	    }
	    
	    return bits;
	}
	public static ArrayList<String[]> selectIndex(String tableName, String[] cols, String[] vals) {
		long startTime = System.currentTimeMillis();
		
		Table t = FileManager.loadTable(tableName);
		
		ArrayList<String> indexedQueried = new ArrayList<>();
		ArrayList<String> nonIndexedQueried = new ArrayList<>();
		ArrayList<String> nonIndexedVals = new ArrayList<>();
		
		for (int i = 0; i < cols.length; i++) {
			if (t.isIndexed(cols[i])) {
				indexedQueried.add(cols[i]);
			} else {
				nonIndexedQueried.add(cols[i]);
				nonIndexedVals.add(vals[i]);
			}
		}
		
		ArrayList<String[]> result = new ArrayList<>();
		if (indexedQueried.isEmpty()) {
			// Case: No indexes, perform full linear search
			result = t.select(cols, vals);
			long stopTime = System.currentTimeMillis();
			
			// Alphabetically sort non-indexed columns to match test assertions
			ArrayList<String> sortedNonIndexed = new ArrayList<>(nonIndexedQueried);
			Collections.sort(sortedNonIndexed);
			
			String tracer = "Select index condition:" + Arrays.toString(cols)
					+ "->" + Arrays.toString(vals)
					+ ", Non Indexed:" + sortedNonIndexed.toString()
					+ ", Final count: " + result.size()
					+ ", execution time (mil):" + (stopTime - startTime);
			
			t.addTrace(tracer);
			FileManager.storeTable(tableName, t);
			return result;
		}
		
		String combinedBits = null;
		for (String indexedCol : indexedQueried) {
			String queryVal = null;
			for (int i = 0; i < cols.length; i++) {
				if (cols[i].equals(indexedCol)) {
					queryVal = vals[i];
					break;
				}
			}
			BitmapIndex index = FileManager.loadTableIndex(tableName, indexedCol);
			String bits = (index != null) ? index.getBits(queryVal) : null;

			if (bits == null) {
				combinedBits = repeatZeros(t.getRecordsCount());
				break;
			}
			combinedBits = (combinedBits == null)
					? bits
					: BitmapIndex.andBitStrings(combinedBits, bits);
		}

		int indexedSelectionCount = 0;
		ArrayList<Integer> positions = BitmapIndex.getMatchingPositions(combinedBits);
		indexedSelectionCount = positions.size();
		
		int pageSize = DBApp.dataPageSize;
		ArrayList<String[]> candidates = new ArrayList<>();

		for (int pos : positions) {
			int pageNum = pos / pageSize;
			int recNum = pos % pageSize;
			Page page = FileManager.loadTablePage(tableName, pageNum);
			if (page != null) {
				ArrayList<String[]> recs = page.select();
				if (recNum < recs.size()) {
					candidates.add(recs.get(recNum));
				}
			}
		}
		
		if (nonIndexedQueried.isEmpty()) {
			result = candidates;
		} else {
			String[] nonIdxColsArr = nonIndexedQueried.toArray(new String[0]);
			String[] nonIdxValsArr = nonIndexedVals.toArray(new String[0]);
			String[] cond = t.fixCond(nonIdxColsArr, nonIdxValsArr);

			for (String[] record : candidates) {
				boolean match = true;
				for (int i = 0; i < cond.length; i++) {
					if (cond[i] != null && !cond[i].equals(record[i])) {
						match = false;
						break;
					}
				}
				if (match) result.add(record);
			}
		}
		
		long stopTime = System.currentTimeMillis();
		
		
		ArrayList<String> sortedIndexed = new ArrayList<>(indexedQueried);
		Collections.sort(sortedIndexed);
		ArrayList<String> sortedNonIndexed = new ArrayList<>(nonIndexedQueried);
		Collections.sort(sortedNonIndexed);
		
		String tracer = "Select index condition:" + Arrays.toString(cols)
				+ "->" + Arrays.toString(vals)
				+ ", Indexed columns:" + sortedIndexed.toString()
				+ ", Indexed selection count:" + indexedSelectionCount;

		if (!sortedNonIndexed.isEmpty()) {
			tracer += ", Non Indexed:" + sortedNonIndexed.toString();
		}

		tracer += ", Final count: " + result.size()
				+ ", execution time (mil):" + (stopTime - startTime);

		t.addTrace(tracer);
		FileManager.storeTable(tableName, t);

		return result;
	}
	private static String repeatZeros(int count) {
	    StringBuilder sb = new StringBuilder();
	    for (int i = 0; i < count; i++) sb.append('0');
	    return sb.toString();
	}
	
	public static ArrayList<String[]> validateRecords(String tableName) {
	    Table t = FileManager.loadTable(tableName);
	    String fullTrace = t.getFullTrace();
	    String[] lines = fullTrace.split("\n");

	    HashMap<Integer, ArrayList<String[]>> expectedByPage = new HashMap<>();

	    for (String line : lines) {
	        if (line.startsWith("Inserted:")) {
	            
	            int bracketStart = line.indexOf('[');
	            int bracketEnd = line.indexOf(']');
	            String recordStr = line.substring(bracketStart + 1, bracketEnd);
	            String[] record = recordStr.split(", ");

	            int pageNumStart = line.indexOf("at page number:") + "at page number:".length();
	            int pageNumEnd = line.indexOf(",", pageNumStart);
	            int pageNum = Integer.parseInt(line.substring(pageNumStart, pageNumEnd).trim());

	            expectedByPage.computeIfAbsent(pageNum, k -> new ArrayList<>()).add(record);
	        }
	    }

	    
	    ArrayList<String[]> missingRecords = new ArrayList<>();

	    for (int pageNum : expectedByPage.keySet()) {
	        Page p = FileManager.loadTablePage(tableName, pageNum);
	        if (p == null) {
	           
	            missingRecords.addAll(expectedByPage.get(pageNum));
	        }
	    }

	    t.addTrace("Validating records: " + missingRecords.size() + " records missing.");
	    FileManager.storeTable(tableName, t);

	    return missingRecords;
	}
	public static void recoverRecords(String tableName, ArrayList<String[]> missing) {
	    Table t = FileManager.loadTable(tableName);
	    
	    if (missing == null || missing.isEmpty()) {
	        t.addTrace("Recovering 0 records in pages: [].");
	        FileManager.storeTable(tableName, t);
	        return;
	    }

	    String fullTrace = t.getFullTrace();
	    String[] lines = fullTrace.split("\n");


	    ArrayList<String[]> allRecordsInOrder = new ArrayList<>();
	    for (String line : lines) {
	        if (line.startsWith("Inserted:")) {
	            int bracketStart = line.indexOf('[');
	            int bracketEnd = line.indexOf(']');
	            String recordStr = line.substring(bracketStart + 1, bracketEnd);
	            String[] record = recordStr.split(", ");
	            allRecordsInOrder.add(record);
	        }
	    }

	   
	    HashSet<String> missingKeys = new HashSet<>();
	    for (String[] rec : missing) {
	        missingKeys.add(Arrays.toString(rec));
	    }

	 
	    HashMap<Integer, ArrayList<String[]>> recoverByPage = new HashMap<>();
	    int pageSize = DBApp.dataPageSize;

	    for (int i = 0; i < allRecordsInOrder.size(); i++) {
	        String key = Arrays.toString(allRecordsInOrder.get(i));
	        if (missingKeys.contains(key)) {
	            int pageNum = i / pageSize;
	            recoverByPage.computeIfAbsent(pageNum, k -> new ArrayList<>())
	                         .add(allRecordsInOrder.get(i));
	        }
	    }

	  
	    ArrayList<Integer> recoveredPages = new ArrayList<>(recoverByPage.keySet());
	    Collections.sort(recoveredPages);

	    for (int pageNum : recoveredPages) {
	        Page page = new Page();
	        for (String[] rec : recoverByPage.get(pageNum)) {
	            page.insert(rec);
	        }
	        FileManager.storeTablePage(tableName, pageNum, page);
	    }

	    t.addTrace("Recovering " + missing.size() + " records in pages: " 
	            + recoveredPages + ".");
	    FileManager.storeTable(tableName, t);
	}


	public static void main(String []args) throws IOException
	{
		FileManager.reset();
		String[] cols = {"id","name","major","semester","gpa"};
		createTable("student", cols);
		String[] r1 = {"1", "stud1", "CS", "5", "0.9"};
		insert("student", r1);
		String[] r2 = {"2", "stud2", "BI", "7", "1.2"};
		insert("student", r2);
		String[] r3 = {"3", "stud3", "CS", "2", "2.4"};
		insert("student", r3);
		String[] r4 = {"4", "stud4", "DMET", "9", "1.2"};
		insert("student", r4);
		String[] r5 = {"5", "stud5", "BI", "4", "3.5"};
		insert("student", r5);
		 System.out.println("Output of selecting the whole table content:");
		ArrayList<String[]> result1 = select("student");
		 for (String[] array : result1) {
		 for (String str : array) {
		 System.out.print(str + " ");
		 }
		 System.out.println();
		 }
		 
		 System.out.println("--------------------------------");
		 System.out.println("Output of selecting the output by position:");
		ArrayList<String[]> result2 = select("student", 1, 1);
		 for (String[] array : result2) {
		 for (String str : array) {
		 System.out.print(str + " ");
		 }
		 System.out.println(); 
		 }
		 
		 System.out.println("--------------------------------");
		 System.out.println("Output of selecting the output by column condition:");
		ArrayList<String[]> result3 = select("student", new String[]{"gpa"}, new
		String[]{"1.2"});
		 for (String[] array : result3) {
		 for (String str : array) {
		 System.out.print(str + " ");
		 }
		 System.out.println(); 
		 }
		 System.out.println("--------------------------------");
		System.out.println("Full Trace of the table:");
		System.out.println(getFullTrace("student"));
		System.out.println("--------------------------------");
		System.out.println("Last Trace of the table:");
		System.out.println(getLastTrace("student"));
		System.out.println("--------------------------------");
		System.out.println("The trace of the Tables Folder:");
		System.out.println(FileManager.trace());
		FileManager.reset();
		System.out.println("--------------------------------");
		System.out.println("The trace of the Tables Folder after resetting:");
		System.out.println(FileManager.trace());
	}

}
