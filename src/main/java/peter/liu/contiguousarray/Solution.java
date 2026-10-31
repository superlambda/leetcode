package peter.liu. contiguousarray;

import java.util.HashMap;
import java.util.Map;

public class Solution {
   public int findMaxLength(int[] nums) {
        Map<Integer, Integer> firstIndex = new HashMap<> ();
        firstIndex.put(0, -1);
        
        int maxLength = 0;
        int sum = 0;
        
        for (int i = 0; i < nums.length; i++) {
            sum += nums[i] == 0? -1 : 1;
            
            if (firstIndex.containsKey(sum)) {
                maxLength = Math.max(maxLength, i - firstIndex.get(sum));
            } else {
                firstIndex.put(sum, i);
            }
        }
        
        return maxLength;
        
        
    }
}
