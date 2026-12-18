package DBMS;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;

public class BitmapIndex implements Serializable {
	
	private static final long serialVersionUID =1L;
	
	String columnName;
	HashMap<String ,String>valueMap;
	
	public BitmapIndex (String columnName){
		this.columnName =columnName;
		this.valueMap=new HashMap<>();
		
	}
	private static String repeatZeros(int count) {
	    StringBuilder sb = new StringBuilder();
	    for (int i = 0; i < count; i++) sb.append('0');
	    return sb.toString();
	}
	//bet-get called in createBitMapIndex adds a full bit string for a value
	public void addValueBits(String value,String bits){
		valueMap.put(value,bits);
		
	}
	public String getBits(String value){
		return valueMap.getOrDefault(value,null);
	}
	public void updateOnInsert(String insertedValue){
		if(!valueMap.containsKey(insertedValue)){
			int currentLength=0;
			for (String bits : valueMap.values()){
				currentLength=bits.length();
				break;
			}
			valueMap.put(insertedValue, repeatZeros(currentLength));

			
		}
		for(String key : valueMap.keySet()){
			if(key.equals(insertedValue)){
				valueMap.put(key, valueMap.get(key)+"1");
			}else {
				valueMap.put(key, valueMap.get(key)+"0");
			}
		}
		
	}
	 public static String andBitStrings(String bits1, String bits2) {
	        StringBuilder result = new StringBuilder();
	        for (int i = 0; i < bits1.length(); i++) {
	            result.append((bits1.charAt(i) == '1' && bits2.charAt(i) == '1') ? '1' : '0');
	        }
	        return result.toString();
	    }

	 public static ArrayList<Integer> getMatchingPositions(String bits) {
	        ArrayList<Integer> positions = new ArrayList<>();
	        for (int i = 0; i < bits.length(); i++) {
	            if (bits.charAt(i) == '1') positions.add(i);
	        }
	        return positions;
	    }
}